package com.cereal.client.infrastructure.data.datasource.filesystem.reader

import com.cereal.client.application.Environment
import com.cereal.client.domain.model.exception.InvalidManifestException
import com.cereal.client.infrastructure.data.datasource.filesystem.security.Encryption
import com.cereal_automation.cereal_client.BuildConfig
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScriptJarReaderTest {
    @TempDir
    lateinit var tempFolder: Path

    private val testEncryptionKey = Encryption.getEncryptionKey("test-encryption-key", "32-chars-lon")

    @BeforeEach
    fun setUp() {
        // Mock BuildConfig to force encryption during tests
        mockkObject(BuildConfig)
        every { BuildConfig.ENVIRONMENT } returns Environment.PRODUCTION
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(BuildConfig)
    }

    @Test
    fun `readManifest should parse valid manifest json correctly with encryption`() {
        val manifestJson =
            """
            {
                "package_name": "com.example.test",
                "name": "Test Script",
                "version_code": 123,
                "script": "com.example.TestScript",
                "child_scripts": ["com.example.ChildScript1", "com.example.ChildScript2"]
            }
            """.trimIndent()

        val jarFile = createJarWithManifest(manifestJson)
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNotNull(reader.manifest)
        assertEquals("com.example.test", reader.manifest!!.packageName)
        assertEquals("Test Script", reader.manifest!!.name)
        assertEquals(123L, reader.manifest!!.versionCode)
    }

    @Test
    fun `readManifest should parse minimal manifest json correctly with encryption`() {
        val manifestJson =
            """
            {
                "package_name": "com.example.minimal",
                "name": "Minimal Script",
                "version_code": 1,
                "script": "com.example.TestScript"
            }
            """.trimIndent()

        val jarFile = createJarWithManifest(manifestJson)
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNotNull(reader.manifest)
        assertEquals("com.example.minimal", reader.manifest!!.packageName)
        assertEquals("Minimal Script", reader.manifest!!.name)
        assertEquals(1L, reader.manifest!!.versionCode)
        assertEquals(emptyList(), reader.manifest!!.features)
    }

    @Test
    fun `readManifest should parse declared features as raw values`() {
        val manifestJson =
            """
            {
                "package_name": "com.example.ai",
                "name": "AI Script",
                "version_code": 1,
                "script": "com.example.TestScript",
                "features": ["llm", "teleport"]
            }
            """.trimIndent()

        val reader = ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())

        assertEquals(listOf("llm", "teleport"), reader.manifest!!.features)
    }

    @Test
    fun `readManifest should return null for invalid json with encryption`() {
        val invalidManifestJson =
            """
            {
                "package_name": "com.example.test",
                "name": "Test Script",
                "invalid_json"
            }
            """.trimIndent()

        val jarFile = createJarWithManifest(invalidManifestJson)
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNull(reader.manifest)
    }

    @Test
    fun `readManifest should return null when manifest file is missing with encryption`() {
        val jarFile = createJarWithoutManifest()
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNull(reader.manifest)
    }

    @Test
    fun `readManifest should return null for empty manifest file with encryption`() {
        val jarFile = createJarWithManifest("")
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNull(reader.manifest)
    }

    @Test
    fun `readManifest should parse manifest with instructions correctly with encryption`() {
        val manifestJson =
            """
            {
                "package_name": "com.example.test",
                "name": "Test Script",
                "version_code": 123,
                "script": "com.example.TestScript",
                "instructions": "Please configure all settings before running this script."
            }
            """.trimIndent()

        val jarFile = createJarWithManifest(manifestJson)
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNotNull(reader.manifest)
        assertEquals("com.example.test", reader.manifest!!.packageName)
        assertEquals("Test Script", reader.manifest!!.name)
        assertEquals(123L, reader.manifest!!.versionCode)
        assertEquals("Please configure all settings before running this script.", reader.manifest!!.instructions)
    }

    @Test
    fun `readManifest should handle null instructions correctly with encryption`() {
        val manifestJson =
            """
            {
                "package_name": "com.example.test",
                "name": "Test Script",
                "version_code": 123,
                "script": "com.example.TestScript"
            }
            """.trimIndent()

        val jarFile = createJarWithManifest(manifestJson)
        val encryption = Encryption()
        val reader = ScriptJarReader(jarFile, testEncryptionKey, encryption)

        assertNotNull(reader.manifest)
        assertNull(reader.manifest!!.instructions)
    }

    @Test
    fun `a malformed scripts entry rejects the package with a reason naming the problem`() {
        val checkout = """{ "id": "checkout", "name": "Checkout", "script": "fixtures.scripts.CheckoutVariantScript" }"""
        val cases =
            mapOf(
                """{ "id": "", "name": "Checkout", "script": "fixtures.scripts.CheckoutVariantScript" }""" to "a script has no id",
                """{ "id": "checkout", "name": " ", "script": "fixtures.scripts.CheckoutVariantScript" }""" to
                    "Script 'checkout' has no name",
                """{ "id": "checkout", "name": "Checkout", "script": "" }""" to "Script 'checkout' has no script class",
                """{ "name": "Checkout", "script": "fixtures.scripts.CheckoutVariantScript" }""" to "a script has no id",
                """{ "id": "checkout", "script": "fixtures.scripts.CheckoutVariantScript" }""" to
                    "Script 'checkout' has no name",
                """{ "id": "checkout", "name": "Checkout" }""" to "Script 'checkout' has no script class",
                "$checkout, $checkout" to "Duplicate script id 'checkout'",
                """{ "id": "checkout", "name": "Checkout", "script": "fixtures.scripts.DoesNotExist" }""" to
                    "Script 'checkout' class fixtures.scripts.DoesNotExist could not be loaded as a Script",
                """{ "id": "checkout", "name": "Checkout", "script": "fixtures.scripts.NotAScript" }""" to
                    "Script 'checkout' class fixtures.scripts.NotAScript could not be loaded as a Script",
            )

        cases.forEach { (scripts, reason) ->
            val manifestJson =
                """
                { "package_name": "com.example.test", "name": "Test Script", "version_code": 1, "scripts": [ $scripts ] }
                """.trimIndent()

            val exception =
                assertFailsWith<InvalidManifestException> {
                    ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())
                }
            assertTrue(exception.message!!.contains(reason), "Expected '$reason' in '${exception.message}'")
        }
    }

    @Test
    fun `recommended models resolve per variant - replace, inherit or opt out`() {
        val manifestJson =
            """
            { "package_name": "com.example.agent", "name": "Agent", "version_code": 1, "features": ["llm"],
              "recommended_models": ["claude-haiku-5-5", "anthropic/claude-haiku-5.5"],
              "scripts": [
                { "id": "deep", "name": "Deep", "script": "fixtures.scripts.CheckoutVariantScript", "recommended_models": ["claude-opus-5-5"] },
                { "id": "plain", "name": "Plain", "script": "fixtures.scripts.CheckoutVariantScript" },
                { "id": "manual", "name": "Manual", "script": "fixtures.scripts.CheckoutVariantScript", "recommended_models": [] }
              ] }
            """.trimIndent()

        val reader = ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())

        assertEquals(listOf("claude-haiku-5-5", "anthropic/claude-haiku-5.5"), reader.manifest!!.recommendedModels)
        assertEquals(listOf("claude-opus-5-5"), reader.variants.getValue("deep").recommendedModels)
        assertEquals(listOf("claude-haiku-5-5", "anthropic/claude-haiku-5.5"), reader.variants.getValue("plain").recommendedModels)
        assertEquals(emptyList<String>(), reader.variants.getValue("manual").recommendedModels)
    }

    @Test
    fun `without a package list a variant without the key has no recommendation`() {
        val manifestJson =
            """
            { "package_name": "com.example.agent", "name": "Agent", "version_code": 1, "features": ["llm"],
              "scripts": [ { "id": "plain", "name": "Plain", "script": "fixtures.scripts.CheckoutVariantScript" } ] }
            """.trimIndent()

        val reader = ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())

        assertEquals(emptyList<String>(), reader.manifest!!.recommendedModels)
        assertEquals(emptyList<String>(), reader.variants.getValue("plain").recommendedModels)
    }

    @Test
    fun `an invalid recommended models list rejects the manifest naming the package or variant`() {
        fun manifest(
            features: String,
            packageModels: String,
            variantModels: String,
        ) = """
            { "package_name": "com.example.agent", "name": "Agent", "version_code": 1, "features": [$features]
              $packageModels,
              "scripts": [ { "id": "deep", "name": "Deep", "script": "fixtures.scripts.CheckoutVariantScript" $variantModels } ] }
            """.trimIndent()

        val llm = "\"llm\""
        val cases =
            listOf(
                manifest("", """, "recommended_models": ["a"]""", "") to "com.example.agent",
                manifest("", "", """, "recommended_models": ["a"]""") to "Script 'deep'",
                manifest(llm, """, "recommended_models": [" "]""", "") to "com.example.agent",
                manifest(llm, """, "recommended_models": ["a", "a"]""", "") to "com.example.agent",
                manifest(llm, """, "recommended_models": [" a"]""", "") to "com.example.agent",
                manifest(llm, "", """, "recommended_models": [""]""") to "Script 'deep'",
                manifest(llm, "", """, "recommended_models": ["a", "a"]""") to "Script 'deep'",
                manifest(llm, "", """, "recommended_models": ["a "]""") to "Script 'deep'",
            )

        cases.forEach { (manifestJson, subject) ->
            val exception =
                assertFailsWith<InvalidManifestException>(manifestJson) {
                    ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())
                }
            assertTrue(exception.message!!.contains(subject), "Expected '$subject' in '${exception.message}'")
        }
    }

    @Test
    fun `an empty recommended models list needs no llm feature`() {
        val manifestJson =
            """
            { "package_name": "com.example.agent", "name": "Agent", "version_code": 1, "recommended_models": [],
              "scripts": [ { "id": "deep", "name": "Deep", "script": "fixtures.scripts.CheckoutVariantScript", "recommended_models": [] } ] }
            """.trimIndent()

        val reader = ScriptJarReader(createJarWithManifest(manifestJson), testEncryptionKey, Encryption())

        assertEquals(emptyList<String>(), reader.variants.getValue("deep").recommendedModels)
    }

    private fun createJarWithManifest(manifestContent: String): File {
        val jarFile = tempFolder.resolve("test-script.jar").toFile()
        val byteArrayOutputStream = ByteArrayOutputStream()

        // Create jar with manifest
        JarOutputStream(byteArrayOutputStream).use { jarOut ->
            val manifestEntry = JarEntry("manifest.json")
            jarOut.putNextEntry(manifestEntry)
            jarOut.write(manifestContent.toByteArray())
            jarOut.closeEntry()
        }

        // Write jar with encrypted entries to file (will be encrypted since we mocked BuildConfig.ENVIRONMENT)
        val encryption = Encryption()
        encryption.writeJar(
            inputStream = byteArrayOutputStream.toByteArray().inputStream(),
            outputStream = jarFile.outputStream(),
            key = testEncryptionKey,
        )

        return jarFile
    }

    private fun createJarWithoutManifest(): File {
        val jarFile = tempFolder.resolve("test-script-no-manifest.jar").toFile()
        val byteArrayOutputStream = ByteArrayOutputStream()

        // Create empty jar
        JarOutputStream(byteArrayOutputStream).use { jarOut ->
            val dummyEntry = JarEntry("dummy.txt")
            jarOut.putNextEntry(dummyEntry)
            jarOut.write("dummy content".toByteArray())
            jarOut.closeEntry()
        }

        // Write jar with encrypted entries to file (will be encrypted since we mocked BuildConfig.ENVIRONMENT)
        val encryption = Encryption()
        encryption.writeJar(
            inputStream = byteArrayOutputStream.toByteArray().inputStream(),
            outputStream = jarFile.outputStream(),
            key = testEncryptionKey,
        )

        return jarFile
    }
}
