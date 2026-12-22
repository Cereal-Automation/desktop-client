package com.cereal.client.presentation.authenticate.login

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Environment
import com.cereal.client.application.Interactor
import com.cereal.client.application.auth.UserAuthenticatingState
import com.cereal.client.application.exception.TwoFactorRequiredException
import com.cereal.client.application.interactor.auth.AuthenticateGuestInteractor
import com.cereal.client.application.interactor.auth.AuthenticateInteractor
import com.cereal.client.application.interactor.auth.AuthenticateWithOAuthInteractor
import com.cereal.client.application.interactor.auth.GetAuthenticatedUserInteractor
import com.cereal.client.domain.model.auth.OAuthProvider
import com.cereal.client.domain.model.auth.TwoFactorCode
import com.cereal.client.domain.model.user.User
import com.cereal.client.presentation.model.AuthType
import com.cereal.client.presentation.model.LoadState
import com.cereal_automation.cereal_client.BuildConfig
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
class LoginViewModel(
    private val coroutineScope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val authenticateInteractor: AuthenticateInteractor,
    private val authenticateGuestInteractor: AuthenticateGuestInteractor,
    private val getAuthenticatedUserInteractor: GetAuthenticatedUserInteractor,
    private val authenticateWithOAuthInteractor: AuthenticateWithOAuthInteractor,
) {
    private val _isAuthenticated = mutableStateOf<Boolean?>(null)
    val isAuthenticated: State<Boolean?> = _isAuthenticated

    private val _loginSuccess = MutableSharedFlow<Unit>()
    val loginSuccess = _loginSuccess.asSharedFlow()

    private val _username = mutableStateOf("")
    val username: State<String> = _username

    private val _password = mutableStateOf("")
    val password: State<String> = _password

    private val _twoFactorRequired = mutableStateOf(false)

    /** True once the password was accepted for an account with 2FA: the form then asks for the code. */
    val twoFactorRequired: State<Boolean> = _twoFactorRequired

    private val _useRecoveryCode = mutableStateOf(false)

    /** Whether the two-factor step takes a recovery code instead of the authenticator app's code. */
    val useRecoveryCode: State<Boolean> = _useRecoveryCode

    private val _twoFactorCode = mutableStateOf("")
    val twoFactorCode: State<String> = _twoFactorCode

    private val _loadingState = mutableStateOf<LoadState>(LoadState.NotLoading())
    val loadingState: State<LoadState> = _loadingState

    private val _user = mutableStateOf<User?>(null)
    val user: State<User?> = _user

    private val _setupState = mutableStateOf<SetupProgress?>(null)

    /**
     * Non-null once the post-authentication setup phase has been running long enough to be worth
     * showing (see [SETUP_VIEW_GRACE_MILLIS]); drives the full "Signing you in..." setup view. Stays
     * null for fast/cached logins, so they go straight into the app without a flash.
     */
    val setupState: State<SetupProgress?> = _setupState

    private val _awaitingBrowser = mutableStateOf(false)

    /** True while an SSO sign-in waits for the user to finish in the browser; see [cancelBrowserSignIn]. */
    val awaitingBrowser: State<Boolean> = _awaitingBrowser

    private var authenticationJob: Job? = null

    private var authenticatedUser: User? = null

    init {
        if (BuildConfig.ENVIRONMENT == Environment.LOCAL) {
            _username.value = "sample@domain.com"
            _password.value = "somepassword"
        }

        coroutineScope.launch(dispatcherProvider.io) {
            getAuthenticatedUserInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    if (result is SuspendableResult.Success) {
                        authenticatedUser = result.value
                        _user.value = result.value
                    } else if (result is SuspendableResult.Failure) {
                        authenticatedUser = null
                        _user.value = null
                    }

                    _isAuthenticated.value =
                        authenticatedUser != null &&
                        _loadingState.value !is LoadState.Loading
                }
            }
        }
    }

    fun onUsernameChanged(value: String) {
        _username.value = value
        clearError()
    }

    fun onPasswordChanged(value: String) {
        _password.value = value
        clearError()
    }

    fun onTwoFactorCodeChanged(value: String) {
        // An authenticator code is 6 digits; recovery codes are free-form.
        _twoFactorCode.value = if (_useRecoveryCode.value) value.trim() else value.filter(Char::isDigit).take(TOTP_LENGTH)
        clearError()
    }

    /** Switches the two-factor step between the authenticator code and a recovery code. */
    fun toggleRecoveryCode() {
        _useRecoveryCode.value = !_useRecoveryCode.value
        _twoFactorCode.value = ""
        clearError()
    }

    /** Leaves the two-factor step and returns to the email/password form. */
    fun cancelTwoFactor() {
        resetTwoFactor()
        clearError()
    }

    private fun resetTwoFactor() {
        _twoFactorRequired.value = false
        _useRecoveryCode.value = false
        _twoFactorCode.value = ""
    }

    /** Editing either field dismisses a failed sign-in's error. */
    private fun clearError() {
        if (_loadingState.value is LoadState.Error) _loadingState.value = LoadState.NotLoading()
    }

    /** Pre-fills the username field, e.g. after a successful forgot-password flow. */
    fun prefillUsername(email: String) {
        _username.value = email
        clearError()
    }

    fun login() {
        if (isSignedInOrBusy()) {
            return
        }

        authenticate(AuthType.REGULAR) {
            authenticateInteractor(
                AuthenticateInteractor.Params(
                    username = _username.value.trim(),
                    password = _password.value,
                    twoFactorCode = currentTwoFactorCode(),
                ),
            )
        }
    }

    private fun currentTwoFactorCode(): TwoFactorCode? {
        if (!_twoFactorRequired.value) return null
        val code = _twoFactorCode.value
        return if (_useRecoveryCode.value) TwoFactorCode.Recovery(code) else TwoFactorCode.Totp(code)
    }

    fun loginWithGoogle() {
        if (isSignedInOrBusy()) {
            return
        }

        authenticate(AuthType.GOOGLE) {
            authenticateWithOAuthInteractor(AuthenticateWithOAuthInteractor.Params(OAuthProvider.GOOGLE))
        }
    }

    fun loginWithDiscord() {
        if (isSignedInOrBusy()) {
            return
        }

        authenticate(AuthType.DISCORD) {
            authenticateWithOAuthInteractor(AuthenticateWithOAuthInteractor.Params(OAuthProvider.DISCORD))
        }
    }

    /**
     * Abandons an SSO sign-in the user did not finish in the browser. Closing the browser tab sends no
     * signal back, so without this the form stays blocked until the sign-in times out.
     */
    fun cancelBrowserSignIn() {
        if (!_awaitingBrowser.value) return

        authenticationJob?.cancel()
        _awaitingBrowser.value = false
        _loadingState.value = LoadState.NotLoading()
    }

    /**
     * A sign-in attempt is a no-op when already signed in as a non-guest (guests may still upgrade
     * via a real login) or while another authentication is in flight.
     */
    private fun isSignedInOrBusy(): Boolean =
        (_isAuthenticated.value == true && authenticatedUser?.isGuest != true) ||
            _loadingState.value is LoadState.Loading

    /**
     * Shared driver for the flow-based sign-in paths (password + SSO: Google, Discord): shows the
     * loading state, reveals the "Signing you in..." setup view only if setup outlives a short grace
     * period, and emits [loginSuccess] on completion. [obtainResults] supplies the interactor's result flow.
     */
    private fun authenticate(
        authType: AuthType,
        obtainResults: suspend () -> Flow<SuspendableResult<UserAuthenticatingState, Exception>>,
    ) {
        _loadingState.value = LoadState.Loading(authType)
        _setupState.value = null
        _awaitingBrowser.value = authType == AuthType.GOOGLE || authType == AuthType.DISCORD

        authenticationJob =
            coroutineScope.launch(dispatcherProvider.io) {
                // Bookkeeping is confined to the main dispatcher (below), so plain vars are race-free.
                var failed = false
                var graceElapsed = false
                var latestProgress: SetupProgress? = null
                var graceJob: Job? = null

                obtainResults().collect { result ->
                    withContext(dispatcherProvider.main) {
                        _awaitingBrowser.value = false
                        when (result) {
                            is SuspendableResult.Failure -> {
                                failed = true
                                graceJob?.cancel()
                                _setupState.value = null
                                if (result.error is TwoFactorRequiredException && !_twoFactorRequired.value) {
                                    // Password accepted; move to the code step. Not an error to show yet.
                                    _twoFactorRequired.value = true
                                    _loadingState.value = LoadState.NotLoading()
                                } else {
                                    _loadingState.value = LoadState.Error(result.error.localizedMessage)
                                }
                            }

                            is SuspendableResult.Success -> {
                                val progress = result.value.toSetupProgress()
                                latestProgress = progress
                                if (graceJob == null) {
                                    // Only reveal the setup view if setup is still running after a short grace
                                    // period, so fast (cached) logins go straight into the app without a flash.
                                    graceJob =
                                        coroutineScope.launch(dispatcherProvider.main) {
                                            delay(SETUP_VIEW_GRACE_MILLIS)
                                            graceElapsed = true
                                            if (!failed) {
                                                _setupState.value = latestProgress
                                            }
                                        }
                                } else if (graceElapsed) {
                                    _setupState.value = progress
                                }
                            }
                        }
                    }
                }

                withContext(dispatcherProvider.main) {
                    if (!failed) {
                        graceJob?.cancel()
                        resetTwoFactor()
                        // The main screen keeps this view model for the app's lifetime: don't offer the password after a sign-out.
                        _password.value = ""
                        _setupState.value = null
                        _loadingState.value = LoadState.NotLoading()
                        _isAuthenticated.value = true
                        _loginSuccess.emit(Unit)
                    }
                }
            }
    }

    fun loginAsGuest() {
        if (_isAuthenticated.value == true || _loadingState.value is LoadState.Loading) {
            return
        }

        _loadingState.value = LoadState.Loading(AuthType.GUEST)

        coroutineScope.launch(dispatcherProvider.io) {
            authenticateGuestInteractor(Interactor.None()) { result ->
                withContext(dispatcherProvider.main) {
                    when (result) {
                        is SuspendableResult.Failure -> {
                            _loadingState.value =
                                LoadState.Error(result.error.localizedMessage)
                        }

                        is SuspendableResult.Success -> {
                            _loadingState.value = LoadState.NotLoading()
                            _isAuthenticated.value = true
                            _loginSuccess.emit(Unit)
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** How long setup may run before the "Signing you in..." view is shown, to avoid a fast-login flash. */
        private const val SETUP_VIEW_GRACE_MILLIS = 300L

        private const val TOTP_LENGTH = 6
    }
}
