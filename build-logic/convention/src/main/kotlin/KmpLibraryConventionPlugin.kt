import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Plain (non-UI) multiplatform library: Android + iOS targets, Koin and coroutines in commonMain.
 * Used by core:model, core:common, core:network, core:data, core:domain, etc.
 */
class KmpLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.library")

        configureKotlinMultiplatform()

        extensions.configure<LibraryExtension> {
            namespace = derivedNamespace()
            configureAndroidCommon(this)
        }
    }
}
