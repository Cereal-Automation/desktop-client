package com.cereal.client.presentation.authenticate.login

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.auth.UserAuthenticatingState
import com.cereal.client.application.exception.TwoFactorRequiredException
import com.cereal.client.application.interactor.auth.AuthenticateGuestInteractor
import com.cereal.client.application.interactor.auth.AuthenticateInteractor
import com.cereal.client.application.interactor.auth.AuthenticateWithOAuthInteractor
import com.cereal.client.application.interactor.auth.GetAuthenticatedUserInteractor
import com.cereal.client.domain.model.auth.OAuthProvider
import com.cereal.client.domain.model.auth.TwoFactorCode
import com.cereal.client.domain.model.user.User
import com.cereal.client.presentation.model.LoadState
import com.github.kittinunf.result.coroutines.SuspendableResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(FlowPreview::class)
@ExperimentalCoroutinesApi
class LoginViewModelTest {
    private val dispatcherProvider = mockk<CoroutinesDispatcherProvider>()
    private val authenticateInteractor = mockk<AuthenticateInteractor>()
    private val authenticateGuestInteractor = mockk<AuthenticateGuestInteractor>()
    private val getAuthenticatedUserInteractor = mockk<GetAuthenticatedUserInteractor>()
    private val authenticateWithOAuthInteractor = mockk<AuthenticateWithOAuthInteractor>()

    private lateinit var viewModel: LoginViewModel

    @BeforeEach
    fun setup() {
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        coEvery { dispatcherProvider.main } returns testDispatcher
        coEvery { dispatcherProvider.io } returns testDispatcher

        // Mock initial user state
        coEvery { getAuthenticatedUserInteractor(any()) } returns flowOf(SuspendableResult.of(null))

        viewModel =
            LoginViewModel(
                TestScope(testDispatcher),
                dispatcherProvider,
                authenticateInteractor,
                authenticateGuestInteractor,
                getAuthenticatedUserInteractor,
                authenticateWithOAuthInteractor,
            )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `login emits success event when authentication succeeds`() =
        runTest {
            // Given
            val emittedEvents = mutableListOf<Unit>()
            val collectionJob =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.loginSuccess.collect { emittedEvents.add(it) }
                }

            val state: UserAuthenticatingState = UserAuthenticatingState.RestoreTasks
            coEvery { authenticateInteractor(any()) } returns flowOf(SuspendableResult.of(state))

            viewModel.onUsernameChanged("user")
            viewModel.onPasswordChanged("pass")

            // When
            viewModel.login()

            // Then
            assertTrue(viewModel.isAuthenticated.value == true)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
            assertEquals(1, emittedEvents.size)

            collectionJob.cancel()
        }

    @Test
    fun `loginWithDiscord drives the OAuth interactor with the Discord provider`() =
        runTest {
            val emittedEvents = mutableListOf<Unit>()
            val collectionJob =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.loginSuccess.collect { emittedEvents.add(it) }
                }

            val state: UserAuthenticatingState = UserAuthenticatingState.RestoreTasks
            coEvery { authenticateWithOAuthInteractor(any()) } returns flowOf(SuspendableResult.of(state))

            // When
            viewModel.loginWithDiscord()

            // Then
            coVerify { authenticateWithOAuthInteractor(AuthenticateWithOAuthInteractor.Params(OAuthProvider.DISCORD)) }
            assertTrue(viewModel.isAuthenticated.value == true)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
            assertEquals(1, emittedEvents.size)

