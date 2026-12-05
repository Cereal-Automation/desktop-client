package com.cereal.client.application.interactor.agent

import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import fixtures.aScriptPackage
import fixtures.aScriptPackageInstance
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

class GetPreviousRunModelsInteractorTest {
    private val repository = InMemoryScriptInstanceRepository()
    private val interactor = GetPreviousRunModelsInteractor(repository)
    private val agent = aScriptPackage("com.example.agent")

    @Test
    fun `a model changed later through Edit wins over a newer setup`() =
        runTest {
            val now = Clock.System.now()
            val older = aScriptPackageInstance("older", agent.manifest.packageName).copy(createdAt = now - 2.hours, updatedAt = now - 2.hours, model = "older-model")
            val newer = aScriptPackageInstance("newer", agent.manifest.packageName).copy(createdAt = now - 1.hours, updatedAt = now - 1.hours, model = "newer-model")
            repository.seed(listOf(older, newer))

            repository.updateScriptPackageInstance(older.copy(model = "edited-model"))

            assertEquals(mapOf<String?, String>(null to "edited-model"), interactor.run(GetPreviousRunModelsInteractor.Params(agent)))
        }

    @Test
    fun `without edits the newest setup's model is used, and other packages' setups are ignored`() =
        runTest {
            val now = Clock.System.now()
            repository.seed(
                listOf(
                    aScriptPackageInstance("older", agent.manifest.packageName).copy(createdAt = now - 2.hours, updatedAt = now - 2.hours, model = "older-model"),
                    aScriptPackageInstance("newer", agent.manifest.packageName).copy(createdAt = now - 1.hours, updatedAt = now - 1.hours, model = "newer-model"),
                    aScriptPackageInstance("other", "com.example.other").copy(createdAt = now, updatedAt = now, model = "other-model"),
                ),
            )

            assertEquals(mapOf<String?, String>(null to "newer-model"), interactor.run(GetPreviousRunModelsInteractor.Params(agent)))
        }
}
