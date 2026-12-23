package com.cereal.client.infrastructure.provider.inmemory

import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider

class InMemoryStartAtSignInProvider(
    var status: StartAtSignIn = StartAtSignIn.Disabled,
) : StartAtSignInProvider {
    override suspend fun status(): StartAtSignIn = status

    override suspend fun setEnabled(enabled: Boolean): StartAtSignIn {
        status = if (enabled) StartAtSignIn.Enabled else StartAtSignIn.Disabled
        return status
    }
}
