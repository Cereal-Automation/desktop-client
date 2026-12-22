package com.cereal.client.presentation.profile

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.auth.GetAuthenticatedUserInteractor
import com.cereal.client.application.interactor.auth.LogoutInteractor
import com.cereal.client.application.interactor.settings.OpenUrlInteractor
import com.cereal.client.domain.model.user.User
import com.cereal.client.presentation.error.ErrorAction
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.error.handleFailureOrElse
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    getUserInteractor: GetAuthenticatedUserInteractor,
    private val logoutInteractor: LogoutInteractor,
    private val openUrlInteractor: OpenUrlInteractor,
    private val errorResolver: ErrorResolver,
) {
    val user = mutableStateOf<User?>(null)

    private val _isLoggingOut = mutableStateOf(false)
    val isLoggingOut: State<Boolean> = _isLoggingOut

    val errorAction: State<ErrorAction> = errorResolver.errorAction

    init {
        scope.launch(dispatcherProvider.io) {
            getUserInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    if (result is SuspendableResult.Success) {
                        user.value = result.value
                    }
                }
            }
        }
    }

    fun openUrl(url: String) {
        scope.launch(dispatcherProvider.io) {
            openUrlInteractor(OpenUrlInteractor.Params(url)) { result ->
                withContext(dispatcherProvider.main) { result.handleFailureOrElse(errorResolver) {} }
            }
        }
    }

    fun logout() {
        if (_isLoggingOut.value) return
        _isLoggingOut.value = true
        scope.launch(dispatcherProvider.io) {
            // Signing out first waits for running scripts to finish. The scope dies when the user opens another page,
            // which would leave them signed in with their tasks already stopped.
            withContext(NonCancellable) {
                logoutInteractor(Interactor.None()) { result ->
                    withContext(dispatcherProvider.main) {
                        _isLoggingOut.value = false
                        result.handleFailureOrElse(errorResolver) {}
                    }
                }
            }
        }
    }
}
