package com.cereal.client.presentation.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import com.cereal.client.application.exception.ChromeNotInstalledException
import com.cereal.client.domain.model.task.UserInteraction
import com.cereal.client.domain.model.url.isWebUrl
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.theme.tabularNumbers
import com.cereal.client.presentation.view.CerealButton
import com.cereal.client.presentation.view.CerealButtonType
import com.cereal.client.presentation.view.CerealOutlinedButton
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextField
import com.cereal.sdk.component.userinteraction.ConfirmationResult
import com.cereal.sdk.component.userinteraction.UserInteractionCanceledException
import com.cereal.sdk.component.userinteraction.WebResourceException
import com.cereal.sdk.component.userinteraction.WebResourceRequest
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.confirmation_expires_in
import com.cereal_automation.cereal_client.generated.resources.submit
import com.cereal_automation.cereal_client.generated.resources.task_title_with_number
import dev.kdriver.cdp.domain.Network
import dev.kdriver.cdp.domain.network
import dev.kdriver.cdp.domain.page
import dev.kdriver.core.browser.Browser
import dev.kdriver.core.browser.createBrowser
import dev.kdriver.core.exceptions.BrowserExecutableNotFoundException
import dev.kdriver.core.exceptions.NoBrowserExecutablePathException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource
import java.net.URLDecoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Composable
fun UserInteractionWindow(
    userInteraction: UserInteraction,
    taskNumber: Int? = null,
    reviewRequests: Int = 0,
    closeWindow: () -> Unit,
) {
    // A script's next interaction can replace this one without a frame in between: it must start fresh, not inherit
    // the typed text or an already finished browser session.
    key(userInteraction) {
        when (userInteraction) {
            is UserInteraction.Confirmation -> {
                ConfirmationWindow(userInteraction, taskNumber, reviewRequests)
            }

            is UserInteraction.Browser -> {
                BrowserWindow(userInteraction, taskNumber, closeWindow)
            }

            is UserInteraction.TextInput -> {
                TextInputWindow(userInteraction, taskNumber, closeWindow)
            }

            else -> {}
        }
    }
}

@Composable
private fun BrowserWindow(
    userInteraction: UserInteraction.Browser,
    taskNumber: Int? = null,
    closeWindow: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val browserRef = remember { mutableStateOf<Browser?>(null) }

    DisposableEffect(Unit) {
        val job =
            scope.launch(Dispatchers.IO) {
                launchBrowserInteraction(
                    userInteraction = userInteraction,
                    scope = this,
                    browserRef = browserRef,
                    closeWindow = closeWindow,
                )
            }
        onDispose {
            job.cancel()
            if (!userInteraction.continuation.isCompleted) {
                userInteraction.continuation.resumeWithException(UserInteractionCanceledException())
            }
            browserRef.value?.let { browser ->
                scope.launch(Dispatchers.IO) {
                    if (!browser.stopped) browser.stop()
                }
            }
        }
    }
}

private const val MAX_BROWSER_GET_RETRIES = 20
private const val BROWSER_GET_RETRY_DELAY_MS = 250L
private const val BROWSER_CLOSED_POLL_MS = 500L

