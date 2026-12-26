package com.cereal.client.domain.provider

import com.cereal.client.domain.model.app.StartAtSignIn

/**
 * Registers Cereal with the operating system to start when the user signs in. The operating system holds the only
 * record: the user can change it there too, so Cereal stores no copy.
 */
interface StartAtSignInProvider {
    suspend fun status(): StartAtSignIn

    /** Returns the status the operating system reports afterwards, which may differ from what was asked. */
    suspend fun setEnabled(enabled: Boolean): StartAtSignIn
}
