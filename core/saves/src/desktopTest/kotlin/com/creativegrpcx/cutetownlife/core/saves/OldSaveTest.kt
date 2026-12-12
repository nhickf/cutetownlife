package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.CollectionTunables
import com.creativegrpcx.cutetownlife.core.sim.CookingTunables
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.Engagement
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.FamilyTunables
import com.creativegrpcx.cutetownlife.core.sim.FestivalStallTunables
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundSeason
import com.creativegrpcx.cutetownlife.core.sim.Furnishings
import com.creativegrpcx.cutetownlife.core.sim.GoalKind
import com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.MiningTunables
import com.creativegrpcx.cutetownlife.core.sim.NewsTunables
import com.creativegrpcx.cutetownlife.core.sim.Offices
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Rate
import com.creativegrpcx.cutetownlife.core.sim.RelationshipTunables
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.Terminal
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.XpAction
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.goalProgress
import com.creativegrpcx.cutetownlife.core.sim.holdsRod
import com.creativegrpcx.cutetownlife.core.sim.middleHistory
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.sim.yesterdayMiddle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-502: a save the previous SaveCodec wrote still loads. `saves/world-v7.json` was written by the engine at version
 * 7 (the commit before CTL-507), `saves/world-v6.json` at version 6 (the commit before CTL-408): each a solo
 * farmer's world, seed 6, after 5 days with the neighbors playing. `saves/world-v8.json` was written at version 8
 * (the commit before CTL-609): a solo farmer's world, seed 6, on day 1 with the farmer in bed, created with chicks at
 * ₱150, 30 kg of pork a pig and coops for 10. `saves/world-v9.json` was written at version 9 (the commit before
 * CTL-701): a solo farmer's world, seed 6, the farmer's tomato planted on day 1, everyone asleep, now day 2.
 * `saves/world-v10.json` was written at version 10 (the commit before CTL-703) the same way. `saves/world-v11.json` was
 * written at version 11 (the commit before CTL-708): a solo fisher's world, seed 6, three Auto casts at the pond from
 * 06:00 on day 1 (7 kg of tilapia), everyone asleep, now day 2. `saves/world-v12.json` was written at version 12 (the
 * commit before CTL-819): a one-player world (`GameState.new`, seed 6), 20 kg of tomato bought wholesale on day 1,
 * asleep, now day 2. `saves/world-v13.json` was written at version 13 (the commit before CTL-821): a one-player world
 * (`GameState.new`, seed 6), asleep through day 1, now day 2; its tunables still carry `festivalDays` [14, 28].
 * `saves/world-v14.json` was written at version 14 (the commit before CTL-839) the same way: its mining tunables have
 * no `deepFindPercent` and `mineKgPercent` 1,564. `saves/world-v15.json` was written at version 15 (the commit before
 * CTL-843) the same way: no insurance tunables, and its player has no `insuredSeason` or `insuranceClaim`.
 * `saves/world-v16.json` was written at version 16 (the commit before CTL-825) the same way: `yesterdayMiddles` (day
 * 1's middles before the restock), no `middleHistory`. `saves/world-v17.json` was written at version 17 (the commit
 * before CTL-828) the same way: no house tunables, and its player has no `houseUpgrade2`. `saves/world-v18.json` is
 * version 18's (the commit before CTL-854) the same way: no furniture tunables, and its player has no `furniture`.
 * `saves/world-v23.json` is version 23's (the commit before CTL-880) the same way: no `daily` tunables, and its player
 * has no `daily` goals. `saves/world-v25.json` is version 25's (CTL-867's codec, written before CTL-886) the same way:
 * no `cooking` tunables. `saves/world-v26.json` is version 26's (CTL-886's codec, written before CTL-888) the same way:
 * no `storage` tunables, and its player has no `storage`. `saves/world-v27.json` is version 27's (CTL-888's codec, the
 * v26 fixture with its empty `storage` and the `storage` tunables added, before CTL-889): no `festivalFood` tunables,
 * and its player has no `boost`. `saves/world-v28.json` is version 28's (CTL-889's codec: the v27 fixture with the
 * `festivalFood` tunables and each player's `boost` added, before CTL-891): its two BRING requests have no `place` or
 * `storm`, and its request tunables no fix numbers. `saves/world-v29.json` is version 29's (CTL-891's codec: the v28
 * fixture written again, with a friendship with Teddy added, before CTL-894): its friendship has no `heartEventsSeen`,
 * its player no `heartEventOn`, and its tunables no `relationships`.
 * `saves/world-v31.json` is version 31's (CTL-899's codec: the v30 fixture with a `partner` (Ivy) and the dating
 * tunables added, before CTL-901): its player has no `engaged` or `bandsOrder`, and its relationships no ring numbers.
 * `saves/world-v32.json` is version 32's (CTL-901's codec: the v31 fixture with an engagement to Ivy (a fine ring, no
 * day set), a band order and the ring numbers added, before CTL-902): its player has no `spouse`, its engagement no
 * `day` or `place`, and its relationships no wedding numbers.
 * `saves/world-v37.json` is version 37's (CTL-918's codec: the v36 fixture read and written again, before CTL-924): its
 * cooking recipes are the five without the sweet rice cake and the seafood platter.
 * `saves/world-v38.json` is version 38's (CTL-924's codec: the v37 fixture read and written again, before CTL-926): no
 * `festivalStalls` in the state or the tunables, and its night summary's players no `festivalSales`.
 * `saves/world-v39.json` is version 39's (CTL-926's codec: the v38 fixture read and written again, before CTL-928): its
 * festival stall numbers have no `jewelerPercent`, and the junkshop's lists no gold bar or ruby.
 * `saves/world-v40.json` is version 40's (CTL-928's codec: the v39 fixture read and written again, before CTL-930): its
 * cooking recipes have no whole roast pig.
 * `saves/world-v41.json` is version 41's (the v40 fixture with CTL-930's migration applied, before CTL-932): no
 * `townProject` and no `government` tunables; it has built the quarry road already.
 * `saves/world-v42.json` is version 42's (the v41 fixture with CTL-932's migration applied, before CTL-934): no
 * `fundBook`; the fund holds ₱5,000 on Dry 2.
 * `saves/world-v43.json` is version 43's (the v42 fixture with CTL-934's migration applied, before CTL-936): no
 * `offices`, no player `office`, and the government tunables without CTL-936's numbers.
 * `saves/world-v44.json` is version 44's (the v43 fixture with CTL-936's migration applied, before CTL-938): no
 * `rates`, `pendingRates`, `proposal`, `nextProposalId`, `chosenProject` or `skippedOnce`, and the government tunables
 * without CTL-938's numbers.
 * `saves/world-v45.json` is version 45's (the v44 fixture with CTL-938's migration applied, before CTL-941): no `stories`,
 * no player `reporter` or `harvestMark`, and no `news` tunables.
 * `saves/world-v46.json` is version 46's (the v45 fixture with CTL-941's migration applied, before CTL-944): no
 * player `book` or `setsComplete`, and no `collection` tunables.
 * `saves/world-v47.json` is version 47's (the v46 fixture with CTL-944's migration applied, before CTL-947): no
 * `fiestaBudget`, `fiestaSpent`, `recall`, `recallAskers` or `lastElection`, no offices' `treasurer`, no Fund book
 * entry `approvedBy`, and the government tunables without CTL-947's numbers.
 * `saves/world-v48.json` is version 48's (the v47 fixture with CTL-947's migration applied, which writes nothing, before
 * CTL-949): no player `plaques`.
 * `saves/world-v49.json` is version 49's (the v48 fixture with CTL-949's migration applied, which writes nothing, before
 * CTL-950): no player `album` or `photosTaken`, no furniture `framed`, `framing` or `nextFrame`, no `photos` tunables.
 * `saves/world-v50.json` is version 50's (the v49 fixture with CTL-950's fields at their empty values, before CTL-951): no
 * `photoEntries`, `hallPhoto`, `dailyEntries` or `readerPhoto`, and the `photos` tunables without CTL-951's numbers.
 * `saves/world-v51.json` is version 51's (the v50 fixture with CTL-951's fields at their empty values, before CTL-956): no
 * `drama` tunables, and nobody `sick` or with a `doorLock`.
 * `saves/world-v56.json` is version 56's (the v55 fixture with CTL-965's migration applied, which writes nothing, before
 * CTL-967): no player `post`, `postShifts` or `postPayDue`, no `onDuty`, no night `postPay`, `watchOnDuty` or
 * `healthDeskOpen`, and the government tunables without CTL-967's numbers.
 */
