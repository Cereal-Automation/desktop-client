package com.cereal.client.presentation.myscripts

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.agent.canUninstall
import com.cereal.client.application.interactor.app.ObserveMyScriptsIntroDismissedInteractor
import com.cereal.client.application.interactor.app.SetMyScriptsIntroDismissedInteractor
import com.cereal.client.application.interactor.marketplace.GetMarketplaceListingsInteractor
import com.cereal.client.application.interactor.marketplace.GetRunningTaskCountsInteractor
import com.cereal.client.application.interactor.marketplace.RemoveMarketplaceScriptInteractor
import com.cereal.client.application.interactor.script.GetReleasesRequiringClientUpdateInteractor
import com.cereal.client.application.interactor.script.GetScriptsInteractor
import com.cereal.client.application.interactor.script.GetSdkVersionInteractor
import com.cereal.client.application.interactor.script.UpdateScriptInteractor
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.script.Release
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.entryIds
import com.cereal.client.domain.model.script.entryName
import com.cereal.client.domain.model.script.isClientUpdateRequired
import com.cereal.client.presentation.error.DEFAULT_ERROR_MESSAGE
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.model.LoadState
import com.cereal.client.presentation.tasks.script.overview.ScriptRequest
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.swiftzer.semver.SemVer

// Constructor parameters are injected dependencies and screen arguments; each function is one user action on the page.
@Suppress("TooManyFunctions", "LongParameterList")
class MyScriptsViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getScriptsInteractor: GetScriptsInteractor,
    private val getSdkVersionInteractor: GetSdkVersionInteractor,
    private val getRunningTaskCountsInteractor: GetRunningTaskCountsInteractor,
    private val getReleasesRequiringClientUpdateInteractor: GetReleasesRequiringClientUpdateInteractor,
    private val getMarketplaceListingsInteractor: GetMarketplaceListingsInteractor,
    private val removeMarketplaceScriptInteractor: RemoveMarketplaceScriptInteractor,
    private val updateScriptInteractor: UpdateScriptInteractor,
    private val observeMyScriptsIntroDismissedInteractor: ObserveMyScriptsIntroDismissedInteractor,
    private val setMyScriptsIntroDismissedInteractor: SetMyScriptsIntroDismissedInteractor,
    private val errorResolver: ErrorResolver,
    private val onStartNewInstance: (ScriptRequest) -> Unit = {},
) {
    /** The most urgent thing about an installed script, in priority order. */
    enum class InstalledScriptStatus {
        CLIENT_UPDATE_REQUIRED,
        UPDATE_AVAILABLE,
        RUNNING_TASKS,
    }

    /** The quick filters above the grid. */
    enum class Filter {
        ALL,
        UPDATES,
        RUNNING,
    }

    data class InstalledScriptRow(
        val scriptPackage: ScriptPackage,
        val listing: MarketplaceScript?,
        val status: InstalledScriptStatus?,
        /** How many of this package's tasks run; the variants of a package share them. */
        val runningTaskCount: Int,
        val isRemoving: Boolean,
        /** The marketplace lookup for this script hasn't finished yet, so it may still gain a listing. */
        val isListingLoading: Boolean,
        /** The variant this row stands for; null for the package's default entry. */
        val variantId: String? = null,
        /** The marketplace lookup for this script failed (e.g. offline), so it is unknown whether it has a listing. */
        val isListingUnknown: Boolean = false,
        /** The package's update is downloading and installing. */
        val isUpdating: Boolean = false,
    ) {
        val hasRunningTasks: Boolean get() = runningTaskCount > 0

        /**
         * The marketplace has no listing for this script: a team or development script, or one taken off the
         * marketplace. Not decided while the lookup is pending or failed, so an offline client doesn't move every row.
         */
        val isUnlisted: Boolean get() = listing == null && !isListingLoading && !isListingUnknown

        val hasUpdate: Boolean
            get() = status == InstalledScriptStatus.UPDATE_AVAILABLE || status == InstalledScriptStatus.CLIENT_UPDATE_REQUIRED

        /** The script asks for the user's AI model (manifest feature `llm`). */
        val usesAiModel: Boolean get() = scriptPackage.manifest.declares(ScriptFeature.LLM)

        /** The text a search matches against: the name, the description, the developer and the tags. */
        internal val searchText: String
            get() =
                listOfNotNull(name, listing?.shortDescription, listing?.developer?.name, scriptPackage.manifest.name)
                    .plus(listing?.tags.orEmpty())
                    .joinToString(" ")
                    .lowercase()

        /** The release an update installs: offered only when the listing has a newer one this client can run. */
        val updateRelease: Release?
            get() = listing?.latestRelease?.takeIf { status == InstalledScriptStatus.UPDATE_AVAILABLE && !isUpdating }

        /** Only rows with a marketplace listing can open the script detail dialog. */
        val isClickable: Boolean get() = listing != null

        val name: String
            get() = variantId?.let(scriptPackage::entryName) ?: listing?.title ?: scriptPackage.manifest.name

        /** Uninstall removes the whole jar, so it stays hidden for every row of a package that can't be uninstalled. */
        val canUninstall: Boolean get() = scriptPackage.canUninstall
    }

    private val installedScripts = mutableStateOf<List<ScriptPackage>>(emptyList())
    private val runningTaskCounts = mutableStateOf<Map<String, Int>>(emptyMap())
    private val updatingPackages = mutableStateOf<Set<String>>(emptySet())
    private val releasesRequiringClientUpdate = mutableStateOf<Map<String, Long>>(emptyMap())
    private val listings = mutableStateOf<Map<String, MarketplaceScript>>(emptyMap())
    private val sdkVersion = mutableStateOf<SemVer?>(null)
    private val removingPackages = mutableStateOf<Set<String>>(emptySet())
    private val pendingListingLookups = mutableStateOf<Set<String>>(emptySet())
    private val failedListingLookups = mutableStateOf<Set<String>>(emptySet())
    private val introDismissed = mutableStateOf<Boolean?>(null)

    val searchQuery = mutableStateOf("")
    val filter = mutableStateOf(Filter.ALL)

    // Package names already sent to the marketplace, so each is looked up at most once.
    private var requestedPackageNames = emptySet<String>()

    /** Loading and Error only cover the first load; once scripts are shown they stay on screen. */
    val loadState = mutableStateOf<LoadState>(LoadState.Loading())

    val rows: State<List<InstalledScriptRow>> =
        derivedStateOf {
            installedScripts.value
                .flatMap { pkg -> pkg.entryIds.map { pkg to it } }
                .map { (pkg, variantId) ->
                    val packageName = pkg.manifest.packageName
                    val listing = listings.value[packageName]
                    val runningCount = runningTaskCounts.value[packageName] ?: 0
                    InstalledScriptRow(
                        scriptPackage = pkg,
                        listing = listing,
                        status = statusOf(pkg, listing, runningCount > 0),
                        runningTaskCount = runningCount,
                        isRemoving = packageName in removingPackages.value,
                        isListingLoading = packageName in pendingListingLookups.value,
                        variantId = variantId,
                        isListingUnknown = packageName in failedListingLookups.value,
                        isUpdating = packageName in updatingPackages.value,
                    )
                }.sortedBy { it.name.lowercase() }
        }

    /** Rows that match the search, before the quick filter: the counts on the filter buttons come from these. */
    private val searchedRows: State<List<InstalledScriptRow>> =
        derivedStateOf {
            val query = searchQuery.value.trim().lowercase()
            if (query.isEmpty()) rows.value else rows.value.filter { query in it.searchText }
        }

    private val filteredRows: State<List<InstalledScriptRow>> =
        derivedStateOf { searchedRows.value.filter { it.matches(filter.value) } }

    /** The cards in the main grid: every script with a listing, or whose listing is still loading or unknown. */
    val marketplaceRows: State<List<InstalledScriptRow>> = derivedStateOf { filteredRows.value.filterNot { it.isUnlisted } }

    /** Scripts without a marketplace listing, shown in their own group under the grid. */
    val unlistedRows: State<List<InstalledScriptRow>> = derivedStateOf { filteredRows.value.filter { it.isUnlisted } }

    /** How many searched rows each quick filter would show. */
    val filterCounts: State<Map<Filter, Int>> =
        derivedStateOf { Filter.entries.associateWith { f -> searchedRows.value.count { it.matches(f) } } }

    /** The intro stays hidden until the stored choice is known, so it doesn't flash for users who closed it. */
    val showIntro: State<Boolean> = derivedStateOf { introDismissed.value == false }

    val isUnlistedGroupExpanded = mutableStateOf(true)

    val selectedScript = mutableStateOf<MarketplaceScript?>(null)

    // The variant of the row whose detail is open, so starting from it opens that variant.
    private var selectedVariantId: String? = null
    val confirmRemoveTarget = mutableStateOf<ScriptPackage?>(null)

    /** The update the user is asked to confirm. */
    val updateRequest = mutableStateOf<UpdateRequest?>(null)

    // The release the open update dialog installs.
    private var pendingRelease: Release? = null

    /** What the last update did, shown above the grid until closed. */
    val updateNotice = mutableStateOf<UpdateNotice?>(null)
    val errorAction = errorResolver.errorAction

    init {
        scope.launch(dispatcherProvider.io) {
            observeMyScriptsIntroDismissedInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    introDismissed.value = if (result is SuspendableResult.Success) result.value else false
                }
            }
        }
        scope.launch(dispatcherProvider.io) {
            getSdkVersionInteractor(Interactor.None()) { result ->
                withContext(dispatcherProvider.main) {
                    if (result is SuspendableResult.Success) {
                        sdkVersion.value = result.value
                    }
                }
            }
        }
        loadScripts()
        scope.launch(dispatcherProvider.io) {
            getRunningTaskCountsInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    if (result is SuspendableResult.Success) {
                        runningTaskCounts.value = result.value
                        // Tasks can start or finish while the dialog is open.
                        updateRequest.value = updateRequest.value?.let { it.copy(runningTaskCount = result.value[it.packageName] ?: 0) }
                    }
                }
            }
        }
        scope.launch(dispatcherProvider.io) {
            getReleasesRequiringClientUpdateInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    if (result is SuspendableResult.Success) {
                        releasesRequiringClientUpdate.value = result.value
                    }
                }
            }
        }
    }

    /** Loads the installed scripts again after a failed first load. */
    fun onRetry() {
        if (loadState.value is LoadState.Error) loadScripts()
    }

    private fun loadScripts() {
        loadState.value = LoadState.Loading()
        scope.launch(dispatcherProvider.io) {
            getScriptsInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    when (result) {
                        is SuspendableResult.Success -> {
                            installedScripts.value = result.value
                            loadState.value = LoadState.NotLoading(success = true)
                            loadMissingListings()
                        }

                        is SuspendableResult.Failure -> {
                            if (loadState.value is LoadState.Loading) {
                                loadState.value = LoadState.Error(result.error.localizedMessage ?: DEFAULT_ERROR_MESSAGE)
                            } else {
                                errorResolver.setError(result.error)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun statusOf(
        pkg: ScriptPackage,
        listing: MarketplaceScript?,
        hasRunningTasks: Boolean,
    ): InstalledScriptStatus? {
        val version = sdkVersion.value
        val latestVersionCode = listing?.latestRelease?.versionCode
        return when {
            (version != null && pkg.isClientUpdateRequired(version)) ||
                pkg.manifest.versionCode < (releasesRequiringClientUpdate.value[pkg.manifest.packageName] ?: 0) -> InstalledScriptStatus.CLIENT_UPDATE_REQUIRED

            latestVersionCode != null && pkg.manifest.versionCode < latestVersionCode -> InstalledScriptStatus.UPDATE_AVAILABLE

            hasRunningTasks -> InstalledScriptStatus.RUNNING_TASKS

            else -> null
        }
    }

    private fun loadMissingListings() {
        val missing = installedScripts.value.map { it.manifest.packageName }.toSet() - requestedPackageNames
        if (missing.isEmpty()) return
        requestedPackageNames = requestedPackageNames + missing
        pendingListingLookups.value = pendingListingLookups.value + missing
        scope.launch(dispatcherProvider.io) {
            getMarketplaceListingsInteractor(GetMarketplaceListingsInteractor.Params(missing)) { result ->
                withContext(dispatcherProvider.main) {
                    // A failure is deliberately not surfaced: rows simply stay manifest-only (e.g. offline), but are
                    // marked unknown so they aren't mistaken for scripts without a listing.
                    if (result is SuspendableResult.Success) {
                        listings.value = listings.value + result.value
                    } else {
                        failedListingLookups.value = failedListingLookups.value + missing
                    }
                    pendingListingLookups.value = pendingListingLookups.value - missing
                }
            }
        }
    }

    fun onRowClicked(row: InstalledScriptRow) {
        selectedScript.value = row.listing ?: return
        selectedVariantId = row.variantId
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterChanged(newFilter: Filter) {
        filter.value = newFilter
    }

    fun onToggleUnlistedGroup() {
        isUnlistedGroupExpanded.value = !isUnlistedGroupExpanded.value
    }

    fun onDismissIntro() {
        introDismissed.value = true
        scope.launch(dispatcherProvider.io) {
            setMyScriptsIntroDismissedInteractor(SetMyScriptsIntroDismissedInteractor.Params(dismissed = true))
        }
    }

    /** Opens the new-task flow for this row's entry straight from its card. */
    fun onCreateTask(row: InstalledScriptRow) {
        onStartNewInstance.invoke(ScriptRequest(row.scriptPackage.manifest.packageName, row.variantId))
    }

    fun onDismissDetail() {
        selectedScript.value = null
        selectedVariantId = null
    }

    fun onStartNewInstance(publicIdentifier: String) {
        selectedScript.value = null
        this.onStartNewInstance.invoke(ScriptRequest(publicIdentifier, selectedVariantId))
    }

    /** Asks to confirm the update; its running tasks stop while it installs. */
    fun onUpdateClicked(row: InstalledScriptRow) {
        val release = row.updateRelease ?: return
        pendingRelease = release
        updateRequest.value =
            UpdateRequest(
                packageName = row.scriptPackage.manifest.packageName,
                scriptName = row.listing?.title ?: row.scriptPackage.manifest.name,
                versionName = release.versionName,
                releaseNotes = release.releaseNotes,
                runningTaskCount = row.runningTaskCount,
            )
    }

    fun onRestartTasksChanged(restart: Boolean) {
        updateRequest.value = updateRequest.value?.copy(restartTasks = restart)
    }

    fun onUpdateDismissed() {
        updateRequest.value = null
        pendingRelease = null
    }

    fun onUpdateConfirmed() {
        val request = updateRequest.value ?: return
        val release = pendingRelease ?: return
        updateRequest.value = null
        pendingRelease = null
        updateNotice.value = null
        updatingPackages.value = updatingPackages.value + request.packageName

        scope.launch(dispatcherProvider.io) {
            updateScriptInteractor(
                UpdateScriptInteractor.Params(request.packageName, release, restartTasks = request.restartTasks),
            ) { result ->
                withContext(dispatcherProvider.main) {
                    updatingPackages.value = updatingPackages.value - request.packageName
                    when (result) {
                        is SuspendableResult.Success -> {
                            updateNotice.value =
                                UpdateNotice(
                                    scriptName = request.scriptName,
                                    versionName = request.versionName,
                                    stoppedTasks = result.value.stoppedTasks,
                                    restartedTasks = result.value.restartedTasks,
                                    restartWasOn = request.restartTasks,
                                )
                        }

                        is SuspendableResult.Failure -> {
                            errorResolver.setError(result.error)
                        }
                    }
                }
            }
        }
    }

    fun onDismissUpdateNotice() {
        updateNotice.value = null
    }

    fun onRemoveClicked(scriptPackage: ScriptPackage) {
        confirmRemoveTarget.value = scriptPackage
    }

    fun onRemoveDismissed() {
        confirmRemoveTarget.value = null
    }

    fun onRemoveConfirmed() {
        val target = confirmRemoveTarget.value ?: return
        confirmRemoveTarget.value = null
        val packageName = target.manifest.packageName
        removingPackages.value = removingPackages.value + packageName

        scope.launch(dispatcherProvider.io) {
            removeMarketplaceScriptInteractor(RemoveMarketplaceScriptInteractor.Params(target)) { result ->
                withContext(dispatcherProvider.main) {
                    removingPackages.value = removingPackages.value - packageName
                    if (result is SuspendableResult.Failure) {
                        errorResolver.setError(result.error)
                    }
                    // On success, the GetScriptsInteractor flow refreshes the list automatically.
                }
            }
        }
    }
}

private fun MyScriptsViewModel.InstalledScriptRow.matches(filter: MyScriptsViewModel.Filter): Boolean =
    when (filter) {
        MyScriptsViewModel.Filter.ALL -> true
        MyScriptsViewModel.Filter.UPDATES -> hasUpdate
        MyScriptsViewModel.Filter.RUNNING -> hasRunningTasks
    }

/** An update waiting for the user's go-ahead. */
data class UpdateRequest(
    val packageName: String,
    val scriptName: String,
    val versionName: String,
    val releaseNotes: String?,
    /** Tasks that stop when the update installs. */
    val runningTaskCount: Int,
    /** Start the stopped tasks again on the new version; on by default. */
    val restartTasks: Boolean = true,
)

/** The outcome of a finished update. */
data class UpdateNotice(
    val scriptName: String,
    val versionName: String,
    val stoppedTasks: Int,
    val restartedTasks: Int,
    val restartWasOn: Boolean,
) {
    /** Tasks that were asked to restart but didn't; each says why in its status. */
    val tasksNeedingAttention: Int get() = if (restartWasOn) stoppedTasks - restartedTasks else 0
}