// Single linear browser-setup flow; splitting it would obscure the sequence more than it helps.
@Suppress("LongMethod", "CyclomaticComplexMethod")
private suspend fun launchBrowserInteraction(
    userInteraction: UserInteraction.Browser,
    scope: CoroutineScope,
    browserRef: androidx.compose.runtime.MutableState<Browser?>,
    closeWindow: () -> Unit,
) {
    val continuation = userInteraction.continuation
    // Already answered or canceled (e.g. by leaving the Tasks screen, which stops the browser): don't open it again.
    if (continuation.isCompleted) {
        closeWindow()
        return
    }
    var browser: Browser? = null
    try {
        browser = createBrowser(coroutineScope = scope, headless = false)
        browserRef.value = browser

        userInteraction.onStatusUpdate("Waiting for you in the browser…")

        val url = if (userInteraction.url?.isNotEmpty() == true) userInteraction.url else "about:blank"
        val hasHeaders = !userInteraction.headers.isNullOrEmpty()

        var tab: dev.kdriver.core.tab.Tab? = null
        var retries = 0

        // kdriver's browser.get() synchronously expects the browser's target list to be populated.
        // On fresh browser launch, fetching targets via websocket can race with this call, causing a
        // NoSuchElementException. We retry with a delay to allow the browser to initialize its targets.
        while (tab == null) {
            try {
                // Headers can only be set on an open tab, so with headers the page itself loads further down.
                tab = browser.get(if (hasHeaders) "about:blank" else url)
            } catch (e: NoSuchElementException) {
                if (retries >= MAX_BROWSER_GET_RETRIES) throw e
                delay(BROWSER_GET_RETRY_DELAY_MS)
                retries++
            }
        }

        // The user closed the browser, or the script gave up waiting (a timeout): neither shows up as a network event.
        scope.launch {
            while (continuation.isActive && !browser.stopped && browser.tabs.isNotEmpty()) delay(BROWSER_CLOSED_POLL_MS)
            if (continuation.isActive) {
                continuation.resumeWithException(UserInteractionCanceledException())
                closeWindow()
            } else if (continuation.isCancelled) {
                closeWindow()
            }
        }

        // If HTML content was provided, inject it into the page
        if (userInteraction.html?.isNotEmpty() == true) {
            tab.page.enable()
            val frameTree = tab.page.getFrameTree()
            tab.page.setDocumentContent(frameTree.frameTree.frame.id, userInteraction.html)
        }

        // Enable network monitoring and set extra headers if provided
        tab.network.enable()
        if (!userInteraction.headers.isNullOrEmpty()) {
            tab.network.setExtraHTTPHeaders(
                userInteraction.headers.mapValues { (_, v) -> JsonPrimitive(v) },
            )
            tab.page.navigate(url)
        }

        // Monitor loading failures for DOCUMENT resources. A canceled load is no failure: the user followed another
        // link before the page finished, or the page started a download.
        scope.launch {
            tab.network.loadingFailed.collect { event ->
                if (event.type == Network.ResourceType.DOCUMENT && event.canceled != true && !continuation.isCompleted) {
                    continuation.resumeWithException(
                        WebResourceException(
                            failedUrl = "",
                            errorText = event.errorText,
                            errorCode = -1,
                        ),
                    )
                    closeWindow()
                }
            }
        }

        // Monitor outgoing requests — use first{} to suspend until shouldFinish returns true
        tab.network.requestWillBeSent.first { event ->
            val request = event.request
            val headers =
                request.headers.mapValues { (_, v) ->
                    val str = v.toString()
                    // Strip surrounding quotes from JsonElement string representation
                    if (str.startsWith("\"") && str.endsWith("\"")) str.substring(1, str.length - 1) else str
                }

            val postData = parseFormPostData(request.postData, headers["Content-Type"] ?: headers["content-type"])

            val webResourceRequest =
                WebResourceRequest(
                    method = request.method,
                    requestHeaders = headers,
                    url = request.url,
                    postData = postData,
                )

            if (userInteraction.shouldFinish(webResourceRequest) && !continuation.isCompleted) {
                continuation.resume(webResourceRequest)
                closeWindow()
                true
            } else {
                false
            }
        }
        browser.stop()
    } catch (e: CancellationException) {
        browser?.takeIf { !it.stopped }?.stop()
        throw e
    } catch (e: Exception) {
        val mapped = mapBrowserException(e) ?: e
        if (!continuation.isCompleted) {
            continuation.resumeWithException(mapped)
            closeWindow()
        }
        browser?.stop()
    }
}

internal fun mapBrowserException(e: Exception): ChromeNotInstalledException? =
    when (e) {
        is NoBrowserExecutablePathException,
        is BrowserExecutableNotFoundException,
        -> ChromeNotInstalledException(cause = e)

        else -> null
    }

/**
 * Parses URL-encoded form POST data into a key-value map.
 * Only parses if the content type is `application/x-www-form-urlencoded`. A malformed escape stays as sent.
 */
internal fun parseFormPostData(
    rawPostData: String?,
    contentType: String?,
): Map<String, String>? {
    if (rawPostData.isNullOrEmpty()) return null
    if (contentType?.contains("application/x-www-form-urlencoded") != true) return null

    val result = mutableMapOf<String, String>()
    rawPostData.split("&").forEach { param ->
        val keyValue = param.split("=", limit = 2)
        if (keyValue.size == 2) {
            val key = decodeFormValue(keyValue[0])
            val value = decodeFormValue(keyValue[1])
            result[key] = value
        }
    }
    return result
}

private fun decodeFormValue(raw: String): String =
    try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: IllegalArgumentException) {
        raw
    }

