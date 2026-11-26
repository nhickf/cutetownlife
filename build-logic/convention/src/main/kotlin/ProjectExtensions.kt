import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

internal const val BASE_PACKAGE = "com.creativegrpcx.cutetownlife"

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.version(alias: String): String = findVersion(alias).get().requiredVersion

/** ":core:model" -> "com.creativegrpcx.cutetownlife.core.model" */
internal fun Project.derivedNamespace(): String = BASE_PACKAGE + path.replace(':', '.').replace("-", "")

/** Android, iOS and desktop (JVM: Windows, macOS, Linux) targets shared by every multiplatform module. */
internal fun Project.configureKotlinMultiplatform() {
    extensions.configure<KotlinMultiplatformExtension> {
        androidTarget {
            compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        }
        iosArm64()
        iosSimulatorArm64()
        jvm("desktop") {
            compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        }

        compilerOptions {
            freeCompilerArgs.add("-Xexpect-actual-classes")
        }

        sourceSets.getByName("commonMain").dependencies {
            implementation(libs.lib("koin-core"))
            implementation(libs.lib("kotlinx-coroutines-core"))
        }
        sourceSets.getByName("commonTest").dependencies {
            implementation(libs.lib("kotlin-test"))
        }
    }
}

internal fun Project.configureAndroidCommon(extension: CommonExtension<*, *, *, *, *, *>) {
    extension.apply {
        compileSdk = libs.version("android-compileSdk").toInt()
        defaultConfig {
            minSdk = libs.version("android-minSdk").toInt()
        }
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
}