class OldSaveTest {
    /**
     * Today's defaults as the fixtures up to v15 have them: written before CTL-851, with the worker's perk at 15 (now 19). A
     * save keeps the numbers it was created with.
     */
    private val savedDefaults = Balance.DEFAULT.copy(workerPayBonusPercent = 15)

    /**
     * The default numbers as every fixture has them: written before CTL-830, with ₱280 shifts, the ₱400 foreman, pens
     * for 2 pigs and the butcher's XP at 6 a feeding and 60 a butchering; and before CTL-832, with 15 XP a plot
     * planted, watered or harvested and 13 a fish landed. A save keeps the numbers it was created with.
     */
    private val beforeRolesEven = savedDefaults.copy(
        shiftRate = 280,
        foremanRate = 400,
        livestock = Balance.DEFAULT.livestock.copy(penCapacity = 2),
        xpPerAction = Balance.DEFAULT.xpPerAction + mapOf(
            XpAction.FEED to 6L,
            XpAction.BUTCHER to 60L,
            XpAction.PLANT to 15L,
            XpAction.WATER to 15L,
            XpAction.HARVEST to 15L,
            XpAction.CATCH to 13L,
        ),
    )

    /**
     * The default numbers as a save from before CTL-701 has them: no fish in the demand, the ₱415 budget; the v9 -> 10
     * migration gives its XP table the fishing actions at today's defaults.
     */
    private val beforeFishing = beforeRolesEven.copy(
        xpPerAction =
            beforeRolesEven.xpPerAction + (XpAction.CATCH to Balance.DEFAULT.xpPerAction.getValue(XpAction.CATCH)),
        villageDemand = Balance.DEFAULT.villageDemand.filterKeys { Catalog.item(it).category != ItemCategory.FISH },
        householdSpendPerResident = 415,
    )

    /** The default numbers as a fishing world saved before CTL-802 has them: catches land 4x the rolled grams. */
    private val beforeFishKgPercent = beforeRolesEven.copy(fishing = Balance.DEFAULT.fishing.copy(fishKgPercent = 400))

    /**
     * The numbers of a v11 save, written before CTL-803: no buyer for clay, silver ore, quartz or amethyst. The v39 -> 40
     * migration (CTL-928) adds the gold bar and the ruby to the junkshop's saved lists, the v54 -> 55 one (CTL-962) the
     * deep cave's gold ore, jade and fossils.
     */
    private val beforeMinedBuyers = beforeFishKgPercent.copy(
        mining = beforeFishKgPercent.mining.copy(
            hardwareBuys = listOf("stone", "gravel", "copper_bar", "iron_bar", "silver_bar"),
            junkshopBuys = listOf(
                "copper_ore",
                "iron_ore",
                "gold_bar",
                "ruby",
                "gold_ore",
                "jade",
                "shell_fossil",
                "fern_fossil",
            ),
            junkshopReducedGoods = beforeFishKgPercent.mining.junkshopReducedGoods,
            junkshopPricePercent = beforeFishKgPercent.mining.junkshopPricePercent,
        ),
    )

    /**
     * The drop multiplier as a save written before CTL-838 has it (v11 to v13 carry the mining tunables): every find
     * 2,350% of the units rolled; and, written before CTL-839, no deep floors' multiplier: the v14 -> 15 migration
     * gives it 100 (the deep floors find as they did). Older saves get the mining tunables at today's defaults from
     * their migration.
     */
    private fun Tunables.beforeMineKgResolve() =
        copy(mining = mining.copy(mineKgPercent = 2_350, deepFindPercent = 100))

    private fun load(fixture: String): LoadResult.Loaded {
        val text = checkNotNull(javaClass.getResource("/saves/$fixture")).readText()
        val fs = FakeFileSystem()
        val root = "/saves".toPath()
        fs.createDirectories(root / "slot-1")
        fs.write(root / "slot-1" / "world.json") { writeUtf8(text) }
        return assertIs<LoadResult.Loaded>(SaveStore(fs, root).load(1))
    }