@Composable
private fun TextInputWindow(
    userInteraction: UserInteraction.TextInput,
    taskNumber: Int? = null,
    closeWindow: () -> Unit,
) {
    val windowState = rememberWindowState(width = 400.dp, height = 250.dp)
    var finished by remember { mutableStateOf(false) }

    // Closes even when the continuation is already completed: a script that stopped waiting (a timeout) leaves this
    // window behind. Only once, so a double click can't dismiss the script's next interaction.
    fun finish(answer: () -> Unit) {
        if (finished) return
        finished = true
        if (!userInteraction.continuation.isCompleted) answer()
        closeWindow()
    }

    Window(
        onCloseRequest = { finish { userInteraction.continuation.resumeWithException(UserInteractionCanceledException()) } },
        title =
            taskNumber?.let { stringResource(Res.string.task_title_with_number, it, userInteraction.title) }
                ?: userInteraction.title,
        state = windowState,
        alwaysOnTop = true,
    ) {
        CerealTheme {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                TextInputContent(
                    description = userInteraction.description,
                    onSubmit = { text -> finish { userInteraction.continuation.resume(text) } },
                )
            }
        }
    }
}

/** The script's prompt, which scrolls when long so the field and button stay reachable, and the answer. Enter submits. */
@Composable
internal fun TextInputContent(
    description: String,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CerealText(
            text = description,
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        )
        CerealTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
        )
        CerealButton(
            onClick = { onSubmit(text) },
            modifier = Modifier.align(Alignment.End),
        ) {
            CerealText(stringResource(Res.string.submit))
        }
    }
}

/**
 * A script's `requestConfirmation`, always on top. Closing it declines. Nothing here clears the interaction: the
 * component does so on any answer, expiry or a stopped task, which removes the window. A second clear from here could
 * land late and remove the script's next interaction.
 */
@OptIn(ExperimentalTime::class)
@Composable
private fun ConfirmationWindow(
    confirmation: UserInteraction.Confirmation,
    taskNumber: Int?,
    reviewRequests: Int,
) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(confirmation) {
        while (true) {
            delay(1.seconds)
            now = Clock.System.now()
        }
    }
    Window(
        onCloseRequest = { confirmation.answer.complete(ConfirmationResult.Declined) },
        title =
            taskNumber?.let { stringResource(Res.string.task_title_with_number, it, confirmation.title) }
                ?: confirmation.title,
        state = rememberWindowState(width = 460.dp, height = 400.dp),
        alwaysOnTop = true,
    ) {
        // Review on the task row: bring a buried or minimized window back.
        LaunchedEffect(reviewRequests) {
            if (reviewRequests > 0) {
                window.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
        }
        CerealTheme {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                ConfirmationContent(confirmation, now)
            }
        }
    }
}

/** Leaves room for both buttons and the countdown, however long the script's labels are. */
private val MAX_ANSWER_BUTTON_WIDTH = 168.dp

/** The confirmation's question, details, page link, countdown and buttons; every text is shown as plain text. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun ConfirmationContent(
    confirmation: UserInteraction.Confirmation,
    now: Instant,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CerealText(
                text = confirmation.question,
                style = MaterialTheme.typography.titleMedium,
            )
            confirmation.details.forEachIndexed { index, paragraph ->
                CerealText(
                    text = paragraph,
                    color = if (index == 0) MaterialTheme.colorScheme.onSurface else CerealTheme.colorScheme.contentSecondary,
                )
            }
            confirmation.url?.let { PageLink(it) }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(CerealTheme.colorScheme.surfaceRaised)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) {
                confirmation.expiresAt?.let { expiresAt ->
                    CerealText(
                        text =
                            stringResource(
                                Res.string.confirmation_expires_in,
                                (expiresAt - now).toCountdown(),
                                confirmation.declineLabel,
                            ),
                        color = CerealTheme.colorScheme.contentTertiary,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            CerealOutlinedButton(
                onClick = { confirmation.answer.complete(ConfirmationResult.Declined) },
                modifier = Modifier.widthIn(max = MAX_ANSWER_BUTTON_WIDTH),
                type = CerealButtonType.Neutral,
            ) {
                CerealText(confirmation.declineLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            CerealButton(
                onClick = { confirmation.answer.complete(ConfirmationResult.Confirmed) },
                modifier = Modifier.widthIn(max = MAX_ANSWER_BUTTON_WIDTH),
            ) {
                CerealText(confirmation.confirmLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The step's page; only a valid web address opens, anything else stays plain text. */
@Composable
private fun PageLink(url: String) {
    val uriHandler = LocalUriHandler.current
    val isWeb = isWebUrl(url)
    CerealText(
        text = url,
        color = if (isWeb) CerealTheme.colorScheme.link else CerealTheme.colorScheme.contentSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = if (isWeb) Modifier.clickable(role = Role.Button) { uriHandler.openUri(url) } else Modifier,
    )
}

/** mm:ss, never below 0:00. */
internal fun Duration.toCountdown(): String = coerceAtLeast(Duration.ZERO).toComponents { minutes, seconds, _ -> "%d:%02d".format(minutes, seconds) }
