package com.cereal.client.domain.model.script

import com.cereal.client.domain.model.exception.InvalidManifestException
import com.cereal.client.domain.model.exception.UnknownScriptVariantException
import fixtures.aScriptPackage
import fixtures.aScriptPackageWithVariant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.test.assertFailsWith

class ScriptVariantTest {
    @Test
    fun `a variant with a blank name is rejected`() {
        assertFailsWith<IllegalArgumentException> { aScriptPackageWithVariant("com.example", variantName = " ") }
    }

    @Test
    fun `a package with a blank variant id is rejected`() {
        assertFailsWith<IllegalArgumentException> { aScriptPackageWithVariant("com.example", variantId = "") }
    }

    @Test
    fun `a package without variants offers only its default entry`() {
        assertEquals(listOf(null), aScriptPackage("com.example").entryIds)
    }

    @Test
    fun `a package with variants offers only its variants`() {
        assertEquals(listOf("checkout"), aScriptPackageWithVariant("com.example", variantId = "checkout").entryIds)
    }

    @Test
    fun `a package with variants has no default entry`() {
        val definition = aScriptPackageWithVariant("com.example", variantId = "checkout")

        assertFailsWith<UnknownScriptVariantException> { definition.entry(null) }
        assertFailsWith<UnknownScriptVariantException> { definition.entryName(null) }
        assertFailsWith<UnknownScriptVariantException> { definition.entryInstructions(null) }
    }

    @Test
    fun `an entry's recommended models are the package's for the default entry and the variant's otherwise`() {
        val default = aScriptPackage("com.example")
        val withVariant = aScriptPackageWithVariant("com.example", variantId = "checkout")
        val variant = withVariant.variants.getValue("checkout").copy(recommendedModels = listOf("claude-opus-5-5"))

        assertEquals(
            listOf("gpt-5-mini"),
            default.copy(manifest = default.manifest.copy(features = setOf(ScriptFeature.LLM), recommendedModels = listOf("gpt-5-mini"))).entryRecommendedModels(null),
        )
        assertEquals(
            listOf("claude-opus-5-5"),
            withVariant
                .copy(manifest = withVariant.manifest.copy(features = setOf(ScriptFeature.LLM)), variants = mapOf("checkout" to variant))
                .entryRecommendedModels("checkout"),
        )
        assertFailsWith<UnknownScriptVariantException> { withVariant.entryRecommendedModels(null) }
    }

    @Test
    fun `a package needs a main script or variants`() {
        assertFailsWith<IllegalArgumentException> { aScriptPackage("com.example").copy(mainScript = null) }
    }

    @Test
    fun `a package with variants needs no main script`() {
        val definition = aScriptPackageWithVariant("com.example", variantId = "checkout").copy(mainScript = null)

        assertEquals(listOf("checkout"), definition.entryIds)
    }

    @Test
    fun `a variant's recommended models follow the package rule, naming the variant`() {
        val withVariant = aScriptPackageWithVariant("com.example", variantId = "checkout")
        val variant = withVariant.variants.getValue("checkout")

        listOf(
            emptySet<ScriptFeature>() to listOf("a"),
            setOf(ScriptFeature.LLM) to listOf("a", "a"),
        ).forEach { (features, ids) ->
            val exception =
                assertFailsWith<InvalidManifestException> {
                    withVariant.copy(
                        manifest = withVariant.manifest.copy(features = features),
                        variants = mapOf("checkout" to variant.copy(recommendedModels = ids)),
                    )
                }
            assertTrue(exception.message!!.contains("Script 'checkout'"), exception.message)
        }
    }
}
