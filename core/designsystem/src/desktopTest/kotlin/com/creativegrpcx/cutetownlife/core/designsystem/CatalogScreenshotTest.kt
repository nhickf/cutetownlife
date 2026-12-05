package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.catalog.Catalog
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** Renders the catalog in every mode (Light, Dusk, High contrast) to PNGs in build/catalog, the screenshots the PR shows. */
class CatalogScreenshotTest {
    @Test
    fun rendersTheCatalogInEveryMode() {
        val out = File(System.getProperty("catalogOut") ?: "build/catalog").apply { mkdirs() }
        ThemeMode.entries.forEach { mode ->
            val png = ImageComposeScene(width = 1100, height = 2300, density = Density(1f)) {
                Catalog(mode, PixelScale.Phone)
            }.use { scene -> scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "catalog-${mode.name.lowercase()}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }
}
