package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** The album's composables render (CTL-954) and the Mark draws on a copy; the screenshots ticket frames them. */
class AlbumRenderTest {
    private val photos = (1..7).map {
        Photo("photo-$it", it, Clock.at(9, it), "village-v1", "Plaza", people = listOf("pilar"))
    }
    private val game: GameState = GameState.newSolo(seed = 1, role = Role.FARMER).let { state ->
        val human = state.players.first { it.human }.copy(album = photos, photosTaken = photos.size, cash = 50_000)
        state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }
    private val player get() = game.players.first { it.human }

    private fun picture(): ByteArray {
        val bitmap = ImageBitmap(96, 72)
        val canvas = Canvas(bitmap)
        canvas.drawRect(0f, 0f, 96f, 72f, Paint().apply { color = Color(0xFF7BBF5A) })
        return encodePng(bitmap)!!
    }

    private fun render(ui: AlbumUi, portrait: Boolean = true, canShare: Boolean = true): ByteArray {
        val (w, h) = if (portrait) 412 to 915 else 915 to 412
        return ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme(mode = ThemeMode.Light) { AlbumSheetView(ui, onAction = {}, canShare = canShare) }
            }
        }.use { scene ->
            for (i in 0 until 3) scene.render(i * 16_000_000L)
            scene.render(3 * 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
    }

    private fun files() = AlbumFiles(photos.associate { it.id to picture() })

    @Test
    fun theGridOpenPhotoAndFrameChoicesRender() {
        val grid = albumOf(game, player, mark = true, files = files())
        assertEquals(1, grid.groups.size)
        assertTrue(render(grid).isNotEmpty())
        assertTrue(render(grid, portrait = false).isNotEmpty())
        val open = grid.copy(openId = "photo-3").resolved(game, player)
        assertNotNull(open.open)
        assertTrue(render(open).isNotEmpty())
        assertTrue(render(open, canShare = false).isNotEmpty())
        assertTrue(render(open.copy(framing = true).resolved(game, player)).isNotEmpty())
        assertTrue(render(grid.copy(deleting = "photo-2")).isNotEmpty())
        assertTrue(render(albumOf(game, player, mark = true)).isNotEmpty(), "files not read yet")
        assertTrue(render(open.copy(files = AlbumFiles(mapOf("photo-3" to null)))).isNotEmpty(), "a missing file")
    }

    @Test
    fun theMarkDrawsOnACopyOnly() {
        val original = picture()
        val bytes = original.copyOf()
        var marked: ByteArray? = null
        ImageComposeScene(width = 100, height = 100, density = Density(1f)) {
            CuteTownTheme(mode = ThemeMode.Light) {
                val measurer = rememberTextMeasurer()
                val style = CuteTown.type.text
                marked = markedPng(bytes, measurer, style)
            }
        }.use { it.render(0L) }

        val out = assertNotNull(marked)
        assertContentEquals(original, bytes, "the album's own bytes are untouched")
        val before = assertNotNull(decodePng(original))
        val after = assertNotNull(decodePng(out))
        assertEquals(before.width, after.width)
        assertEquals(before.height, after.height)
        assertTrue(!out.contentEquals(original), "the mark changed some pixels")
    }
}
