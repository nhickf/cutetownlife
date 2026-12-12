package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Change
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ClosedBuilding
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Future
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.ProjectRun
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.VILLAGE_MAP
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.licenseQuestions
import com.creativegrpcx.cutetownlife.core.sim.newServer
import com.creativegrpcx.cutetownlife.core.sim.proLicenseQuestions
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-1037: one late-game world that holds every optional system at once, so every later save version must migrate
 * it (`saves/late-game-v<N>.json`, loaded by [OldSaveTest]). Built through `reduce` wherever an action exists; state
 * is set directly only where nothing but a night, an election or the years can get there, and each such line says so.
 *
 * Covered (add the next system here and in [lateGame]):
 * - government: a player Chief (p1) with an open rate proposal, a recall asked (p2), a closed building (the health
 *   center), growing pains running at City level, a project building with a skim (a scandal)
 * - family: generation 2 (p1 retired into Luz: elders), a moved-in spouse with a chore, a teen with a chore, a
 *   moved-out child (a season letter due), a pet
 * - vehicles: a bicycle, a tricycle at hand, a spare and one leased out (to p2), a jeepney with a hired driver, a
 *   multicab on order, both franchises, the driver's and the professional license
 * - news and photos: a reporter (p2) with leads, evidence and a filed story; photos, a hung frame, a photo contest
 *   entry, a festival contest entry, a Village Daily entry
 * - the regional fair: a crop entry (p1) and an animal entry (p3)
 * - away: p3 away with helpers hired and an away night kept
 * - money: board orders both sides, a signed supply contract, a loan, crop insurance, goods in the chest
 * - requests: one of every [RequestKind] (one taken)
 * - the Trades: a certified player (p1) with a workbench and a built chair, a course in progress (p2)
 */
class LateGameSaveTest {
    @Test
    fun theLateGameWorldRoundTrips() {
        val state = lateGame()
        val text = SaveCodec.encode(state)
        val decoded = assertIs<DecodeResult.Ok>(SaveCodec.decode(text)).state
        assertEquals(state, decoded)
        assertEquals(text, SaveCodec.encode(decoded))

        val fs = FakeFileSystem()
        val store = SaveStore(fs, "/saves".toPath())
        store.save(1, state, SaveMeta(villageName = "Sampaguita"))
        val loaded = assertIs<LoadResult.Loaded>(store.load(1))
        assertEquals(state, loaded.state)

        // -PwriteLateGame=true writes the fixture (core:saves' build file): a new save version writes the next one.
        if (System.getProperty("writeLateGame") == "true") {
            val dir = File(System.getProperty("lateGameDir") ?: error("lateGameDir not set"))
            File(dir, "late-game-v${SaveCodec.CURRENT_VERSION}.json").writeText(text)
        }
    }

    @Test
    fun theLateGameWorldHoldsEverySystem() {
        val state = lateGame()
        val p1 = state.player("p1")
        val p2 = state.player("p2")
        val p3 = state.player("p3")
        assertEquals(Holder.Player("p1"), state.offices.chief)
        assertNotNull(state.proposal)
        assertEquals(listOf("p2"), state.recallAskers)
        assertTrue(state.closedBuildings.isNotEmpty())
        assertTrue(state.painsRunning.isNotEmpty())
        assertTrue(state.scandals.isNotEmpty())
        assertEquals(2, p1.generation)
        assertNotNull(p1.elders)
        assertTrue(assertNotNull(p1.spouse).movedIn)
        assertNotNull(p1.spouse?.chore)
        assertTrue(p1.family.children.any { it.chore != null })
        assertTrue(p1.family.children.any { it.movedOut })
        assertNotNull(p1.pet)
        assertTrue(VehicleKind.BICYCLE in p1.vehicles && VehicleKind.JEEPNEY in p1.vehicles)
        assertTrue(p1.fleet.isNotEmpty())
        assertTrue(p1.leasedOut.isNotEmpty())
        assertNotNull(p1.driver)
        assertNotNull(p1.vehicleOrder)
        assertNotNull(p1.franchise)
        assertNotNull(p1.routeFranchise)
        val reporter = assertNotNull(p2.reporter)
        assertTrue(reporter.leads.any { it.evidence.isNotEmpty() })
        assertTrue(state.stories.isNotEmpty())
        assertTrue(p2.album.isNotEmpty())
        assertTrue(p2.furniture.framed.any { it.placement != null })
        assertTrue(state.photoEntries.isNotEmpty())
        assertTrue(state.contestEntries.isNotEmpty())
        assertTrue(state.dailyEntries.isNotEmpty())
        assertEquals(setOf(FairCategory.CROP, FairCategory.ANIMAL), state.fairEntries.map { it.category }.toSet())
        assertNotNull(p3.away)
        assertNotNull(p3.helpers)
        assertTrue(p3.awayNights.isNotEmpty())
        assertEquals(setOf(OrderSide.SELL, OrderSide.BUY), state.board.map { it.side }.toSet())
        assertTrue(state.contracts.any { it.signed })
        assertNotNull(p1.loan)
        assertNotNull(p1.insuredSeason)
        assertTrue(p1.storage.batches.isNotEmpty())
        assertEquals(RequestKind.entries.toSet(), state.requests.map { it.kind }.toSet())
        assertTrue(state.requests.any { it.takenBy != null })
        assertNotNull(p1.trades?.certifiedOn)
        assertTrue(p1.furniture.built.isNotEmpty())
        assertNotNull(p2.trades)
    }