    @Test
    fun aSaveFromThePreviousCodecVersionLoads() {
        // world-v91.json is world-v90.json as version 91 writes it (CTL-1032: the barber shop's starts, the police and
        // firefighter numbers).
        val loaded = load("world-v91.json")
        assertEquals(91, loaded.fromVersion)
        // A new codec version: write a fixture with the version before it, so "the previous version" stays tested.
        assertEquals(92, SaveCodec.CURRENT_VERSION, "add saves/world-v${SaveCodec.CURRENT_VERSION - 1}.json")
        assertEquals(GameDate(2), loaded.state.date)
        // The v91 -> 92 migration (CTL-1034): the Health and Tech unlock numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun theLateGameSaveLoads() {
        // CTL-1037: late-game-v92.json is LateGameSaveTest's world as version 92 wrote it: every optional system in use
        // at once (its comment lists them). Every later version must migrate it; keep this test as it is and add
        // what a migration sets below.
        val loaded = load("late-game-v92.json")
        assertEquals(92, loaded.fromVersion)
        val state = loaded.state
        assertEquals(GameDate(255), state.date)
        assertEquals(Holder.Player("p1"), state.offices.chief)
        assertTrue(state.proposal != null && state.recallAskers.isNotEmpty() && state.scandals.isNotEmpty())
        assertTrue(state.closedBuildings.isNotEmpty() && state.painsRunning.isNotEmpty())
        assertEquals(RequestKind.entries.toSet(), state.requests.map { it.kind }.toSet())
        assertEquals(2, state.fairEntries.size)
        assertTrue(state.board.isNotEmpty() && state.contracts.isNotEmpty() && state.stories.isNotEmpty())
        assertTrue(state.photoEntries.isNotEmpty() && state.contestEntries.isNotEmpty())
        assertTrue(state.dailyEntries.isNotEmpty())
        val luz = state.players.single { it.id == "p1" }
        assertEquals(2, luz.generation)
        assertTrue(luz.spouse?.movedIn == true && luz.pet != null && luz.driver != null && luz.vehicleOrder != null)
        assertTrue(luz.family.children.any { it.movedOut } && luz.family.children.any { it.chore != null })
        assertTrue(luz.leasedOut.isNotEmpty() && luz.fleet.isNotEmpty() && luz.loan != null)
        val away = state.players.single { it.id == "p3" }
        assertTrue(away.away != null && away.helpers != null && away.awayNights.isNotEmpty())
        val again = SaveCodec.decode(SaveCodec.encode(state))
        assertEquals(state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion90SaveLoads() {
        // world-v90.json is world-v89.json as version 90 writes it (CTL-1030: nothing new in the save).
        val loaded = load("world-v90.json")
        assertEquals(90, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v90 -> 91 migration (CTL-1032): the barber shop joins the saved town job starts, the police and
        // firefighter numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion89SaveLoads() {
        // world-v89.json is world-v88.json as version 89 writes it (CTL-1028: Carmen and Rudy, the fair's scores).
        val loaded = load("world-v89.json")
        assertEquals(89, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v89 -> 90 migration (CTL-1030): upkeep at its defaults, nothing closed.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.closedBuildings.isEmpty())
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion88SaveLoads() {
        // world-v88.json is world-v87.json as version 88 writes it (CTL-1026: an empty ring, no clean-up, no quota).
        val loaded = load("world-v88.json")
        assertEquals(88, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v88 -> 89 migration (CTL-1028): Carmen and Rudy join the saved fair villagers, the scores at defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.fairEntries.isEmpty())
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion87SaveLoads() {
        // world-v87.json is world-v86.json as version 87 writes it (CTL-1025: no franchise cap, no traffic running).
        val loaded = load("world-v87.json")
        assertEquals(87, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v87 -> 88 migration (CTL-1026): an empty ring, no clean-up, no quota, nothing mined today.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.minedKg.isEmpty())
        assertTrue(loaded.state.cleanUpJoins.isEmpty())
        assertNull(loaded.state.cleanUntil)
        assertFalse(loaded.state.quarryQuota)
        assertTrue(loaded.state.players.all { it.mining.minedGramsToday == 0L })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion86SaveLoads() {
        // world-v86.json is world-v85.json as version 86 writes it (CTL-1024: the City projects, pains on, none running).
        val loaded = load("world-v86.json")
        assertEquals(86, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v86 -> 87 migration (CTL-1025): no franchise cap, no traffic running, trafficCapNights at its default.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertFalse(loaded.state.franchiseCap)
        assertNull(loaded.state.trafficSince)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion85SaveLoads() {
        // world-v85.json is world-v84.json as version 85 writes it (CTL-1023: the photo XP numbers, no photo XP today).
        val loaded = load("world-v85.json")
        assertEquals(85, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v85 -> 86 migration (CTL-1024): the City projects join the projects and the order, pains on, none running.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val government = loaded.state.tunables.government
        assertEquals(GovernmentTunables.CITY_PROJECTS.keys.toList(), government.projectOrder.takeLast(3))
        assertTrue(government.town.pains.enabled)
        assertTrue(loaded.state.painsRunning.isEmpty())
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion84SaveLoads() {
        // world-v84.json is world-v83.json as version 84 writes it (CTL-1022: the kariton's and bicycle's rows
        // rain-slowed, 150%).
        val loaded = load("world-v84.json")
        assertEquals(84, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v84 -> 85 migration (CTL-1023): the photo XP numbers at their defaults, no photo XP today, saved XP kept.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.photoXpToday == 0 })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion83SaveLoads() {
        // world-v83.json is world-v82.json as version 83 writes it (CTL-1021: no request from a player).
        val loaded = load("world-v83.json")
        assertEquals(83, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v83 -> 84 migration (CTL-1022): the kariton's and the bicycle's rows rain-slowed, 150%.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val vehicles = loaded.state.tunables.government.town.vehicles
        assertTrue(vehicles.table.getValue(VehicleKind.BICYCLE).rainSlowed)
        assertTrue(vehicles.table.getValue(VehicleKind.KARITON).rainSlowed)
        assertEquals(150, vehicles.rainSlowPercent)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion82SaveLoads() {
        // world-v82.json is world-v81.json as version 82 writes it (CTL-1018: the repair numbers in the request
        // tunables, no repair on the board).
        val loaded = load("world-v82.json")
        assertEquals(82, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v82 -> 83 migration (CTL-1021): no request from a player.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.requests.none { it.fromPlayer != null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion81SaveLoads() {
        // world-v81.json is world-v80.json as version 81 writes it (CTL-1017: nobody enrolled, nothing built, the trades
        // numbers in the furniture tunables).
        val loaded = load("world-v81.json")
        assertEquals(81, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v81 -> 82 migration (CTL-1018): the repair numbers at their defaults, no repair on the board.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.requests.none { it.kind == RequestKind.REPAIR })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion80SaveLoads() {
        // world-v80.json is world-v79.json as version 80 writes it (CTL-1014: the haul numbers in the request tunables,
        // no haul on the board).
        val loaded = load("world-v80.json")
        assertEquals(80, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v80 -> 81 migration (CTL-1017): nobody enrolled, nothing built, the trades numbers at their defaults and
        // the workbench for sale.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.trades == null && it.furniture.built.isEmpty() })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion79SaveLoads() {
        // world-v79.json is world-v78.json as version 79 writes it (CTL-1013: no lease offers, spares or tricycles
        // leased out, the boundary and fleet numbers in the vehicle tunables).
        val loaded = load("world-v79.json")
        assertEquals(79, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v79 -> 80 migration (CTL-1014): no haul on the board, the haul numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.requests.none { it.kind == RequestKind.HAUL || it.pickedUp || it.to != null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion78SaveLoads() {
        // world-v78.json is world-v77.json as version 78 writes it (CTL-1012: no hired driver, the driver's numbers in
        // the vehicle tunables).
        val loaded = load("world-v78.json")
        assertEquals(78, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v78 -> 79 migration (CTL-1013): no lease offers, spares or tricycles leased out, the boundary and fleet
        // numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.leaseOffers.isEmpty())
        assertTrue(loaded.state.players.all { it.fleet.isEmpty() && it.leasedOut.isEmpty() && it.driver == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion77SaveLoads() {
        // world-v77.json is world-v76.json as version 77 writes it (CTL-1011: no route franchise, no trips today, the
        // jeepney numbers in the vehicle tunables).
        val loaded = load("world-v77.json")
        assertEquals(77, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v77 -> 78 migration (CTL-1012): nobody has a hired driver, the driver's numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.driver == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion76SaveLoads() {
        // world-v76.json is world-v75.json as version 76 writes it (CTL-1010: nothing on order, the multicab's and the
        // jeepney's rows and the professional test's numbers in the vehicle tunables).
        val loaded = load("world-v76.json")
        assertEquals(76, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v76 -> 77 migration (CTL-1011): nobody holds a route franchise, no trips driven, the jeepney numbers at
        // their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.routeFranchise == null && it.tripsToday.isEmpty() })
        assertTrue(loaded.state.players.all { it.vehicleOrder == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion75SaveLoads() {
        // world-v75.json is world-v74.json as version 75 writes it (CTL-1008: no franchise, an empty terminal, the
        // transport numbers in the vehicle tunables).
        val loaded = load("world-v75.json")
        assertEquals(75, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v75 -> 76 migration (CTL-1010): the multicab's and the jeepney's rows join the saved table, the
        // professional test's numbers at their defaults, nothing on order.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.vehicleOrder == null })
        assertTrue(loaded.state.players.all { it.franchise == null })
        assertEquals(Terminal(), loaded.state.terminal)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion73SaveLoads() {
        // world-v73.json is world-v72.json as version 73 writes it (CTL-1004: nobody leasing, the motor rows in the
        // vehicle table, fuelHikePercent 130).
        val loaded = load("world-v73.json")
        assertEquals(73, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v73 -> 74 migration (CTL-1005): nothing broken, the breakdown, mechanic and storm numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { p -> p.vehicles.values.none { it.broken } })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion72SaveLoads() {
        // world-v72.json is world-v71.json as version 72 writes it (CTL-1003: nobody licensed or tested, the license
        // numbers in the vehicle tunables).
        val loaded = load("world-v72.json")
        assertEquals(72, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v72 -> 73 migration (CTL-1004): nobody leasing, the motor rows join the vehicle table, fuelHikePercent 130.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.lease == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion71SaveLoads() {
        // world-v71.json is world-v70.json as version 71 writes it (CTL-1002: no vehicles, on foot, the vehicle table).
        val loaded = load("world-v71.json")
        assertEquals(71, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v71 -> 72 migration (CTL-1003): nobody licensed or tested, the license numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.license == null && it.licenseTestedOn == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion70SaveLoads() {
        // world-v70.json is world-v69.json as version 70 writes it (CTL-1001: each player's vehicle null, the bicycle's
        // numbers in the vehicle tunables).
        val loaded = load("world-v70.json")
        assertEquals(70, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v70 -> 71 migration (CTL-1002): no vehicles, on foot, the vehicle table at its defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.vehicles.isEmpty() && it.riding == null })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion69SaveLoads() {
        // world-v69.json is world-v68.json as version 69 writes it (CTL-1000's routes at their defaults).
        val loaded = load("world-v69.json")
        assertEquals(69, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v69 -> 70 migration (CTL-1001): nobody owns a vehicle, the vehicle numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.vehicles.isEmpty() })
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion68SaveLoads() {
        // world-v68.json is world-v67.json as version 68 writes it (CTL-998's fields at their defaults: no fair entries).
        val loaded = load("world-v68.json")
        assertEquals(68, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v68 -> 69 migration (CTL-1000): the routes at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion67SaveLoads() {
        // world-v67.json is world-v66.json as version 67 writes it (CTL-997's legacy rows, no legacy donors).
        val loaded = load("world-v67.json")
        assertEquals(67, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v67 -> 68 migration (CTL-998): no fair entries, never won, the fair's numbers at their defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertEquals(emptyList(), loaded.state.fairEntries)
        assertNull(loaded.state.fairWonOn)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion66SaveLoads() {
        // world-v66.json is world-v65.json as version 66 writes it (CTL-995's fields at their defaults: a Village).
        val loaded = load("world-v66.json")
        assertEquals(66, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v66 -> 67 migration (CTL-997): the legacy rows join the saved projects and order, no legacy donors.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertEquals(emptyMap(), loaded.state.legacyDonors)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion65SaveLoads() {
        // world-v65.json is world-v64.json as version 65 writes it (CTL-994's fields at their defaults: Newcomers).
        val loaded = load("world-v65.json")
        assertEquals(65, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v65 -> 66 migration (CTL-995): a Village since day 1 at the normal pace, the town numbers at their defaults.
        assertEquals(TownLevel.VILLAGE, loaded.state.townLevel)
        assertEquals(1, loaded.state.townLevelSince)
        assertEquals(GrowthPace.NORMAL, loaded.state.growthPace)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion64SaveLoads() {
        // world-v64.json is world-v63.json as version 64 writes it (CTL-989's field at its default: no board trades).
        val loaded = load("world-v64.json")
        assertEquals(64, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v64 -> 65 migration (CTL-994): everyone a Newcomer, the town numbers at their defaults.
        assertTrue(loaded.state.players.all { it.rank == Rank.NEWCOMER })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion63SaveLoads() {
        // world-v63.json is world-v62.json as version 63 writes it (CTL-980's fields at their defaults).
        val loaded = load("world-v63.json")
        assertEquals(63, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v63 -> 64 migration (CTL-989): no board trades today.
        assertTrue(loaded.state.players.all { it.boardTradesToday.isEmpty() })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion62SaveLoads() {
        // world-v62.json is world-v61.json as version 62 writes it (CTL-979's field at its default: nobody away).
        val loaded = load("world-v62.json")
        assertEquals(62, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v62 -> 63 migration (CTL-980): no helpers, no away nights, no last listing, the helper numbers' defaults.
        assertTrue(loaded.state.players.all { it.helpers == null && it.awayNights.isEmpty() && it.lastListed == null })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion61SaveLoads() {
        // world-v61.json is world-v60.json as version 61 writes it (CTL-978's fields at their defaults: no device ids,
        // looks or pronouns, no host, no bans, 8 seats).
        val loaded = load("world-v61.json")
        assertEquals(61, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v61 -> 62 migration (CTL-979): nobody away.
        assertTrue(loaded.state.players.all { it.away == null })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion60SaveLoads() {
        // world-v60.json is world-v59.json as version 60 writes it (CTL-973's fields at their defaults: generation 1,
        // no elders, lastChildNumber 0, the family's three retire numbers).
        val loaded = load("world-v60.json")
        assertEquals(60, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v60 -> 61 migration (CTL-978): no device ids, looks or pronouns, no host, no bans, 8 seats.
        assertTrue(loaded.state.players.all { it.deviceId == null && it.look.isEmpty() && it.pronoun == null })
        assertNull(loaded.state.hostDeviceId)
        assertTrue(loaded.state.banned.isEmpty())
        assertEquals(8, loaded.state.maxPlayers)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion59SaveLoads() {
        // world-v59.json is world-v58.json as version 59 writes it (CTL-971's fields at their defaults: the family's
        // ownLifeReputation and letterPesos, the child's future and movedOutOn null).
        val loaded = load("world-v59.json")
        assertEquals(59, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v59 -> 60 migration (CTL-973): generation 1, no elders, no child number set aside, the three retire
        // numbers at their defaults.
        val p1 = loaded.state.players.first { it.id == "p1" }
        assertEquals(1, p1.generation)
        assertNull(p1.elders)
        assertEquals(0, p1.family.lastChildNumber)
        assertEquals(FamilyTunables(), loaded.state.tunables.family)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion58SaveLoads() {
        val loaded = load("world-v58.json")
        assertEquals(58, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v58 -> 59 migration (CTL-971): no child has a future or moved out, the family's new numbers at their
        // defaults.
        assertEquals(FamilyTunables(), loaded.state.tunables.family)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion57SaveLoads() {
        val loaded = load("world-v57.json")
        assertEquals(57, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v57 -> 58 migration (CTL-969): the crafting recipes and the festival stalls' crafted pools at their
        // defaults.
        assertEquals(RelationshipTunables(), loaded.state.tunables.relationships)
        assertEquals(FestivalStallTunables(), loaded.state.tunables.festivalStalls)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion56SaveLoads() {
        val loaded = load("world-v56.json")
        assertEquals(56, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v56 -> 57 migration (CTL-967): nobody holds a post, no post shifts or pay due, nobody on duty, the
        // government's post numbers at their defaults.
        assertEquals(GovernmentTunables(), loaded.state.tunables.government)
        assertEquals(true, loaded.state.players.all { it.post == null && it.postShifts == 0 && it.postPayDue == 0L })
        assertEquals(emptyMap(), loaded.state.onDuty)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion55SaveLoads() {
        val loaded = load("world-v55.json")
        assertEquals(55, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v55 -> 56 migration (CTL-965): the fire numbers at their defaults, nobody scorched, no extinguisher, nobody
        // has cooked.
        assertEquals(DramaTunables(), loaded.state.tunables.drama)
        assertEquals(true, loaded.state.players.all { it.scorched == null && !it.extinguisher && it.cookedOn == null })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion54SaveLoads() {
        val loaded = load("world-v54.json")
        assertEquals(54, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v54 -> 55 migration (CTL-962): the deep cave's floors, bands, junkshop goods and gold smelt; the miner
        // brain's brainMaxFloor 20.
        assertEquals(40, loaded.state.tunables.mining.floors)
        assertEquals(listOf(1, 11, 15, 21, 31), loaded.state.tunables.mining.floorBands.map { it.fromFloor })
        assertEquals(20, loaded.state.tunables.mining.brainMaxFloor)
        assertEquals(MiningTunables(), loaded.state.tunables.mining)
        // Through v52 -> 53 (CTL-957), which v54 wrote too: no FIND requests, the drama's lost-thing numbers at their defaults.
        assertEquals(DramaTunables(), loaded.state.tunables.drama)
        assertEquals(true, loaded.state.requests.none { it.kind == RequestKind.FIND })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion51SaveLoads() {
        val loaded = load("world-v51.json")
        assertEquals(51, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v51 -> 52 migration (CTL-956): the drama numbers at their defaults, nobody sick, no door lock.
        assertEquals(DramaTunables(), loaded.state.tunables.drama)
        assertEquals(true, loaded.state.players.all { it.sick == null && !it.doorLock })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion50SaveLoads() {
        val loaded = load("world-v50.json")
        assertEquals(50, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v50 -> 51 migration (CTL-951): no photo entries, nothing at the Hall or the Daily, the photo numbers at
        // their defaults.
        assertEquals(true, loaded.state.photoEntries.isEmpty() && loaded.state.dailyEntries.isEmpty())
        assertEquals(null, loaded.state.hallPhoto)
        assertEquals(null, loaded.state.readerPhoto)
        assertEquals(true, loaded.state.players.all { it.album.isEmpty() && it.ribbons.isEmpty() })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion49SaveLoads() {
        val loaded = load("world-v49.json")
        assertEquals(49, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v49 -> 50 migration (CTL-950): empty albums, no frames made or on order, the photo numbers at defaults.
        assertEquals(true, loaded.state.players.all { it.album.isEmpty() && it.photosTaken == 0 })
        assertEquals(
            true,
            loaded.state.players.all { it.furniture.framed.isEmpty() && it.furniture.framing.isEmpty() },
        )
        assertEquals(mapOf(FurnitureKind.PLANT to 1), loaded.state.players.single().furniture.box)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion48SaveLoads() {
        val loaded = load("world-v48.json")
        assertEquals(48, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v48 -> 49 migration (CTL-949): no plaques for anyone.
        assertEquals(true, loaded.state.players.all { it.plaques.isEmpty() })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion47SaveLoads() {
        val loaded = load("world-v47.json")
        assertEquals(47, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v47 -> 48 migration (CTL-947): a fiesta budget of 0, nothing spent, Carmen Treasurer, no recall or askers,
        // no election kept, the government's new numbers at their defaults.
        assertEquals(0L, loaded.state.fiestaBudget)
        assertEquals(null, loaded.state.fiestaSpent)
        assertEquals(Holder.Villager("carmen"), loaded.state.offices.treasurer)
        assertEquals(null, loaded.state.recall)
        assertEquals(true, loaded.state.recallAskers.isEmpty())
        assertEquals(null, loaded.state.lastElection)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion46SaveLoads() {
        val loaded = load("world-v46.json")
        assertEquals(46, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v46 -> 47 migration (CTL-944): an empty book, no sets complete, the collection numbers at their defaults.
        assertEquals(true, loaded.state.players.all { it.book.isEmpty() && it.setsComplete.isEmpty() })
        assertEquals(CollectionTunables(), loaded.state.tunables.collection)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion45SaveLoads() {
        val loaded = load("world-v45.json")
        assertEquals(45, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v45 -> 46 migration (CTL-941): nobody a reporter, no stories, the news numbers at their defaults, the
        // harvest mark at what each player had harvested; the council's rates kept.
        assertEquals(true, loaded.state.players.none { it.reporter != null })
        assertEquals(emptyList(), loaded.state.stories)
        assertEquals(NewsTunables(), loaded.state.tunables.news)
        assertEquals(true, loaded.state.players.all { it.harvestMark == it.tally.harvestedKg })
        assertEquals(Rate.entries.associateWith { 100 }, loaded.state.rates)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion44SaveLoads() {
        val loaded = load("world-v44.json")
        assertEquals(44, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v44 -> 45 migration (CTL-938): every rate at 100%, nothing pending, no proposal, nothing chosen or
        // skipped, the government's new numbers at their defaults; the offices and the road kept.
        assertEquals(Rate.entries.associateWith { 100 }, loaded.state.rates)
        assertEquals(emptyMap(), loaded.state.pendingRates)
        assertEquals(null, loaded.state.proposal)
        assertEquals(1, loaded.state.nextProposalId)
        assertEquals(null, loaded.state.chosenProject)
        assertEquals(emptySet(), loaded.state.skippedOnce)
        assertEquals(Holder.Villager("rosa"), loaded.state.offices.chief)
        assertEquals(setOf(TownProject.QUARRY_ROAD), loaded.state.projects)
        assertEquals(GovernmentTunables(), loaded.state.tunables.government)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion43SaveLoads() {
        val loaded = load("world-v43.json")
        assertEquals(43, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v43 -> 44 migration (CTL-936): Chief Rosa and Councilors Ben, Iris and Dante to Cool 28, nobody filed,
        // nobody in office; the Fund book and the road kept.
        assertEquals(
            Offices(
                chief = Holder.Villager("rosa"),
                council = listOf(Holder.Villager("ben"), Holder.Villager("iris"), Holder.Villager("dante")),
                termEnds = 112,
            ),
            loaded.state.offices,
        )
        assertEquals(null, loaded.state.players.single().office)
        assertEquals(FundBook(FundSeason(firstDay = 1, opening = 5_000)), loaded.state.fundBook)
        assertEquals(setOf(TownProject.QUARRY_ROAD), loaded.state.projects)
        assertEquals(GovernmentTunables(), loaded.state.tunables.government)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion42SaveLoads() {
        val loaded = load("world-v42.json")
        assertEquals(42, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v42 -> 43 migration (CTL-934): an empty Fund book whose season (Dry, from day 1) opens at the fund.
        assertEquals(FundBook(FundSeason(firstDay = 1, opening = 5_000)), loaded.state.fundBook)
        assertEquals(5_000, loaded.state.villageFund)
        assertEquals(setOf(TownProject.QUARRY_ROAD), loaded.state.projects)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion41SaveLoads() {
        val loaded = load("world-v41.json")
        assertEquals(41, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v41 -> 42 migration (CTL-932): the child and the built road kept; no project running, the government
        // numbers at their defaults.
        assertEquals("Luz", loaded.state.players.single().family.children.single().name)
        assertEquals(setOf(TownProject.QUARRY_ROAD), loaded.state.projects)
        assertEquals(null, loaded.state.townProject)
        assertEquals(GovernmentTunables(), loaded.state.tunables.government)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion40SaveLoads() {
        val loaded = load("world-v40.json")
        assertEquals(40, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v40 -> 41 migration (CTL-930): the child kept; the whole roast pig's recipe joins the saved ones.
        assertEquals("Luz", loaded.state.players.single().family.children.single().name)
        assertEquals(
            CookingTunables.ROAST_RECIPES.getValue(ItemIds.WHOLE_ROAST_PIG),
            loaded.state.tunables.cooking.recipes[ItemIds.WHOLE_ROAST_PIG],
        )
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion39SaveLoads() {
        val loaded = load("world-v39.json")
        assertEquals(39, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v39 -> 40 migration (CTL-928): the child kept; the jeweler at 150%, the junkshop buys gold bars and rubies.
        assertEquals("Luz", loaded.state.players.single().family.children.single().name)
        assertEquals(150, loaded.state.tunables.festivalStalls.jewelerPercent)
        assertTrue(ItemIds.GOLD_BAR in loaded.state.tunables.mining.junkshopBuys)
        assertTrue(ItemIds.RUBY in loaded.state.tunables.mining.junkshopReducedGoods)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion38SaveLoads() {
        val loaded = load("world-v38.json")
        assertEquals(38, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v38 -> 39 migration (CTL-926): the child kept; the festival stall numbers at their defaults, none rented.
        assertEquals("Luz", loaded.state.players.single().family.children.single().name)
        assertEquals(FestivalStallTunables(), loaded.state.tunables.festivalStalls)
        assertEquals(emptyList(), loaded.state.festivalStalls)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion37SaveLoads() {
        val loaded = load("world-v37.json")
        assertEquals(37, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v37 -> 38 migration (CTL-924): the child kept; the sweet rice cake's and the seafood platter's recipes
        // join the five the save had (and v40 -> 41's whole roast pig, CTL-930).
        assertEquals("Luz", loaded.state.players.single().family.children.single().name)
        assertEquals(
            CookingTunables.PANTRY_RECIPES.keys + CookingTunables.ROAST_RECIPES.keys,
            loaded.state.tunables.cooking.recipes.keys - FIVE_RECIPES,
        )
        assertEquals(Balance.DEFAULT.cooking, loaded.state.tunables.cooking)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion36SaveLoads() {
        val loaded = load("world-v36.json")
        assertEquals(36, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v36 -> 37 migration (CTL-918): the child kept, with no school skills, never taught and no chore; the
        // school numbers at their defaults.
        val child = loaded.state.players.single().family.children.single()
        assertEquals("Luz", child.name)
        assertEquals(emptyMap(), child.skills)
        assertNull(child.taughtOn)
        assertNull(child.chore)
        assertEquals(Balance.DEFAULT.family, loaded.state.tunables.family)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion35SaveLoads() {
        val loaded = load("world-v35.json")
        assertEquals(35, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v35 -> 36 migration (CTL-915): the pet kept; no children, nobody expecting, the family numbers at their
        // defaults.
        val player = loaded.state.players.single()
        assertEquals("Bantay", player.pet?.name)
        assertEquals(Family(), player.family)
        assertEquals(Balance.DEFAULT.family, loaded.state.tunables.family)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion34SaveLoads() {
        val loaded = load("world-v34.json")
        assertEquals(34, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v34 -> 35 migration (CTL-907): the spouse and the chore kept; no pet, no stray offered or answered, the
        // pet numbers at their defaults (the stray comes the next morning: play day 3).
        val player = loaded.state.players.single()
        assertEquals(Chore.WATER_CROPS, player.spouse?.chore)
        assertNull(player.pet)
        assertNull(player.strayOffer)
        assertFalse(player.strayAnswered)
        assertEquals(Balance.DEFAULT.pets, loaded.state.tunables.pets)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertEquals(Family(), player.family)
    }

    @Test
    fun aVersion33SaveLoads() {
        val loaded = load("world-v33.json")
        assertEquals(33, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v33 -> 34 migration (CTL-905): the spouse kept, moved in, no chore asked, no morning, choreHour the
        // default.
        val player = loaded.state.players.single()
        assertEquals(Spouse("ivy", since = GameDate(1), ring = RingTier.FINE, movedIn = true), player.spouse)
        assertNull(player.spouse?.chore)
        assertNull(player.morning)
        assertEquals(Balance.DEFAULT.relationships, loaded.state.tunables.relationships)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion32SaveLoads() {
        val loaded = load("world-v32.json")
        assertEquals(32, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v32 -> 33 migration (CTL-902): the engagement and the band order kept, no wedding day set, nobody
        // married, the wedding numbers the defaults.
        val player = loaded.state.players.single()
        assertEquals("ivy", player.partner?.villagerId)
        assertEquals(Engagement("ivy", RingTier.FINE, since = GameDate(2)), player.engaged)
        assertEquals(2, player.bandsOrder)
        assertNull(player.spouse)
        assertEquals(Balance.DEFAULT.relationships, loaded.state.tunables.relationships)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion31SaveLoads() {
        val loaded = load("world-v31.json")
        assertEquals(31, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v31 -> 32 migration (CTL-901): the partner kept, nobody engaged, no bands ordered, the ring numbers the
        // defaults.
        val player = loaded.state.players.single()
        assertEquals("ivy", player.partner?.villagerId)
        assertNull(player.engaged)
        assertNull(player.bandsOrder)
        assertEquals(Balance.DEFAULT.relationships, loaded.state.tunables.relationships)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion30SaveLoads() {
        val loaded = load("world-v30.json")
        assertEquals(30, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v30 -> 31 migration (CTL-899): the heart event seen kept, nobody dating, the dating numbers the defaults.
        val player = loaded.state.players.single()
        assertEquals(setOf(2), player.friendship.getValue("teddy").heartEventsSeen)
        assertEquals(2, player.heartEventOn)
        assertNull(player.partner)
        assertEquals(Balance.DEFAULT.relationships, loaded.state.tunables.relationships)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion29SaveLoads() {
        val loaded = load("world-v29.json")
        assertEquals(29, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v29 -> 30 migration (CTL-894): no heart event seen or played, the relationship numbers at the defaults.
        val teddy = loaded.state.players.single().friendship.getValue("teddy")
        assertEquals(250, teddy.points)
        assertTrue(teddy.heartEventsSeen.isEmpty())
        assertTrue(loaded.state.players.all { it.heartEventOn == null })
        assertEquals(Balance.DEFAULT.relationships, loaded.state.tunables.relationships)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion28SaveLoads() {
        val loaded = load("world-v28.json")
        assertEquals(28, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v28 -> 29 migration (CTL-891): the saved requests are BRINGs with no place, the fix numbers the defaults.
        assertEquals(listOf(RequestKind.BRING, RequestKind.BRING), loaded.state.requests.map { it.kind })
        assertTrue(loaded.state.requests.all { it.place == null && !it.storm })
        assertEquals(Balance.DEFAULT.requests, loaded.state.tunables.requests)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion27SaveLoads() {
        val loaded = load("world-v27.json")
        assertEquals(27, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v27 -> 28 migration (CTL-889): nobody Refreshed, the food-cart numbers at the defaults.
        assertTrue(loaded.state.players.all { it.boost == null })
        assertEquals(Balance.DEFAULT.festivalFood, loaded.state.tunables.festivalFood)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion26SaveLoads() {
        val loaded = load("world-v26.json")
        assertEquals(26, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v26 -> 27 migration (CTL-888): empty storage, the storage numbers at the defaults.
        assertTrue(loaded.state.players.all { it.storage == Inventory() })
        assertEquals(Balance.DEFAULT.storage, loaded.state.tunables.storage)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion25SaveLoads() {
        val loaded = load("world-v25.json")
        assertEquals(25, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v25 -> 26 migration (CTL-886): the cooking numbers at the defaults.
        assertEquals(Balance.DEFAULT.cooking, loaded.state.tunables.cooking)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion24SaveLoads() {
        val loaded = load("world-v24.json")
        assertEquals(24, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v24 -> 25 migration (CTL-867): no contest entries, no ribbons, the contest numbers at the defaults.
        assertTrue(loaded.state.contestEntries.isEmpty())
        assertTrue(loaded.state.players.all { it.ribbons.isEmpty() })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion23SaveLoads() {
        val loaded = load("world-v23.json")
        assertEquals(23, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v23 -> 24 migration (CTL-880): nobody has Today's goals yet (they roll before the first action), and
        // their numbers are the defaults.
        assertTrue(loaded.state.players.all { it.daily == null })
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertEquals(3, reduce(loaded.state, Action.Wait(1)).state.players.first().daily?.goals?.size)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion22SaveLoads() {
        val loaded = load("world-v22.json")
        assertEquals(22, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v22 -> 23 migration (CTL-865): no requests yet, their numbers at the defaults.
        assertTrue(loaded.state.requests.isEmpty())
        assertEquals(1, loaded.state.nextRequestId)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion21SaveLoads() {
        val loaded = load("world-v21.json")
        assertEquals(21, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v21 -> 22 migration (CTL-881): the old default corn (1,400) becomes 2,000, so the numbers are today's.
        assertEquals(2_000, loaded.state.tunables.livestock.cornFeedPermille)
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion20SaveLoads() {
        val loaded = load("world-v20.json")
        assertEquals(20, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v20 -> 21 migration (CTL-862): friendship numbers at their defaults, nobody met, reputation 0.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.friendship.isEmpty() && it.reputation == 0 })
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion19SaveLoads() {
        val loaded = load("world-v19.json")
        assertEquals(19, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v19 -> 20 migration (CTL-858): an empty inbox, no read marks.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.inbox.isEmpty() && it.noticesReadUpTo.isEmpty() })
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion18SaveLoads() {
        val loaded = load("world-v18.json")
        assertEquals(18, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v18 -> 19 migration (CTL-854): furniture prices at their defaults, the starter bed and chest placed.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.furniture == Furnishings.starter(0) })
    }

    @Test
    fun aVersion17SaveLoads() {
        val loaded = load("world-v17.json")
        assertEquals(17, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v17 -> 18 migration (CTL-828): house upgrade 2's numbers at their defaults, nobody has it.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        assertTrue(loaded.state.players.none { it.houseUpgrade2 })
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion16SaveLoads() {
        val loaded = load("world-v16.json")
        assertEquals(16, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // Written after CTL-851: today's defaults.
        assertEquals(Balance.DEFAULT, loaded.state.tunables)
        // The v16 -> 17 migration (CTL-825): the history starts from yesterday's middle (the fixture's tomato ₱44),
        // and today's middle goes in last.
        val tomato = loaded.state.middleHistory(ItemIds.TOMATO)
        assertEquals(listOf(44L, loaded.state.wholesaleMiddle(ItemIds.TOMATO)), tomato)
        assertEquals(44L, loaded.state.yesterdayMiddle(ItemIds.TOMATO))
        assertEquals(Wholesale.goods(loaded.state.tunables), loaded.state.middleHistory.keys)
        // The next night adds a day.
        val night = reduce(loaded.state, Action.Sleep).state
        assertEquals(3, night.middleHistory(ItemIds.TOMATO).size)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion15SaveLoads() {
        val loaded = load("world-v15.json")
        assertEquals(15, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v15 -> 16 migration (CTL-843): crop insurance's numbers at their defaults, nobody insured.
        assertEquals(savedDefaults, loaded.state.tunables)
        assertTrue(loaded.state.players.all { it.insuredSeason == null && it.insuranceClaim.isEmpty() })
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion14SaveLoads() {
        val loaded = load("world-v14.json")
        assertEquals(14, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v14 -> 15 migration (CTL-839): the deep floors find as they did (deepFindPercent 100), and the drop
        // multiplier stays the 1,564 it was saved with.
        val mining = Balance.DEFAULT.mining.copy(mineKgPercent = 1_564, deepFindPercent = 100)
        assertEquals(savedDefaults.copy(mining = mining), loaded.state.tunables)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion13SaveLoads() {
        val loaded = load("world-v13.json")
        assertEquals(13, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        // The v13 -> 14 migration (CTL-821): `festivalDays` is dropped (the festivals are core:model's calendar), and
        // the paydays' demand loads at its default.
        assertEquals(beforeRolesEven.beforeMineKgResolve(), loaded.state.tunables)
        assertTrue("festivalDays" !in SaveCodec.encode(loaded.state))
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion12SaveLoads() {
        val loaded = load("world-v12.json")
        assertEquals(12, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        assertEquals(beforeRolesEven.beforeMineKgResolve(), loaded.state.tunables)
        assertEquals(20, loaded.state.players.first().inventory.count(ItemIds.TOMATO))
        // The v12 -> 13 migration (CTL-819): no yesterday's middles yet, so the first Village Daily shows no change
        // (CTL-825: the history holds today's only); the next night records them.
        assertEquals(null, loaded.state.yesterdayMiddle(ItemIds.TOMATO))
        val night = reduce(loaded.state, Action.Sleep).state
        assertEquals(Wholesale.goods(night.tunables), night.middleHistory.keys)
        assertEquals(loaded.state.wholesaleMiddle(ItemIds.TOMATO), night.yesterdayMiddle(ItemIds.TOMATO))
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion11SaveLoads() {
        val loaded = load("world-v11.json")
        assertEquals(11, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        // The v11 -> 12 migration (CTL-708): the fisher's goals at their defaults, every fish tally at 0 (the fisher
        // landed 7 kg of tilapia before the tally counted fish).
        assertEquals(beforeMinedBuyers.beforeMineKgResolve(), loaded.state.tunables)
        val fisher = loaded.state.players.first()
        assertEquals(Role.FISHER, fisher.role)
        assertEquals(7, fisher.inventory.count(ItemIds.TILAPIA))
        assertTrue(loaded.state.players.all { it.tally.fishKg == 0L })
        assertEquals(
            listOf(GoalKind.FISH_KG, GoalKind.FISHING_LEVEL, GoalKind.SAVINGS),
            fisher.goalProgress().map {
                it.goal.kind
            },
        )
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion10SaveLoads() {
        val loaded = load("world-v10.json")
        assertEquals(10, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        // The v10 -> 11 migration (CTL-703): no quarry road, no pass, the fund at its start, MINE in the XP table.
        assertEquals(beforeFishKgPercent, loaded.state.tunables)
        assertTrue(TownProject.QUARRY_ROAD !in loaded.state.projects)
        assertTrue(loaded.state.players.none { it.mining.pass })
        assertEquals(Balance.DEFAULT.mining.villageFundStart, loaded.state.villageFund)
        assertEquals(8, loaded.state.tunables.xpPerAction[XpAction.MINE])
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion9SaveLoads() {
        val loaded = load("world-v9.json")
        assertEquals(9, loaded.fromVersion)
        assertEquals(GameDate(2), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        // The v9 -> 10 migration (CTL-701): its markets as they were (no fish, the ₱415 budget), no fisher, and the
        // fishing actions in its XP table.
        assertEquals(beforeFishing, loaded.state.tunables)
        assertTrue(loaded.state.players.none { it.role == Role.FISHER || it.holdsRod })
        assertEquals(1, loaded.state.tunables.xpPerAction[XpAction.CAST])
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion8SaveLoads() {
        val loaded = load("world-v8.json")
        assertEquals(8, loaded.fromVersion)
        // The v8 -> 9 migration (CTL-609): the livestock numbers it was created with, now nested; goals at defaults.
        val livestock = beforeRolesEven.livestock.copy(chickPrice = 150, porkYield = 30, coopCapacity = 10)
        assertEquals(beforeFishing.copy(livestock = livestock), loaded.state.tunables)
        assertEquals(10, loaded.state.players.single { it.role == Role.BUTCHER }.coopCapacity)
    }

    @Test
    fun aVersion7SaveLoads() {
        val loaded = load("world-v7.json")
        assertEquals(7, loaded.fromVersion)
        assertEquals(GameDate(6), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        // CTL-507: the butcher keeps the 8 chicks and 2 piglets it bought, and gets no starting hens.
        val butcher = loaded.state.players.single { it.role == Role.BUTCHER }
        assertEquals(10, butcher.animals.size)
        assertEquals(8, butcher.animals.count { it.kind == AnimalKind.CHICKEN })
        assertEquals(5, butcher.animals.first().fedDays)
        // The v7 -> 8 migration: the healer on net worth, at the new defaults.
        assertEquals(Balance.DEFAULT.healerFeePermille, loaded.state.tunables.healerFeePermille)
        assertEquals(Balance.DEFAULT.healerMaxFee, loaded.state.tunables.healerMaxFee)
    }

    @Test
    fun anOlderSaveStillLoadsThroughEveryMigration() {
        val loaded = load("world-v6.json")
        assertEquals(6, loaded.fromVersion)
        assertEquals(GameDate(6), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        assertEquals(emptyList(), loaded.state.board) // the v6 -> 7 migration's empty board
        assertEquals(10, loaded.state.players.single { it.role == Role.BUTCHER }.animals.size)
    }

    private companion object {
        /** The cooking recipes before CTL-924. */
        val FIVE_RECIPES = setOf("fried_egg_rice", "vegetable_stew", "grilled_fish", "chicken_soup", "braised_pork")
    }
}
