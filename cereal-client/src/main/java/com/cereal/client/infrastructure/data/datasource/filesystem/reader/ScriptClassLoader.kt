package com.cereal.client.infrastructure.data.datasource.filesystem.reader

import com.cereal.client.infrastructure.data.datasource.filesystem.security.Encryption
import com.cereal.client.infrastructure.data.datasource.filesystem.security.EncryptionKey
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.jar.JarFile

class ScriptClassLoader(
    private val file: File,
    private val encryptionKey: EncryptionKey,
    private val encryption: Encryption,
) : ClassLoader() {
    // List of packages that are available in the main classloader. These packages are either part of the public
    // interface of the script SDK or large libraries that are packaged with Cereal.
    // Note that the packages in the script SDK should not be obfuscated or else it's impossible to replace their
    // implementation.
    private val parentClassloaderPackages =
        arrayListOf("com.cereal.sdk", "kotlinx.coroutines")

    /**
     * The jar's entry names, so a name it lacks (every JDK class a script uses) doesn't reopen the jar. Null when they
     * can't be listed; each read then finds out by itself. The jar isn't kept open: Windows couldn't delete it then.
     */
    private val entryNames: Set<String>? by lazy {
        try {
            JarFile(file).use { jar -> jar.entries().asSequence().mapTo(HashSet()) { it.name } }
        } catch (_: IOException) {
            null
        }
    }

    private fun readEntry(name: String): ByteArray? = if (entryNames?.contains(name) == false) null else encryption.readJarEntry(file, name, encryptionKey)

    override fun loadClass(
        name: String,
        resolve: Boolean,
    ): Class<*> {
        synchronized(getClassLoadingLock(name)) {
            // First, check if the class has already been loaded
            var clazz = findLoadedClass(name)

            if (clazz == null) {
                clazz =
                    if (parentClassloaderPackages.any { name.startsWith(it) }) {
                        // Prevent conflicts by loading specific packages from parent first.
                        super.loadClass(name, resolve)
                    } else {
                        try {
                            findClass(name)
                        } catch (e: ClassNotFoundException) {
                            // If the class is not found, delegate to the parent if not in the cereal package.
                            // This is needed to prevent a script sideloading cereal classes.
                            if (!name.startsWith("com.cereal")) {
                                super.loadClass(name, resolve)
                            } else {
                                throw e
                            }
                        }
                    }
            }
            // Resolve the class if necessary
            if (resolve) {
                resolveClass(clazz)
            }

            return clazz
        }
    }

    // The script's own files (Class.getResourceAsStream), read like its classes so encrypted jars work too.
    // getResource stays parent-only: a jar: URL would hand the script the encrypted bytes.
    override fun getResourceAsStream(name: String): InputStream? = readEntry(name)?.inputStream() ?: super.getResourceAsStream(name)

    @Throws(ClassNotFoundException::class)
    override fun findClass(name: String): Class<*> {
        val classBytes = readEntry(name.replace('.', '/') + ".class") ?: throw ClassNotFoundException(name)
        return defineClass(name, classBytes, 0, classBytes.size)
    }
}
