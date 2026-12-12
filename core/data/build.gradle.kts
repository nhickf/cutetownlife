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
            // CTL-985: the game client and the loopback host; features see only core:data's own types.
            implementation(projects.core.netplay)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.okio.fakefilesystem)
        }
        // CTL-1035: the played year drives the human with core:testing's BrainPlayer (core:testing's main depends on
        // core:data's main only, so this is no cycle).
        getByName("desktopTest").dependencies {
            implementation(projects.core.testing)
        }
    }
}
