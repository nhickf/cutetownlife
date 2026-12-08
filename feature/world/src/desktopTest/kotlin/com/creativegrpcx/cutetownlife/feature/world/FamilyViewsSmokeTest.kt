package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Draws the family screens (CTL-917) once to see that they lay out with the real art sheet and don't throw; the
 * screenshots of CTL-917 are the screenshots agent's.
 */
class FamilyViewsSmokeTest {
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val newest = checkNotNull(
            dir.listFiles { f -> Regex("our-art-v\\d+\\.png").matches(f.name) }
                ?.maxByOrNull { it.name.removePrefix("our-art-v").removeSuffix(".png").toInt() },
        )
        val image = Image.makeFromEncoded(newest.readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, newest.name.replace(".png", ".json")).readText())
        Atlas(image = image, sprites = sprites)
    }

    private val state: GameState = GameState.newSolo(seed = 1, role = Role.FARMER).let { solo ->
        val kids = listOf(
            Child("child-1", "Mara", Pronoun.SHE, GameDate(30), adopted = true, ageAtArrival = 1),
            Child("child-2", "Nico", Pronoun.HE, GameDate(40), adopted = false, ageAtArrival = 0),
        )
        solo.copy(
            date = GameDate(41),
            players = solo.players.map {
                if (!it.human) {
                    it
                } else {
                    it.copy(
                        spouse = Spouse("ivy", GameDate(20), RingTier.SIMPLE, movedIn = true),
                        family = Family(kids),
                    )
                }
            },
        )
    }

    private fun render(content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = 412, height = 700, density = Density(1f)) {
            CuteTownTheme(mode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.Center) {
                    content()
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        assertTrue(png.isNotEmpty())
    }

    @Test
    fun theStartFamilyCardDraws() {
        val player = state.players.first { it.human }
        val card = assertNotNull(state.startFamilyUi(player))
        render { StartFamilyCardPanel(card, {}, Modifier.padding(8.dp)) }
        render { StartFamilyCardPanel(card.copy(babyBlocked = "Needs a bigger house"), {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun theArrivalCardAndTheChildProfileDraw() {
        val player = state.players.first { it.human }
        val arrival = assertNotNull(
            player.arrivalFor(ArrivalView(), GameDate(40)) { false },
        )
        render { ArrivalCardPanel(arrival.copy(error = "Letters and spaces only."), atlas, {}) }
        val profile = assertNotNull(state.childProfile(player, "child-1"))
        render { ChildProfileView(profile, atlas) }
    }

    @Test
    fun theChildsTalkBoxAndTheFamilyGroupDraw() {
        val player = state.players.first { it.human }
        val talk = assertNotNull(state.talkUi(player, "child-1", counter = null, reaction = null))
        render { TalkBox(talk, atlas, {}, Modifier.padding(8.dp)) }
        val baby = assertNotNull(state.talkUi(player, "child-2", counter = null, reaction = null))
        render { TalkBox(baby, atlas, {}, Modifier.padding(8.dp)) }
        val people = state.phonePeople(player, PeopleTab.All, null)
        render { PhonePeopleView(people, atlas) {} }
    }
}