            collectionJob.cancel()
        }

    @Test
    fun `loginAsGuest emits success event when authentication succeeds`() =
        runTest {
            // Given
            val emittedEvents = mutableListOf<Unit>()
            val collectionJob =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.loginSuccess.collect { emittedEvents.add(it) }
                }

            val callbackSlot = slot<suspend (SuspendableResult<Unit, Exception>) -> Unit>()
            coEvery { authenticateGuestInteractor(any(), capture(callbackSlot)) } coAnswers {
                callbackSlot.captured(SuspendableResult.of(Unit))
            }

            // When
            viewModel.loginAsGuest()

            // Then
            assertTrue(viewModel.isAuthenticated.value == true)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
            assertEquals(1, emittedEvents.size)

            collectionJob.cancel()
        }

    @Test
    fun `cancelling a browser sign-in unblocks the form`() =
        runTest {
            coEvery { authenticateWithOAuthInteractor(any()) } coAnswers { awaitCancellation() }
            viewModel.loginWithGoogle()
            assertTrue(viewModel.awaitingBrowser.value)

            viewModel.cancelBrowserSignIn()

            assertFalse(viewModel.awaitingBrowser.value)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
            assertTrue(viewModel.isAuthenticated.value != true)
        }

    @Test
    fun `login trims the email and forgets the password once signed in`() =
        runTest {
            val state: UserAuthenticatingState = UserAuthenticatingState.RestoreTasks
            coEvery { authenticateInteractor(any()) } returns flowOf(SuspendableResult.of(state))
            viewModel.onUsernameChanged(" user@example.com ")
            viewModel.onPasswordChanged("pass")

            viewModel.login()

            coVerify { authenticateInteractor(AuthenticateInteractor.Params("user@example.com", "pass", null)) }
            assertEquals("", viewModel.password.value)
        }

    @Test
    fun `a user signed in elsewhere counts as authenticated after a failed login`() =
        runTest {
            val users = MutableStateFlow<SuspendableResult<User?, Exception>>(SuspendableResult.Success(null))
            coEvery { getAuthenticatedUserInteractor(any()) } returns users
            coEvery { authenticateInteractor(any()) } returns flowOf(SuspendableResult.Failure(Exception("boom")))
            val viewModel =
                LoginViewModel(
                    TestScope(UnconfinedTestDispatcher(testScheduler)),
                    dispatcherProvider,
                    authenticateInteractor,
                    authenticateGuestInteractor,
                    getAuthenticatedUserInteractor,
                    authenticateWithOAuthInteractor,
                )
            viewModel.onPasswordChanged("pass")
            viewModel.login()
            assertTrue(viewModel.loadingState.value is LoadState.Error)
            // A failed attempt keeps the input.
            assertEquals("pass", viewModel.password.value)

            users.value = SuspendableResult.Success(User(id = "1", name = "Jane", email = "jane@example.com", encryptionKey = "k", accessToken = "t", isGuest = false))

            assertTrue(viewModel.isAuthenticated.value == true)
        }

    private fun twoFactorFailure(message: String) = flowOf<SuspendableResult<UserAuthenticatingState, Exception>>(SuspendableResult.Failure(TwoFactorRequiredException(message)))

    @Test
    fun `a two-factor account moves to the code step without showing an error`() =
        runTest {
            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("Two-factor authentication code required.")
            viewModel.onUsernameChanged("user")
            viewModel.onPasswordChanged("pass")

            viewModel.login()

            assertTrue(viewModel.twoFactorRequired.value)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
            assertTrue(viewModel.isAuthenticated.value != true)
            coVerify { authenticateInteractor(AuthenticateInteractor.Params("user", "pass", null)) }
        }

    @Test
    fun `the code step resends the credentials with the authenticator code and signs in`() =
        runTest {
            val emittedEvents = mutableListOf<Unit>()
            val collectionJob =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.loginSuccess.collect { emittedEvents.add(it) }
                }
            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("Two-factor authentication code required.")
            viewModel.onUsernameChanged("user")
            viewModel.onPasswordChanged("pass")
            viewModel.login()

            val state: UserAuthenticatingState = UserAuthenticatingState.RestoreTasks
            coEvery { authenticateInteractor(any()) } returns flowOf(SuspendableResult.of(state))
            viewModel.onTwoFactorCodeChanged("12 34-56789")
            assertEquals("123456", viewModel.twoFactorCode.value)
            viewModel.login()

            coVerify { authenticateInteractor(AuthenticateInteractor.Params("user", "pass", TwoFactorCode.Totp("123456"))) }
            assertTrue(viewModel.isAuthenticated.value == true)
            assertEquals(1, emittedEvents.size)
            // A later sign-in starts from the password step again.
            assertFalse(viewModel.twoFactorRequired.value)
            assertEquals("", viewModel.twoFactorCode.value)

            collectionJob.cancel()
        }

    @Test
    fun `a wrong code shows the server message and keeps the code step`() =
        runTest {
            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("Two-factor authentication code required.")
            viewModel.login()

            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("The two-factor authentication code is invalid.")
            viewModel.onTwoFactorCodeChanged("000000")
            viewModel.login()

            assertTrue(viewModel.twoFactorRequired.value)
            assertEquals(LoadState.Error("The two-factor authentication code is invalid."), viewModel.loadingState.value)

            // Editing the code dismisses the error so the user can try again.
            viewModel.onTwoFactorCodeChanged("111111")
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
        }

    @Test
    fun `a recovery code is sent as a recovery code`() =
        runTest {
            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("Two-factor authentication code required.")
            viewModel.onUsernameChanged("user")
            viewModel.onPasswordChanged("pass")
            viewModel.login()

            viewModel.toggleRecoveryCode()
            viewModel.onTwoFactorCodeChanged("aaaaaaaaaa-bbbbbbbbbb")
            viewModel.login()

            coVerify {
                authenticateInteractor(AuthenticateInteractor.Params("user", "pass", TwoFactorCode.Recovery("aaaaaaaaaa-bbbbbbbbbb")))
            }
        }

    @Test
    fun `cancelling the code step returns to the password form`() =
        runTest {
            coEvery { authenticateInteractor(any()) } returns twoFactorFailure("Two-factor authentication code required.")
            viewModel.login()
            viewModel.toggleRecoveryCode()
            viewModel.onTwoFactorCodeChanged("abc")

            viewModel.cancelTwoFactor()

            assertFalse(viewModel.twoFactorRequired.value)
            assertFalse(viewModel.useRecoveryCode.value)
            assertEquals("", viewModel.twoFactorCode.value)
            assertTrue(viewModel.loadingState.value is LoadState.NotLoading)
        }
}
