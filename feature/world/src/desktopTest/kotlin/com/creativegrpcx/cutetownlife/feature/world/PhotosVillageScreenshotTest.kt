package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.encodePng
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.FramedPhoto
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders photos in the village (CTL-955) to docs/screenshots/CTL-955, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the contest sheet's Photo contest tab, the photo contest's results card, the Village Daily's
 * reader photo, a framed photo on the house wall and the winning photo's card at the Hall. Placeholder art only: the
 * pictures are coloured boxes drawn here.
 */
class PhotosVillageScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-955").apply { mkdirs() }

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

    private fun shot(name: String, content: @Composable (SheetLayout) -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CuteTownTheme(mode = mode) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content(layout) }
                    }
                }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun contestPhotoTab() {
        val files = AlbumFiles(mapOf("photo-1" to picture(0), "photo-2" to picture(1)))
        val tab = PhotoContestTabUi(
            rule = listOf(
                "Enter a photo from today's festival.",
                "Festival, people, frame and filter all score.",
                "Entries close at 18:00",
            ),
            prizes = "Prizes ₱500 · ₱250 · ₱100",
            rows = listOf(
                PhotoContestRowUi("photo-2", "Plaza · 13:20 · 2 people · Bunting frame", selected = true),
                PhotoContestRowUi("photo-1", "Plaza · 12:10 · 1 person", selected = false),
            ),
            canEnter = true,
            files = files,
        )
        val sheet = ContestSheet(
            title = "Photo contest",
            subtitle = "Planting Festival · run by Mika",
            kind = ContestKind.JUDGED,
            rule = "Quality first",
            prizes = "Prizes ₱800 · ₱400 · ₱200",
            closes = "Entries close at 18:00",
            emptyLine = "Nothing in your bag to enter.",
            photo = tab,
            photoTab = true,
        )
        shot("contest-photo-tab") { ContestSheetView(sheet, run = null, onAction = {}) }
    }

    @Test
    fun photoResults() {
        val card = PhotoContestResultsCard(
            title = "Photo contest",
            festival = "Planting Festival",
            top = listOf(
                ResultRow(1, null, "Mika", 72, false),
                ResultRow(2, null, "Juan", 66, true),
                ResultRow(3, null, "Pilar", 51, false),
            ),
            headline = "Mika's photo won.",
            you = "Your photo placed 2nd · ₱250",
            reputation = "+2 reputation",
        )
        shot("photo-results") { PhotoContestResultsCardView(card, Atlas.Placeholder, {}) }
    }

    @Test
    fun dailyReaderPhoto() {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = GameDate(6))
        val daily = state.villageDaily().copy(
            readerPhoto = ReaderPhotoUi(
                photoId = "photo-2",
                credit = "Harvest at the farm, by you. ₱200 paid.",
                yours = true,
                png = picture(1),
                loaded = true,
            ),
        )
        shot("daily-reader-photo") { layout ->
            PhoneSheetView(PhoneSheet.Paper(daily), Atlas.Placeholder, layout) {}
        }
    }

    @Test
    fun frameOnWall() {
        val house = RealMaps.map("house-2")
        val furniture = Furnishings.starter(1).copy(
            framed = listOf(
                FramedPhoto("frame-1", FrameSize.LARGE, "photo-1", Placement(FurnitureKind.PHOTO_FRAME_LARGE, 1, 1)),
                FramedPhoto("frame-2", FrameSize.SMALL, "photo-2", Placement(FurnitureKind.PHOTO_FRAME_SMALL, 4, 1)),
            ),
        )
        val files = AlbumFiles().with("photo-1", picture(0)).with("photo-2", picture(2))
        val decorate = decorateUi(house, furniture, held = null)
        shot("frame-on-wall") { layout -> DecorateView(decorate, Atlas.Placeholder, {}, layout, files) }
    }

    @Test
    fun hallLook() {
        val ui = HallPhotoUi("Winning photo, Planting Festival · by Mika", photoId = null)
        shot("hall-look") { layout -> HallPhotoCardView(ui, AlbumFiles(), Atlas.Placeholder, {}, layout) }
    }
}
