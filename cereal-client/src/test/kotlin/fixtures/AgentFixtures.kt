package fixtures

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.agent.AI_BROWSER_AGENT_PACKAGE
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptPackageInstancesByPackageNameInteractor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.script.Release
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.ScriptVariant
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigSection
import com.cereal.client.domain.model.script.configuration.ConfigValue
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationDefinition
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationItemDefinition
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.provider.LlmProvider
import com.cereal.client.domain.provider.ScriptInstallProvider
import com.cereal.client.domain.repository.LlmProviderConfigRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptRepository
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.settings.ai.ModelListLoader
import com.cereal.client.presentation.tasks.script.overview.configuration.ScriptConfigurationViewModel
import com.cereal.sdk.ScriptConfiguration
import com.cereal.sdk.statemodifier.ScriptConfig
import com.cereal.sdk.statemodifier.ScriptConfigValue
import com.cereal.sdk.statemodifier.StateModifier
import com.cereal.sdk.statemodifier.Visibility
import com.github.kittinunf.result.coroutines.SuspendableResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Mirrors the agent script's own `RunMode`, which lives in the script jar the client can't reference. */
enum class FakeRunMode { Once, Repeat }

/** Mirrors the agent's `GoalState`: the script's own validator for the goal. */
private object GoalRequired : StateModifier {
    override fun getVisibility(scriptConfig: ScriptConfig): Visibility = Visibility.VisibleRequired

    override fun getError(scriptConfig: ScriptConfig): String? {
        val goal = (scriptConfig.valueForKey("goal") as? ScriptConfigValue.StringScriptConfigValue)?.value
        return if (goal.isNullOrBlank()) "Goal is required" else null
    }
}

/** Mirrors a script field marked required: always shown, no error of its own. */
private object AlwaysRequired : StateModifier {
    override fun getVisibility(scriptConfig: ScriptConfig): Visibility = Visibility.VisibleRequired

    override fun getError(scriptConfig: ScriptConfig): String? = null
}

/** Mirrors the agent's `RepeatOnlyState`: shown and required in Repeat, hidden in Once. */
private object RepeatOnly : StateModifier {
    override fun getVisibility(scriptConfig: ScriptConfig): Visibility =
        if ((scriptConfig.valueForKey("runMode") as? ScriptConfigValue.EnumScriptConfigValue)?.value == FakeRunMode.Repeat) {
            Visibility.VisibleRequired
        } else {
            Visibility.Hidden
        }

    override fun getError(scriptConfig: ScriptConfig): String? = null
}

fun anAgentItem(
    key: String,
    type: ConfigItemType,
    position: Int,
    defaultValue: ConfigValue? = null,
    stateModifier: StateModifier? = null,
) = ScriptConfigurationItemDefinition(
    name = key,
    description = "",
    key = key,
    position = position,
    type = type,
    isNullable = false,
    stateModifier = stateModifier,
    isScriptIdentifier = false,
    defaultValue = defaultValue,
)

@Suppress("UNCHECKED_CAST")
val fakeRunModeType = ConfigItemType.EnumConfigItem(FakeRunMode::class as KClass<Enum<*>>)

/** The agent's collapsed "Advanced" section, where its caps live. */
val agentAdvancedSection = ConfigSection("advanced", "Advanced", collapsed = true, order = 2)

/**
 * The agent's definition as the client sees it: what Home shows (goal, start URL, run mode, and in Repeat check every
 * and vary by) plus Max steps, which like the real caps is non-nullable with a default but sits in the collapsed
 * Advanced section, so it stays behind More options.
 */
fun agentConfigurationItems(): List<ScriptConfigurationItemDefinition> =
    listOf(
        anAgentItem("goal", ConfigItemType.StringConfigItem, 0, stateModifier = GoalRequired),
        anAgentItem("startUrl", ConfigItemType.StringConfigItem, 1),
        anAgentItem("runMode", fakeRunModeType, 2, defaultValue = ConfigValue.EnumValue(FakeRunMode.Once), stateModifier = AlwaysRequired),
        anAgentItem("repeatInterval", ConfigItemType.IntConfigItem, 3, defaultValue = ConfigValue.IntValue(300), stateModifier = RepeatOnly),
        anAgentItem("repeatJitter", ConfigItemType.IntConfigItem, 4, defaultValue = ConfigValue.IntValue(20), stateModifier = RepeatOnly),
        anAgentItem("maxSteps", ConfigItemType.IntConfigItem, 31, defaultValue = ConfigValue.IntValue(40)).copy(section = agentAdvancedSection),
    )

/** An installed AI browser agent whose definition has the given [items] ([agentConfigurationItems] by default). */
fun anAgentPackage(items: List<ScriptConfigurationItemDefinition> = agentConfigurationItems()): ScriptPackage {
    val base = aScriptPackage(AI_BROWSER_AGENT_PACKAGE)
    return base.copy(
        manifest = base.manifest.copy(name = "AI Browser Agent"),
        mainScript =
            base.mainScript!!.copy(
                configuration = ScriptConfigurationDefinition(ScriptConfiguration::class, items),
            ),
    )
}

/**
 * The agent as it ships with variants: its goal composer as the first variant, "browser-agent" ("Custom goal"), then a
 * "product-checkout" variant whose only field is a required product URL, so Home shows it.
 */
fun anAgentWithCheckoutVariant(): ScriptPackage {
    val agent = anAgentPackage()
    val checkout =
        agent.mainScript!!.copy(
            configuration =
                ScriptConfigurationDefinition(ScriptConfiguration::class, listOf(anAgentItem("productUrl", ConfigItemType.StringConfigItem, 0))),
        )
    return agent.copy(
        variants =
            mapOf(
                "browser-agent" to ScriptVariant("Custom goal", instructions = null, script = agent.mainScript),
                "product-checkout" to ScriptVariant("Product Checkout", instructions = null, script = checkout),
            ),
    )
}

