package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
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
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSticker
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders photo mode (CTL-953) to docs/screenshots/CTL-953, Light and Dusk, portrait (412 x 915) and landscape
 * (915 x 412): the Pose tab (a wave), the Stickers tab (three stickers, one selected) and the shutter card. Placeholder
 * art only: the map's tiles are boxes and the card's picture is drawn here.
 */
class PhotoModeScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-953").apply { mkdirs() }

    private val game: GameState = GameState.newSolo(seed = 1, role = Role.FARMER).let { state ->
        val human = state.players.first { it.human }.copy(clock = Clock.at(12, 40), stamina = 100)
        state.copy(players = state.players.map { if (it.id == human.id) human else it })
    }
    private val player get() = game.players.first { it.human }

    private fun world(photo: PhotoModeUi): WorldUiState {
        val map = RealMaps.map("village-v1")
        val spawn = map.spawns.getValue("player-start")
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = "12:40",
                afterMidnight = false,
                date = "Dry 1 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = 76,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, spawn, serial = 1),
            photo = photo,
        )
    }

    private fun cardPng(): ByteArray {
        val bitmap = ImageBitmap(96, 72)
        val canvas = Canvas(bitmap)
        fun box(color: Color, l: Float, t: Float, r: Float, b: Float) =
            canvas.drawRect(l, t, r, b, Paint().apply { this.color = color })
        box(Color(0xFF9BD3F0), 0f, 0f, 96f, 40f)
        box(Color(0xFF7BBF5A), 0f, 40f, 96f, 72f)
        box(Color(0xFFE0A070), 40f, 26f, 56f, 56f)
        return encodePng(bitmap)!!
    }

    private fun shot(name: String, photo: PhotoModeUi) {
        val state = world(photo)
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { WorldScreen(state, onAction = {}) }
                    }
                }.use { scene ->
                    // Several frames: the camera learns the view size after the first layout.
                    for (i in 0 until 5) scene.render(i * 16_000_000L)
                    scene.render(5 * 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun pose() = shot("pose", photoModeFor(game, player).copy(tab = PhotoTab.POSE, pose = PhotoPose.WAVE))

    @Test
    fun stickers() = shot(
        "stickers",
        photoModeFor(game, player).copy(
            tab = PhotoTab.STICKERS,
            pose = PhotoPose.WAVE,
            stickers = listOf(
                PhotoStickerUi(PhotoSticker.HEART, 0.3f, 0.3f, 1.5f),
                PhotoStickerUi(PhotoSticker.STAR, 0.7f, 0.25f, 1f),
                PhotoStickerUi(PhotoSticker.RIBBON, 0.6f, 0.7f, 2f),
            ),
            selected = 2,
        ),
    )

    @Test
    fun card() = shot(
        "card",
        photoModeFor(game, player).copy(card = savedCard("photo-1", cardPng())),
    )
}
