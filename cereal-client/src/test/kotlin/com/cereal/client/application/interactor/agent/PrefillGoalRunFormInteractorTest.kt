package com.cereal.client.application.interactor.agent

import com.cereal.client.domain.model.script.configuration.ConfigValue
import fixtures.GoalRunWorld
import fixtures.anAgentPackage
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PrefillGoalRunFormInteractorTest {
    private val world = GoalRunWorld()

    @Test
    fun `the prefilled task setup keeps the composer's configuration and model`() =
        runTest {
            val configuration = mapOf("goal" to ConfigValue.StringValue("Find pliers"))

            val prefill =
                world.prefillGoalRunFormInteractor.run(
                    PrefillGoalRunFormInteractor.Params(anAgentPackage(), configuration, model = "gpt-5-mini"),
                )

            assertEquals(configuration, prefill.instance.mainConfiguration)
            assertEquals("gpt-5-mini", prefill.instance.model)
        }
}
