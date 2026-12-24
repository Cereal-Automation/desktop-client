package com.cereal.client.smoke

import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

class SmokeProbesTest {
    @Test
    fun `enum lookup passes on an unobfuscated build`() {
        assertInstanceOf(ProbeOutcome.Pass::class.java, SmokeProbes.exerciseEnumLookup())
    }
}
