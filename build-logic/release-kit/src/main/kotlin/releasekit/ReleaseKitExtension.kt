package releasekit

import javax.inject.Inject
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property

/**
 * ```
 * releaseKit {
 *     secretsPrefix = "SHIN"                       // reads SHIN_KEYSTORE_FILE, SHIN_KEY_ALIAS, ...
 *     appVersionPackage = "com.example.app"        // optional: generates AppVersion { NAME, CODE } for commonMain
 *     iosVersionXcconfig = rootProject.layout.projectDirectory.file("iosApp/Configuration/Version.xcconfig")
 * }
 * ```
 * versionName / versionCode / numericVersion are read-only and available as soon as the plugin is applied,
 * e.g. for `compose.desktop { nativeDistributions { packageVersion = releaseKit.numericVersion } }`.
 */
abstract class ReleaseKitExtension @Inject constructor(val version: AppVersion) {
    /** Prefix of the Android signing values (Gradle properties or environment variables). */
    abstract val secretsPrefix: Property<String>

    /** Generated xcconfig holding MARKETING_VERSION and CURRENT_PROJECT_VERSION for the iOS app. */
    abstract val iosVersionXcconfig: RegularFileProperty

    /** Package of the generated `internal object AppVersion`; nothing is generated when unset. */
    abstract val appVersionPackage: Property<String>

    val versionName: String get() = version.name
    val versionCode: Int get() = version.code
    val numericVersion: String get() = version.numeric
}
