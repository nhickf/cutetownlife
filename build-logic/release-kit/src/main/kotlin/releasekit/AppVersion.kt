package releasekit

import java.io.Serializable

/**
 * The app version from the single version source (`app-version` in gradle/libs.versions.toml).
 *
 * `name` is used as-is for Android versionName (it may carry a suffix: 1.2.0-rc1). `numeric` (1.2.0) is what
 * iOS MARKETING_VERSION and jpackage accept. `code` is computed: major * 10000 + minor * 100 + patch, so it
 * rises with every version (1.0.0 is 10000) and is used for Android versionCode and iOS CFBundleVersion.
 */
data class AppVersion(val name: String, val major: Int, val minor: Int, val patch: Int) : Serializable {
    val numeric: String get() = "$major.$minor.$patch"
    val code: Int get() = major * 10_000 + minor * 100 + patch

    companion object {
        private val PATTERN = Regex("""(\d+)\.(\d+)\.(\d+)([-+][0-9A-Za-z.\-+]*)?""")

        // Play's ceiling for versionCode is 2100000000.
        private const val MAX_MAJOR = 209_999

        fun parse(value: String): AppVersion {
            val match = PATTERN.matchEntire(value.trim())
                ?: throw IllegalArgumentException("app version '$value' must look like 1.2.3 (optionally 1.2.3-rc1)")
            val (major, minor, patch) = match.destructured.toList().take(3).map(String::toInt)
            require(minor < 100 && patch < 100) { "app version $value: minor and patch must stay below 100" }
            require(major <= MAX_MAJOR) { "app version $value: major must stay at or below $MAX_MAJOR" }
            return AppVersion(value.trim(), major, minor, patch)
        }
    }
}
