// core:netplay — what a game server and a client say to each other (CTL-981): the messages, their JSON codec, the
// join check, chat and the join link. Pure rules, no networking yet (the Ktor server and client come in sprint 24).
// A source module: features never depend on it (the feature convention plugin's rule), and core:sim never does.
plugins {
    alias(libs.plugins.cutetown.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sim)
            // CTL-982's host loop plays the AI neighbours each morning.
            api(projects.core.ai)
            implementation(projects.core.model)
            implementation(projects.core.common)
            api(libs.kotlinx.serialization.json)
        }
    }
}

// The module rule (CLAUDE.md): source modules never depend on each other; the engine, the brains and the model only.
afterEvaluate {
    val allowed = setOf(":core:sim", ":core:ai", ":core:model", ":core:common")
    val forbidden = configurations
        .flatMap { it.dependencies.withType<ProjectDependency>().map { dependency -> dependency.path } }
        .distinct()
        .filter { it != path && it !in allowed }
    if (forbidden.isNotEmpty()) {
        throw GradleException("$path may depend only on $allowed, not on $forbidden.")
    }
}
