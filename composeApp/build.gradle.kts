import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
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
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.uiTestJUnit4)
                implementation(compose.desktop.currentOs)
                implementation(libs.okio.fakefilesystem)
            }
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
        }
        commonMain {
            kotlin.srcDir(tasks.named("generateAppVersion"))
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.androidx.lifecycle.viewmodel.navigation3)
            implementation(libs.androidx.navigation3.ui)
            implementation(libs.androidx.navigation3.runtime)

            // composeApp is the only module that sees everything: it wires Koin and owns the nav graph.
            implementation(projects.core.common)
            implementation(projects.core.sim)
            implementation(projects.core.data)
            implementation(projects.core.saves)
            implementation(projects.core.designsystem)
            implementation(projects.core.render)
            implementation(projects.core.ui)
            implementation(projects.feature.setup)
            implementation(projects.feature.world)
            implementation(projects.feature.settings)
            implementation(projects.feature.play)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(projects.core.testing)
        }
    }
}

// The maps (CTL-505): docs/design/maps/*.tmj are copied into the app's resources at build time as files/maps/, next
// to src/commonMain/composeResources (the fetched atlas). Edit the maps in Tiled under docs/, never the copies.
val appResources = tasks.register<Sync>("syncAppResources") {
    group = "assets"
    description = "Copies composeResources and the Tiled maps into one resources folder for Compose Resources"
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(rootProject.layout.projectDirectory.dir("docs/design/maps")) {
        include("*.tmj")
        into("files/maps")
    }
    into(layout.buildDirectory.dir("generated/appResources"))
}

compose.resources {
    packageOfResClass = "com.creativegrpcx.cutetownlife.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = appResources.map { layout.projectDirectory.dir(it.destinationDir.absolutePath) },
    )
}

// The sprite atlas (CTL-401): `fetchAtlas` copies the version pinned in gradle/atlas.properties from CTL_ATLAS_DIR
// (a local copy of Drive `Assets/Atlas/`) into composeResources/files/atlas/ (git-ignored), checking every SHA-256
// with tools:atlas. Without CTL_ATLAS_DIR it skips with a warning and the app draws placeholders.
val atlasTool by configurations.creating {
    isCanBeConsumed = false
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME)) }
}

dependencies {
    atlasTool(projects.tools.atlas)
}

val atlasPin = Properties().apply { rootProject.file("gradle/atlas.properties").inputStream().use(::load) }
val atlasDir: String? = providers.gradleProperty("CTL_ATLAS_DIR")
    .orElse(providers.environmentVariable("CTL_ATLAS_DIR"))
    .orNull

tasks.register<JavaExec>("fetchAtlas") {
    group = "assets"
    description = "Copies and verifies the pinned sprite atlas from CTL_ATLAS_DIR into the app's resources"
    classpath = atlasTool
    mainClass = "com.creativegrpcx.cutetownlife.tools.atlas.MainKt"
    val into = layout.projectDirectory.dir("src/commonMain/composeResources/files/atlas").asFile.path
    args(
        "fetch",
        "--from",
        atlasDir.orEmpty(),
        "--version",
        atlasPin.getProperty("atlas.version"),
        "--into",
        into,
        "--manifest-sha256",
        atlasPin.getProperty("atlas.manifestSha256").orEmpty(),
    )
    // A local copy, so the check doesn't capture the build script (configuration cache).
    val atlasDirSet = !atlasDir.isNullOrBlank()
    onlyIf("CTL_ATLAS_DIR is set") { task ->
        if (!atlasDirSet) {
            task.logger.warn("fetchAtlas: CTL_ATLAS_DIR is not set; skipped, the app draws placeholder sprites")
        }
        atlasDirSet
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
