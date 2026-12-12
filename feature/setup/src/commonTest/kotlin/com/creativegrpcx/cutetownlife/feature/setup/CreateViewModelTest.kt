package com.creativegrpcx.cutetownlife.feature.setup

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.render.CreatorFamily
import com.creativegrpcx.cutetownlife.core.render.LookOption
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.testing.FakeServerGames
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

/** CTL-607: character creation (D-106) on the fake repository and a small atlas.json with a creator. */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.creator(atlas: String? = ATLAS_JSON): CreateViewModel {
        val resources = SetupResources { path ->
            atlas?.takeIf { path == "files/atlas/atlas.json" }?.encodeToByteArray()
                ?: error(path)
        }
        val viewModel = CreateViewModel(slot = 2, game = game, resources = resources)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val CreateViewModel.ui get() = state.value

    @Test
    fun theWorldSettingsDefaultToDramaAndNormal() = runTest {
        val creator = creator()
        assertEquals(Politics.DRAMA, creator.ui.politics)
        assertEquals(IncidentLevel.NORMAL, creator.ui.incidents)
    }

    @Test
    fun politicsAndIncidentsAreChosenAndPassedToTheNewGame() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.SetPolitics(Politics.AI_ONLY))
        creator.onAction(CreateAction.SetIncidents(IncidentLevel.OFF))
        assertEquals(Politics.AI_ONLY, creator.ui.politics)
        assertEquals(IncidentLevel.OFF, creator.ui.incidents)
        creator.onAction(CreateAction.SetName("Ana Cruz"))
        creator.onAction(CreateAction.Create)
        val setup = game.setups.single()
        assertEquals(Politics.AI_ONLY, setup.politics)
        assertEquals(IncidentLevel.OFF, setup.incidents)
        val drama = game.game.value!!.state.tunables.drama
        assertEquals(Politics.AI_ONLY, drama.politics)
        assertEquals(IncidentLevel.OFF, drama.incidents)
    }

    @Test
    fun growthPaceIsChosenAndPassedToTheNewGame() = runTest {
        val creator = creator()
        assertEquals(GrowthPace.NORMAL, creator.ui.growthPace)
        creator.onAction(CreateAction.SetGrowthPace(GrowthPace.FAST))
        assertEquals(GrowthPace.FAST, creator.ui.growthPace)
        creator.onAction(CreateAction.SetName("Ana Cruz"))
        creator.onAction(CreateAction.Create)
        assertEquals(GrowthPace.FAST, game.setups.single().growthPace)
    }

    @Test
    fun growingPainsStartOnAndAreChosenAndPassedToTheNewGame() = runTest {
        val creator = creator()
        assertEquals(true, creator.ui.growingPains)
        creator.onAction(CreateAction.SetGrowingPains(false))
        assertEquals(false, creator.ui.growingPains)
        creator.onAction(CreateAction.SetName("Ana Cruz"))
        creator.onAction(CreateAction.Create)
        assertEquals(false, game.setups.single().growingPains)
        assertEquals(false, game.game.value!!.state.tunables.government.town.pains.enabled)
    }

    @Test
    fun theNameMustBeOneToSixteenLettersAndSpaces() = runTest {
        val creator = creator()
        // Nothing typed yet: no error, but Create is off.
        assertNull(creator.ui.nameError)
        assertFalse(creator.ui.canCreate)

        creator.onAction(CreateAction.SetName("Juan2"))
        assertEquals("Letters and spaces only.", creator.ui.nameError)
        creator.onAction(CreateAction.SetName("Seventeen Letters"))
        assertEquals("16 letters at most.", creator.ui.nameError)
        creator.onAction(CreateAction.SetName("big shit"))
        assertEquals("Please choose another name.", creator.ui.nameError)
        creator.onAction(CreateAction.SetName(""))
        assertEquals("Type a name.", creator.ui.nameError)
        assertFalse(creator.ui.canCreate)

        creator.onAction(CreateAction.SetName("Ana Cruz"))
        assertNull(creator.ui.nameError)
        assertTrue(creator.ui.canCreate)
    }

    @Test
    fun createWithABadNameShowsTheErrorAndStartsNothing() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.Create)
        assertEquals("Type a name.", creator.ui.nameError)
        assertTrue(game.newGames.isEmpty())
        creator.onAction(CreateAction.SetName("Ana"))
        creator.onAction(CreateAction.SetVillage("  "))
        creator.onAction(CreateAction.Create)
        assertEquals("Type a village name.", creator.ui.villageError)
        assertTrue(game.newGames.isEmpty())
    }

    @Test
    fun createStartsTheGameAsSetUpAndGoesIntoTheWorld() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.SetName("  Ana   Cruz "))
        creator.onAction(CreateAction.SetVillage("San Roque"))
        creator.onAction(CreateAction.ChooseRole(Role.BUTCHER))
        creator.onAction(CreateAction.StepStyle("hair", 1))
        creator.onAction(CreateAction.StepColour("hair", -1))
        creator.onAction(CreateAction.Create)

        assertEquals(SetupDestination.World(2), creator.ui.destination)
        assertEquals(listOf(2), game.newGames)
        val look = listOf("body/5", "eyes/4", "hair/curly-2")
        assertEquals(NewGame("Ana Cruz", "San Roque", Role.BUTCHER, look), game.setups.single())
        val player = game.game.value!!.player
        assertEquals("Ana Cruz", player.name)
        assertEquals(Role.BUTCHER, player.role)
        // CTL-507: a new butcher starts with 2 laying hens.
        assertEquals(2, player.animals.size)
        assertEquals("San Roque", game.game.value!!.villageName)
        assertEquals(look, game.game.value!!.look)
    }

    @Test
    fun theCreatorStartsWithNoPetAndTheStrayNote() = runTest {
        val creator = creator()
        assertEquals(PetChoice.NONE, creator.ui.pet)
        assertEquals("", creator.ui.petName)
        assertEquals(STRAY_NOTE, creator.ui.strayNote)
        assertEquals(listOf("Cat", "Dog", "None"), creator.ui.pets.map { it.label })
        assertEquals(listOf("Pet/Cat", "Pet/Dog", null), creator.ui.pets.map { it.sprite })
    }

    @Test
    fun choosingAPetPutsItsDefaultNameInAndACustomNameSurvives() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.ChoosePet(PetChoice.CAT))
        assertEquals("Mochi", creator.ui.petName)
        assertNull(creator.ui.strayNote)
        creator.onAction(CreateAction.ChoosePet(PetChoice.DOG))
        assertEquals("Bantay", creator.ui.petName)
        creator.onAction(CreateAction.SetPetName("Kiko"))
        creator.onAction(CreateAction.ChoosePet(PetChoice.CAT))
        assertEquals("Kiko", creator.ui.petName)
        creator.onAction(CreateAction.ChoosePet(PetChoice.NONE))
        assertEquals(STRAY_NOTE, creator.ui.strayNote)
        assertNull(creator.ui.petNameError)
    }

    @Test
    fun aBadPetNameBlocksCreate() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.SetName("Ana"))
        creator.onAction(CreateAction.ChoosePet(PetChoice.DOG))
        assertTrue(creator.ui.canCreate)
        creator.onAction(CreateAction.SetPetName("Rex2"))
        assertEquals("Letters and spaces only.", creator.ui.petNameError)
        assertFalse(creator.ui.canCreate)
        creator.onAction(CreateAction.Create)
        assertTrue(game.newGames.isEmpty())
        // With no pet the stale name doesn't matter.
        creator.onAction(CreateAction.ChoosePet(PetChoice.NONE))
        assertTrue(creator.ui.canCreate)
    }

    @Test
    fun createSendsThePetAndItsName() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.SetName("Ana"))
        creator.onAction(CreateAction.ChoosePet(PetChoice.CAT))
        creator.onAction(CreateAction.SetPetName("  Little   Mochi "))
        creator.onAction(CreateAction.Create)
        val setup = game.setups.single()
        assertEquals(PetChoice.CAT, setup.pet)
        assertEquals("Little Mochi", setup.petName)
    }

    @Test
    fun createWithNoPetSendsNone() = runTest {
        val creator = creator()
        creator.onAction(CreateAction.SetName("Ana"))
        creator.onAction(CreateAction.ChoosePet(PetChoice.DOG))
        creator.onAction(CreateAction.ChoosePet(PetChoice.NONE))
        creator.onAction(CreateAction.Create)
        val setup = game.setups.single()
        assertEquals(PetChoice.NONE, setup.pet)
        assertEquals("", setup.petName)
    }

    @Test
    fun theLookStartsAtTheDefaultPlayerAndStepsWrapRound() = runTest {
        val creator = creator()
        // The atlas's "player" look: body/5, eyes/4, hair/wavy-0.
        assertEquals(listOf("body/5", "eyes/4", "hair/wavy-0"), creator.ui.look)
        val hair = creator.ui.lookRows.single { it.family == "hair" }
        assertEquals("Wavy", hair.style)
        assertEquals("Black", hair.colour)
        creator.onAction(CreateAction.StepStyle("hair", -1))
        assertEquals("hair/curly-0", creator.ui.look.last()) // wrapped from the first style to the last
        creator.onAction(CreateAction.StepColour("skin", 1))
        assertEquals("body/6", creator.ui.look.first())
    }

    @Test
    fun fisherCanBeChosenAndStudentIsComingSoon() = runTest {
        val creator = creator()
        assertEquals(
            listOf("Farmer", "Vendor", "Butcher", "Worker", "Fisher", "Student"),
            creator.ui.roles.map { it.label },
        )
        assertEquals(listOf("Student"), creator.ui.roles.filter { it.comingSoon }.map { it.label })
        assertEquals(Role.FARMER, creator.ui.role)
        // Fishing is on screen (CTL-705): a new game can start as a fisher.
        creator.onAction(CreateAction.ChooseRole(Role.FISHER))
        assertEquals(Role.FISHER, creator.ui.role)
    }

    @Test
    fun withoutACreatorTheDefaultLookStands() = runTest {
        val creator = creator(atlas = """{"sprites":{}}""")
        assertTrue(creator.ui.lookRows.isEmpty())
        assertTrue(creator.ui.look.isEmpty())
        val missing = creator(atlas = null)
        assertTrue(missing.ui.lookRows.isEmpty())
    }

    @Test
    fun choicesFollowTheLooksLayers() {
        val families = listOf(
            CreatorFamily(
                "hair",
                listOf("wavy", "curly"),
                2,
                emptyList(),
                listOf(listOf("h/w0", "h/w1"), listOf("h/c0", "h/c1")),
            ),
        )
        assertEquals(listOf(LookOption("hair", 1, 1)), choicesFor(families, listOf("x", "h/c1")))
        assertEquals(listOf(LookOption("hair", 0, 0)), choicesFor(families, listOf("x")))
    }

    private fun TestScope.joiner(servers: FakeServerGames): CreateViewModel {
        val resources = SetupResources { path ->
            ATLAS_JSON.takeIf { path == "files/atlas/atlas.json" }?.encodeToByteArray() ?: error(path)
        }
        val viewModel = CreateViewModel(-1, game, resources, joining = true, servers = servers)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    @Test
    fun joiningNeedsOnlyANameAndMakesTheCharacterOnTheServer() = runTest {
        val servers = FakeServerGames()
        val creator = joiner(servers)
        assertTrue(creator.ui.joining)
        assertFalse(creator.ui.canCreate)
        // The village name and the pet don't matter when joining.
        creator.onAction(CreateAction.SetVillage(""))
        creator.onAction(CreateAction.SetName("  Mara   Lopez "))
        assertTrue(creator.ui.canCreate)
        creator.onAction(CreateAction.ChooseRole(Role.VENDOR))

        creator.onAction(CreateAction.Create)
        val (name, role, look) = servers.characters.single()
        assertEquals("Mara Lopez", name)
        assertEquals(Role.VENDOR, role)
        assertEquals(listOf("body/5", "eyes/4", "hair/wavy-0"), look)
        assertEquals(SetupDestination.Joined, creator.ui.destination)
        assertTrue(game.setups.isEmpty())
        creator.onAction(CreateAction.Navigated)
        assertNull(creator.ui.destination)
    }

    @Test
    fun aRefusedCharacterShowsItsMessageAndStaysOnTheCreator() = runTest {
        val servers = FakeServerGames(characterRefusal = Rejection.WorldFull(4))
        val creator = joiner(servers)
        creator.onAction(CreateAction.SetName("Mara"))
        creator.onAction(CreateAction.Create)
        assertEquals("The world is full now.", creator.ui.message)
        assertNull(creator.ui.destination)
        assertFalse(creator.ui.busy)

        creator.onAction(CreateAction.DismissMessage)
        servers.characterRefusal = Rejection.InvalidName(NameProblem.BLOCKED)
        creator.onAction(CreateAction.Create)
        assertEquals("Please choose another name.", creator.ui.message)
        assertNull(creator.ui.destination)
    }

    @Test
    fun joiningWithABadNameSendsNothing() = runTest {
        val servers = FakeServerGames()
        val creator = joiner(servers)
        creator.onAction(CreateAction.SetName("Juan2"))
        creator.onAction(CreateAction.Create)
        assertTrue(servers.characters.isEmpty())
        assertEquals("Letters and spaces only.", creator.ui.nameError)
    }
}

/** A creator with skin (8 colours of one style), eyes and hair (2 styles x 3 colours), and the default player look. */
private val ATLAS_JSON = """
{
  "sprites": {},
  "looks": { "player": ["body/5", "eyes/4", "hair/wavy-0"] },
  "creator": {
    "skin": { "styles": ["body"], "colours": 8, "layers": [["body/0","body/1","body/2","body/3","body/4","body/5","body/6","body/7"]] },
    "eyes": { "styles": ["eyes"], "colours": 6, "layers": [["eyes/0","eyes/1","eyes/2","eyes/3","eyes/4","eyes/5"]] },
    "hair": {
      "styles": ["wavy", "curly"],
      "colours": 3,
      "colourNames": ["black", "brown", "blonde"],
      "layers": [["hair/wavy-0","hair/wavy-1","hair/wavy-2"], ["hair/curly-0","hair/curly-1","hair/curly-2"]]
    }
  }
}
""".trimIndent()
