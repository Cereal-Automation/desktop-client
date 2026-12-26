package com.cereal.client.application.interactor.settings.startup

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider

class GetStartAtSignInInteractor(
    private val startAtSignInProvider: StartAtSignInProvider,
) : Interactor<StartAtSignIn, Interactor.None>() {
    override suspend fun run(params: None): StartAtSignIn = startAtSignInProvider.status()
}
