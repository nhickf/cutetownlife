// core:data — the repositories the features use. Interfaces are public; their implementations are internal and wired
// by dataModule. It runs the game (core:sim's reduce, core:ai's neighbors) and keeps it in the save slots
// (core:saves), so features never see a source module.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sim)
            api(projects.core.model)
            implementation(projects.core.ai)
            implementation(projects.core.saves)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.okio.fakefilesystem)
        }
    }
}
