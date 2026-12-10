// core:ui — shared composables and labels for every feature: the ones that take core:model types (the date, money,
// play time), and the skills' wording (CTL-811), read from core:sim's Tunables and catalog in one place.
plugins {
    alias(libs.plugins.cutetown.kmp.compose)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            implementation(projects.core.designsystem)
            implementation(projects.core.sim)
        }
    }
}
