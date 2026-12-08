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
                // Input tests on the real screen (CTL-869: the joystick after a night).
                implementation(compose.desktop.uiTestJUnit4)
                // The atlas lists in docs/design/atlas (CTL-873: every sprite the world asks for is listed).
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

// Screenshot tests (CTL-804) write their PNGs here; the PR commits them.
tasks.withType<Test>().configureEach {
    systemProperty("screenshotsOut", rootProject.layout.projectDirectory.dir("docs/screenshots").asFile.absolutePath)
    // CTL-911: `-PwriteNeeds=true` makes MapNeedsTest rewrite docs/design/maps/needs.json and NEEDS.md.
    val writeNeeds = providers.gradleProperty("writeNeeds").orElse("false")
    inputs.property("writeNeeds", writeNeeds)
    systemProperty("writeNeeds", writeNeeds.get())
    // Tests read the maps and the atlas lists (InteriorPathsTest, CTL-873's SpriteNamesTest): rerun when they change.
    val docs = rootProject.layout.projectDirectory.dir("docs/design")
    inputs.dir(docs.dir("maps")).withPropertyName("designMaps").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(docs.dir("atlas").asFileTree.matching { include("*.json") })
        .withPropertyName("atlasLists").withPathSensitivity(PathSensitivity.RELATIVE)
}
