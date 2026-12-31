package com.cereal.client.infrastructure.data.datasource.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * The app can't open its database on a platform sqlite-bundled has no native library for, and a dependency
 * update can drop one silently (2.7.0 dropped Intel macOS). CI runs on Linux only, so check every platform here.
 */
class BundledSqliteNativesTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "natives/osx_arm64/libsqliteJni.dylib",
            "natives/osx_x64/libsqliteJni.dylib",
            "natives/linux_x64/libsqliteJni.so",
            "natives/windows_x64/sqliteJni.dll",
        ],
    )
    fun `sqlite-bundled ships a native library for every platform we release`(resource: String) {
        assertNotNull(BundledSQLiteDriver::class.java.classLoader.getResource(resource), "Missing $resource")
    }
}
