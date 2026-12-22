package com.cereal.client.presentation.marketplace

import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.exception.CorruptDownloadException
import com.cereal.client.application.exception.InvalidSignatureException
import com.cereal.client.application.interactor.marketplace.GetMarketplaceScriptsInteractor
import com.cereal.client.domain.model.marketplace.MarketplaceDirection
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.marketplace.MarketplaceSort
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.model.LoadState
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.marketplace_error_generic
import com.cereal_automation.cereal_client.generated.resources.marketplace_error_offline
import com.cereal_automation.cereal_client.generated.resources.marketplace_error_timeout
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import java.io.IOException
import java.io.InterruptedIOException

class MarketplaceViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getMarketplaceScriptsInteractor: GetMarketplaceScriptsInteractor,
    private val errorResolver: ErrorResolver,
    private val onStartNewInstance: (publicIdentifier: String) -> Unit = {},
) {
    companion object {
        const val PAGE_SIZE = 20
        private const val SEARCH_DEBOUNCE_MILLIS = 300L
    }

    val scripts = mutableStateOf<List<MarketplaceScript>>(emptyList())
    val loadState = mutableStateOf<LoadState>(LoadState.NotLoading())
    val searchQuery = mutableStateOf("")
    val errorAction = errorResolver.errorAction

    val selectedScript = mutableStateOf<MarketplaceScript?>(null)

    // Infinite scroll state
    val isLoadingMore = mutableStateOf(false)

    /** Why the last load failed; with no scripts loaded the screen shows it full-screen, otherwise inline. */
    val loadError = mutableStateOf<LoadError?>(null)
    private var currentPage = 1
    private var lastPage = 1
    private var isLoading = false

    enum class PriceFilter {
        ALL,
        FREE,
        PAID,
    }

    enum class CommunityFilter {
        ALL,
        COMMUNITY,
    }

    enum class LoadError(
        val message: StringResource,
    ) {
        OFFLINE(Res.string.marketplace_error_offline),
        TIMEOUT(Res.string.marketplace_error_timeout),
        GENERIC(Res.string.marketplace_error_generic),
    }

    val priceFilter = mutableStateOf(PriceFilter.ALL)
    val communityFilter = mutableStateOf(CommunityFilter.ALL)

    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        resetAndLoad()
    }

    fun onScriptSelected(script: MarketplaceScript) {
        selectedScript.value = script
    }

    fun onDismissDetail() {
        selectedScript.value = null
    }

    fun onStartNewInstance(publicIdentifier: String) {
        selectedScript.value = null
        this.onStartNewInstance.invoke(publicIdentifier)
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
        searchJob?.cancel()
        searchJob =
            scope.launch(dispatcherProvider.main) {
                delay(SEARCH_DEBOUNCE_MILLIS)
                resetAndLoad()
            }
    }

    fun onPriceFilterChanged(filter: PriceFilter) {
        priceFilter.value = filter
        resetAndLoad()
    }

    fun onCommunityFilterChanged(filter: CommunityFilter) {
        communityFilter.value = filter
        resetAndLoad()
    }

    fun refresh() {
        resetAndLoad()
    }

    /** Called by the UI when the last visible item is near the bottom of the list. */
    fun loadNextPage() {
        if (isLoading || currentPage >= lastPage) return
        loadScripts(page = currentPage + 1, append = true)
    }

    private fun resetAndLoad() {
        // Drop any in-flight load so its stale result can't overwrite the new query's.
        loadJob?.cancel()
        isLoading = false
        isLoadingMore.value = false
        currentPage = 1
        lastPage = 1
        scripts.value = emptyList()
        loadScripts(page = 1, append = false)
    }

    private fun loadScripts(
        page: Int,
        append: Boolean,
    ) {
        if (isLoading) return
        isLoading = true
        loadError.value = null

        loadJob =
            scope.launch(dispatcherProvider.io) {
                withContext(dispatcherProvider.main) {
                    if (append) {
                        isLoadingMore.value = true
                    } else {
                        loadState.value = LoadState.Loading()
                    }
                }

                val isFreeParam =
                    when (priceFilter.value) {
                        PriceFilter.ALL -> null
                        PriceFilter.FREE -> true
                        PriceFilter.PAID -> false
                    }

                val communityParam =
                    when (communityFilter.value) {
                        CommunityFilter.ALL -> null
                        CommunityFilter.COMMUNITY -> true
                    }

                val params =
                    GetMarketplaceScriptsInteractor.Params(
                        search = searchQuery.value.ifBlank { null },
                        sort = MarketplaceSort.RATING,
                        direction = MarketplaceDirection.DESC,
                        isFree = isFreeParam,
                        community = communityParam,
                        page = page,
                        perPage = PAGE_SIZE,
                    )

                getMarketplaceScriptsInteractor(params) { result ->
                    withContext(dispatcherProvider.main) {
                        isLoading = false
                        isLoadingMore.value = false
                        when (result) {
                            is SuspendableResult.Failure -> {
                                loadError.value = result.error.toLoadError()
                                loadState.value = LoadState.NotLoading()
                            }

                            is SuspendableResult.Success -> {
                                val paginated = result.value
                                currentPage = paginated.currentPage
                                lastPage = paginated.lastPage
                                scripts.value =
                                    if (append) {
                                        (scripts.value + paginated.items).distinctBy { it.id }
                                    } else {
                                        paginated.items
                                    }
                                loadState.value = LoadState.NotLoading(success = true)
                            }
                        }
                    }
                }
            }
    }
}

/** Interactors wrap network failures in a CerealException, so look through the cause chain. */
private fun Throwable.toLoadError(): MarketplaceViewModel.LoadError {
    val chain = generateSequence(this) { it.cause }
    return when {
        chain.any { it is InterruptedIOException } -> {
            MarketplaceViewModel.LoadError.TIMEOUT
        }

        // These two are IOExceptions but not connectivity problems, so "you're offline" would mislead.
        chain.any { it is IOException && it !is InvalidSignatureException && it !is CorruptDownloadException } -> {
            MarketplaceViewModel.LoadError.OFFLINE
        }

        else -> {
            MarketplaceViewModel.LoadError.GENERIC
        }
    }
}
