package com.cereal.client.domain.repository

import com.cereal.client.domain.model.user.User
import kotlinx.coroutines.flow.Flow

/**
 * Owns the local authentication session: persisting the signed-in user's token, restoring the
 * stored user on startup, and exposing the current session as a flow. Talking to the marketplace
 * to actually authenticate, register or fetch entitlements is a provider concern — see
 * [com.cereal.client.domain.provider.AuthProvider].
 */
interface SessionRepository {
    suspend fun setSessionUser(user: User?)

    /**
     * The user of the stored session, or null when there is none or the marketplace rejected it. Throws when the
     * marketplace can't be reached, because then the session may still be good.
     */
    suspend fun getStoredUser(): User?

    /**
     * Returns the user if the user is authenticated or else null.
     */
    suspend fun getAuthenticatedUserFlow(): Flow<User?>
}
