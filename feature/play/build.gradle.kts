// feature:play — playing together (CTL-986, D-1001): Play together (host or join) and the host setup; the hosting
// screen (CTL-987) and joining (CTL-988) follow. It reaches hosting only through core:data's ServerGames, never
// core:netplay (the feature convention plugin's rule).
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
