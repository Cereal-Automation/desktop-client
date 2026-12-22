package com.cereal.client.application.interactor.script

import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import fixtures.aScriptPackageInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GetScriptsInGroupInteractorTest {
    private val scriptInstanceRepository = InMemoryScriptInstanceRepository()
    private val interactor = GetScriptsInGroupInteractor(scriptInstanceRepository)

    @Test
    fun `run should emit an empty list when the group has no script instances`() =
        runTest {
            assertTrue(interactor.run(GetScriptsInGroupInteractor.Params("group-1")).first().isEmpty())
        }

    @Test
    fun `run should emit only the setups in the group`() =
        runTest {
            scriptInstanceRepository.seed(listOf(aScriptPackageInstance("instance-1", "com.example.one")), groupId = "group-1")

            assertEquals(listOf("instance-1"), interactor.run(GetScriptsInGroupInteractor.Params("group-1")).first().map { it.id })
            assertTrue(interactor.run(GetScriptsInGroupInteractor.Params("group-2")).first().isEmpty())
        }
}
