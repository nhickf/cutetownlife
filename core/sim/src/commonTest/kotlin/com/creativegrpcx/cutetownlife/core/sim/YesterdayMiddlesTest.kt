package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The Village Daily's "vs yesterday" (CTL-819): each night keeps the wholesale middles before the market restocks. */
class YesterdayMiddlesTest {
    @Test
    fun aNewWorldHasNoYesterday() {
        assertEquals(emptyMap(), GameState.new(seed = 3).yesterdayMiddles)
    }

    @Test
    fun eachNightRecordsTheMiddlesBeforeThePricesMove() {
        val fresh = GameState.new(seed = 3)
        // Tomatoes ran short today: the evening's price is high, and the night's restock brings it down.
        val normal = Wholesale.normalStock(fresh.tunables, fresh.population, ItemIds.TOMATO)
        val evening = fresh.copy(wholesaleStock = fresh.wholesaleStock + (ItemIds.TOMATO to normal / 4))
        val expected = Wholesale.goods(evening.tunables).associateWith { evening.wholesaleMiddle(it) }

        val morning = reduce(evening, Action.Sleep).state

        assertEquals(expected, morning.yesterdayMiddles)
        assertTrue(morning.wholesaleMiddle(ItemIds.TOMATO) < morning.yesterdayMiddles.getValue(ItemIds.TOMATO))
        // The next night writes over it.
        val next = reduce(morning, Action.Sleep).state
        assertEquals(morning.wholesaleMiddle(ItemIds.TOMATO), next.yesterdayMiddles.getValue(ItemIds.TOMATO))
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
    fun aVersion12SaveLoadsWithNoYesterday() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject - "yesterdayMiddles"
        val v12 = JsonObject(mapOf("version" to JsonPrimitive(12), "state" to JsonObject(state))).toString()

        val result = SaveCodec.decode(v12)

        assertIs<DecodeResult.Ok>(result)
        assertEquals(12, result.fromVersion)
        assertEquals(played.copy(yesterdayMiddles = emptyMap()), result.state)
        assertEquals(15, SaveCodec.CURRENT_VERSION)
    }
}
