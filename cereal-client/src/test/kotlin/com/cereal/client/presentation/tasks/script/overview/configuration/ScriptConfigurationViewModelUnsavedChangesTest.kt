package com.cereal.client.presentation.tasks.script.overview.configuration

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptPackageInstancesByPackageNameInteractor
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigValue
import com.cereal.client.domain.model.script.configuration.ConfigurationItem
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationItemDefinition
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.view.fields.state.TextFieldState
import com.cereal.sdk.statemodifier.DefaultStateModifier
import com.github.kittinunf.result.coroutines.SuspendableResult
import fixtures.aScriptPackageInstance
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Seam: [ScriptConfigurationViewModel] over a stubbed definition (the edge). Covers what decides "Discard changes?",
 * the copy-from confirmation, and which field a blocked Start reveals.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScriptConfigurationViewModelUnsavedChangesTest {
    private val dispatcher = StandardTestDispatcher()

    private fun item(
        key: String,
        value: String? = null,
        isNullable: Boolean = true,
    ) = ConfigurationItem(
        definition =
            ScriptConfigurationItemDefinition(
                name = key,
                description = "",
                key = key,
                position = Int.MAX_VALUE,
                type = ConfigItemType.StringConfigItem,
                isNullable = isNullable,
                stateModifier = DefaultStateModifier,
                isScriptIdentifier = false,
            ),
        value = value?.let { ConfigValue.StringValue(it) },
    )

    private fun createViewModel(items: List<ConfigurationItem>): ScriptConfigurationViewModel {
        val getDefinition: GetScriptConfigDefinitionInteractor = mockk()
        coEvery { getDefinition(any(), any()) } coAnswers {
            secondArg<suspend (SuspendableResult<GetScriptConfigDefinitionInteractor.Result, Exception>) -> Unit>()(
                SuspendableResult.Success(GetScriptConfigDefinitionInteractor.Result(items, emptyMap())),
            )
        }
        val getInstances: GetScriptPackageInstancesByPackageNameInteractor = mockk()
        coEvery { getInstances(any(), any()) } coAnswers {
            secondArg<suspend (SuspendableResult<List<ScriptPackageInstance>, Exception>) -> Unit>()(
                SuspendableResult.Success(emptyList()),
            )
        }
        return ScriptConfigurationViewModel(
            scriptPackage = mockk(relaxed = true),
            initialScriptPackageInstance = null,
            scope = CoroutineScope(dispatcher),
            errorResolver = ErrorResolver(),
            dispatcherProvider = CoroutinesDispatcherProvider(dispatcher, dispatcher, dispatcher),
            getScriptConfigDefinitionInteractor = getDefinition,
            getScriptPackageInstancesByPackageNameInteractor = getInstances,
            readCustomDatasetFileInteractor = mockk(relaxed = true),
            readProxyFileInteractor = mockk(relaxed = true),
            readListFileInteractor = mockk(relaxed = true),
            modelList = mockk(relaxed = true),
        ).also { dispatcher.scheduler.advanceUntilIdle() }
    }

    private fun ScriptConfigurationViewModel.field(key: String) = fieldSections().flatMap { it.fields.entries }.single { it.key.definition.key == key }.value as TextFieldState<*>

    private fun instanceWith(vararg values: Pair<String, String>) = aScriptPackageInstance("other", "com.example").copy(mainConfiguration = values.associate { (k, v) -> k to ConfigValue.StringValue(v) })

    @Test
    fun `an untouched form, defaults included, has no unsaved changes`() {
        val viewModel = createViewModel(listOf(item("user", value = "default")))

        assertFalse(viewModel.hasUnsavedChanges())
    }

    @Test
    fun `typing makes the form changed, and undoing it makes it unchanged again`() {
        val viewModel = createViewModel(listOf(item("user")))

        viewModel.field("user").onValueChange("alice")
        assertTrue(viewModel.hasUnsavedChanges())

        viewModel.field("user").onValueChange("")
        assertFalse(viewModel.hasUnsavedChanges())
    }

    @Test
    fun `copying into an untouched form applies at once`() {
        val viewModel = createViewModel(listOf(item("user")))

        viewModel.copyFromInstance(instanceWith("user" to "copied"))

        assertNull(viewModel.copyFromConfirmation.value)
        assertEquals("copied", viewModel.field("user").text)
    }

    @Test
    fun `copying over typed values asks first and applies only once confirmed`() {
        val viewModel = createViewModel(listOf(item("user")))
        viewModel.field("user").onValueChange("typed")
        val source = instanceWith("user" to "copied")

        viewModel.copyFromInstance(source)
        assertSame(source, viewModel.copyFromConfirmation.value)
        assertEquals("typed", viewModel.field("user").text)

        viewModel.confirmCopyFrom()
        assertNull(viewModel.copyFromConfirmation.value)
        assertEquals("copied", viewModel.field("user").text)
        assertEquals("other", viewModel.copiedFromInstanceId)
    }

    @Test
    fun `declining the copy keeps the typed values`() {
        val viewModel = createViewModel(listOf(item("user")))
        viewModel.field("user").onValueChange("typed")

        viewModel.copyFromInstance(instanceWith("user" to "copied"))
        viewModel.cancelCopyFrom()

        assertEquals("typed", viewModel.field("user").text)
        assertNull(viewModel.copiedFromInstanceId)
    }

    @Test
    fun `a blocked start reveals the first invalid field in screen order`() {
        val viewModel = createViewModel(listOf(item("first", value = "ok", isNullable = false), item("second", isNullable = false), item("third", isNullable = false)))

        assertFalse(viewModel.validate())

        assertSame(viewModel.field("second"), viewModel.invalidFieldToReveal.value?.target)
        viewModel.onInvalidFieldRevealed()
        assertNull(viewModel.invalidFieldToReveal.value)
    }
}
