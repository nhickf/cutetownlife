// Plugins are declared here (not applied) so build-logic and every module share one classpath.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.spotless)
}

// One Spotless config for the whole tree (modules, build-logic, Gradle scripts).
// `./gradlew spotlessApply` formats; `./gradlew spotlessCheck` fails CI on drift. Rules: .editorconfig.
val spotlessExcludes = listOf("**/build/**", "**/.gradle/**", "**/.kotlin/**")

// ktlint reads the rest of .editorconfig, but under Spotless it ignores the trailing-comma
// properties there, so they are repeated here (the IDE still takes them from .editorconfig).
val ktlintOverrides = mapOf(
    "ij_kotlin_allow_trailing_comma" to true,
    "ij_kotlin_allow_trailing_comma_on_call_site" to true,
)

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude(spotlessExcludes)
        ktlint(libs.versions.ktlint.get())
            .setEditorConfigPath(rootProject.file(".editorconfig"))
            .editorConfigOverride(ktlintOverrides)
    }
    kotlinGradle {
        target("**/*.kts")
        targetExclude(spotlessExcludes)
        ktlint(libs.versions.ktlint.get())
            .setEditorConfigPath(rootProject.file(".editorconfig"))
            .editorConfigOverride(ktlintOverrides)
    }
}
