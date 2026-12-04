// feature:world — the village on screen (CTL-506): walking, the HUD, doors and sleeping to end the day. It reaches
// the game only through core:data; the maps come from the app's resources (WorldResources, provided by composeApp).
plugins {
    alias(libs.plugins.cutetown.kmp.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.render)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// Screenshot tests (CTL-804) write their PNGs here; the PR commits them.
tasks.withType<Test>().configureEach {
    systemProperty("screenshotsOut", rootProject.layout.projectDirectory.dir("docs/screenshots").asFile.absolutePath)
}
