import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.neerminder.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 34
    }

    jvm()

    iosArm64()
    iosSimulatorArm64()

    watchosArm64()
    watchosSimulatorArm64()
    watchosDeviceArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }

    @OptIn(ExperimentalSwiftExportDsl::class)
    export {
        swift {
            moduleName.set("NeerMinderShared")
            rootPackage.set("com.neerminder.shared")
            xcodeIntegration()
            swiftPackageIntegration {
                outputDirectory.set(rootProject.layout.projectDirectory.dir("apple/Packages/NeerMinderShared"))
            }
        }
    }
}
