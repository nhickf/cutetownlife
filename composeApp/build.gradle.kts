import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.release.kit)
}

// Release convention (build-logic/release-kit): one version source, `app-version` in gradle/libs.versions.toml
// -> versionName, versionCode (major * 10000 + minor * 100 + patch), AppVersion and the desktop packageVersion.
// Release signing from CTL_KEYSTORE_FILE, CTL_KEYSTORE_PASSWORD, CTL_KEY_ALIAS and CTL_KEY_PASSWORD
// (Gradle properties or env); without them the release build is unsigned.
releaseKit {
    secretsPrefix = "CTL"
    appVersionPackage = "com.creativegrpcx.cutetownlife"
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        commonMain {
            kotlin.srcDir(tasks.named("generateAppVersion"))
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)

            // composeApp is the only module that sees everything: it wires Koin and owns the nav graph.
            implementation(projects.core.common)
            implementation(projects.core.sim)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

android {
    namespace = "com.creativegrpcx.cutetownlife"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.creativegrpcx.cutetownlife"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // versionCode, versionName and the release signing config come from releaseKit (above).
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-release-kit.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "com.creativegrpcx.cutetownlife.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Cute Town Life"
            // jpackage needs MAJOR >= 1 for macOS/Windows installers; pre-1.0 builds package as 1.0.0.
            packageVersion = releaseKit.numericVersion.takeUnless { it.startsWith("0.") } ?: "1.0.0"
            description = "Cute Town Life: a cozy town life sim"
            vendor = "creativegrpcx"
        }
    }
}
