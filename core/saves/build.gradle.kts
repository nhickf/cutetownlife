// core:saves — save files: three slots on the device's own storage (okio), each a versioned world (core:sim's
// SaveCodec) and a small card for the saves screen. A source module: features never see it (the feature convention
// plugin's rule); composeApp wires it into core:data.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sim)
            api(libs.okio)
        }
        commonTest.dependencies {
            implementation(projects.core.ai)
            implementation(libs.okio.fakefilesystem)
        }
    }
}

// The module rule (CLAUDE.md): source modules never depend on each other. Only the engine is allowed; core:ai
// plays the test worlds.
afterEvaluate {
    val allowed = setOf(":core:sim", ":core:model", ":core:common")
    val forbidden = configurations
        .flatMap { configuration ->
            configuration.dependencies.withType<ProjectDependency>()
                .map { it.path }
                .filterNot { configuration.name.contains("Test") && it == ":core:ai" }
        }
        .distinct()
        .filter { it != path && it !in allowed }
    if (forbidden.isNotEmpty()) {
        throw GradleException("$path may depend only on $allowed, not on $forbidden.")
    }
}

// CTL-1037: `-PwriteLateGame=true` makes LateGameSaveTest write saves/late-game-v<N>.json into the test resources.
tasks.withType<Test>().configureEach {
    val writeLateGame = providers.gradleProperty("writeLateGame").orElse("false")
    inputs.property("writeLateGame", writeLateGame)
    systemProperty("writeLateGame", writeLateGame.get())
    systemProperty("lateGameDir", layout.projectDirectory.dir("src/desktopTest/resources/saves").asFile.absolutePath)
}
