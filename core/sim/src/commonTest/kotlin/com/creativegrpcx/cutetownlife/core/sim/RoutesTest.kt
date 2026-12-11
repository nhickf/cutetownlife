package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The region map's routes (CTL-1000, D-1501): each place opens with its projects, the quarry reads the mining trip's
 * minutes and fare, the island waits for a later update, and save 69.
 */
class RoutesTest {
    private fun world(vararg built: TownProject): GameState =
        GameState.newSolo(seed = 1, role = Role.FARMER).copy(projects = built.toSet())

    @Test
    fun nothingIsOpenInANewVillage() {
        val state = world()
        Route.entries.forEach { assertFalse(state.routeOpen(it), "$it") }
        assertEquals(listOf(TownProject.FISHING_PIER), state.routeMissing(Route.COAST))
        assertEquals(listOf(TownProject.WAITING_SHED, TownProject.QUARRY_ROAD), state.routeMissing(Route.CITY))
    }

    @Test
    fun eachPlaceOpensWithItsProjects() {
        assertTrue(world(TownProject.FISHING_PIER).routeOpen(Route.COAST))
        assertTrue(world(TownProject.QUARRY_ROAD).routeOpen(Route.QUARRY))
        assertFalse(world(TownProject.QUARRY_ROAD).routeOpen(Route.CITY))
        assertEquals(listOf(TownProject.WAITING_SHED), world(TownProject.QUARRY_ROAD).routeMissing(Route.CITY))
        assertFalse(world(TownProject.WAITING_SHED).routeOpen(Route.CITY))
        assertTrue(world(TownProject.WAITING_SHED, TownProject.QUARRY_ROAD).routeOpen(Route.CITY))
    }

    @Test
    fun theIslandIsALaterUpdateWhateverIsBuilt() {
        val all = world(*TownProject.entries.toTypedArray())
        assertFalse(all.routeOpen(Route.ISLAND))
        assertTrue(all.routeMissing(Route.ISLAND).isEmpty())
        assertEquals(RouteMode.BOAT, all.tunables.routeSpec(Route.ISLAND).mode)
    }

    @Test
    fun minutesAndFaresFollowTheDocAndTheQuarryTrip() {
        val state = world()
        assertEquals(30, state.tunables.routeMinutes(Route.COAST))
        assertEquals(20L, state.routeFare(Route.COAST))
        assertEquals(60, state.tunables.routeMinutes(Route.CITY))
        assertEquals(30L, state.routeFare(Route.CITY))
        assertEquals(45, state.tunables.routeMinutes(Route.ISLAND))
        assertEquals(50L, state.routeFare(Route.ISLAND))
        assertEquals(state.tunables.mining.tripMinutes, state.tunables.routeMinutes(Route.QUARRY))
        assertEquals(40, state.tunables.routeMinutes(Route.QUARRY))
        assertEquals(25L, state.routeFare(Route.QUARRY))
        val dearer = state.copy(tunables = state.tunables.copy(mining = state.tunables.mining.copy(tripMinutes = 50)))
        assertEquals(50, dearer.tunables.routeMinutes(Route.QUARRY))
    }

    @Test
    fun faresInflate() {
        val state = world().copy(priceIndexPermille = 1_100)
        assertEquals(33L, state.routeFare(Route.CITY))
    }

    @Test
    fun aVersion68SaveGetsTheDefaultRoutes() {
        val played = world(TownProject.QUARRY_ROAD)
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(69, SaveCodec.CURRENT_VERSION)
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = government.getValue("town").jsonObject
        val old = JsonObject(
            state + (
                "tunables" to JsonObject(
                    tunables + ("government" to JsonObject(government + ("town" to JsonObject(town - "routes")))),
                )
                ),
        )
        val v68 = JsonObject(root + ("version" to JsonPrimitive(68)) + ("state" to old))
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(v68.toString()))
        assertEquals(68, loaded.fromVersion)
        assertEquals(DEFAULT_ROUTES, loaded.state.tunables.government.town.routes)
        assertTrue(loaded.state.routeOpen(Route.QUARRY))
    }
}
