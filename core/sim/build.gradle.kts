// core:sim — the game engine. Pure Kotlin: depends only on core:model and core:common, no platform code,
// so the phone, the game server and tools/sim-bots all run exactly the same rules.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            implementation(projects.core.common)
        }
    }
}
