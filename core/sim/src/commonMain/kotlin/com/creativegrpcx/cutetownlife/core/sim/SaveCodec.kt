package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A saved game: the [state] plus the save format [version] it was written with. */
@Serializable
data class SaveEnvelope(val version: Int, val state: GameState)

/** A migration turns the JSON of a state saved at version `v` into the JSON of version `v + 1`. */
typealias SaveMigration = (JsonObject) -> JsonObject

/** What [SaveCodec.decode] returns: the state, or why the save can't be read. Decoding never throws. */
sealed interface DecodeResult {
    /** The save was read; [fromVersion] is the version it was written with (older ones were migrated). */
    data class Ok(val state: GameState, val fromVersion: Int) : DecodeResult

    /** The save comes from a newer game than this one. */
    data class NewerVersion(val version: Int, val supported: Int) : DecodeResult

    /** No migration exists from [fromVersion] to the next version. */
    data class MissingMigration(val fromVersion: Int) : DecodeResult

    /** The text isn't a save at all, or doesn't match the format. */
    data class Corrupt(val reason: String) : DecodeResult
}

/** Turns a [GameState] into save JSON and back, upgrading older saves through [MIGRATIONS]. */
object SaveCodec {
    const val CURRENT_VERSION = 92

    /** Keyed by the version a migration upgrades from. */
    val MIGRATIONS: Map<Int, SaveMigration> = mapOf(
        1 to ::clockPerPlayer,
        2 to ::wholesaleSpread,
        3 to ::householdBudget,
        4 to ::economyEvents,
        5 to ::upkeep,
        6 to ::marketplaceBoard,
        7 to ::healerOnNetWorth,
        8 to ::livestockNested,
        9 to ::fishing,
        10 to ::mining,
        11 to ::fisherGoals,
        12 to ::yesterdayMiddles,
        13 to ::festivalCalendar,
        14 to ::deepFinds,
        15 to ::cropInsurance,
        16 to ::middleHistory,
        17 to ::houseLadder,
        18 to ::furniture,
        19 to ::notices,
        20 to ::friendship,
        21 to ::richerCorn,
        22 to ::requests,
        23 to ::dailyGoals,
        24 to ::contests,
        25 to ::cooking,
        26 to ::storage,
        27 to ::festivalFood,
        28 to ::fixRequests,
        29 to ::heartEvents,
        30 to ::dating,
        31 to ::rings,
        32 to ::wedding,
        33 to ::chores,
        34 to ::pets,
        35 to ::family,
        36 to ::school,
        37 to ::pantry,
        38 to ::festivalStalls,
        39 to ::jeweler,
        40 to ::roastPig,
        41 to ::townProjects,
        42 to ::fundBook,
        43 to ::offices,
        44 to ::council,
        45 to ::reporter,
        46 to ::collection,
        47 to ::fiestaTreasurerRecall,
        48 to ::hallOfFame,
        49 to ::photos,
        50 to ::photoContest,
        51 to ::drama,
        52 to ::lostThings,
        53 to ::scandals,
        54 to ::deepCave,
        55 to ::fire,
        56 to ::posts,
        57 to ::jewelryCrafting,
        58 to ::youngAdultsChoice,
        59 to ::nextGeneration,
        60 to ::joining,
        61 to ::awayPlayers,
        62 to ::helpers,
        63 to ::boardTrades,
        64 to ::ranks,
        65 to ::townLevels,
        66 to ::legacyProjects,
        67 to ::regionalFair,
        68 to ::regionMap,
        69 to ::bicycle,
        70 to ::vehicleTable,
        71 to ::licenseTest,
        72 to ::motorVehicles,
        73 to ::breakdowns,
        74 to ::franchise,
        75 to ::townVehicles,
        76 to ::jeepneyRoute,
        77 to ::drivers,
        78 to ::leasingOut,
        79 to ::hauling,
        80 to ::trades,
        81 to ::repairs,
        82 to ::playerMechanics,
        83 to ::rainSlowed,
        84 to ::healthTechXp,
        85 to ::growingPains,
        86 to ::traffic,
        87 to ::pollution,
        88 to ::fairAnimalAndStall,
        89 to ::buildingUpkeep,
        90 to ::townServices,
        91 to ::healthTechUnlocks,
    )

    /**
     * Version 91 → 92: Health and Tech level unlocks (CTL-1034). Nothing to migrate: [DramaTunables]' health numbers and
     * [PhotoTunables]' tech numbers take their defaults, which the defaults give; saved XP and levels stay where they are.
     */
    internal fun healthTechUnlocks(state: JsonObject): JsonObject = state

