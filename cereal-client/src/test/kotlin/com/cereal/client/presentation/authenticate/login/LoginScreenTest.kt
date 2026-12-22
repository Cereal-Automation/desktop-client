package com.cereal.client.presentation.authenticate.login

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.cereal.client.application.exception.TwoFactorRequiredException
import com.cereal.client.domain.model.auth.TwoFactorCode
import com.cereal.client.domain.model.user.User
import com.cereal.client.domain.provider.AuthProvider
import com.cereal.client.infrastructure.provider.inmemory.InMemoryAuthProvider
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test

/**
 * Renders [LoginScreen] on the in-memory repository graph supplied by the harness. Resolves the real
 * [LoginViewModel] (a Koin `factory` that takes a coroutine scope) and exercises the email/password
 * fields, the submit button and the registration/forgot-password navigation links.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class LoginScreenTest {
    @Test
    fun rendersLoginForm() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            onNodeWithText("Email").assertIsDisplayed()
            onNodeWithText("Password").assertIsDisplayed()
            onNodeWithText("Sign in").assertIsDisplayed()
            onNodeWithText("Forgot password?").assertIsDisplayed()
        }

    @Test
    fun rendersGuestOption() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            onNodeWithText("Continue without an account").assertExists()
        }

    @Test
    fun rendersRegistrationFooterLink() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            // The footer label is rendered with a trailing space, so match on a substring.
            onNodeWithText("New to Cereal?", substring = true).assertExists()
            onNodeWithText("Create account").assertExists()
        }

    @Test
    fun acceptsEmailInput() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            // The email field is the first editable text field on the screen.
            onAllNodes(hasSetTextAction())[0].performTextInput("tester@example.com")

            onNodeWithText("tester@example.com", substring = true).assertExists()
        }

    @Test
    fun acceptsPasswordInputAndSubmits() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            // The password field is the second editable text field on the screen.
            onAllNodes(hasSetTextAction())[1].performTextInput("hunter2")

            // The submit button stays present and clickable after entering credentials.
            onNodeWithText("Sign in").performClick()
            onNodeWithText("Sign in").assertExists()
        }

    @Test
    fun navigationLinksAreClickable() =
        runScreenTest {
            setScreenContent { LoginScreenUnderTest() }

            onNodeWithText("Forgot password?").performClick()
            onNodeWithText("Create account").performClick()

            onNodeWithText("Forgot password?").assertExists()
        }

    @Test
    fun twoFactorAccountIsAskedForTheCodeAndCanSwitchToARecoveryCodeOrGoBack() =
        runScreenTest(overrides = listOf(module { single<AuthProvider> { TwoFactorAuthProvider() } })) {
            setScreenContent { LoginScreenUnderTest() }

            onNodeWithText("Sign in").performClick()
            awaitText("Authentication code")
            onNodeWithText("Enter the 6-digit code from your authenticator app.").assertIsDisplayed()
            onNodeWithText("Verify").assertIsDisplayed()
            // The code field itself takes focus, not the link in its label.
            onNode(hasSetTextAction()).assertIsFocused()

            onNodeWithText("Use a recovery code").performClick()
            onNodeWithText("Recovery code").assertIsDisplayed()

            onNodeWithText("Back to sign in").performClick()
            onNodeWithText("Password").assertIsDisplayed()
        }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
}

/** Accepts the password only together with a second factor, like the server does for an account with 2FA. */
private class TwoFactorAuthProvider(
    private val delegate: InMemoryAuthProvider = InMemoryAuthProvider(),
) : AuthProvider by delegate {
    override suspend fun authenticate(
        email: String,
        password: String,
        twoFactorCode: TwoFactorCode?,
    ): User = twoFactorCode?.let { delegate.authenticate(email, password, it) } ?: throw TwoFactorRequiredException("Two-factor authentication code required.")
}

@Composable
private fun LoginScreenUnderTest() {
    val scope = rememberCoroutineScope()
    val loginViewModel =
        remember {
            KoinJavaComponent.get<LoginViewModel>(
                LoginViewModel::class.java,
                parameters = { parametersOf(scope) },
            )
        }
    LoginScreen(
        loginViewModel = loginViewModel,
        onNavigateToRegister = {},
        onNavigateToForgotPassword = {},
    )
}
