// core:ai — the brains: one per role, proposing actions for a player id that the caller applies with reduce.
// The balance bots (tools/sim-bots) and the game's AI neighbors run the same brains. Deterministic: only
// SeededRandom, like core:sim. It may depend on core:sim, core:model and core:common only (checked below).
plugins {
    alias(libs.plugins.cutetown.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sim)
            implementation(projects.core.model)
            implementation(projects.core.common)
        }
    }
}

// The module rule (CLAUDE.md): a project dependency on anything but these three fails the build.
afterEvaluate {
    val allowed = setOf(":core:sim", ":core:model", ":core:common")
    val forbidden = configurations
        .flatMap { it.dependencies.withType<ProjectDependency>().map { dependency -> dependency.path } }
        .distinct()
        .filter { it != path && it !in allowed }
    if (forbidden.isNotEmpty()) {
        throw GradleException("$path may depend only on $allowed, not on $forbidden.")
    }
}
