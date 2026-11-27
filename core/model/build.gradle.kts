// core:model — the center of the architecture. Plain Kotlin data classes only.
// Must not depend on any other project module.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.core)
        }
    }
}