    private fun GameState.player(id: String): Player = players.single { it.id == id }

    private fun GameState.edit(id: String, change: (Player) -> Player): GameState =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.ok(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        outcome.rejection?.let { fail("$id $action refused: $it") }
        return outcome.state
    }

    /** Tries [actions] in turn and keeps the first one the engine accepts (a free tile for a piece or a frame). */
    private fun GameState.first(id: String, actions: Sequence<Action>): GameState {
        for (action in actions) {
            val outcome = reduce(this, PlayerAction(id, action))
            if (outcome.rejection == null) return outcome.state
        }
        fail("$id: none of the actions was accepted")
    }

    private fun tiles(): Sequence<Pair<Int, Int>> = sequence {
        for (y in 0 until 12) for (x in 0 until 16) yield(x to y)
    }

    private fun GameState.at(clock: Clock): GameState = copy(players = players.map { it.copy(clock = clock) })

    private fun lateGame(): GameState {
        val seed = 7
        var s = GameState.newServer(seed, listOf(Role.FARMER, Role.VENDOR, Role.BUTCHER))
        // Direct: the device ids ServerGames binds when a world is hosted and joined (no action names a device).
        s = s.edit("p1") { it.copy(deviceId = "device-1", cash = 3_000_000) }
            .edit("p2") { it.copy(deviceId = "device-2", cash = 500_000) }
            .edit("p3") { it.copy(deviceId = "device-3", cash = 200_000) }
        s = s.ok("p1", Action.SetHost("device-1"))

        // Year 2, Cool 5: the regional fair takes entries (Cool 1..19). Direct: the date and the town level, which
        // only nights and growth reach.
        val coolFive = GameDate(112 + 84 + 5)
        s = s.copy(date = coolFive, townLevel = TownLevel.TOWN, townLevelSince = 150).at(Clock.at(9, 0))
        s = s.ok("p1", Action.BuyWholesale("tomato", 1))
        s = s.ok("p1", Action.EnterRegionalFair(FairCategory.CROP, "tomato", Quality.NORMAL))
        val hen = s.player("p3").animals.first().id
        s = s.ok("p3", Action.EnterRegionalFairAnimal(hen))

        // Year 3, Rainy 2 (a Tuesday). Direct: the date (the years between), City level (nights and growth), the
        // health center built and the covered market building (funded at night).
        val rainyTwo = GameDate(2 * 112 + 28 + 2)
        s = s.copy(
            date = rainyTwo,
            townLevel = TownLevel.CITY,
            townLevelSince = 230,
            projects = s.projects + setOf(TownProject.QUARRY_ROAD, TownProject.WAITING_SHED, TownProject.HEALTH_CENTER),
            townProject = ProjectRun(
                project = TownProject.COVERED_MARKET,
                funded = 40_000,
                startedOn = 240,
                buildingFrom = rainyTwo.day,
                doneOn = rainyTwo.day + 9,
            ),
        ).at(Clock.at(8, 0))

        // The family: three adopted children (direct: they arrive at night and grow up over years), and the first
        // generation's spouse (direct: the wedding takes a week's lead). Then p1 retires into Luz through reduce.
        s = s.edit("p1") {
            it.copy(
                spouse = Spouse("dante", GameDate(40), RingTier.SIMPLE, movedIn = true),
                family = Family(
                    children = listOf(
                        Child("child-1", "Luz", Pronoun.SHE, GameDate(10), adopted = true, ageAtArrival = 1),
                        Child("child-2", "Mara", Pronoun.SHE, GameDate(12), adopted = true, ageAtArrival = 1),
                        Child("child-3", "Kai", Pronoun.HE, GameDate(130), adopted = true, ageAtArrival = 1),
                    ),
                    lastChildNumber = 3,
                ),
                skillMilliXp = it.skillMilliXp + (Skill.LABOR to 5_000_000L),
            )
        }
        s = s.ok("p1", Action.Retire("child-1"))
        s = s.ok("p1", Action.ChooseFuture("child-2", Future.OWN_LIFE))
        // Direct: Luz's own marriage (a week's lead) to Ivy, moved in.
        s = s.edit("p1") {
            it.copy(
                spouse = Spouse("ivy", GameDate(200), RingTier.FINE, movedIn = true),
                friendship = it.friendship + ("ivy" to Friendship(points = 1_000, met = true, married = true)),
            )
        }
        // Direct: the stray offered by the morning step; adopted through reduce.
        s = s.edit("p1") { it.copy(strayOffer = PetKind.DOG) }
        s = s.ok("p1", Action.AdoptStray("Bantay"))

        // Vehicles, licenses and franchises (p1), the lease (p2).
        val questions = licenseQuestions(seed, s.date.day, "p1", s.tunables.government.town.vehicles.licenseQuestions)
        s = s.ok("p1", Action.TakeLicenseTest(questions.map { it.correct }))
        s = s.ok("p1", Action.BuyVehicle(VehicleKind.BICYCLE))
        repeat(3) { s = s.ok("p1", Action.BuyVehicle(VehicleKind.TRICYCLE)) }
        s = s.ok("p1", Action.BuyFranchise)
        s = s.ok("p1", Action.BuyVehicle(VehicleKind.JEEPNEY)) // ordered from the City, here in the morning
        s = s.ok("p1", Action.OfferLease(VehicleKind.TRICYCLE, 300))
        s = s.ok("p2", Action.LeaseTricycle("p1"))

        // The Trades: p1 enrols and is certified (direct: the three classes take three evenings), p2 enrols.
        s = s.ok("p1", Action.EnrolCourse)
        s = s.edit("p1") { it.copy(trades = it.trades?.copy(classesDone = 3, lastClassOn = 253, certifiedOn = 253)) }
        s = s.edit("p2") { it.copy(skillMilliXp = it.skillMilliXp + (Skill.LABOR to 5_000_000L)) }
        s = s.ok("p2", Action.EnrolCourse)
        s = s.ok("p1", Action.BuyFurniture(FurnitureKind.WORKBENCH))
        s = s.first("p1", tiles().map { (x, y) -> Action.PlaceFurniture(FurnitureKind.WORKBENCH, x, y) })
        s = s.ok("p1", Action.BuyMaterial("lumber", 2))
        s = s.ok("p1", Action.BuildFurniture(FurnitureKind.CHAIR))

        // Photos (p2): one framed tonight, hung tomorrow.
        s = s.ok("p2", Action.TakePhoto(VILLAGE_MAP, people = listOf("p2")))
        val framedPhoto = s.player("p2").album.last().id
        s = s.ok("p2", Action.FramePhoto(framedPhoto, FrameSize.SMALL))

        // The reporter (p2): leads come at night (direct), evidence and a story through reduce.
        s = s.ok("p2", Action.TakeReporterJob(NORA))
        s = s.edit("p2") {
            val reporter = checkNotNull(it.reporter)
            it.copy(
                reporter = reporter.copy(
                    leads = listOf(
                        Lead("lead-1", LeadKind.PROJECT_STARTED, "COVERED_MARKET", "rosa", 250, 257),
                        Lead("lead-2", LeadKind.TIP, "mel", "mel", 251, 258),
                    ),
                    nextLead = 3,
                ),
            )
        }
        s = s.ok("p2", Action.NoteEvidence("lead-1", Evidence.WITNESS, "rosa"))
        s = s.ok("p2", Action.FileStory("lead-1"))
        s = s.ok("p2", Action.NoteEvidence("lead-2", Evidence.WITNESS, "mel"))

        // p3 hires helpers and goes away tonight.
        s = s.ok("p3", Action.HireHelpers(farmhand = false, animalKeeper = true, stallKeeper = true))
        s = s.ok("p3", Action.SetAway("device-3", true))

        // The night: everyone to bed (the AI neighbours too).
        val sleepers = s.players.filter { it.away == null }.map { it.id }.sortedDescending()
        for (id in sleepers) s = s.ok(id, Action.Sleep)
        assertEquals(rainyTwo.day + 1, s.date.day, "the night ran")

        // Rainy 3 (the Planting Festival, a Wednesday). Direct: what only nights write: the health center closed for
        // unpaid upkeep (a Sunday night the Fund couldn't pay) and the growing pains running.
        s = s.copy(
            closedBuildings = mapOf(TownProject.HEALTH_CENTER to ClosedBuilding(since = 245, owed = 1_000)),
            painsRunning = setOf(GrowingPain.COSTS, GrowingPain.TRAFFIC),
        ).at(Clock.at(8, 0))
        val pro = proLicenseQuestions(seed, s.date.day, "p1", s.tunables.government.town.vehicles.proLicenseQuestions)
        s = s.ok("p1", Action.TakeLicenseTest(pro.map { it.correct }, professional = true))
        s = s.ok("p1", Action.BuyRouteFranchise)
        s = s.ok("p1", Action.HireDriver(VehicleKind.JEEPNEY))
        s = s.ok("p1", Action.BuyVehicle(VehicleKind.MULTICAB))

        // The chief's desk: p1 seated Chief (direct: an election), proposes; p2 asks for a recall; p1 skims.
        val termEnds = 3 * 112
        s = s.copy(offices = s.offices.copy(chief = Holder.Player("p1"), termEnds = termEnds))
            .edit("p1") { it.copy(office = Office(Seat.CHIEF, termEnds)) }
        s = s.ok("p1", Action.ProposeChange(Change.Rate(Rate.STALL_RENT, 110)))
        s = s.ok("p1", Action.SkimProject)
        s = s.ok("p2", Action.AskRecall)

        // Money: a loan, crop insurance, a planted plot, goods in the chest (p1); the board and a contract (p2, p1).
        s = s.ok("p1", Action.TakeLoan(5_000))
        s = s.ok("p1", Action.BuyCropInsurance)
        s = s.ok("p1", Action.Plant(0, "tomato"))
        s = s.ok("p1", Action.BuyWholesale("rice", 10))
        s = s.ok("p1", Action.StoreItems("rice", Quality.NORMAL, 5))
        s = s.ok("p1", Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        s = s.ok("p1", Action.SetChore(Chore.WATER_CROPS, everyDay = false, childId = "child-3"))
        s = s.ok("p2", Action.BuyWholesale("tomato", 10))
        val tomato = s.wholesaleMid("tomato")
        s = s.ok("p2", Action.PostOrder("tomato", 5, tomato, 3, OrderSide.SELL))
        s = s.ok("p2", Action.PostOrder("eggplant", 5, s.wholesaleMid("eggplant"), 3, OrderSide.BUY))
        s = s.ok("p2", Action.OfferContract("tomato", 4, tomato, 14))
        s = s.ok("p1", Action.AcceptContract(s.contracts.last().id))

        // The frame came overnight: hung on the wall.
        val frameId = s.player("p2").furniture.framed.single().frameId
        s = s.first("p2", tiles().map { (x, y) -> Action.HangFrame(frameId, x, y) })

        // Requests are rolled by the morning (direct): one of every kind, the BRING taken through reduce.
        val day = s.date.day
        s = s.copy(
            requests = listOf(
                Request(901, RequestKind.BRING, "mel", "tomato", 3, 200, day, day + 3),
                Request(902, RequestKind.FIX, "pilar", "", 0, 400, day, day + 3, place = "plaza-fence"),
                Request(903, RequestKind.FIND, "mika", "camera", 0, 300, day, day + 2, place = "Plaza"),
                Request(904, RequestKind.HAUL, "rudy", "rice", 40, 60, day, day + 1, place = "Market", to = "Eatery"),
                Request(905, RequestKind.REPAIR, "rosa", "radio", 0, 300, day, day + 3, place = "Plaza"),
            ),
            nextRequestId = 906,
        )
        s = s.ok("p1", Action.TakeRequest(901))

        // The festival from 12:00: the rice-planting race and the photo contest (p2); a photo for the Daily.
        s = s.ok("p2", Action.Wait(4 * 60))
        s = s.ok("p2", Action.EnterContest(score = 70))
        s = s.ok("p2", Action.TakePhoto(VILLAGE_MAP, people = listOf("p2"), frame = PhotoFrame.FESTIVAL))
        val festivalPhoto = s.player("p2").album.last().id
        s = s.ok("p2", Action.EnterPhoto(festivalPhoto))
        s = s.ok("p2", Action.SendToDaily(festivalPhoto))
        return s
    }

    private fun GameState.wholesaleMid(itemId: String): Long = wholesaleMiddle(itemId)
}
