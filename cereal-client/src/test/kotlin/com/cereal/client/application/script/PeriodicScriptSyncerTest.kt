package com.cereal.client.application.script

import com.cereal.client.application.auth.UserAuthManager
import com.cereal.client.domain.model.user.User
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class PeriodicScriptSyncerTest {
    private val scriptSyncManager = mockk<ScriptSyncManager>()
    private val user = User(id = "u", name = "n", email = "u@example.com", encryptionKey = "key", accessToken = "token")
    private val userAuthManager =
        mockk<UserAuthManager>(relaxed = true) { coEvery { getAuthenticatedUserFlow() } returns MutableStateFlow(user) }

    /** Runs one sync per entry of [failing], 4 hours apart. */
    private fun TestScope.sync(vararg failing: Boolean) {
        val outcomes = failing.iterator()
        coEvery { scriptSyncManager.sync(updateScripts = false) } answers { if (outcomes.next()) throw IOException("offline") else emptyMap() }
        PeriodicScriptSyncer(scriptSyncManager, userAuthManager, backgroundScope).start()
        advanceTimeBy(4.hours * failing.size + 1.minutes)
    }

    @Test
    fun `failures with a success in between don't sign the user out`() =
        runTest {
            sync(true, true, false, true, true)

            coVerify(exactly = 0) { userAuthManager.deauthenticate() }
        }

    @Test
    fun `three failures in a row sign the user out`() =
        runTest {
            sync(false, true, true, true)

            coVerify(exactly = 1) { userAuthManager.deauthenticate() }
        }
}
