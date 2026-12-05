// feature:settings — the settings screen (CTL-815, D-207): Display and Saves (CTL-816); World (CTL-817) later.
// It reaches the device settings only through core:data.
plugins {
    alias(libs.plugins.cutetown.kmp.feature)
}

kotlin {
    sourceSets {
        // The system's document dialogs for Settings · Saves (CTL-816).
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// Screenshot tests write their PNGs here; the PR commits them.
tasks.withType<Test>().configureEach {
    systemProperty("screenshotsOut", rootProject.layout.projectDirectory.dir("docs/screenshots").asFile.absolutePath)
}
