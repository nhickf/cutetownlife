import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Feature module: Compose UI + ViewModel + Koin, wired to the modules a feature may use.
 * Navigation keys are `@Serializable` Navigation 3 `NavKey`s so composeApp can save the back stacks.
 *
 * Dependency rules (enforced at configuration time):
 * - a feature never depends on a source module (netplay, saves, database, datastore)
 * - a feature never depends on another feature
 */
class KmpFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("cutetown.kmp.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.getByName("commonMain").dependencies {
                implementation(project(":core:model"))
                implementation(project(":core:common"))
                // core:domain arrives with the first use case two features share; until then there is none.
                if (findProject(":core:domain") != null) implementation(project(":core:domain"))
                implementation(project(":core:data"))
                implementation(project(":core:designsystem"))
                implementation(project(":core:ui"))

                implementation(libs.lib("koin-compose"))
                implementation(libs.lib("koin-compose-viewmodel"))
                implementation(libs.lib("androidx-lifecycle-viewmodel"))
                implementation(libs.lib("androidx-navigation3-runtime"))
                implementation(libs.lib("kotlinx-serialization-core"))
            }
            sourceSets.getByName("commonTest").dependencies {
                implementation(project(":core:testing"))
                implementation(libs.lib("kotlinx-coroutines-test"))
                implementation(libs.lib("turbine"))
            }
        }

        afterEvaluate { enforceFeatureDependencyRules() }
    }

    private fun Project.enforceFeatureDependencyRules() {
        val forbiddenSources = setOf(
            ":core:netplay",
            ":core:saves",
            ":core:database",
            ":core:datastore",
        )
        val violations = configurations
            .flatMap { configuration ->
                configuration.dependencies.withType<ProjectDependency>().map { it.path }
            }
            .distinct()
            .filter { depPath ->
                depPath in forbiddenSources || (depPath.startsWith(":feature:") && depPath != path)
            }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "$path breaks the module rules: features may not depend on $violations. " +
                    "Go through core:data / core:domain instead.",
            )
        }
    }
}