/** The agent as it ships: it declares `llm` and recommends [recommendedModels] for its default entry. */
fun anLlmAgent(vararg recommendedModels: String): ScriptPackage {
    val agent = anAgentPackage()
    return agent.copy(manifest = agent.manifest.copy(features = setOf(ScriptFeature.LLM), recommendedModels = recommendedModels.toList()))
}

/** A script "com.example" that declares [features] (`llm` by default) and recommends [recommendedModels]. */
fun anLlmScript(
    recommendedModels: List<String>,
    features: Set<ScriptFeature> = setOf(ScriptFeature.LLM),
): ScriptPackage = aScriptPackage("com.example").let { it.copy(manifest = it.manifest.copy(features = features, recommendedModels = recommendedModels)) }

/**
 * The configure screen on [scriptPackage], its models listed from [llmConfigs] through [llmProvider]. The script's
 * definition is stubbed empty: the real read reflects over an SDK configuration class.
 */
fun aConfigurationViewModel(
    scriptPackage: ScriptPackage,
    llmConfigs: LlmProviderConfigRepository,
    llmProvider: LlmProvider,
    dispatcher: CoroutineDispatcher,
    initialInstance: ScriptPackageInstance? = null,
    editing: Boolean = false,
): ScriptConfigurationViewModel {
    val getDefinition = mockk<GetScriptConfigDefinitionInteractor>()
    coEvery { getDefinition(any(), any()) } coAnswers {
        secondArg<suspend (SuspendableResult<GetScriptConfigDefinitionInteractor.Result, Exception>) -> Unit>()(
            SuspendableResult.Success(GetScriptConfigDefinitionInteractor.Result(emptyList(), emptyMap())),
        )
    }
    val scope = CoroutineScope(dispatcher)
    val dispatcherProvider = CoroutinesDispatcherProvider(dispatcher, dispatcher, dispatcher)
    return ScriptConfigurationViewModel(
        scriptPackage = scriptPackage,
        initialScriptPackageInstance = initialInstance,
        editing = editing,
        scope = scope,
        errorResolver = ErrorResolver(),
        dispatcherProvider = dispatcherProvider,
        getScriptConfigDefinitionInteractor = getDefinition,
        getScriptPackageInstancesByPackageNameInteractor = GetScriptPackageInstancesByPackageNameInteractor(InMemoryScriptInstanceRepository()),
        readCustomDatasetFileInteractor = mockk(relaxed = true),
        readProxyFileInteractor = mockk(relaxed = true),
        readListFileInteractor = mockk(relaxed = true),
        modelList = ModelListLoader(scope, dispatcherProvider, ListSavedConnectionModelsInteractor(llmConfigs, llmProvider)),
    )
}

/** An installed agent that declares an SDK newer than the client's (the in-memory client SDK is 1.0.0). */
fun anAgentRequiringNewerClient(): ScriptPackage {
    val agent = anAgentPackage()
    return agent.copy(manifest = agent.manifest.copy(sdkVersion = "9.0.0"))
}

/** The agent's marketplace listing, installable. */
fun anAgentListing(maintenanceMode: Boolean = false) =
    MarketplaceScript(
        id = "agent",
        publicIdentifier = AI_BROWSER_AGENT_PACKAGE,
        title = "AI Browser Agent",
        isFree = true,
        maintenanceMode = maintenanceMode,
        latestRelease = Release(versionName = "1.0.0", versionCode = 1, releaseNotes = null),
    )

/**
 * [ScriptInstallProvider] whose install lands in [scripts] (like a real install landing on disk), or
 * throws [failWith] when set.
 */
class FakeScriptInstallProvider(
    private val scripts: InMemoryScriptRepository,
    private val installs: ScriptPackage = anAgentPackage(),
) : ScriptInstallProvider {
    var failWith: Exception? = null

    override suspend fun updateScript(
        scriptPackage: ScriptPackage,
        release: Release,
    ): ScriptPackage = scriptPackage

    override suspend fun installScript(
        packageName: String,
        release: Release,
    ): ScriptPackage {
        failWith?.let { throw it }
        scripts.seed(listOf(installs))
        return installs
    }
}

/** A task of the agent (a goal run) whose instance carries the composer's values; the last status message is current. */
@OptIn(ExperimentalTime::class)
fun aGoalRun(
    id: String,
    goal: String,
    startUrl: String = "https://example.com",
    repeat: Boolean = false,
    createdAtSeconds: Long = 0,
    statusMessages: List<String> = listOf("Starting Chrome"),
): JobTask {
    val createdAt = Instant.fromEpochSeconds(createdAtSeconds)
    val packageInstance =
        aScriptPackageInstance("pkg-$id", AI_BROWSER_AGENT_PACKAGE).copy(
            definition = anAgentPackage(),
            createdAt = createdAt,
            mainConfiguration =
                mapOf(
                    "goal" to ConfigValue.StringValue(goal),
                    "startUrl" to ConfigValue.StringValue(startUrl),
                    "runMode" to ConfigValue.EnumValue(if (repeat) FakeRunMode.Repeat else FakeRunMode.Once),
                ),
        )
    return aTask(id, aScriptInstance(packageInstance), running = true).copy(
        createdAt = createdAt,
        statusHistory = statusMessages.map { TaskStatus.Running(message = it, timestamp = createdAt) },
    )
}
