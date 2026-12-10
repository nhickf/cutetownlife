// feature:setup — the way into a game: the title screen, the save slots (D-201) and character creation (CTL-607,
// D-106). It reaches the saves only through core:data (the feature convention plugin's rule); the creator's options
// and the look preview come from the app's atlas (SetupResources, provided by composeApp).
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

// Screenshot tests write their PNGs here; the PR commits them.
tasks.withType<Test>().configureEach {
    systemProperty("screenshotsOut", rootProject.layout.projectDirectory.dir("docs/screenshots").asFile.absolutePath)
}
