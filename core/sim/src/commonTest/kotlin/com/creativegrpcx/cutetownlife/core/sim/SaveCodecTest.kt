package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class SaveCodecTest {
    private fun roundTrip(state: GameState): GameState {
        val result = SaveCodec.decode(SaveCodec.encode(state))
        assertIs<DecodeResult.Ok>(result)
        assertEquals(SaveCodec.CURRENT_VERSION, result.fromVersion)
        return result.state
    }

    @Test
    fun aFreshGameRoundTrips() {
        val state = GameState.new(seed = 42)
        assertEquals(state, roundTrip(state))
    }

    @Test
    fun aPlayedGameRoundTrips() {
        val state = GameState.new(seed = 7).copy(
            date = GameDate(31),
            rngState = -123_456_789,
            players = listOf(
                Player(
                    id = "p1",
                    name = "Nhick",
                    cash = 4_321,
                    stamina = 37,
                    inventory = Inventory.of(
                        ItemIds.TOMATO to 18L,
                        ItemIds.EGG to 12L,
                    ).add(ItemIds.TOMATO, 4, GameDate(30)),
                    iceBox = true,
                    clock = Clock.at(14, 35),
                    mustChooseWake = true,
                    role = Role.FARMER,
                    plots = listOf(
                        Plot.Empty,
                        Plot.Growing(ItemIds.RICE, daysGrown = 3, wateredToday = true, daysNeeded = 8, 28, 0),
                        Plot.Ready(ItemIds.EGGPLANT, daysNeeded = 5, yieldUnits = 16, regrowsLeft = 1),
                    ),
                    stall = Stall(
                        listOf(
                            StallListing(ItemIds.CORN, listOf(Batch(30, GameDate(29))), Tier.PREMIUM, Clock.at(6, 15)),
                        ),
                    ),
                    regulars = 12,
                    debt = 150,
                    unpaidRentDays = 2,
                    bedtime = Bedtime(Clock.at(22, 0), passedOut = false),
                    livestockPermit = true,
                    coopCapacity = 8,
                    penCapacity = 2,
                    animals = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 9, fedToday = true, happiness = 80)),
                    feedGrams = 1_800,
                    skillMilliXp = mapOf(Skill.FARMING to 43_750L, Skill.LABOR to 37_500L),
                    actionsToday = mapOf(XpAction.WATER to 31),
                ),
            ),
            wholesaleStock =
                Wholesale.openingStock(Balance.DEFAULT, Balance.DEFAULT.basePopulation) + (ItemIds.TOMATO to 7L),
            weather = Weather.RAIN,
            lastNight = NightSummary(
                night = GameDate(30),
                players = listOf(
                    PlayerNight(
                        playerId = "p1",
                        sales = listOf(StallSale("p1", ItemIds.CORN, Tier.FAIR, 40, 35, 2_100, 42)),
                        rent = 100,
                        spoiled = mapOf(ItemIds.TOMATO to 3L),
                    ),
                ),
                weatherTomorrow = Weather.RAIN,
            ),
        )
        assertEquals(state, roundTrip(state))
    }

    @Test
    fun aSaveFromBeforeTheFreeRolePermitKeepsItsPermitsAndNumbers() {
        // A world saved before CTL-402: a butcher who never bought the permit, one who did, the old defaults.
        val oldNumbers = Balance.DEFAULT.copy(
            livestock = LivestockTunables(pigletPrice = 2_500),
            stallCap = 60,
            vendorStartingCash = 6_000,
        )
        val old = GameState.newServer(seed = 3, humans = listOf(Role.BUTCHER, Role.BUTCHER), tunables = oldNumbers)
        val saved = old.copy(
            players = old.players.mapIndexed { i, p -> if (i == 0) p.copy(livestockPermit = false) else p },
        )
        val loaded = roundTrip(saved)
        assertEquals(listOf(false, true), loaded.players.take(2).map { it.livestockPermit })
        assertEquals(oldNumbers, loaded.tunables)
        // A version 1 save has no per-player clock; its butcher without the permit field still has none.
        val v1 = """{"version":1,"state":{"players":[{"id":"p1","name":"P","cash":9000,"role":"BUTCHER"}],""" +
            """"rngState":1}}"""
        val result = SaveCodec.decode(v1)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(false, result.state.players.single().livestockPermit)
    }

    @Test
    fun aSaveFromBeforeTheTunableSpreadKeepsFivePercent() {
        // A version 2 save has no spread in its tunables: it was played at ±5% and loads that way (CTL-404).
        val spread = listOf("wholesaleBuySurchargePercent", "wholesaleSellDiscountPercent")
        val envelope = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 5))).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - spread.toSet())
        val v2 = JsonObject(
            mapOf("version" to JsonPrimitive(2), "state" to JsonObject(state + ("tunables" to tunables))),
        ).toString()
        val result = SaveCodec.decode(v2)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(2, result.fromVersion)
        val old = Balance.DEFAULT.copy(wholesaleBuySurchargePercent = 5, wholesaleSellDiscountPercent = 5)
        assertEquals(old, result.state.tunables)
        assertEquals(12, roundTrip(GameState.new(seed = 5)).tunables.wholesaleSellDiscountPercent) // new worlds: 12%
    }

    @Test
    fun aSaveFromBeforeTheHouseholdBudgetKeepsBuyersWithoutOne() {
        // A version 3 save has no household budget in its tunables: its buyers never had one (CTL-405).
        val envelope = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 5))).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "householdSpendPerResident")
        val v3 = JsonObject(
            mapOf("version" to JsonPrimitive(3), "state" to JsonObject(state + ("tunables" to tunables))),
        ).toString()
        val result = SaveCodec.decode(v3)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(3, result.fromVersion)
        val old = Balance.DEFAULT.copy(householdSpendPerResident = SaveCodec.UNLIMITED_HOUSEHOLD_SPEND)
        assertEquals(old, result.state.tunables)
        assertEquals(600, roundTrip(GameState.new(seed = 5)).tunables.householdSpendPerResident) // new worlds
    }

    @Test
    fun aSaveFromBeforeEconomyEventsKeepsPlayingWithoutThem() {
        // A version 4 save has no event setting in its tunables: it loads with events Off (CTL-406).
        val envelope = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 5))).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "economyEvents")
        val v4 = JsonObject(
            mapOf("version" to JsonPrimitive(4), "state" to JsonObject(state + ("tunables" to tunables))),
        ).toString()
        val result = SaveCodec.decode(v4)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(4, result.fromVersion)
        assertEquals(Balance.DEFAULT.copy(economyEvents = EventFrequency.OFF), result.state.tunables)
        assertEquals(emptyList(), result.state.economyEvents)
        assertEquals(EventFrequency.NORMAL, roundTrip(GameState.new(seed = 5)).tunables.economyEvents) // new worlds
        // A world with events saves and loads them as they are.
        val withEvents = GameState.new(seed = 5).copy(
            economyEvents = listOf(EconomyEvent(EconomyEventKind.ANIMAL_DISEASE, 40, 14, 40, ItemIds.PORK, 37)),
            priceIndexPermille = 1_040,
        )
        assertEquals(withEvents, roundTrip(withEvents))
    }

    @Test
    fun aSaveFromBeforeSupplyContractsLoadsWithNone() {
        // A save written before CTL-511 has no contracts, no contract id and none of the contract tunables.
        val envelope = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 5))).jsonObject
        val state = envelope.getValue("state").jsonObject
        val contractTunables = Tunables.NAMES.filter { "ontract" in it }.toSet()
        val tunables = JsonObject(state.getValue("tunables").jsonObject - contractTunables)
        val old = JsonObject(
            envelope + ("state" to JsonObject(state - setOf("contracts", "nextContractId") + ("tunables" to tunables))),
        ).toString()
        val result = SaveCodec.decode(old)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(emptyList(), result.state.contracts)
        assertEquals(1, result.state.nextContractId)
        assertEquals(Balance.DEFAULT, result.state.tunables)
    }

    @Test
    fun aSaveFromBeforeTheWorldSeedRollsItsEventsFromItsStream() {
        // A save written before CTL-517 has no world seed: the stream's state as saved stands in for it, for good.
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        assertEquals(5, played.worldSeed)
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val old = JsonObject(envelope + ("state" to JsonObject(envelope.getValue("state").jsonObject - "worldSeed")))
        val result = SaveCodec.decode(old.toString())
        assertIs<DecodeResult.Ok>(result)
        assertEquals(played.rngState, result.state.worldSeed)
        assertEquals(played.copy(worldSeed = played.rngState), result.state)
        val loaded = reduce(result.state, Action.Sleep).state
        assertEquals(played.rngState, loaded.worldSeed)
        // CTL-850: the night's weather rolls from the world seed and the day, so an idle night leaves the game's
        // stream where it was (it used to move it, which this test checked); the world seed stays fixed either way.
        assertEquals(result.state.rngState, loaded.rngState)
    }

    @Test
    fun aVersion8SaveKeepsItsLivestockNumbersNested() {
        // Version 8 kept the livestock numbers at the top level of the tunables (CTL-609 nests them).
        val numbers = Balance.DEFAULT.copy(livestock = LivestockTunables(chickPrice = 150, porkYield = 30))
        val envelope = Json.parseToJsonElement(SaveCodec.encode(GameState.new(seed = 5, numbers))).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        // cornFeedPermille came later (CTL-801), so a version 8 save never had it.
        val old = tunables.getValue("livestock").jsonObject - "cornFeedPermille"
        val flat = JsonObject(tunables - setOf("livestock", "goals") + old)
        val v8 = JsonObject(
            mapOf("version" to JsonPrimitive(8), "state" to JsonObject(state + ("tunables" to flat))),
        ).toString()
        val result = SaveCodec.decode(v8)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(8, result.fromVersion)
        assertEquals(numbers, result.state.tunables)
        assertEquals(GoalTunables(), result.state.tunables.goals)
    }

    @Test
    fun theDateIsSavedAsItsDayNumber() {
        val text = SaveCodec.encode(GameState.new(seed = 1).copy(date = GameDate(31)))
        assertTrue("\"date\":31" in text, text)
        assertTrue("\"version\":${SaveCodec.CURRENT_VERSION}" in text, text)
    }

    // Version 0 is made up for this test: cash sat on the state, before players existed.
    private val versionZeroSave = """{"version":0,"state":{"date":3,"cash":900,"rngState":7}}"""

    private val moveCashIntoAPlayer: SaveMigration = { old ->
        val player = JsonObject(
            mapOf(
                "id" to JsonPrimitive("p1"),
                "name" to JsonPrimitive("Player"),
                "cash" to old.getValue("cash"),
            ),
        )
        JsonObject(old - "cash" + ("players" to JsonArray(listOf(player))))
    }

    @Test
    fun aVersionZeroSaveIsMigrated() {
        val result = SaveCodec.decode(versionZeroSave, mapOf(0 to moveCashIntoAPlayer), currentVersion = 1)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(0, result.fromVersion)
        assertEquals(GameDate(3), result.state.date)
        assertEquals(7, result.state.rngState)
        assertEquals(Player(id = "p1", name = "Player", cash = 900), result.state.players.single())
    }

    @Test
    fun anOldSaveWithoutAMigrationIsAnError() {
        assertEquals(DecodeResult.MissingMigration(0), SaveCodec.decode(versionZeroSave))
    }

    @Test
    fun aSaveFromANewerGameIsATypedError() {
        val current = SaveCodec.CURRENT_VERSION
        val newer = SaveCodec.encode(GameState.new(seed = 1))
            .replace("\"version\":$current", "\"version\":${current + 1}")
        assertEquals(DecodeResult.NewerVersion(version = current + 1, supported = current), SaveCodec.decode(newer))
    }

    @Test
    fun garbageIsCorruptNotACrash() {
        listOf("", "not json", "[]", """{"version":1}""", """{"version":1,"state":{"date":0}}""").forEach {
            assertIs<DecodeResult.Corrupt>(SaveCodec.decode(it), it)
        }
    }
}
