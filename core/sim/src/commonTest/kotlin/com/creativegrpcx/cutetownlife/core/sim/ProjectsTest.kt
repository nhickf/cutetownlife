package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GRAVEL
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.STONE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-932: town projects in the engine: the AI Chief, the Village Fund's nights, donations, the save. */
class ProjectsTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = players.map(change))

    private fun GameState.act(action: Action): Outcome {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    /** One night: the lone farmer sleeps at 05:00. */
    private fun GameState.night(): GameState = act(Action.Sleep).state

    private fun GameState.nights(n: Int): GameState = (1..n).fold(this) { s, _ -> s.night() }

    /**
     * A farmer "p1" on Dry 2 (no plot rent: that is a season's first night) with no plots, so the fund takes in nothing
     * at night; no storms or events; the fund at [fund].
     */
    private fun world(fund: Long = 5_000, cash: Long = 20_000): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(2),
            villageFund = fund,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap(), economyEvents = EventFrequency.OFF),
        ).withPlayer { it.copy(cash = cash, plots = emptyList()) }
    }

    private fun GameState.running(project: TownProject, funded: Long = 0, donors: Map<String, Long> = emptyMap()) =
        copy(townProject = ProjectRun(project, funded = funded, donors = donors, startedOn = date.day - 1))

    private fun GameState.notices(kind: NoticeKind): List<Notice> = p().inbox.filter { it.kind == kind }

    @Test
    fun theDefaultsAreTheDecision() {
        val g = Balance.DEFAULT.government
        assertEquals(
            listOf(
                TownProject.QUARRY_ROAD,
                TownProject.WAITING_SHED,
                TownProject.FISHING_PIER,
                TownProject.BASKETBALL_COURT,
                TownProject.COVERED_MARKET,
                TownProject.HEALTH_CENTER,
                TownProject.PUBLIC_SCHOOL,
                // The legacy projects after the village order, cheapest first (CTL-997).
                TownProject.CENTRAL_PARK,
                TownProject.OWN_FESTIVAL,
                TownProject.FOUNDERS_STATUE,
                TownProject.SPORTS_COURT,
                TownProject.BEACH_RESORT,
                // The City projects last (CTL-1024).
                TownProject.NEW_TERMINAL,
                TownProject.WASTE_FACILITY,
                TownProject.AFFORDABLE_HOUSING,
            ),
            g.projectOrder,
        )
        assertEquals(ProjectSpec(15_000, ProjectSize.MEDIUM, 7), g.projects[TownProject.QUARRY_ROAD])
        assertEquals(ProjectSpec(15_000, ProjectSize.SMALL, 5), g.projects[TownProject.WAITING_SHED])
        assertEquals(ProjectSpec(40_000, ProjectSize.MEDIUM, 10), g.projects[TownProject.FISHING_PIER])
        assertEquals(ProjectSpec(15_000, ProjectSize.SMALL, 5), g.projects[TownProject.BASKETBALL_COURT])
        assertEquals(ProjectSpec(40_000, ProjectSize.MEDIUM, 10), g.projects[TownProject.COVERED_MARKET])
        assertEquals(ProjectSpec(100_000, ProjectSize.BIG, 14), g.projects[TownProject.HEALTH_CENTER])
        assertEquals(ProjectSpec(100_000, ProjectSize.BIG, 14), g.projects[TownProject.PUBLIC_SCHOOL])
        assertEquals(3_000, g.fundReservePesos)
        assertTrue(g.aiChiefBuilds)
        assertEquals(1_000, g.donationReputationPesos)
    }

    @Test
    fun theFirstProjectStartsOnTheFirstNightAndTakesTheFundAboveTheReserve() {
        val after = world(fund = 5_000).night()
        val run = assertNotNull(after.townProject)
        assertEquals(TownProject.QUARRY_ROAD, run.project)
        assertEquals(2_000, run.funded)
        assertEquals(2, run.startedOn)
        assertNull(run.buildingFrom)
        assertEquals(3_000, after.villageFund)
        assertEquals(
            listOf(Notice(3, NoticeFrom.VILLAGE_HALL, NoticeKind.PROJECT_STARTED, listOf("QUARRY_ROAD"))),
            after.notices(NoticeKind.PROJECT_STARTED),
        )
    }

    @Test
    fun theDaysFundIncomeArrivesBeforeTheProjectTakesItsShare() {
        // A stall's rent (₱100) goes into the fund at night, then the fund above the reserve moves into the project.
        val start = world(fund = 3_000).withPlayer { it.copy(stall = Stall()) }
        val after = start.night()
        assertEquals(100, after.townProject!!.funded)
        assertEquals(3_000, after.villageFund)
    }

    @Test
    fun fundedPesosNeverComeBack() {
        val start = world(fund = 2_000).running(TownProject.QUARRY_ROAD, funded = 5_000)
        val after = start.night()
        assertEquals(5_000, after.townProject!!.funded)
        assertEquals(2_000, after.villageFund)
    }

    @Test
    fun buildingStartsTheNightItIsFundedAndFinishesAfterItsBuildDays() {
        val start = world(fund = 20_000)
        val population = start.population
        val funded = start.night() // the night of Dry 2
        val run = funded.townProject!!
        assertEquals(15_000, run.funded)
        assertEquals(3, run.buildingFrom)
        assertEquals(9, run.doneOn) // 3 + 7 − 1
        assertEquals(5_000, funded.villageFund)
        assertEquals(
            listOf(Notice(3, NoticeFrom.VILLAGE_HALL, NoticeKind.PROJECT_FUNDED, listOf("QUARRY_ROAD", "9"))),
            funded.notices(NoticeKind.PROJECT_FUNDED),
        )
        // The builders work; nothing more leaves the fund, and the quarry stays closed until the night of Dry 9.
        val day9 = funded.nights(6)
        assertEquals(GameDate(9), day9.date)
        assertTrue(TownProject.QUARRY_ROAD !in day9.projects)
        assertEquals(5_000, day9.villageFund)
        assertEquals(1, day9.projectProgress()!!.buildingDaysLeft)
        val built = day9.night()
        assertTrue(TownProject.QUARRY_ROAD in built.projects)
        assertNull(built.townProject)
        assertEquals(TownProject.QUARRY_ROAD, built.lastNight!!.projectFinished)
        assertEquals(population + 20, built.population) // a medium jump at size factor 1
        assertEquals(
            listOf(Notice(10, NoticeFrom.VILLAGE_HALL, NoticeKind.PROJECT_FINISHED, listOf("QUARRY_ROAD"))),
            built.notices(NoticeKind.PROJECT_FINISHED),
        )
        // The quarry opens: the pass holder may take the jeep from the morning after.
        val withPass = built.withPlayer { it.copy(mining = it.mining.copy(pass = true)) }
        assertNull(withPass.refused(Action.GoToQuarry(walk = false)))
        // The next project starts the night after.
        val next = built.night()
        assertEquals(TownProject.WAITING_SHED, next.townProject!!.project)
        assertNull(next.lastNight!!.projectFinished)
        assertEquals(3_000, next.villageFund)
        assertEquals(2_000, next.townProject!!.funded)
    }

    @Test
    fun theAiChiefOffStartsNothing() {
        val off = world().let {
            it.copy(tunables = it.tunables.copy(government = it.tunables.government.copy(aiChiefBuilds = false)))
        }
        val after = off.nights(3)
        assertNull(after.townProject)
        assertEquals(5_000, after.villageFund)
    }

    @Test
    fun builtProjectsAreSkipped() {
        val after = world().copy(projects = setOf(TownProject.QUARRY_ROAD)).night()
        assertEquals(TownProject.WAITING_SHED, after.townProject!!.project)
        assertEquals(
            listOf(
                TownProject.FISHING_PIER,
                TownProject.BASKETBALL_COURT,
                TownProject.COVERED_MARKET,
                TownProject.HEALTH_CENTER,
                TownProject.PUBLIC_SCHOOL,
            ),
            after.projectsNext(),
        )
    }

    @Test
    fun aDonationCompletingTheCostStartsTheBuildersThatNight() {
        val start = world(fund = 3_000).running(TownProject.WAITING_SHED, funded = 14_000)
        val after = start.act(Action.Donate(5_000)).state
        assertEquals(15_000, after.townProject!!.funded)
        assertEquals(19_000, after.p().cash) // only the ₱1,000 still missing
        val night = after.night()
        assertEquals(3, night.townProject!!.buildingFrom)
        assertEquals(7, night.townProject!!.doneOn) // 5 build days
    }

    @Test
    fun donateRefusals() {
        val none = world()
        assertEquals(Rejection.NoProject, none.refused(Action.Donate(100)))
        val running = none.running(TownProject.QUARRY_ROAD, funded = 2_000)
        assertEquals(Rejection.InvalidQuantity(0), running.refused(Action.Donate(0)))
        assertEquals(Rejection.InvalidQuantity(-5), running.refused(Action.Donate(-5)))
        val poor = running.withPlayer { it.copy(cash = 300) }
        assertEquals(Rejection.NotEnoughCash(needed = 500, available = 300), poor.refused(Action.Donate(500)))
        val full = running.copy(townProject = running.townProject!!.copy(funded = 15_000, buildingFrom = 3, doneOn = 9))
        assertEquals(Rejection.ProjectFullyFunded, full.refused(Action.Donate(100)))
        // Fully funded during the day (before the night starts the builders) is refused too.
        val met = running.copy(townProject = running.townProject!!.copy(funded = 15_000))
        assertEquals(Rejection.ProjectFullyFunded, met.refused(Action.Donate(100)))
    }

    @Test
    fun aDonationIsASinkAndCostsNoClockOrStamina() {
        val start = world().running(TownProject.QUARRY_ROAD)
        val after = start.act(Action.Donate(1_000)).state
        assertEquals(19_000, after.p().cash)
        assertEquals(-1_000, after.p().flowsToday[MoneyFlow.DONATION])
        assertEquals(FlowClass.SINK, MoneyFlow.DONATION.flowClass)
        assertEquals(FlowClass.TRANSFER, MoneyFlow.PROJECT_FUNDING.flowClass)
        assertEquals(start.p().clock, after.p().clock)
        assertEquals(start.p().stamina, after.p().stamina)
        assertEquals(mapOf("p1" to 1_000L), after.townProject!!.donors)
    }

    @Test
    fun reputationIsOnePerThousandOnTheRunningTotal() {
        val start = world().running(TownProject.QUARRY_ROAD)
        val first = start.act(Action.Donate(600)).state
        assertEquals(0, first.p().reputation)
        val second = first.act(Action.Donate(400)).state
        assertEquals(1, second.p().reputation) // ₱600 + ₱400 make one point
        val third = second.act(Action.Donate(2_500)).state
        assertEquals(3, third.p().reputation) // ₱3,500 in all
        assertEquals(3_500, third.townProject!!.donors["p1"])
    }

    @Test
    fun stoneAndGravelGiveTheirValueAtTheFundsPrice() {
        val start = world().running(TownProject.QUARRY_ROAD)
            .withPlayer { it.copy(inventory = it.inventory.add(STONE, 40, GameDate(1)).add(GRAVEL, 10, GameDate(1))) }
        val stone = start.act(Action.DonateGoods(STONE, 40)).state
        assertEquals(200, stone.townProject!!.funded) // 40 kg × ₱5
        assertEquals(0, stone.p().inventory.count(STONE))
        assertEquals(20_000, stone.p().cash)
        assertEquals(null, stone.p().flowsToday[MoneyFlow.DONATION])
        val gravel = stone.act(Action.DonateGoods(GRAVEL, 10)).state
        assertEquals(240, gravel.townProject!!.funded) // + 10 kg × ₱4
        assertEquals(240, gravel.townProject!!.donors["p1"])
    }

    @Test
    fun goodsTakeNoMoreThanTheProjectStillNeeds() {
        val start = world().running(TownProject.QUARRY_ROAD, funded = 14_993)
            .withPlayer { it.copy(inventory = it.inventory.add(STONE, 40, GameDate(1))) }
        val after = start.act(Action.DonateGoods(STONE, 40)).state
        assertEquals(15_000, after.townProject!!.funded) // ₱7 missing: 2 kg taken, worth no more than that
        assertEquals(38, after.p().inventory.count(STONE))
    }

    @Test
    fun donateGoodsRefusals() {
        val none = world().withPlayer { it.copy(inventory = it.inventory.add(STONE, 5, GameDate(1))) }
        assertEquals(Rejection.NotDonatable(TOMATO), none.refused(Action.DonateGoods(TOMATO, 1)))
        assertEquals(Rejection.NoProject, none.refused(Action.DonateGoods(STONE, 1)))
        val running = none.running(TownProject.QUARRY_ROAD)
        assertEquals(Rejection.InvalidQuantity(0), running.refused(Action.DonateGoods(STONE, 0)))
        assertEquals(Rejection.NotEnoughGoods(STONE, 5), running.refused(Action.DonateGoods(STONE, 6)))
        assertEquals(Rejection.NotEnoughGoods(GRAVEL, 0), running.refused(Action.DonateGoods(GRAVEL, 1)))
        val full = running.copy(townProject = running.townProject!!.copy(funded = 15_000))
        assertEquals(Rejection.ProjectFullyFunded, full.refused(Action.DonateGoods(STONE, 1)))
    }

    @Test
    fun theProgressListsDonorsByAmount() {
        val start = world().running(TownProject.QUARRY_ROAD, funded = 9_200, donors = mapOf("p2" to 400, "p3" to 1_000))
        val progress = start.projectProgress()!!
        assertEquals(TownProject.QUARRY_ROAD, progress.project)
        assertEquals(9_200, progress.funded)
        assertEquals(15_000, progress.cost)
        assertEquals(61, progress.percent)
        assertNull(progress.buildingDaysLeft)
        assertEquals(listOf(ProjectDonor("p3", 1_000), ProjectDonor("p2", 400)), progress.donors)
        assertEquals(5_800, start.projectMissing())
        assertNull(world().projectProgress())
    }

    @Test
    fun costsAreInflated() {
        val inflated = world(fund = 20_000).copy(priceIndexPermille = 1_100)
        assertEquals(16_500, inflated.projectCost(TownProject.QUARRY_ROAD))
        val after = inflated.night()
        assertEquals(16_500, after.townProject!!.funded)
        assertEquals(3_500, after.villageFund)
    }

    @Test
    fun theProjectIsSavedAndAVersion41SaveMigrates() {
        val running = world().running(TownProject.FISHING_PIER, funded = 9_000, donors = mapOf("p1" to 1_000))
        assertEquals(DecodeResult.Ok(running, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(running)))
        assertEquals(89, SaveCodec.CURRENT_VERSION)
        // A version 41 save: no `townProject`, no `government` tunables, the road already built.
        val built = world().copy(projects = setOf(TownProject.QUARRY_ROAD))
        val root = Json.parseToJsonElement(SaveCodec.encode(built)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "government")
        val old = JsonObject(
            root + ("version" to JsonPrimitive(41)) +
                ("state" to JsonObject(state - "townProject" + ("tunables" to tunables))),
        )
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(41, loaded.fromVersion)
        assertEquals(built, loaded.state)
        assertEquals(GovernmentTunables(), loaded.state.tunables.government)
        assertNull(loaded.state.townProject)
        assertEquals(TownProject.WAITING_SHED, loaded.state.night().townProject!!.project)
    }
}

/**
 * [this] with the AI Chief off (CTL-932): for tests of other night notices or of the Village Fund's balance, which a
 * town project starting on the first night would add to or take from.
 */
internal fun GameState.noTownProjects(): GameState =
    copy(tunables = tunables.copy(government = tunables.government.copy(aiChiefBuilds = false)))
