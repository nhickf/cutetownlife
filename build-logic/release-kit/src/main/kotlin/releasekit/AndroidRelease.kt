package releasekit

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.Project

/** Loaded only once com.android.application is applied, so desktop-only modules never need AGP. */
internal object AndroidRelease {
    private val SIGNING_KEYS = listOf("KEYSTORE_FILE", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")

    fun configure(project: Project, extension: ReleaseKitExtension) {
        val components = project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
        components.finalizeDsl { android ->
            android.defaultConfig.versionCode = extension.versionCode
            android.defaultConfig.versionName = extension.versionName

            val signing = readSigning(project, extension) ?: return@finalizeDsl
            val config = android.signingConfigs.maybeCreate("release")
            config.storeFile = signing.storeFile
            config.storePassword = signing.storePassword
            config.keyAlias = signing.keyAlias
            config.keyPassword = signing.keyPassword
            android.buildTypes.getByName("release").signingConfig = config
        }
    }

    private class Signing(val storeFile: File, val storePassword: String, val keyAlias: String, val keyPassword: String)

    /**
     * All four values, or none (the release build stays unsigned). Never logs a value, only variable names.
     * `-Preleasekit.requireSigning=true` (or RELEASEKIT_REQUIRE_SIGNING=true) turns "none" into an error: CI uses it.
     */
    private fun readSigning(project: Project, extension: ReleaseKitExtension): Signing? {
        val prefix = extension.secretsPrefix.orNull?.takeIf(String::isNotBlank)
            ?: throw GradleException("release-kit: set releaseKit { secretsPrefix = \"APP\" } in ${project.path}.")
        val names = SIGNING_KEYS.map { "${prefix}_$it" }
        val values = names.associateWith { project.secretValue(it) }
        val missing = names.filter { values[it] == null }
        val required = project.secretValue("releasekit.requireSigning") == "true" ||
            project.secretValue("RELEASEKIT_REQUIRE_SIGNING") == "true"

        when {
            missing.size == names.size && !required -> {
                project.logger.info("release-kit: ${prefix}_* signing values not set; the release build is unsigned.")
                return null
            }

            missing.isNotEmpty() -> throw GradleException(
                "release-kit: release signing needs ${missing.joinToString()} " +
                    "(Gradle properties in ~/.gradle/gradle.properties, or environment variables).",
            )
        }

        val path = values.getValue(names[0])!!
        val storeFile = if (path.startsWith("~/")) {
            File(System.getProperty("user.home"), path.removePrefix("~/"))
        } else {
            project.rootProject.file(path)
        }
        if (!storeFile.isFile) {
            throw GradleException("release-kit: ${names[0]} doesn't point to an existing keystore file.")
        }
        return Signing(storeFile, values.getValue(names[1])!!, values.getValue(names[2])!!, values.getValue(names[3])!!)
    }

    private fun Project.secretValue(name: String): String? =
        providers.gradleProperty(name).orNull?.takeIf(String::isNotBlank)
            ?: providers.environmentVariable(name).orNull?.takeIf(String::isNotBlank)
}
