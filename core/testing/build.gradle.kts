// core:testing — fakes of core:data's repositories and test worlds, for the features' ViewModel tests.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.data)
            // The neighbors' real day for tests that ask for it (CTL-877).
            implementation(projects.core.ai)
        }
    }
}
