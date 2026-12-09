package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The 7-day price history (CTL-825; CTL-819 kept yesterday's only): each night ends by adding each wholesale good's
 * middle as the market opens, today's last, at most [MIDDLE_HISTORY_DAYS].
 */
class MiddleHistoryTest {
    @Test
    fun aNewWorldHasTodayOnly() {
        val fresh = GameState.new(seed = 3)
        assertEquals(emptyMap(), fresh.middleHistory)
        assertEquals(listOf(fresh.wholesaleMiddle(ItemIds.TOMATO)), fresh.middleHistory(ItemIds.TOMATO))
        assertNull(fresh.yesterdayMiddle(ItemIds.TOMATO))
    }

    @Test
    fun eachNightAddsTheMiddleTheMarketOpensAt() {
        val fresh = GameState.new(seed = 3)
        // Tomatoes ran short today: the evening's price is high, and the night's restock brings it down.
        val normal = Wholesale.normalStock(fresh.tunables, fresh.population, ItemIds.TOMATO)
        val evening = fresh.copy(wholesaleStock = fresh.wholesaleStock + (ItemIds.TOMATO to normal / 4))

        val morning = reduce(evening, Action.Sleep).state

        assertEquals(Wholesale.goods(morning.tunables), morning.middleHistory.keys)
        assertEquals(listOf(morning.wholesaleMiddle(ItemIds.TOMATO)), morning.middleHistory(ItemIds.TOMATO))
        assertTrue(morning.wholesaleMiddle(ItemIds.TOMATO) < evening.wholesaleMiddle(ItemIds.TOMATO))

        val next = reduce(morning, Action.Sleep).state
        assertEquals(
            listOf(morning.wholesaleMiddle(ItemIds.TOMATO), next.wholesaleMiddle(ItemIds.TOMATO)),
            next.middleHistory(ItemIds.TOMATO),
        )
        // Yesterday's middle is the history's second-to-last.
        assertEquals(morning.wholesaleMiddle(ItemIds.TOMATO), next.yesterdayMiddle(ItemIds.TOMATO))
    }

    @Test
    fun theHistoryKeepsSevenDaysOldestDropped() {
        var state = GameState.new(seed = 3)
        val opened = mutableListOf<Long>()
        repeat(9) {
            // Each day a different shortage, so the days' middles differ.
            val normal = Wholesale.normalStock(state.tunables, state.population, ItemIds.RICE)
            state = state.copy(wholesaleStock = state.wholesaleStock + (ItemIds.RICE to normal * (it + 1) / 10))
            state = reduce(state, Action.Sleep).state
            opened += state.wholesaleMiddle(ItemIds.RICE)
        }

        assertEquals(MIDDLE_HISTORY_DAYS, state.middleHistory(ItemIds.RICE).size)
        assertEquals(opened.takeLast(7), state.middleHistory(ItemIds.RICE))
        assertEquals(opened[7], state.yesterdayMiddle(ItemIds.RICE))
        assertTrue(Wholesale.goods(state.tunables).all { state.middleHistory(it).size == 7 })
    }

    @Test
    fun theMiddleIsTheBoardMidpointAsTheMarketOpens() {
        val state = GameState.new(seed = 3)
        assertEquals(
            state.wholesaleMidPrice(state.players.first().id, ItemIds.RICE),
            state.wholesaleMiddle(ItemIds.RICE),
        )
    }

    @Test
    fun aVersion16SaveStartsFromYesterdaysMiddle() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val yesterday = JsonObject(mapOf(ItemIds.TOMATO to JsonPrimitive(41)))
        val state = envelope.getValue("state").jsonObject - "middleHistory" + ("yesterdayMiddles" to yesterday)
        val v16 = JsonObject(mapOf("version" to JsonPrimitive(16), "state" to JsonObject(state))).toString()

        val result = SaveCodec.decode(v16)

        assertIs<DecodeResult.Ok>(result)
        assertEquals(16, result.fromVersion)
        val today = played.wholesaleMiddle(ItemIds.TOMATO)
        assertEquals(listOf(41L, today), result.state.middleHistory(ItemIds.TOMATO))
        assertEquals(41L, result.state.yesterdayMiddle(ItemIds.TOMATO))
        // A good with no yesterday starts from today.
        assertEquals(listOf(played.wholesaleMiddle(ItemIds.RICE)), result.state.middleHistory(ItemIds.RICE))
        assertTrue("yesterdayMiddles" !in SaveCodec.encode(result.state))
        assertEquals(49, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion12SaveLoadsWithTodayOnly() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject - "middleHistory"
        val v12 = JsonObject(mapOf("version" to JsonPrimitive(12), "state" to JsonObject(state))).toString()

        val result = SaveCodec.decode(v12)

        assertIs<DecodeResult.Ok>(result)
        assertEquals(12, result.fromVersion)
        assertEquals(played, result.state)
    }

    @Test
    fun theHistoryRoundTrips() {
        var state = GameState.new(seed = 5)
        repeat(3) { state = reduce(state, Action.Sleep).state }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }
}
