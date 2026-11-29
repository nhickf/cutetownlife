// core:render — the world on screen: the sprite atlas (CTL-401), Tiled maps (.tmj), the collision grid, the camera,
// depth order and the Canvas renderer that draws a map at the design system's pixel scale.
// Reads no resources itself: the app passes a reader for its files (the atlas from fetchAtlas, the copied maps).
plugins {
    alias(libs.plugins.cutetown.kmp.compose)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(compose.components.resources)
            implementation(libs.kotlinx.serialization.json)
            implementation(projects.core.designsystem)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.uiTestJUnit4)
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

// The loader tests read the real maps (docs/design/maps) and, when fetched, the real atlas.
tasks.withType<Test>().configureEach {
    val maps = rootProject.layout.projectDirectory.dir("docs/design/maps")
    inputs.dir(maps)
    systemProperty("mapsDir", maps.asFile.absolutePath)
    systemProperty(
        "atlasDir",
        rootProject.layout.projectDirectory.dir(
            "composeApp/src/commonMain/composeResources/files/atlas",
        ).asFile.absolutePath,
    )
    systemProperty("screenshotOut", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
}
