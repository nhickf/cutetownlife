package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-994: ranks by net worth, and the Tycoon plaque. */
class RanksTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.night(): GameState = players.fold(this) { s, p ->
        val outcome = reduce(s, PlayerAction(p.id, Action.Sleep))
        assertNull(outcome.rejection)
        outcome.state
    }

    private fun world(cash: Long = 1_500): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(40),
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                haggling = HaggleTunables(chancePercent = 0),
            ),
        ).withPlayer { it.copy(plots = emptyList(), clock = Clock.at(9, 0), cash = cash) }
    }

    private fun GameState.night1() = lastNight!!.players.single { it.playerId == "p1" }

    @Test
    fun theRanksAreTheDocsMilestones() {
        val town = TownTunables()
        assertEquals(0L, town.pesosFor(Rank.NEWCOMER))
        assertEquals(50_000L, town.pesosFor(Rank.KNOWN_AT_MARKET))
        assertEquals(250_000L, town.pesosFor(Rank.ENTREPRENEUR))
        assertEquals(1_000_000L, town.pesosFor(Rank.VILLAGE_TYCOON))
        assertEquals(Rank.NEWCOMER, town.rankFor(49_999))
        assertEquals(Rank.KNOWN_AT_MARKET, town.rankFor(50_000))
        assertEquals(Rank.ENTREPRENEUR, town.rankFor(999_999))
        assertEquals(Rank.VILLAGE_TYCOON, town.rankFor(1_000_000))
        assertEquals(Rank.NEWCOMER, town.rankFor(-500))
        assertEquals(TownTunables(), Balance.DEFAULT.government.town)
    }

    @Test
    fun aNewPlayerIsANewcomerAndAPoorNightChangesNothing() {
        val after = world().night()
        assertEquals(Rank.NEWCOMER, after.p().rank)
        assertNull(after.night1().rankUp)
        assertTrue(after.p().inbox.none { it.kind == NoticeKind.RANK_UP })
    }

    @Test
    fun eachThresholdIsCrossedOnceWithANoticeFromTheHall() {
        val first = world(cash = 60_000).night()
        assertEquals(Rank.KNOWN_AT_MARKET, first.p().rank)
        assertEquals(Rank.KNOWN_AT_MARKET, first.night1().rankUp)
        val notice = first.p().inbox.single { it.kind == NoticeKind.RANK_UP }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("KNOWN_AT_MARKET", "50000"), notice.args)
        assertEquals(41, notice.day)
        // The next night: still known at the market, nothing new.
        val second = first.withPlayer { it.copy(clock = Clock.at(9, 0)) }.night()
        assertEquals(Rank.KNOWN_AT_MARKET, second.p().rank)
        assertNull(second.night1().rankUp)
        assertEquals(1, second.p().inbox.count { it.kind == NoticeKind.RANK_UP })
        // Then rich enough for the next one.
        val third = second.withPlayer { it.copy(clock = Clock.at(9, 0), cash = 300_000) }.night()
        assertEquals(Rank.ENTREPRENEUR, third.p().rank)
        assertEquals(Rank.ENTREPRENEUR, third.night1().rankUp)
    }

    @Test
    fun theRankNeverFallsWhenNetWorthDrops() {
        val rich = world(cash = 300_000).night()
        assertEquals(Rank.ENTREPRENEUR, rich.p().rank)
        val poor = rich.withPlayer { it.copy(clock = Clock.at(9, 0), cash = 0, debt = 10_000) }.night()
        assertTrue(poor.netWorth("p1") < 0)
        assertEquals(Rank.ENTREPRENEUR, poor.p().rank)
        assertNull(poor.night1().rankUp)
    }

    @Test
    fun twoRanksInOneNightGiveTheHigherOnly() {
        val after = world(cash = 400_000).night()
        assertEquals(Rank.ENTREPRENEUR, after.p().rank)
        assertEquals(Rank.ENTREPRENEUR, after.night1().rankUp)
        assertEquals(
            listOf(listOf("ENTREPRENEUR", "250000")),
            after.p().inbox.filter { it.kind == NoticeKind.RANK_UP }.map { it.args },
        )
    }

    @Test
    fun villageTycoonEarnsTheTycoonPlaqueThatNight() {
        assertTrue(!Plaque.TYCOON.comingLater)
        val after = world(cash = 1_200_000).night()
        assertEquals(Rank.VILLAGE_TYCOON, after.p().rank)
        assertEquals(40, after.p().plaques[Plaque.TYCOON])
        assertEquals(listOf(Plaque.TYCOON), after.night1().plaques)
        assertEquals(Rank.VILLAGE_TYCOON, after.night1().rankUp)
        // Kept when the money goes.
        val later = after.withPlayer { it.copy(clock = Clock.at(9, 0), cash = 0) }.night()
        assertEquals(40, later.p().plaques[Plaque.TYCOON])
        assertEquals(Rank.VILLAGE_TYCOON, later.p().rank)
    }

    @Test
    fun theThresholdsAreTunableAndNeverInflated() {
        val base = world(cash = 20_000)
        val cheap = base.copy(
            priceIndexPermille = 2_000,
            tunables = base.tunables.copy(
                government = base.tunables.government.copy(
                    town = TownTunables(
                        rankPesos = TownTunables.DEFAULT_RANK_PESOS + (Rank.KNOWN_AT_MARKET to 10_000L),
                    ),
                ),
            ),
        ).night()
        assertEquals(Rank.KNOWN_AT_MARKET, cheap.p().rank)
    }

    @Test
    fun anAiNeighbourRanksWithoutANotice() {
        val solo = GameState.newSolo(seed = 3, role = Role.FARMER)
        val neighbour = solo.players.first { it.isNeighbor }
        val rich = solo.withPlayer(neighbour.id) { it.copy(cash = 70_000) }
        val after = rich.night()
        assertEquals(Rank.KNOWN_AT_MARKET, after.p(neighbour.id).rank)
        assertTrue(after.p(neighbour.id).inbox.none { it.kind == NoticeKind.RANK_UP })
    }

    @Test
    fun theRankIsSavedAndAVersion64SaveMigratesThenTheNextNightLiftsIt() {
        assertEquals(86, SaveCodec.CURRENT_VERSION)
        val ranked = world(cash = 60_000).night()
        assertEquals(DecodeResult.Ok(ranked, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(ranked)))
        // A version 64 save: no rank on any player, no town numbers.
        val rich = world(cash = 60_000)
        val root = Json.parseToJsonElement(SaveCodec.encode(rich)).jsonObject
        val state = root.getValue("state").jsonObject
        val oldPlayers = JsonArray((state.getValue("players") as JsonArray).map { JsonObject(it.jsonObject - "rank") })
        val old = JsonObject(
            root + ("version" to JsonPrimitive(64)) + ("state" to JsonObject(state + ("players" to oldPlayers))),
        )
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(64, loaded.fromVersion)
        assertEquals(Rank.NEWCOMER, loaded.state.p().rank)
        assertEquals(TownTunables(), loaded.state.tunables.government.town)
        assertEquals(Rank.KNOWN_AT_MARKET, loaded.state.night().p().rank)
    }
}
