package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-867: festival contests (D-901, D-902): entries, scores, refusals, the night's results, prizes and saves. */
class ContestsTest {
    private val fruitFair = GameDate(10) // Dry 10, judged
    private val fiesta = GameDate(22) // Dry 22, judged, prizes × 2
    private val planting = GameDate(31) // Rainy 3, played

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.with(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.sleepAll(): GameState =
        players.fold(this) { s, p -> if (s.date == date) s.act(p.id, Action.Sleep) else s }

    /** A farmer "p1" (human) and an AI neighbour "p2" on [on] at 12:00, the fund at [fund], no storms. */
    private fun world(on: GameDate, fund: Long = 10_000, neighbours: Int = 1): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val human = farmer.players.single().copy(clock = Clock.at(12, 0), name = "Juan")
        val others = (2..neighbours + 1).map { human.copy(id = "p$it", name = "Neighbour $it", human = false) }
        return farmer.copy(
            date = on,
            players = listOf(human) + others,
            villageFund = fund,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    private fun entry(id: String, score: Int, at: Clock = Clock.at(12, 0)) = ContestEntry(id, score, at)

    // The contests

    @Test
    fun eachFestivalHasItsContest() {
        val byFestival = Calendar.festivals.associate { it.name to it.contest }
        val expected = listOf(
            Triple("Summer Fruit Fair", "Best fruit", "rudy"),
            Triple("Village Fiesta", "Best meat or eggs", "mel"),
            Triple("Planting Festival", "Rice-planting race", "pilar"),
            Triple("Rainy Day Bazaar", "Best catch", "carmen"),
            Triple("Rice Harvest Thanksgiving", "Best rice", "pilar"),
            Triple("Neighbors' Day", "Repair-and-help", "teddy"),
            Triple("Harvest Fair", "Best crop", "rudy"),
            Triple("Christmas Festival", "Lantern walk", "pilar"),
        )
        assertEquals(expected.map { it.first }, Calendar.festivals.map { it.name })
        expected.forEach { (festival, name, organiser) ->
            val contest = byFestival.getValue(festival)
            assertEquals(name, contest.name)
            assertEquals(organiser, contest.organiser)
            assertTrue(Villagers.byId(organiser)!!.present, organiser)
        }
        val played = setOf("Planting Festival", "Neighbors' Day", "Christmas Festival")
        Calendar.festivals.forEach {
            val kind = if (it.name in played) ContestKind.PLAYED else ContestKind.JUDGED
            assertEquals(kind, it.contest.kind, it.name)
            assertEquals(it.name == "Village Fiesta", it.contest.fiesta, it.name)
        }
        fun takes(festival: String) =
            Catalog.all.filter { byFestival.getValue(festival).accepts(it) }.map { it.id }.toSet()
        assertEquals(setOf(ItemIds.TOMATO, ItemIds.EGGPLANT, ItemIds.PUMPKIN), takes("Summer Fruit Fair"))
        assertEquals(setOf(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK), takes("Village Fiesta"))
        assertEquals(setOf(ItemIds.RICE), takes("Rice Harvest Thanksgiving"))
        assertEquals(Catalog.all.filter { it.category.name == "FISH" }.map { it.id }.toSet(), takes("Rainy Day Bazaar"))
        assertEquals(Catalog.all.filter { it.category.name == "CROP" }.map { it.id }.toSet(), takes("Harvest Fair"))
        played.forEach { assertEquals(emptySet(), takes(it)) }
        assertEquals("Best fruit", world(fruitFair).contestToday()?.name)
        assertNull(world(GameDate(9)).contestToday())
    }

    // Judged

    @Test
    fun aJudgedScoreIsQualityFreshnessAndCare() {
        val t = Balance.DEFAULT
        assertEquals(60 + 16 + 10, t.judgedScore(Quality.GOLD, 0))
        assertEquals(40 + 10 + 10, t.judgedScore(Quality.SILVER, 3))
        assertEquals(20 + 0 + 10, t.judgedScore(Quality.NORMAL, 8))
        assertEquals(20 + 0 + 10, t.judgedScore(Quality.NORMAL, 30))
    }

    @Test
    fun aJudgedEntryHandsOverTheFreshestUnitAndTakesTenMinutes() {
        val bag = Inventory.of(ItemIds.PUMPKIN to 2L, on = GameDate(2)).add(ItemIds.PUMPKIN, 1, GameDate(9))
        val start = world(fruitFair).with("p1") { it.copy(inventory = bag) }
        assertEquals(20 + 14 + 10, start.judgedScore("p1", ItemIds.PUMPKIN, Quality.NORMAL))
        assertNull(start.judgedScore("p1", ItemIds.PUMPKIN, Quality.GOLD))

        val entered = start.act("p1", Action.EnterContest(ItemIds.PUMPKIN))
        assertEquals(
            ContestEntry("p1", 44, Clock.at(12, 0), ItemIds.PUMPKIN, Quality.NORMAL),
            entered.contestEntryOf("p1"),
        )
        assertEquals(listOf(Batch(2, GameDate(2))), entered.p("p1").inventory.batches[ItemIds.PUMPKIN])
        assertEquals(Clock.at(12, 10), entered.p("p1").clock)
        assertEquals(start.p("p1").stamina, entered.p("p1").stamina)
    }

    // Played

    @Test
    fun aPlayedScoreIsClampedAndAutoScoresSixty() {
        val t = Balance.DEFAULT
        assertEquals(104, t.playedScore(200))
        assertEquals(0, t.playedScore(-5))
        assertEquals(88, t.playedScore(88))
        assertEquals(60, t.playedScore(null))

        val start = world(planting)
        val auto = start.act("p1", Action.EnterContest())
        assertEquals(60, auto.contestEntryOf("p1")!!.score)
        assertEquals(Clock.at(13, 0), auto.p("p1").clock)
        assertEquals(start.p("p1").stamina - 10, auto.p("p1").stamina)
        assertEquals(104, start.act("p1", Action.EnterContest(score = 150)).contestEntryOf("p1")!!.score)
    }

    // Refusals

    @Test
    fun everyRefusal() {
        val bag = Inventory.of(ItemIds.TOMATO to 1L, ItemIds.CABBAGE to 1L, on = GameDate(9))
        val fair = world(fruitFair).with("p1") { it.copy(inventory = bag) }
        val tomato = Action.EnterContest(ItemIds.TOMATO)

        assertEquals(Rejection.NoContestToday, world(GameDate(9)).refused("p1", tomato))
        val closed = Rejection.ContestClosed(Clock.at(12, 0), Clock.at(18, 0))
        assertEquals(closed, fair.with("p1") { it.copy(clock = Clock.at(11, 59)) }.refused("p1", tomato))
        assertEquals(closed, fair.with("p1") { it.copy(clock = Clock.at(18, 0)) }.refused("p1", tomato))
        assertNull(fair.with("p1") { it.copy(clock = Clock.at(17, 59)) }.refused("p1", tomato))
        val typhoon = Storm(StormStrength.TYPHOON, fruitFair, GameDate(8), 40)
        assertEquals(Rejection.ContestCancelled, fair.copy(stormToday = typhoon).refused("p1", tomato))
        val storm = typhoon.copy(strength = StormStrength.STORM)
        assertNull(fair.copy(stormToday = storm).refused("p1", tomato), "a plain storm doesn't cancel it")
        assertEquals(Rejection.AlreadyEntered, fair.act("p1", tomato).refused("p1", tomato))
        assertEquals(Rejection.NotAnEntry(ItemIds.CABBAGE), fair.refused("p1", Action.EnterContest(ItemIds.CABBAGE)))
        assertEquals(Rejection.NotAnEntry(""), fair.refused("p1", Action.EnterContest(score = 80)))
        assertEquals(
            Rejection.NotInBag(ItemIds.TOMATO, Quality.GOLD),
            fair.refused("p1", Action.EnterContest(ItemIds.TOMATO, Quality.GOLD)),
        )
        val tired = world(planting).with("p1") { it.copy(stamina = 9) }
        assertEquals(Rejection.TooTired(10, 9), tired.refused("p1", Action.EnterContest()))
    }

    // The night

    @Test
    fun neighbourScoresAreDeterministicAndInTheirBand() {
        val start = world(planting, neighbours = 4).act("p1", Action.EnterContest(score = 70))
        val (_, result) = start.contestResults()
        val scores = result!!.ranking.filter { it.playerId != "p1" }.associate { it.playerId to it.score }
        assertEquals(4, scores.size)
        assertTrue(scores.values.all { it in 35..85 }, "$scores")
        assertEquals(
            scores,
            start.contestResults().second!!.ranking.filter { it.playerId != "p1" }.associate {
                it.playerId to it.score
            },
        )
        // The neighbours' rolls come from the world seed, the day and the player only: what the human did doesn't
        // move them.
        val other = world(planting, neighbours = 4).act("p1", Action.EnterContest(score = 10))
        assertEquals(
            scores,
            other.contestResults().second!!.ranking.filter { it.playerId != "p1" }.associate {
                it.playerId to it.score
            },
        )
    }

    @Test
    fun rankingIsByScoreAndTiesGoToTheEarlierEntry() {
        val start = world(planting, neighbours = 0).let { s ->
            val more = (2..4).map { s.p("p1").copy(id = "p$it", name = "Human $it") }
            s.copy(players = s.players + more)
        }.copy(
            contestEntries = listOf(
                entry("p1", 70, Clock.at(15, 0)),
                entry("p2", 90, Clock.at(16, 0)),
                entry("p3", 70, Clock.at(13, 0)),
                entry("p4", 70, Clock.at(13, 0)),
            ),
        )
        val ranking = start.contestResults().second!!.ranking
        assertEquals(listOf("p2", "p3", "p4", "p1"), ranking.map { it.playerId })
        assertEquals(listOf(1, 2, 3, 4), ranking.map { it.place })
        assertEquals(listOf(800L, 400L, 200L, 0L), ranking.map { it.prize })
        assertEquals(listOf(3, 2, 1, 0), ranking.map { it.reputation })
    }

    @Test
    fun aNeighbourCountsAsEnteringAtClose() {
        val start = world(planting).copy(contestEntries = listOf(entry("p1", 50, Clock.at(17, 59))))
        val neighbour = start.contestResults().second!!.placeOf("p2")!!.score
        val tied = start.copy(contestEntries = listOf(entry("p1", neighbour, Clock.at(17, 59))))
        assertEquals("p1", tied.contestResults().second!!.ranking.first().playerId)
    }

    @Test
    fun prizesComeOutOfTheFundDoubledAtTheFiesta() {
        val entries = listOf(entry("p1", 90), entry("p3", 80), entry("p4", 70))
        fun prizes(on: GameDate, fund: Long): Pair<List<Long>, GameState> {
            val start = world(on, fund, neighbours = 0).let { s ->
                s.copy(players = s.players + listOf("p3", "p4").map { s.p("p1").copy(id = it, name = it) })
            }.copy(contestEntries = entries)
            val (judged, result) = start.contestResults()
            return result!!.ranking.map { it.prize } to judged.contestPrizesPaid(result)
        }
        val (normal, paid) = prizes(fruitFair, 10_000)
        assertEquals(listOf(800L, 400L, 200L), normal)
        assertEquals(10_000L - 1_400, paid.villageFund)
        assertEquals(800L, paid.p("p1").flowsToday[MoneyFlow.CONTEST_PRIZE])
        assertEquals(world(fruitFair).p("p1").cash + 800, paid.p("p1").cash)
        assertEquals(FlowClass.TRANSFER, MoneyFlow.CONTEST_PRIZE.flowClass)

        assertEquals(listOf(1_600L, 800L, 400L), prizes(fiesta, 10_000).first)

        val (short, emptied) = prizes(fruitFair, 1_000)
        assertEquals(listOf(800L, 200L, 0L), short)
        assertEquals(0L, emptied.villageFund)
        assertNull(emptied.p("p4").flowsToday[MoneyFlow.CONTEST_PRIZE])
    }

    @Test
    fun aPrizePaysDebtFirst() {
        val start = world(planting, neighbours = 0).with("p1") { it.copy(debt = 300) }
            .copy(contestEntries = listOf(entry("p1", 90)))
        val (judged, result) = start.contestResults()
        val paid = judged.contestPrizesPaid(result!!).p("p1")
        assertEquals(0L, paid.debt)
        assertEquals(start.p("p1").cash + 500, paid.cash)
    }

    @Test
    fun theNightGivesReputationRibbonsOrganiserPointsTheSummaryAndANotice() {
        val bag = Inventory.of(ItemIds.TOMATO to 1L, on = fruitFair)
        val start = world(fruitFair).with("p1") { it.copy(inventory = bag, friendship = emptyMap()) }
        val entered = start.act("p1", Action.EnterContest(ItemIds.TOMATO))
        val morning = entered.sleepAll()

        val result = assertNotNull(morning.lastNight?.contest)
        assertEquals("Summer Fruit Fair", result.festival)
        assertEquals("Best fruit", result.contest)
        assertEquals("rudy", result.organiser)
        assertEquals(setOf("p1", "p2"), result.ranking.map { it.playerId }.toSet())
        val mine = result.placeOf("p1")!!
        assertEquals(46, mine.score) // normal 20, fresh 16, care 10

        val p1 = morning.p("p1")
        assertEquals(listOf(Ribbon("Summer Fruit Fair", 1, mine.place)), p1.ribbons)
        assertEquals(start.p("p1").reputation + mine.reputation, p1.reputation)
        assertEquals(100, p1.friendshipWith("rudy").points)
        assertTrue(p1.friendshipWith("rudy").met)
        assertEquals(0, morning.p("p2").friendshipWith("rudy").points, "neighbours don't make friends yet")
        assertEquals(1, morning.p("p2").ribbons.size)
        val flows = morning.lastNight!!.players.first { it.playerId == "p1" }.flows
        assertEquals(mine.prize, flows[MoneyFlow.CONTEST_PRIZE] ?: 0L)

        val notice = p1.inbox.single { it.kind == NoticeKind.CONTEST_RESULTS }
        val winner = result.ranking.first()
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(
            listOf("Best fruit", winner.name, "${winner.score}", "${mine.place}", "46", "${mine.prize}"),
            notice.args,
        )
        assertTrue(morning.p("p2").inbox.none { it.kind == NoticeKind.CONTEST_RESULTS })
        assertTrue(morning.contestEntries.isEmpty())
    }

    @Test
    fun noContestWithoutAHumanEntrant() {
        // A human in the world who didn't enter: nothing is judged, nobody is paid (the sim-bots worlds).
        val idle = world(fruitFair, neighbours = 3)
        val (state, result) = idle.contestResults()
        assertNull(result)
        assertEquals(idle, state)
        val night = idle.sleepAll()
        assertNull(night.lastNight!!.contest)
        assertTrue(night.players.all { it.ribbons.isEmpty() })

        // Only neighbours entered (a world without humans): nothing either, and the entries are cleared.
        val noHumans = world(planting, neighbours = 1)
            .let { s -> s.copy(players = s.players.map { it.copy(human = false) }) }
            .copy(contestEntries = listOf(entry("p1", 80)))
        val (cleared, none) = noHumans.contestResults()
        assertNull(none)
        assertTrue(cleared.contestEntries.isEmpty())

        // A cancelled day's entries (made before the typhoon was known) are judged by nobody.
        val typhoon = Storm(StormStrength.TYPHOON, planting, GameDate(29), 40)
        val cancelled = world(planting).copy(stormToday = typhoon, contestEntries = listOf(entry("p1", 80)))
        assertNull(cancelled.contestResults().second)
    }

    // Saves

    @Test
    fun entriesRibbonsAndTunablesSurviveASave() {
        val state = world(planting).act("p1", Action.EnterContest(score = 77))
            .with("p1") { it.copy(ribbons = listOf(Ribbon("Harvest Fair", 1, 2))) }
        val decoded = SaveCodec.decode(SaveCodec.encode(state))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), decoded)
    }

    @Test
    fun anOldSaveHasNoEntriesOrRibbons() {
        assertEquals(34, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(seed = 1)
        val json = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":24")
        val result = SaveCodec.decode(json)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(24, result.fromVersion)
        assertTrue(result.state.contestEntries.isEmpty())
        assertTrue(result.state.players.all { it.ribbons.isEmpty() })
        assertEquals(ContestTunables(), result.state.tunables.contest)
    }
}
