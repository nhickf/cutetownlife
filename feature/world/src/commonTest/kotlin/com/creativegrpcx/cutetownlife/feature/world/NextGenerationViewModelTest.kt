package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Recall
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pilarNewGenerationGreeting
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The next generation on screen (CTL-974, D-1304): Retire on the Family card (shown, a picker, Disabled with the
 * engine's words), the retire card, the confirm, the look sheet (from the parent's look, saved to the slot), the new
 * generation card, People's elders and siblings, and Pilar's greeting. Luz and Tala came home on day 38 as teens (2),
 * so on day 151 they are young adults.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NextGenerationViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    /** The test maps and an atlas.json holding one creator option group (hair) and the player's named look. */
    private object WithCreator : WorldResources {
        override suspend fun read(path: String): ByteArray = if (path == Atlas.JSON) {
            """{"sprites":{},"looks":{"player":["hair/bob-0"]},"creator":{"hair":{"styles":["bob","wavy"],
               "colours":2,"colourNames":["black","brown"],
               "layers":[["hair/bob-0","hair/bob-1"],["hair/wavy-0","hair/wavy-1"]]}}}""".encodeToByteArray()
        } else {
            TestMaps.read(path)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(resources: WorldResources = TestMaps): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = resources)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun young(number: Int, name: String, ageAtArrival: Int = 2) =
        Child("child-$number", name, Pronoun.SHE, GameDate(38), true, ageAtArrival)

    private fun setUp(vararg kids: Child, married: Boolean = true) {
        fake.update { it.copy(date = GameDate(151)) }
        human {
            it.copy(
                spouse = if (married) Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true) else null,
                strayAnswered = true,
                family = Family(kids.toList()),
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.CHILD_BED, 1, 3),
                ),
            )
        }
    }

    private suspend fun TestScope.atBed(resources: WorldResources = TestMaps): WorldViewModel {
        fake.act(Action.Wait(Clock.at(16, 0).minutes - player.clock.minutes))
        val world = world(resources)
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        world.onAction(WorldAction.Moved(BED_SIDE))
        game.sent.clear()
        return world
    }

    private suspend fun TestScope.familyCard(resources: WorldResources = TestMaps): WorldViewModel {
        val world = atBed(resources)
        assertTrue(world.ui.familyButton)
        world.onAction(WorldAction.OpenFamily)
        return world
    }

    // The Family card.

    @Test
    fun retireShowsOnTheFamilyCardWithOneYoungAdult() = runTest {
        setUp(young(1, "Luz"))
        val card = assertNotNull(familyCard().ui.startFamily)
        assertTrue(card.canStart)
        assertEquals("Retire", card.retire.single().label)
        assertEquals("child-1", card.retire.single().childId)
        assertNull(card.retire.single().blocked)
        assertEquals("You can retire and keep playing as a grown child.", card.retireIntro)
    }

    @Test
    fun twoYoungAdultsMakeAPicker() = runTest {
        setUp(young(1, "Luz"), young(2, "Tala"))
        val card = assertNotNull(familyCard().ui.startFamily)
        assertEquals(listOf("Retire as Luz", "Retire as Tala"), card.retire.map { it.label })
        assertEquals(listOf("child-1", "child-2"), card.retire.map { it.childId })
    }

    @Test
    fun noRetireWithoutAYoungAdult() = runTest {
        setUp(young(1, "Luz", ageAtArrival = 1))
        val card = assertNotNull(familyCard().ui.startFamily)
        assertTrue(card.retire.isEmpty())
        assertNull(card.retireIntro)
    }

    @Test
    fun retireIsDisabledInOfficeAndDuringARecall() = runTest {
        setUp(young(1, "Luz"))
        human { it.copy(office = Office(Seat.CHIEF, 224)) }
        val world = familyCard()
        assertEquals("Finish your term first", world.ui.startFamily?.retire?.single()?.blocked)
        world.onAction(WorldAction.OpenRetire("child-1"))
        assertNull(world.ui.retire)
        assertNotNull(world.ui.startFamily, "the card stays")
        assertEquals("Finish your term first", world.ui.toast?.message)

        human { it.copy(office = null) }
        fake.update { it.copy(recall = Recall("rosa", 150, 157)) }
        assertEquals("A recall is open", world.ui.startFamily?.retire?.single()?.blocked)
        world.onAction(WorldAction.OpenRetire("child-1"))
        assertEquals("A recall is open", world.ui.toast?.message)
        assertTrue(game.sent.none { it is Action.Retire })
    }

    @Test
    fun retireShowsAtTheBedEvenWithNoSpouse() = runTest {
        setUp(young(1, "Luz"), married = false)
        val world = atBed()
        assertTrue(world.ui.familyButton)
        world.onAction(WorldAction.OpenFamily)
        val card = assertNotNull(world.ui.startFamily)
        assertFalse(card.canStart)
        assertEquals("Your family", card.title)
        assertTrue(card.lines.isEmpty())
        assertEquals("Retire", card.retire.single().label)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.startFamily)
    }

    @Test
    fun noFamilyButtonWithNoSpouseAndNoYoungAdult() = runTest {
        setUp(young(1, "Luz", ageAtArrival = 1), married = false)
        assertFalse(atBed().ui.familyButton)
    }

    // The retire card.

    @Test
    fun theRetireCardUsesCoreUisWordsAndNotNowCloses() = runTest {
        setUp(young(1, "Luz"))
        val world = familyCard()
        world.onAction(WorldAction.OpenRetire("child-1"))

        assertNull(world.ui.startFamily, "the family card closes")
        val card = assertNotNull(world.ui.retire)
        assertEquals("Retire and play as Luz?", card.title)
        assertEquals("Luz", card.name)
        assertEquals(TEEN_GIRL_LOOK, card.picture)
        assertEquals("Passes on", card.passesTitle)
        assertTrue("Skills: Luz's, plus a quarter of yours" in card.changes)
        assertTrue("Friends remember the family: half the hearts" in card.changes)
        assertEquals(listOf("Not now", "Retire"), listOf(card.notNow, card.retire))
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.CloseRetire)
        assertNull(world.ui.retire)
        assertTrue(game.sent.none { it is Action.Retire })

        world.onAction(WorldAction.OpenFamily)
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.Back)
        assertNull(world.ui.retire, "Back closes it")
        assertNull(world.ui.pause)
    }

    @Test
    fun confirmingSendsRetireAndTheNewGenerationBegins() = runTest {
        setUp(young(1, "Luz"))
        val world = familyCard()
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.ConfirmRetire)

        assertEquals(listOf<Action>(Action.Retire("child-1")), game.sent.toList())
        assertEquals("Luz", player.name)
        assertEquals(2, player.generation)
        assertNull(world.ui.retire)
    }

    // The look sheet and the new generation card.

    @Test
    fun withACreatorTheLookSheetStartsFromTheParentsLookAndIsSaved() = runTest {
        setUp(young(1, "Luz"))
        fake.updateLook(listOf("hair/wavy-1"))
        val world = familyCard(WithCreator)
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.ConfirmRetire)

        val sheet = assertNotNull(world.ui.lookSheet)
        assertNull(world.ui.newGeneration)
        assertTrue(world.ui.holdsWalking)
        assertEquals("How does Luz look?", sheet.title)
        assertEquals("Starts from your look. Change what you like.", sheet.line)
        assertEquals("Done", sheet.done)
        val row = sheet.rows.single()
        assertEquals("hair", row.family)
        assertEquals(1, row.styleIndex)
        assertEquals(1, row.colourIndex)
        assertEquals(listOf("hair/wavy-1"), sheet.look)

        world.onAction(WorldAction.StepLookStyle("hair", 1))
        assertEquals(0, world.ui.lookSheet?.rows?.single()?.styleIndex, "wraps round")
        world.onAction(WorldAction.StepLookColour("hair", -1))
        assertEquals(listOf("hair/bob-0"), world.ui.lookSheet?.look)
        assertTrue(fake.game.value!!.look == listOf("hair/wavy-1"), "nothing saved yet")

        world.onAction(WorldAction.FinishLook)
        assertEquals(listOf("hair/bob-0"), fake.game.value!!.look)
        assertNull(world.ui.lookSheet)
        val card = assertNotNull(world.ui.newGeneration)
        assertEquals("Generation 2 · Luz", card.headline)
        assertEquals("Your parents retired to the old house.", card.line)
        assertEquals("OK", card.ok)
        assertEquals(listOf("hair/bob-0"), card.look)
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.DismissNewGeneration)
        assertNull(world.ui.newGeneration)
        assertFalse(world.ui.holdsWalking)
    }

    @Test
    fun theLookStartsFromThePlayersNamedLookWhenTheSlotHasNone() = runTest {
        setUp(young(1, "Luz"))
        val world = familyCard(WithCreator)
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.ConfirmRetire)
        assertEquals(listOf("hair/bob-0"), world.ui.lookSheet?.look)
    }

    @Test
    fun backOnTheLookSheetIsDone() = runTest {
        setUp(young(1, "Luz"))
        val world = familyCard(WithCreator)
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.ConfirmRetire)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.lookSheet)
        assertNotNull(world.ui.newGeneration)
        assertEquals(listOf("hair/bob-0"), fake.game.value!!.look)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.newGeneration, "Back is OK")
        assertNull(world.ui.pause)
    }

    @Test
    fun withoutACreatorItGoesStraightToTheNewGenerationCard() = runTest {
        setUp(young(1, "Luz"))
        val world = familyCard()
        world.onAction(WorldAction.OpenRetire("child-1"))
        world.onAction(WorldAction.ConfirmRetire)
        assertNull(world.ui.lookSheet)
        assertEquals("Generation 2 · Luz", world.ui.newGeneration?.headline)
        world.onAction(WorldAction.DismissNewGeneration)
        assertNull(world.ui.newGeneration)
    }

    // People and Pilar.

    @Test
    fun peopleListsTheEldersAndTheSiblingsAfterRetiring() = runTest {
        setUp(young(1, "Luz"), young(2, "Tala", ageAtArrival = 1))
        fake.act(Action.Retire("child-1"))
        val family = engine.phonePeople(player, PeopleTab.All, null).family

        assertEquals(listOf(FamilyKind.Elders, FamilyKind.Child), family.map { it.kind })
        val elders = family.first()
        assertEquals("Retired · with Ivy", elders.line)
        assertNull(elders.villagerId)
        assertNull(elders.childId)
        val sibling = family.last()
        assertEquals("Tala", sibling.title)
        assertEquals("Sibling · Teen", sibling.line)
    }

    @Test
    fun pilarsFirstTalkAfterRetiringGreetsTheNewGenerationOnly() = runTest {
        setUp(young(1, "Luz"))
        fake.act(Action.Retire("child-1"))
        fake.act(Action.Wait(Clock.at(8, 0).minutes - player.clock.minutes))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.Use)
        assertEquals("pilar", world.ui.talk?.villagerId)
        assertEquals(pilarNewGenerationGreeting("Luz", 2), world.ui.talk?.line)
        assertEquals("Luz, generation 2! Your parents must be proud.", world.ui.talk?.line)

        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Use)
        assertEquals("pilar", world.ui.talk?.villagerId)
        assertTrue(world.ui.talk?.line != pilarNewGenerationGreeting("Luz", 2), "later talks greet normally")
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
        val BED_SIDE = Tile(4, 3)
    }
}
