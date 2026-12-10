package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.LookRow
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Elders
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.NEW_LOOK_LINE
import com.creativegrpcx.cutetownlife.core.ui.PARENTS_RETIRED
import com.creativegrpcx.cutetownlife.core.ui.RETIRE_INTRO
import com.creativegrpcx.cutetownlife.core.ui.newGenerationHeadline
import com.creativegrpcx.cutetownlife.core.ui.newLookTitle
import com.creativegrpcx.cutetownlife.core.ui.startFamilyCard
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the next generation (CTL-974) to docs/screenshots/CTL-974, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the Family card's Retire buttons, the retire card, the look sheet, the new generation card
 * and the People app's Family group after retiring. Placeholder art only.
 */
class NextGenerationScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-974").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v29.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v29.json").readText()))
    }

    private val luz = Child("child-1", "Luz", Pronoun.SHE, GameDate(38), true, 2)
    private val paco = Child("child-2", "Paco", Pronoun.HE, GameDate(60), true, 1)

    private fun world(day: Int, children: List<Child>, retired: Boolean): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = GameDate(day), weather = Weather.CLEAR, storms = emptyList())
        val human = state.players.first { it.human }.let { me ->
            me.copy(
                clock = Clock.at(8, 0),
                cash = 12_480,
                strayAnswered = true,
                family = Family(children, me.family.expecting),
                pet = Pet(PetKind.CAT, "Mochi", caredOn = day, lastCaredOn = day),
            ).let {
                if (retired) {
                    it.copy(name = "Luz", generation = 2, elders = Elders("Mara", "ivy", GameDate(day - 1)))
                } else {
                    it
                }
            }
        }
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun render(mode: ThemeMode, portrait: Boolean, name: String, content: @Composable () -> Unit) {
        val (w, h) = if (portrait) 412 to 915 else 915 to 412
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme(mode = mode) { content() }
            }
        }.use {
            it.render(0L)
            it.render(600_000_000L)
            it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val modeName = if (mode == ThemeMode.Light) "light" else "dusk"
        val file = File(out, "$name-$modeName-${if (portrait) "portrait" else "landscape"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) render(mode, portrait, name) { content(portrait) }
        }
    }

    private fun card(name: String, content: @Composable () -> Unit) = eachMode(name) {
        Box(
            Modifier.fillMaxSize().background(Primitives.Leaf500).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
    }

    @Test
    fun theFamilyCardWithRetire() {
        val base = startFamilyCard("Ivy", GameState.newSolo(seed = 1, role = Role.FARMER).tunables.family, 500)
        val ui = StartFamilyUi(
            title = base.title,
            lines = base.lines,
            notNow = base.notNow,
            haveBaby = base.haveBaby,
            adopt = base.adopt,
            babyBlocked = null,
            adoptBlocked = null,
            canStart = true,
            retireIntro = RETIRE_INTRO,
            retire = listOf(
                RetireOptionUi("child-1", "Retire as Luz", null),
                RetireOptionUi("child-2", "Retire as Paco", "Finish your term first"),
            ),
        )
        card("family-retire") { StartFamilyCardPanel(ui, {}) }
    }

    @Test
    fun theRetireCard() {
        val (state, player) = world(150, listOf(luz, paco), retired = false)
        val ui = assertNotNull(state.retireCardUi(player, "child-1"))
        card("retire-card") { RetireCardPanel(ui, atlas, {}) }
    }

    @Test
    fun theLookSheet() {
        val rows = listOf(
            LookRow("skin", "Skin", "Round", 0, 3, "Peach", 1, 6),
            LookRow("eyes", "Eyes", "Soft", 1, 4, "Brown", 0, 5),
            LookRow("hair", "Hair", "Wavy", 0, 8, "Black", 2, 7),
            LookRow("top", "Top", "Tee", 2, 6, "Blue", 3, 8),
            LookRow("bottom", "Bottom", "Pants", 1, 4, "Green", 0, 6),
            LookRow("shoes", "Shoes", "Boots", 0, 3, "Brown", 1, 4),
        )
        val ui = LookSheetUi(
            newLookTitle("Luz"),
            NEW_LOOK_LINE,
            rows,
            listOf("body/1", "eyes/1", "hair/wavy-0", "clothes/pants-1"),
        )
        card("look-sheet") { LookSheetPanel(ui, atlas, {}) }
    }

    @Test
    fun theNewGenerationCard() {
        val ui = NewGenerationUi(
            newGenerationHeadline(2, "Luz"),
            PARENTS_RETIRED,
            listOf("body/1", "eyes/1", "hair/wavy-0", "clothes/pants-1"),
        )
        card("new-generation") { NewGenerationCardPanel(ui, atlas, {}) }
    }

    @Test
    fun peopleAfterRetiring() {
        val (state, player) = world(152, listOf(paco), retired = true)
        val people = state.phonePeople(player, PeopleTab.All, null)
        assertTrue(people.family.any { it.kind == FamilyKind.Elders })
        assertEquals(1, people.family.count { it.kind == FamilyKind.Child })
        eachMode("people-after-retiring") { portrait ->
            Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                PhoneSheetView(
                    PhoneSheet.PeopleApp(people),
                    atlas,
                    if (portrait) SheetLayout.Bottom else SheetLayout.Side,
                ) {}
            }
        }
    }
}
