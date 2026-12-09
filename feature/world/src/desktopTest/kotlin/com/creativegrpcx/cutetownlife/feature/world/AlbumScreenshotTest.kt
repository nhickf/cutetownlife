package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the photo album (CTL-954) to docs/screenshots/CTL-954, Light and Dusk, portrait (412 x 915) and landscape
 * (915 x 412): the grid, a photo open and the Frame it choices, over photo mode. Placeholder art only: the pictures
 * are coloured boxes drawn here.
 */
class AlbumScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-954").apply { mkdirs() }

    private val photos = listOf(
        Photo("photo-1", 5, Clock.at(9, 10), "village-v1", "Your farm", people = emptyList()),
        Photo("photo-2", 12, Clock.at(12, 40), "village-v1", "Plaza", people = listOf("pilar")),
        Photo("photo-3", 20, Clock.at(15, 5), "village-v1", "Plaza", people = listOf("pilar", "rudy")),
        Photo("photo-4", 27, Clock.at(17, 30), "village-v1", "Your farm", people = emptyList()),
        Photo("photo-5", 31, Clock.at(8, 15), "village-v1", "Plaza", people = listOf("mel")),
        Photo("photo-6", 38, Clock.at(13, 0), "village-v1", "Your farm", people = listOf("carmen")),
        Photo("photo-7", 44, Clock.at(16, 20), "village-v1", "Plaza", people = listOf("teddy", "pilar")),
    )
    private val game: GameState = GameState.newSolo(seed = 1, role = Role.FARMER).let { state ->
        val human = state.players.first { it.human }.copy(
            clock = Clock.at(18, 0),
            album = photos,
            photosTaken = photos.size,
            cash = 50_000,
        )
        state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }
    private val player get() = game.players.first { it.human }

    private fun picture(n: Int): ByteArray {
        val bitmap = ImageBitmap(96, 72)
        val canvas = Canvas(bitmap)
        fun box(color: Color, l: Float, t: Float, r: Float, b: Float) =
            canvas.drawRect(l, t, r, b, Paint().apply { this.color = color })
        val skies = listOf(0xFF9BD3F0, 0xFFF0C890, 0xFFB8C8F0)
        val grounds = listOf(0xFF7BBF5A, 0xFF6AAE6A, 0xFFC8B070)
        box(Color(skies[n % 3]), 0f, 0f, 96f, 40f)
        box(Color(grounds[n % 3]), 0f, 40f, 96f, 72f)
        box(Color(0xFFE0A070), (10 + n * 9f) % 70, 26f, (10 + n * 9f) % 70 + 16, 56f)
        return encodePng(bitmap)!!
    }

    private fun shot(name: String, album: AlbumUi) {
        val map = RealMaps.map("village-v1")
        val state = WorldUiState(
            loading = false,
            hud = HudUi(
                time = "18:00",
                afterMidnight = false,
                date = "Dry 16 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = 76,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, map.spawns.getValue("player-start"), serial = 1),
            photo = photoModeFor(game, player).copy(album = album),
        )
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { WorldScreen(state, onAction = {}) }
                    }
                }.use { scene ->
                    for (i in 0 until 5) scene.render(i * 16_000_000L)
                    scene.render(5 * 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    private fun files(): AlbumFiles = AlbumFiles(
        photos.mapIndexed { i, p -> p.id to (if (p.id == "photo-6") null else picture(i)) }.toMap(),
    )

    private fun grid() = albumOf(game, player, mark = true, files = files())

    @Test
    fun album() = shot("album", grid())

    @Test
    fun photo() = shot("photo", grid().copy(openId = "photo-3").resolved(game, player))

    @Test
    fun frameIt() = shot("frameit", grid().copy(openId = "photo-3", framing = true).resolved(game, player))

    @Test
    fun missing() = shot("missing", grid().copy(openId = "photo-6").resolved(game, player))
}
