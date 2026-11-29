// core:ui — shared composables and labels that take core:model types (the date, money, play time), for every feature.
plugins {
    alias(libs.plugins.cutetown.kmp.compose)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
        }
    }
}
