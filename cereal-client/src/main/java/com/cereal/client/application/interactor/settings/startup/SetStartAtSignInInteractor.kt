package com.cereal.client.application.interactor.settings.startup

import com.cereal.client.application.Interactor
import com.cereal.client.application.exception.CerealException
import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider

/** Returns the status after the change; fails when the operating system kept the opposite of what was asked. */
class SetStartAtSignInInteractor(
    private val startAtSignInProvider: StartAtSignInProvider,
) : Interactor<StartAtSignIn, SetStartAtSignInInteractor.Params>() {
    override suspend fun run(params: Params): StartAtSignIn {
        val status = startAtSignInProvider.setEnabled(params.enabled)
        if (status == (if (params.enabled) StartAtSignIn.Disabled else StartAtSignIn.Enabled)) {
            throw CerealException("Your computer didn't accept the change. Try again, or change it in your computer's startup settings.")
        }
        return status
    }

    data class Params(
        val enabled: Boolean,
    )
}
