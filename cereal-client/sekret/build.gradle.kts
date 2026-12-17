plugins {
    kotlin("multiplatform")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    jvm()
    linuxX64 {
        binaries {
            sharedLib()
        }
    }
    linuxArm64 {
        binaries {
            sharedLib()
        }
    }
    macosX64 {
        binaries {
            sharedLib()
        }
    }
    macosArm64 {
        binaries {
            sharedLib()
        }
    }
    mingwX64 {
        binaries {
            sharedLib()
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api(libs.sekret)
        }

        create("jniNativeMain") {
            nativeMain.orNull?.let { dependsOn(it) } ?: dependsOn(commonMain.get())
            // androidNativeMain.orNull?.dependsOn(this)
            linuxMain.orNull?.dependsOn(this)
            mingwMain.orNull?.dependsOn(this)
            macosMain.orNull?.dependsOn(this)
        }

        create("jniMain") {
            dependsOn(commonMain.get())
            // androidMain.orNull?.dependsOn(this)
            jvmMain.orNull?.dependsOn(this)
        }
    }
}