    /**
     * Version 90 → 91: the Town's services (CTL-1032). A saved [TownTunables.townJobStarts] gets the barber shop's
     * starts from [TownTunables.DEFAULT_TOWN_JOB_STARTS] (saved rows kept); [TownTunables.policeTheftPercent] and
     * [TownTunables.firefighterFirePercent] take their defaults.
     */
    internal fun townServices(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        val town = government["town"] as? JsonObject ?: return state
        val saved = town["townJobStarts"] as? JsonObject ?: return state
        val more = TownTunables.DEFAULT_TOWN_JOB_STARTS.filterKeys { it == Job.BARBER_SHOP && it.name !in saved }
            .map { (job, starts) -> job.name to json.encodeToJsonElement(ListSerializer(Clock.serializer()), starts) }
        if (more.isEmpty()) return state
        val newTown = town + ("townJobStarts" to JsonObject(saved + more))
        return JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to JsonObject(newTown)))),
                )
                ),
        )
    }

    /**
     * Version 89 → 90: building upkeep and closures (CTL-1030). Nothing to migrate: [TownTunables.upkeep] takes its
     * defaults (on, 5 ‰ a week, the five buildings) and nothing is closed ([GameState.closedBuildings] empty), which the
     * defaults give; the first Sunday night after loading pays the first week.
     */
    internal fun buildingUpkeep(state: JsonObject): JsonObject = state

    /**
     * Version 88 → 89: the regional fair's prize animal and best stall (CTL-1028). A saved
     * [TownTunables.fairVillagers] gets Carmen (ANIMAL) and Rudy (STALL) from [TownTunables.DEFAULT_FAIR_VILLAGERS]
     * (saved entries kept); the new score numbers take their defaults, every animal's [Animal.fedYesterday] false.
     */
    internal fun fairAnimalAndStall(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        val town = government["town"] as? JsonObject ?: return state
        val saved = town["fairVillagers"] as? JsonObject ?: return state
        val more = TownTunables.DEFAULT_FAIR_VILLAGERS.filterKeys { it.name !in saved }
            .map { (category, villager) -> category.name to JsonPrimitive(villager) }
        if (more.isEmpty()) return state
        val newTown = town + ("fairVillagers" to JsonObject(saved + more))
        return JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to JsonObject(newTown)))),
                )
                ),
        )
    }

    /**
     * Version 87 → 88: pollution and the clean-up drive (CTL-1026). Nothing to migrate: an empty [GameState.minedKg]
     * ring, no clean-up turns or [GameState.cleanUntil], no quarry quota, nothing mined today, and the clean-up hours
     * and [GrowingPainsTunables.pollutionLegacyProjects] at their defaults; a City's pollution starts (with its notice)
     * on the first night it is met after loading.
     */
    internal fun pollution(state: JsonObject): JsonObject = state

    /**
     * Version 86 → 87: traffic and the franchise cap (CTL-1025). Nothing to migrate: [GameState.franchiseCap] off,
     * [GameState.trafficSince] null and [GrowingPainsTunables.trafficCapNights] 7, which the defaults give; a City's
     * traffic starts (with its notice) on its first night after loading.
     */
    internal fun traffic(state: JsonObject): JsonObject = state

    /**
     * Version 85 → 86: growing pains (CTL-1024). An older world's saved government tunables get the City projects
     * ([GovernmentTunables.CITY_PROJECTS]) in `projects` (a saved row of the same key kept) and appended to `projectOrder`
     * (unless already listed); [TownTunables.pains] takes its defaults (switched on) and [GameState.painsRunning] none,
     * which the defaults give, so a City's pains start (with their notice) on its first night after loading.
     */
    internal fun growingPains(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        var updated = government
        (government["projects"] as? JsonObject)?.let { saved ->
            val more = GovernmentTunables.CITY_PROJECTS.filterKeys { it.name !in saved }
                .map { (project, spec) -> project.name to json.encodeToJsonElement(ProjectSpec.serializer(), spec) }
            if (more.isNotEmpty()) updated = JsonObject(updated + ("projects" to JsonObject(saved + more)))
        }
        (government["projectOrder"] as? JsonArray)?.let { saved ->
            val listed = saved.map { it.jsonPrimitive.content }
            val more = GovernmentTunables.CITY_PROJECTS.keys.filter {
                it.name !in listed
            }.map { JsonPrimitive(it.name) }
            if (more.isNotEmpty()) updated = JsonObject(updated + ("projectOrder" to JsonArray(saved + more)))
        }
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("government" to updated))))
    }

    /**
     * Version 84 → 85: Health and Tech XP (CTL-1023). Nothing to migrate: [PhotoTunables]' XP numbers take their
     * defaults and [Player.photoXpToday] 0, which the defaults give; saved XP stays where it is.
     */
    internal fun healthTechXp(state: JsonObject): JsonObject = state

    /**
     * Version 83 → 84: rain slows bicycles and karitons (CTL-1022). A saved [VehicleTunables.table]'s KARITON and BICYCLE
     * rows get [VehicleSpec.rainSlowed] true (their other saved values kept); [VehicleTunables.rainSlowPercent] takes its
     * default (150), which the default gives.
     */
    internal fun rainSlowed(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        val town = government["town"] as? JsonObject ?: return state
        val vehicles = town["vehicles"] as? JsonObject ?: return state
        val table = vehicles["table"] as? JsonObject ?: return state
        val slowed = listOf(VehicleKind.KARITON, VehicleKind.BICYCLE).mapNotNull { kind ->
            val row = table[kind.name] as? JsonObject ?: return@mapNotNull null
            kind.name to JsonObject(row + ("rainSlowed" to JsonPrimitive(true)))
        }
        if (slowed.isEmpty()) return state
        val newTown = town + ("vehicles" to JsonObject(vehicles + ("table" to JsonObject(table + slowed))))
        return JsonObject(
            state + (
                "tunables" to
                    JsonObject(tunables + ("government" to JsonObject(government + ("town" to JsonObject(newTown)))))
                ),
        )
    }

    /**
     * Version 82 → 83: player mechanics (CTL-1021). Nothing to migrate: saved requests have no [Request.fromPlayer]
     * (null, a villager's), which the default gives.
     */
    internal fun playerMechanics(state: JsonObject): JsonObject = state

    /**
     * Version 81 → 82: repair requests (CTL-1018). Nothing to migrate: the repair numbers in [RequestTunables] take their
     * defaults, and saved requests keep their kinds.
     */
    internal fun repairs(state: JsonObject): JsonObject = state

    /**
     * Version 80 → 81: lumber, the Trades course and the workbench (CTL-1017). Nobody enrolled ([Player.trades] null),
     * nothing built ([Furnishings.built] empty) and [TradesTunables] at its defaults, which the defaults give. A saved
     * [FurnitureTunables.prices] gets the workbench's default price (saved prices kept).
     */
    internal fun trades(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val furniture = tunables["furniture"] as? JsonObject ?: return state
        val prices = furniture["prices"] as? JsonObject ?: return state
        val workbench = FurnitureKind.WORKBENCH.name
        if (workbench in prices) return state
        val price = JsonPrimitive(FurnitureTunables().prices.getValue(FurnitureKind.WORKBENCH))
        val newFurniture = furniture + ("prices" to JsonObject(prices + (workbench to price)))
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("furniture" to JsonObject(newFurniture)))))
    }

    /**
     * Version 79 → 80: hauling deliveries (CTL-1014). No haul on the board (every saved request keeps its kind,
     * [Request.to] null, nothing [Request.pickedUp]) and [RequestTunables]' haul numbers at their defaults, which the
     * defaults give. Nothing needs writing.
     */
    internal fun hauling(state: JsonObject): JsonObject = state

    /**
     * Version 78 → 79: leasing a tricycle to another player (CTL-1013). No offers ([GameState.leaseOffers] empty), no
     * spares or tricycles leased out ([Player.fleet], [Player.leasedOut] empty), every vehicle and lease without an owner
     * (Raf's or the player's own) and [VehicleTunables]' boundary and fleet numbers at their defaults, which the defaults
     * give. Nothing needs writing.
     */
    internal fun leasingOut(state: JsonObject): JsonObject = state

    /**
     * Version 77 → 78: hired drivers (CTL-1012). Nobody has a driver ([Player.driver] null) and [VehicleTunables.driver]
     * is at its defaults, which the defaults give. Nothing needs writing.
     */
    internal fun drivers(state: JsonObject): JsonObject = state

    /**
     * Version 76 → 77: the jeepney route (CTL-1011). Nobody holds a route franchise ([Player.routeFranchise] null), no
     * trips were driven today ([Player.tripsToday] empty) and [VehicleTunables.jeepney] is at its defaults, which the
     * defaults give. Nothing needs writing.
     */
    internal fun jeepneyRoute(state: JsonObject): JsonObject = state

    /**
     * Version 75 → 76: the multicab, the jeepney and the professional license (CTL-1010). Nobody has a vehicle on order
     * ([Player.vehicleOrder] null), no license is [License.professional], saved rows are sold from the Village
     * ([VehicleSpec.townLevel]) and need no professional license, and the professional test's numbers are at their
     * defaults, which the defaults give. A saved [VehicleTunables.table] gets the multicab's and the jeepney's default
     * rows; a saved row of the same kind is kept.
     */
    internal fun townVehicles(state: JsonObject): JsonObject = withDefaultVehicleRows(state, VehicleTunables.TOWN_KINDS)

    /**
     * Version 74 → 75: the tricycle franchise and passengers (CTL-1008). Nobody holds a franchise ([Player.franchise]
     * null), the terminal is empty ([GameState.terminal]) and [VehicleTunables.transport] is at its defaults, which the
     * defaults give. Nothing needs writing.
     */
    internal fun franchise(state: JsonObject): JsonObject = state

    /**
     * Version 73 → 74: breakdowns, the mechanic and storms (CTL-1005). No vehicle is broken ([Vehicle.broken] false), the
     * night summary has no breakdowns or storm damage, and the new numbers in [VehicleTunables] (breakdown chance, motor
     * repair, mechanic, typhoon damage, the carport's house level) are at their defaults, which the defaults give.
     * Nothing needs writing.
     */
    internal fun breakdowns(state: JsonObject): JsonObject = state

    /**
     * Version 72 → 73: the motorcycle and the tricycle (CTL-1004). Nobody leases ([Player.lease] and [Player.leaseEnded] null, no vehicle
     * [Vehicle.leased]) and [VehicleTunables.fuelHikePercent] is at its default, which the defaults give. A saved
     * [VehicleTunables.table] gets the motorcycle's and the tricycle's default rows; a saved row of the same kind is kept.
     */
    internal fun motorVehicles(state: JsonObject): JsonObject =
        withDefaultVehicleRows(state, listOf(VehicleKind.MOTORCYCLE, VehicleKind.TRICYCLE))

    /** [state] with [kinds]' default rows added to a saved [VehicleTunables.table]; a saved row of the same kind kept. */
    private fun withDefaultVehicleRows(state: JsonObject, kinds: List<VehicleKind>): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        val town = government["town"] as? JsonObject ?: return state
        val vehicles = town["vehicles"] as? JsonObject ?: return state
        val table = vehicles["table"] as? JsonObject ?: return state
        val added = kinds
            .filter { it.name !in table }
            .associate { kind ->
                kind.name to json.encodeToJsonElement(
                    VehicleSpec.serializer(),
                    VehicleTunables.DEFAULT_TABLE.getValue(kind),
                )
            }
        val newTown = town + ("vehicles" to JsonObject(vehicles + ("table" to JsonObject(table + added))))
        return JsonObject(
            state + (
                "tunables" to
                    JsonObject(tunables + ("government" to JsonObject(government + ("town" to JsonObject(newTown)))))
                ),
        )
    }

    /**
     * Version 71 → 72: the driver's license test (CTL-1003). Nobody holds a license or has tried the test
     * ([Player.license] and [Player.licenseTestedOn] null) and the license numbers in [VehicleTunables] are at their
     * defaults, which the defaults give. Nothing needs writing.
     */
    internal fun licenseTest(state: JsonObject): JsonObject = state

    /**
     * Version 70 → 71: the vehicle table (CTL-1002). Each player's single `vehicle` moves into [Player.vehicles] under
     * its kind (its `riding` flag becomes [Player.riding]); no trip carries a vehicle's cargo
     * ([MiningGear.tripCargoKg] null, the default). The saved vehicle tunables' bicycle numbers become the bicycle's row
     * of [VehicleTunables.table] (the kariton's row at its default) and the shared numbers stay.
     */
    internal fun vehicleTable(state: JsonObject): JsonObject {
        val players = (state["players"] as? JsonArray)?.map { element ->
            val player = element as? JsonObject ?: return@map element
            val saved = player["vehicle"] as? JsonObject
            val vehicles = saved?.let { v ->
                val kind = v["kind"]?.jsonPrimitive?.content ?: return@let null
                kind to JsonObject(v - "riding")
            }
            val riding = saved?.get("riding")?.jsonPrimitive?.booleanOrNull == true && vehicles != null
            JsonObject(
                player - "vehicle" +
                    ("vehicles" to JsonObject(listOfNotNull(vehicles).toMap())) +
                    ("riding" to if (riding) JsonPrimitive(vehicles!!.first) else JsonNull),
            )
        }
        var updated = if (players != null) state + ("players" to JsonArray(players)) else state
        val tunables = state["tunables"] as? JsonObject
        val government = tunables?.get("government") as? JsonObject
        val town = government?.get("town") as? JsonObject
        val saved = town?.get("vehicles") as? JsonObject
        if (saved != null) {
            fun int(key: String, default: Int) = saved[key]?.jsonPrimitive?.intOrNull ?: default
            fun long(key: String, default: Long) = saved[key]?.jsonPrimitive?.longOrNull ?: default
            val defaults = VehicleTunables()
            val bike = defaults.table.getValue(VehicleKind.BICYCLE)
            val table = defaults.table + (
                VehicleKind.BICYCLE to bike.copy(
                    pricePesos = long("bicyclePrice", bike.pricePesos),
                    minutesAcross = int("bicycleCrossMinutes", bike.minutesAcross),
                    cargoKg = int("bicycleCargoKg", bike.cargoKg),
                    wearPerDay = int("bicycleWearPerDay", bike.wearPerDay),
                    quarryMinutes = int("bicycleQuarryMinutes", bike.quarryMinutes),
                )
                )
            val vehicles = defaults.copy(
                table = table,
                repairPercent = int("repairPercent", defaults.repairPercent),
                wornBelow = int("wornBelow", defaults.wornBelow),
                valuePercent = int("valuePercent", defaults.valuePercent),
                footCrossMinutes = int("footCrossMinutes", defaults.footCrossMinutes),
                footTilesPerWalk = int("footTilesPerWalk", defaults.footTilesPerWalk),
            )
            val newTown = town + ("vehicles" to json.encodeToJsonElement(VehicleTunables.serializer(), vehicles))
            updated = updated + (
                "tunables" to
                    JsonObject(tunables + ("government" to JsonObject(government + ("town" to JsonObject(newTown)))))
                )
        }
        return JsonObject(updated)
    }

    /**
     * Version 69 → 70: the bicycle (CTL-1001). Nobody owns a vehicle ([Player.vehicle] null) and the vehicle tunables
     * ([TownTunables.vehicles]) are at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun bicycle(state: JsonObject): JsonObject = state

    /**
     * Version 68 → 69: the region map (CTL-1000). The routes ([TownTunables.routes]) at their defaults, which the
     * defaults give. Nothing needs writing.
     */
    internal fun regionMap(state: JsonObject): JsonObject = state

    /**
     * Version 67 → 68: the regional fair (CTL-998). No entries, never won ([GameState.fairWonOn] null), the fair's town
     * numbers at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun regionalFair(state: JsonObject): JsonObject = state

    /**
     * Version 66 → 67: legacy projects (CTL-997). An older world's saved government tunables get the legacy rows
     * ([GovernmentTunables.LEGACY_PROJECTS]) in `projects` (a saved row of the same key kept) and appended to
     * `projectOrder` (unless already listed); no legacy donors ([GameState.legacyDonors] empty) and the new town numbers at
     * their defaults, which the defaults give. Everything else stays.
     */
    internal fun legacyProjects(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val government = tunables["government"] as? JsonObject ?: return state
        var updated = government
        (government["projects"] as? JsonObject)?.let { saved ->
            val more = GovernmentTunables.LEGACY_PROJECTS.filterKeys { it.name !in saved }
                .map { (project, spec) -> project.name to json.encodeToJsonElement(ProjectSpec.serializer(), spec) }
            if (more.isNotEmpty()) updated = JsonObject(updated + ("projects" to JsonObject(saved + more)))
        }
        (government["projectOrder"] as? JsonArray)?.let { saved ->
            val listed = saved.map { it.jsonPrimitive.content }
            val more = GovernmentTunables.LEGACY_PROJECTS.keys.filter {
                it.name !in listed
            }.map { JsonPrimitive(it.name) }
            if (more.isNotEmpty()) updated = JsonObject(updated + ("projectOrder" to JsonArray(saved + more)))
        }
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("government" to updated))))
    }

    /**
     * Version 65 → 66: town levels (CTL-995). A Village since day 1 at the NORMAL growth pace, no legacy project, the
     * town numbers at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun townLevels(state: JsonObject): JsonObject = state

    /**
     * Version 64 → 65: ranks by net worth (CTL-994). Every player is [Rank.NEWCOMER] and [GovernmentTunables.town] at
     * its defaults, which the defaults give; the next night lifts each player to the rank its net worth reaches.
     * Nothing needs writing.
     */
    internal fun ranks(state: JsonObject): JsonObject = state

    /**
     * Version 63 → 64: the shared day (CTL-989). No player has [Player.boardTradesToday], which the default gives.
     * Nothing needs writing.
     */
    internal fun boardTrades(state: JsonObject): JsonObject = state

    /**
     * Version 62 → 63: helpers while away (CTL-980). No player has [Player.helpers], [Player.awayNights] or a
     * [Player.lastListed]; [Tunables.helpers] at its defaults, which the defaults give. Nothing needs writing.
     */
    internal fun helpers(state: JsonObject): JsonObject = state

    /**
     * Version 61 → 62: the shared day (CTL-979). Nobody is away ([Player.away] null), which the default gives. Nothing
     * needs writing.
     */
    internal fun awayPlayers(state: JsonObject): JsonObject = state

    /**
     * Version 60 → 61: joining a server world (CTL-978). No player has a [Player.deviceId], a [Player.look] or a
     * [Player.pronoun]; the world has no host ([GameState.hostDeviceId]), no bans and [GameState.maxPlayers] 8, which
     * the defaults give. Nothing needs writing.
     */
    internal fun joining(state: JsonObject): JsonObject = state

    /**
     * Version 59 → 60: the next generation (CTL-973). Every player in generation 1 ([Player.generation]) with no
     * [Player.elders], no child's number set aside ([Family.lastChildNumber] 0), the family tunables'
     * [FamilyTunables.inheritPercent], [FamilyTunables.retireFriendshipPercent] and
     * [FamilyTunables.retireReputationPercent] at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun nextGeneration(state: JsonObject): JsonObject = state

    /**
     * Version 58 → 59: the young adult's choice (CTL-971). Children with no [Child.future] and nobody moved out
     * ([Child.movedOutOn] null), the family tunables' [FamilyTunables.ownLifeReputation] and
     * [FamilyTunables.letterPesos] at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun youngAdultsChoice(state: JsonObject): JsonObject = state

    /**
     * Version 57 → 58: jewelry crafting (CTL-969). Saved relationship tunables get [RelationshipTunables.crafted] and the
     * festival stall tunables [FestivalStallTunables.craftedPool] / [FestivalStallTunables.craftedFiestaPool] at their
     * defaults, which the defaults give. Nothing needs writing.
     */
    internal fun jewelryCrafting(state: JsonObject): JsonObject = state

    /**
     * Version 56 → 57: the public posts (CTL-967). Nobody holds a post, no post shifts worked or pay due, nobody on
     * duty, the government's post numbers at their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun posts(state: JsonObject): JsonObject = state

    /**
     * Version 55 → 56: fire (CTL-965). The drama's fire numbers at their defaults, nobody's kitchen scorched, no fire
     * extinguisher, nobody has cooked yet ([Player.cookedOn] null), which the defaults give. Nothing needs writing.
     */
    internal fun fire(state: JsonObject): JsonObject = state

    /**
     * Version 54 → 55: the deep cave (CTL-962). An older world's saved mining tunables get [MiningTunables.floors] 40
     * (a saved number above it kept), the bands from floor 21 and 31 appended after the saved ones (unless a band from
     * that floor is saved), gold ore, jade and both fossils in `junkshopBuys` and `junkshopReducedGoods` and gold ore's
     * smelt to a gold bar in `bars` (any saved value of the same key kept); [MiningTunables.wholeFinds] and
     * [MiningTunables.brainMaxFloor] (20) load at their defaults. Everything else stays.
     */
    internal fun deepCave(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val mining = tunables["mining"] as? JsonObject ?: return state
        val defaults = MiningTunables()
        val deep = defaults.floorBands.filter { it.fromFloor > DEEP_CAVE_FROM }
        var updated = mining
        val floors = (mining["floors"] as? JsonPrimitive)?.int ?: defaults.floors
        updated = JsonObject(updated + ("floors" to JsonPrimitive(maxOf(floors, defaults.floors))))
        (mining["floorBands"] as? JsonArray)?.let { saved ->
            val from = saved.mapNotNull { ((it as? JsonObject)?.get("fromFloor") as? JsonPrimitive)?.int }
            val more = deep.filter {
                it.fromFloor !in from
            }.map { json.encodeToJsonElement(FloorBand.serializer(), it) }
            if (more.isNotEmpty()) updated = JsonObject(updated + ("floorBands" to JsonArray(saved + more)))
        }
        val added = listOf(ItemIds.GOLD_ORE, ItemIds.JADE, ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL)
        updated = listOf("junkshopBuys", "junkshopReducedGoods").fold(updated) { acc, key ->
            val saved = acc[key] as? JsonArray ?: return@fold acc
            val ids = saved.map { it.jsonPrimitive.content }
            val more = added.filter { it !in ids }.map { JsonPrimitive(it) }
            if (more.isEmpty()) acc else JsonObject(acc + (key to JsonArray(saved + more)))
        }
        (updated["bars"] as? JsonObject)?.let { bars ->
            if (ItemIds.GOLD_ORE !in bars) {
                updated =
                    JsonObject(
                        updated + ("bars" to JsonObject(bars + (ItemIds.GOLD_ORE to JsonPrimitive(ItemIds.GOLD_BAR)))),
                    )
            }
        }
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to updated))))
    }

    /** The last floor band before the deep cave's (CTL-962): bands from a floor above it are the new ones. */
    private const val DEEP_CAVE_FROM = 20

    /**
     * Version 53 → 54: scandals (CTL-958). No skims, no scandals, no caught officials, nobody's stall under a scandal, a
     * receipt behind every saved Fund book entry, the new drama numbers at their defaults, which the defaults give.
     * Nothing needs writing.
     */
    internal fun scandals(state: JsonObject): JsonObject = state

    /**
     * Version 52 → 53: lost things (CTL-957). No FIND requests on the board, the new drama numbers (lostChancePercent,
     * findPay*, findDueDays*, findMinutes, findStamina, findXp) at their defaults, which the defaults give. Nothing needs
     * writing.
     */
    internal fun lostThings(state: JsonObject): JsonObject = state

    /**
     * Version 51 → 52: world drama settings, theft and sickness (CTL-956). The drama tunables at their defaults (politics
     * DRAMA, incidents NORMAL), nobody sick, no door lock, which the defaults give. Nothing needs writing.
     */
    internal fun drama(state: JsonObject): JsonObject = state

    /**
     * Version 50 → 51: the photo contest and the reader's photo (CTL-951). No photo entries, no photo at the Village Hall,
     * nothing sent to the Daily, no reader photo, the new photo tunables at their defaults, which the defaults give.
     * Nothing needs writing.
     */
    internal fun photoContest(state: JsonObject): JsonObject = state

    /**
     * Version 49 → 50: photos (CTL-950). Every album empty, no frames made or on order, the photo tunables at their
     * defaults, which the defaults give. Nothing needs writing.
     */
    internal fun photos(state: JsonObject): JsonObject = state

    /**
     * Version 48 → 49: the Hall of Fame (CTL-949). No plaques for anyone; the night after loading awards what is already
     * met. Nothing needs writing.
     */
    internal fun hallOfFame(state: JsonObject): JsonObject = state

    /**
     * Version 47 → 48: the fiesta budget, the Treasurer and recall (CTL-947). A world saved before has a fiesta budget of
     * 0 and nothing spent ([GameState.fiestaBudget], [GameState.fiestaSpent]), Carmen as Treasurer ([Offices.treasurer]'s
     * default), no recall and no askers, no election kept ([GameState.lastElection]) and the government's new numbers at
     * their defaults, which the defaults give. Nothing needs writing.
     */
    internal fun fiestaTreasurerRecall(state: JsonObject): JsonObject = state

    /**
     * Version 46 → 47: the collection book (CTL-944). A world saved before has an empty [Player.book] and no
     * [Player.setsComplete] for every player (nothing is rebuilt from tallies) and the collection tunables at their
     * defaults, which the defaults give. Nothing needs writing.
     */
    internal fun collection(state: JsonObject): JsonObject = state

    /**
     * Version 45 → 46: the reporter (CTL-941). A world saved before has nobody a reporter, no stories
     * ([GameState.stories]) and the news tunables at their defaults, which the defaults give. Each player's
     * [Player.harvestMark] starts at the kg they had harvested, so the first night counts only that day's harvest.
     */
    internal fun reporter(state: JsonObject): JsonObject {
        val players = state["players"] as? JsonArray ?: return state
        val marked = players.map { element ->
            val player = element as? JsonObject ?: return@map element
            val tally = player["tally"] as? JsonObject
            val kg = (tally?.get("harvestedKg") as? JsonPrimitive)?.longOrNull ?: 0L
            if ("harvestMark" in player) player else JsonObject(player + ("harvestMark" to JsonPrimitive(kg)))
        }
        return JsonObject(state + ("players" to JsonArray(marked)))
    }

    /**
     * Version 44 → 45: the council (CTL-938). A world saved before has every rate at 100%, nothing pending, no proposal
     * ([GameState.rates], [GameState.pendingRates], [GameState.proposal], [GameState.nextProposalId],
     * [GameState.chosenProject], [GameState.skippedOnce] all have defaults) and the government's new numbers at their
     * defaults, so the JSON passes through unchanged.
     */
    internal fun council(state: JsonObject): JsonObject = state

    /**
     * Version 43 → 44: offices and elections (CTL-936). A world saved before gets the starting government (Chief Rosa,
     * Councilors Ben, Iris and Dante, [Offices.starting]) to its year's last day, nobody filed; nobody holds an office
     * ([Player.office] null, its default) and the government's new numbers take their defaults.
     */
    internal fun offices(state: JsonObject): JsonObject {
        if ("offices" in state) return state
        val day = state["date"]?.jsonPrimitive?.int ?: GameDate.FIRST.day
        val starting = Offices.starting(GovernmentTunables(), GameDate(day))
        return JsonObject(state + ("offices" to json.encodeToJsonElement(starting)))
    }

    /**
     * Version 42 → 43: the Fund book (CTL-934). A world saved before gets an empty book whose season opens at the fund
     * as loaded ([FundBook.opened]: no lines, no entries, no last season).
     */
    internal fun fundBook(state: JsonObject): JsonObject {
        if ("fundBook" in state) return state
        val fund = state["villageFund"]?.jsonPrimitive?.longOrNull ?: MiningTunables().villageFundStart
        val day = state["date"]?.jsonPrimitive?.int ?: GameDate.FIRST.day
        return JsonObject(state + ("fundBook" to json.encodeToJsonElement(FundBook.opened(fund, GameDate(day)))))
    }

    /**
     * Version 41 → 42: town projects (CTL-932). A world saved before has no project running ([GameState.townProject]
     * null) and [GovernmentTunables] at their defaults; both have defaults, so the JSON passes through unchanged. The
     * projects it already built ([GameState.projects], by name) stay, and the AI Chief skips them.
     */
    internal fun townProjects(state: JsonObject): JsonObject = state

    /**
     * Version 40 → 41: the whole roast pig (CTL-930). Its recipe ([CookingTunables.ROAST_RECIPES]) joins an older world's
     * `cooking.recipes` unless it has a recipe of that id; any other saved recipe or cooking number stays. The older
     * recipes have no `maxBatches`, `minutes` or `stamina` and read as null (the cooking tunables' own).
     */
    internal fun roastPig(state: JsonObject): JsonObject = withRecipes(state, CookingTunables.ROAST_RECIPES)

    /** [state] with [recipes] added to its saved `cooking.recipes`, each unless a recipe of that id is there. */
    private fun withRecipes(state: JsonObject, recipes: Map<String, Recipe>): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val cooking = tunables["cooking"] as? JsonObject ?: return state
        val saved = cooking["recipes"] as? JsonObject ?: return state
        val added = recipes.filterKeys { it !in saved }
            .mapValues { (_, recipe) -> json.encodeToJsonElement(Recipe.serializer(), recipe) }
        if (added.isEmpty()) return state
        val withRecipes = JsonObject(cooking + ("recipes" to JsonObject(saved + added)))
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("cooking" to withRecipes))))
    }

    /**
     * Version 39 → 40: the traveling jeweler (CTL-928). [FestivalStallTunables.jewelerPercent] has a default, so an older
     * world gets 150. The new gold bar and ruby join an older world's saved `mining.junkshopBuys` and
     * `mining.junkshopReducedGoods` (the junkshop buys them at its reduced price) unless already there; any other saved
     * number stays.
     */
    internal fun jeweler(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val mining = tunables["mining"] as? JsonObject ?: return state
        val added = listOf(ItemIds.GOLD_BAR, ItemIds.RUBY)
        val updated = listOf("junkshopBuys", "junkshopReducedGoods").fold(mining) { acc, key ->
            val saved = acc[key] as? JsonArray ?: return@fold acc
            val ids = saved.map { it.jsonPrimitive.content }
            val more = added.filter { it !in ids }.map { JsonPrimitive(it) }
            if (more.isEmpty()) acc else JsonObject(acc + (key to JsonArray(saved + more)))
        }
        if (updated == mining) return state
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to updated))))
    }

    /**
     * Version 38 → 39: festival stalls (CTL-926). A world saved before has [FestivalStallTunables] at their defaults and
     * no rented stalls ([GameState.festivalStalls] empty); both have defaults, so the JSON passes through unchanged.
     */
    internal fun festivalStalls(state: JsonObject): JsonObject = state

    /**
     * Version 37 → 38: the pantry and two new dishes (CTL-924). The sweet rice cake's and the seafood platter's recipes
     * ([CookingTunables.PANTRY_RECIPES]) join an older world's `cooking.recipes` unless it has a recipe of that id; any
     * other saved recipe or cooking number stays. Pantry goods and [MoneyFlow.PANTRY] need nothing.
     */
    internal fun pantry(state: JsonObject): JsonObject = withRecipes(state, CookingTunables.PANTRY_RECIPES)

    /**
     * Version 36 → 37: school, teaching and the teen's chore (CTL-918). A world saved before has children with no school
     * skills, never taught and no chore ([Child.skills] empty, [Child.taughtOn] and [Child.chore] null), no
     * [MorningSummary.teenChores] and the new [FamilyTunables] at their defaults; all have defaults, so the JSON passes
     * through unchanged.
     */
    internal fun school(state: JsonObject): JsonObject = state

    /**
     * Version 35 → 36: children (CTL-915). A world saved before has no children ([Player.family] empty, nobody
     * expecting) and [FamilyTunables] at their defaults; all have defaults, so the JSON passes through unchanged.
     */
    internal fun family(state: JsonObject): JsonObject = state

    /**
     * Version 34 → 35: the pet (CTL-907). A world saved before has no pet ([Player.pet] null), no stray offered or
     * answered, no [MorningSummary.petFind] and [PetTunables] at their defaults; all have defaults, so the JSON passes
     * through unchanged. Its players get the stray the first morning on or after their [PetTunables.strayDay].
     */
    internal fun pets(state: JsonObject): JsonObject = state

    /**
     * Version 33 → 34: married life (CTL-905). A world saved before has no chore asked ([Spouse.chore] null, never done),
     * no [Player.morning] and [RelationshipTunables.choreHour] at its default; all have defaults, so the JSON passes
     * through unchanged.
     */
    internal fun chores(state: JsonObject): JsonObject = state

    /**
     * Version 32 → 33: the wedding (CTL-902). A world saved before has nobody married ([Player.spouse] null), no
     * wedding day set ([Engagement.day] and [Engagement.place] null), no friendship [Friendship.married] and the new
     * [RelationshipTunables] at their defaults; all have defaults, so the JSON passes through unchanged.
     */
    internal fun wedding(state: JsonObject): JsonObject = state

    /**
     * Version 31 → 32: rings and the proposal (CTL-901). A world saved before has nobody engaged ([Player.engaged]
     * null), no bands ordered ([Player.bandsOrder] null) and the new [RelationshipTunables] at their defaults; all have
     * defaults, so the JSON passes through unchanged.
     */
    internal fun rings(state: JsonObject): JsonObject = state

    /**
     * Version 30 → 31: dating (CTL-899). A world saved before has nobody dating ([Player.partner] null) and the new
     * [RelationshipTunables] at their defaults; all have defaults, so the JSON passes through unchanged.
     */
    internal fun dating(state: JsonObject): JsonObject = state

    /**
     * Version 29 → 30: heart events (CTL-894). A world saved before has no heart event seen
     * ([Friendship.heartEventsSeen] empty, [Player.heartEventOn] null) and [RelationshipTunables] at their defaults;
     * all have defaults, so the JSON passes through unchanged.
     */
    internal fun heartEvents(state: JsonObject): JsonObject = state

    /**
     * Version 28 → 29: fix requests (CTL-891). A saved request has no [Request.place] (null: a BRING) and isn't a storm
     * one; [RequestTunables]' fix numbers take their defaults. All have defaults, so the JSON passes through unchanged.
     */
    internal fun fixRequests(state: JsonObject): JsonObject = state

    /**
     * Version 27 → 28: the festival food carts (CTL-889). A world saved before has [FestivalFoodTunables] at their
     * defaults and nobody Refreshed; both have defaults, so the JSON passes through unchanged.
     */
    internal fun festivalFood(state: JsonObject): JsonObject = state

    /**
     * Version 26 → 27: the chests hold things (CTL-888). A world saved before has empty storage and [StorageTunables]
     * at their defaults; both have defaults, so the JSON passes through unchanged.
     */
    internal fun storage(state: JsonObject): JsonObject = state

    /**
     * Version 25 → 26: cooking (CTL-886). A world saved before has [CookingTunables] at their defaults (and no dish
     * of any quality but normal); all have defaults, so the JSON passes through unchanged.
     */
    internal fun cooking(state: JsonObject): JsonObject = state

    /**
     * Version 24 → 25: festival contests (CTL-867). A world saved before has no contest entries, its players no
     * ribbons, and [ContestTunables] at their defaults; all have defaults, so the JSON passes through unchanged.
     */
    internal fun contests(state: JsonObject): JsonObject = state

    /**
     * Version 23 → 24: Today's goals (CTL-880). A world saved before has none (they roll the next morning, or before
     * a player's first action) and [DailyGoalTunables] at their defaults; all have defaults, so the JSON passes through.
     */
    internal fun dailyGoals(state: JsonObject): JsonObject = state

    /**
     * Version 22 → 23: villagers' requests (CTL-865). A world saved before has no requests and [RequestTunables] at
     * their defaults; all have defaults, so the JSON passes through unchanged.
     */
    internal fun requests(state: JsonObject): JsonObject = state

    /** The default `cornFeedPermille` before CTL-881. */
    private const val OLD_CORN_FEED_PERMILLE = 1_400L

    /**
     * Version 21 → 22: feed corn is richer (CTL-881). A world saved with the old default
     * [LivestockTunables.cornFeedPermille] (1,400) moves to the new one (2,000); any other value (a what-if) stays.
     */
    internal fun richerCorn(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val livestock = tunables["livestock"] as? JsonObject ?: return state
        val saved = (livestock["cornFeedPermille"] as? JsonPrimitive)?.longOrNull ?: return state
        if (saved != OLD_CORN_FEED_PERMILLE) return state
        val richer = JsonPrimitive(LivestockTunables().cornFeedPermille)
        val moved = JsonObject(livestock + ("cornFeedPermille" to richer))
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("livestock" to moved))))
    }

    /**
     * Version 20 → 21: friendship (CTL-862). Players get no friendships and reputation 0, the world
     * [FriendshipTunables] at their defaults; all three have defaults, so the JSON passes through unchanged.
     */
    internal fun friendship(state: JsonObject): JsonObject = state

    /**
     * Version 19 → 20: village notices (CTL-858). Players get an empty `inbox` and no `noticesReadUpTo` marks; both
     * have defaults, so the JSON passes through unchanged.
     */
    internal fun notices(state: JsonObject): JsonObject = state

    /**
     * Version 18 → 19: furniture (CTL-854). A world saved before gets [FurnitureTunables] at their defaults (a table
     * that has them keeps its own); each player gets the starter bed and chest of their house level
     * ([Furnishings.starter]) and an empty box.
     */
    internal fun furniture(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject
        val withTunables = if (tunables == null || "furniture" in tunables) {
            state
        } else {
            val prices = json.encodeToJsonElement(FurnitureTunables())
            JsonObject(state + ("tunables" to JsonObject(tunables + ("furniture" to prices))))
        }
        val players = withTunables["players"] as? JsonArray ?: return withTunables
        val furnished = players.map { element ->
            val player = element as? JsonObject ?: return@map element
            if ("furniture" in player) return@map player
            val flag = { key: String -> (player[key] as? JsonPrimitive)?.booleanOrNull == true }
            val level = if (flag("houseUpgrade2")) {
                2
            } else if (flag("houseUpgrade1")) {
                1
            } else {
                0
            }
            JsonObject(player + ("furniture" to json.encodeToJsonElement(Furnishings.starter(level))))
        }
        return JsonObject(withTunables + ("players" to JsonArray(furnished)))
    }

    /**
     * Version 17 → 18: house upgrade 2 (CTL-828). A world saved before gets [HouseTunables] at their defaults (a table
     * that has them keeps its own); its players have no upgrade 2 (`houseUpgrade2` false).
     */
    internal fun houseLadder(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        if ("house" in tunables) return state
        val house = json.encodeToJsonElement(HouseTunables())
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("house" to house))))
    }

    /**
     * Version 16 → 17: the 7-day price history (CTL-825). A world saved before starts from yesterday's middle only
     * (its `yesterdayMiddles`, CTL-819, now dropped); [decode] then adds today's middle as the history's last.
     */
    internal fun middleHistory(state: JsonObject): JsonObject {
        if ("middleHistory" in state) return JsonObject(state - "yesterdayMiddles")
        val yesterday = state["yesterdayMiddles"] as? JsonObject ?: JsonObject(emptyMap())
        val history = JsonObject(yesterday.mapValues { (_, middle) -> JsonArray(listOf(middle)) })
        return JsonObject(state - "yesterdayMiddles" + ("middleHistory" to history))
    }

    /**
     * Version 15 → 16: crop insurance (CTL-843). A world saved before gets [InsuranceTunables] at their defaults (a
     * table that has them keeps its own); its players hold no policy and no claim (`insuredSeason` null).
     */
    internal fun cropInsurance(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        if ("insurance" in tunables) return state
        val insurance = json.encodeToJsonElement(InsuranceTunables())
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("insurance" to insurance))))
    }

    /**
     * Version 14 → 15: the deep floors' own find multiplier (CTL-839, [MiningTunables.deepFindPercent]). A world saved
     * before keeps the finds it had: 100 (no change) in its mining tunables; one with none gets them at the defaults.
     */
    internal fun deepFinds(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val mining = tunables["mining"] as? JsonObject ?: return state
        if ("deepFindPercent" in mining) return state
        val kept = JsonObject(mining + ("deepFindPercent" to JsonPrimitive(100)))
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to kept))))
    }

    /**
     * Version 13 → 14: the festivals come from core:model's calendar (CTL-821), so the saved `festivalDays` is
     * dropped (the calendar is code, not save data); paydays' demand ([Tunables.calendar]) loads at its default.
     */
    internal fun festivalCalendar(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        return JsonObject(state + ("tunables" to JsonObject(tunables - "festivalDays")))
    }

    /**
     * Version 12 → 13: yesterday's wholesale middles (CTL-819). A world saved before has none yet, so its first
     * Village Daily shows no change; the next night records them.
     */
    internal fun yesterdayMiddles(state: JsonObject): JsonObject =
        JsonObject(mapOf("yesterdayMiddles" to JsonObject(emptyMap())) + state)

    /**
     * Version 11 → 12: the fisher's first-season goals (CTL-708). A world saved before gets them at their defaults in
     * its goal table (a table that has them keeps its own); its players' fish tally starts at 0.
     */
    internal fun fisherGoals(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val goals = tunables["goals"] as? JsonObject ?: return state
        val byRole = goals["byRole"] as? JsonObject ?: return state
        if (Role.FISHER.name in byRole) return state
        val fisher = json.encodeToJsonElement(FirstSeasonGoals.of(Role.FISHER))
        val added = JsonObject(goals + ("byRole" to JsonObject(byRole + (Role.FISHER.name to fisher))))
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("goals" to added))))
    }

    /**
     * Version 10 → 11: mining (CTL-703). A world saved before has no quarry road, nobody holds a pass, and the Village
     * Fund starts at [MiningTunables.villageFundStart]; its XP table gets [XpAction.MINE] at its default.
     */
    internal fun mining(state: JsonObject): JsonObject = withXpDefaults(state, listOf(XpAction.MINE))

    /** [state] with [actions] added to its saved XP table at their defaults (a table that has them keeps its own). */
    private fun withXpDefaults(state: JsonObject, actions: List<XpAction>): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val xp = tunables["xpPerAction"] as? JsonObject ?: return state
        val added = actions.associate { it.name to JsonPrimitive(Balance.DEFAULT.xpPerAction.getValue(it)) }
        return JsonObject(state + ("tunables" to JsonObject(tunables + ("xpPerAction" to JsonObject(added + xp)))))
    }

    /**
     * Version 9 → 10: fishing (CTL-701). A world saved before keeps its markets as they were (no fish in its village
     * demand, its household budget as it was) and has no fisher; its XP table gets the fishing actions at their
     * defaults, so a player there who takes up a rod earns XP like anyone.
     */
    internal fun fishing(state: JsonObject): JsonObject = withXpDefaults(state, listOf(XpAction.CAST, XpAction.CATCH))

    /** The livestock tunables as version 8 saved them, at the top level (the names as they were then). */
    private val TOP_LEVEL_LIVESTOCK = setOf(
        "butcherStartingCash", "butcherStartingHens", "coopCapacity", "penCapacity", "livestockPermitPrice",
        "livestockPermitRenewal", "chickPrice", "pigletPrice", "pigletLivestockLevel", "feedPricePerKg",
        "butcherFeedDiscountPercent", "chickenFeedGrams", "pigFeedGrams", "chickenAdultFedDays", "pigReadyFedDays",
        "eggsPerHenPerDay", "chickenMeatYield", "porkYield",
    )

    /**
     * Version 8 → 9: the livestock numbers moved into [Tunables.livestock] (CTL-609), so a world keeps the ones it
     * was saved with. The first-season goals ([Tunables.goals]) were never saved before, so they load at their
     * defaults, the numbers the game used then.
     */
    internal fun livestockNested(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        val moved = tunables.filterKeys { it in TOP_LEVEL_LIVESTOCK }
        if (moved.isEmpty()) return state
        val livestock = JsonObject((tunables["livestock"] as? JsonObject).orEmpty() + moved)
        return JsonObject(state + ("tunables" to JsonObject(tunables - moved.keys + ("livestock" to livestock))))
    }

    /**
     * Version 7 → 8: the healer charges a share of net worth (CTL-507, Design Review M4), not of cash. The old
     * percent-of-cash and its ₱500 cap have no meaning under the new rule, so a world saved before gets the new
     * healer's defaults; its players keep everything they have (a butcher's animals included: only new butchers get
     * the starting hens).
     */
    internal fun healerOnNetWorth(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: return state
        return JsonObject(state + ("tunables" to JsonObject(tunables - setOf("healerFeePercent", "healerMaxFee"))))
    }

    /**
     * Version 6 → 7: the marketplace board (CTL-408). A world saved before starts with an empty board and nobody's
     * money on it; nothing it had changes.
     */
    internal fun marketplaceBoard(state: JsonObject): JsonObject {
        val empty = mapOf("board" to JsonArray(emptyList()), "nextOrderId" to JsonPrimitive(1))
        return JsonObject(empty + state)
    }

    /**
     * Version 5 → 6: upkeep (CTL-407): land tax and tool wear. A world saved before keeps playing without them, so
     * loading it doesn't change its costs; tier 2 tools and the house upgrade are on sale there too.
     */
    internal fun upkeep(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: JsonObject(emptyMap())
        val none = mapOf("landTaxPermille" to JsonPrimitive(0), "toolWearPerUse" to JsonPrimitive(0))
        return JsonObject(state + ("tunables" to JsonObject(none + tunables)))
    }

    /**
     * Version 4 → 5: economy events (CTL-406, default Normal). A world saved before keeps playing without them, so
     * loading it doesn't change its markets; the host can turn them on.
     */
    internal fun economyEvents(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: JsonObject(emptyMap())
        val off = mapOf("economyEvents" to JsonPrimitive(EventFrequency.OFF.name))
        return JsonObject(state + ("tunables" to JsonObject(off + tunables)))
    }

    /** A household budget no market reaches: saves before version 4 had none (₱1,000,000 a resident a day). */
    const val UNLIMITED_HOUSEHOLD_SPEND = 1_000_000L

    /**
     * Version 3 → 4: the NPC household budget (CTL-405). A world saved before keeps buyers without a budget, so
     * loading it doesn't change what its stalls sell.
     */
    internal fun householdBudget(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: JsonObject(emptyMap())
        val unlimited = mapOf("householdSpendPerResident" to JsonPrimitive(UNLIMITED_HOUSEHOLD_SPEND))
        return JsonObject(state + ("tunables" to JsonObject(unlimited + tunables)))
    }

    /** The wholesale spread every save before version 3 was played with: ±5%. */
    private const val OLD_WHOLESALE_SPREAD_PERCENT = 5

    /**
     * Version 2 → 3: the wholesale spread became tunable (CTL-404, default 12%). A world saved before keeps the ±5%
     * it was played with, so loading it doesn't change its prices.
     */
    internal fun wholesaleSpread(state: JsonObject): JsonObject {
        val tunables = state["tunables"] as? JsonObject ?: JsonObject(emptyMap())
        val old = JsonPrimitive(OLD_WHOLESALE_SPREAD_PERCENT)
        val spread = listOf("wholesaleBuySurchargePercent", "wholesaleSellDiscountPercent").associateWith { old }
        return JsonObject(state + ("tunables" to JsonObject(spread + tunables)))
    }

    /**
     * Version 1 → 2: one clock per player (CTL-202). A world-level `clock` or `stamina` moves onto the first player
     * (p1) unless that player already has their own; every other field, debt included, is kept as it is.
     */
    internal fun clockPerPlayer(state: JsonObject): JsonObject {
        val players = state["players"] as? JsonArray ?: return state
        val moved = listOf("clock", "stamina").mapNotNull { key -> state[key]?.let { key to it } }.toMap()
        if (moved.isEmpty()) return state
        val first = players.firstOrNull() as? JsonObject ?: return JsonObject(state - moved.keys)
        val upgraded = JsonObject(moved.filterKeys { it !in first } + first)
        return JsonObject(state - moved.keys + ("players" to JsonArray(listOf(upgraded) + players.drop(1))))
    }

    // Defaults are written out so a later change of a default never changes what an old save means.
    private val json = Json { encodeDefaults = true }

    /** The save JSON for [state], stamped with [CURRENT_VERSION]. */
    fun encode(state: GameState): String = json.encodeToString(SaveEnvelope(CURRENT_VERSION, state))

    /** Reads save JSON, migrating older versions; any problem comes back as a typed [DecodeResult], never thrown. */
    fun decode(text: String): DecodeResult = decode(text, MIGRATIONS, CURRENT_VERSION)

    internal fun decode(text: String, migrations: Map<Int, SaveMigration>, currentVersion: Int): DecodeResult {
        try {
            val envelope = json.parseToJsonElement(text).jsonObject
            val version = envelope.getValue("version").jsonPrimitive.int
            if (version > currentVersion) return DecodeResult.NewerVersion(version, currentVersion)
            var state = envelope.getValue("state").jsonObject
            // Before version 17 a save held yesterday's middles only, no today (CTL-825).
            val noHistory = "middleHistory" !in state
            for (from in version until currentVersion) {
                val migrate = migrations[from] ?: return DecodeResult.MissingMigration(from)
                state = migrate(state)
            }
            val decoded = json.decodeFromJsonElement(GameState.serializer(), state)
            // A history migrated from yesterday's middles (CTL-825) gets today's middle last.
            val migrated = noHistory && version < 17 && currentVersion >= 17
            val loaded = if (migrated) decoded.withTodayInHistory() else decoded
            return DecodeResult.Ok(loaded, version)
        } catch (e: IllegalArgumentException) {
            // SerializationException, a bad number and GameDate's own check all land here.
            return DecodeResult.Corrupt(e.message ?: "unreadable save")
        } catch (e: NoSuchElementException) {
            return DecodeResult.Corrupt(e.message ?: "unreadable save")
        }
    }
}
