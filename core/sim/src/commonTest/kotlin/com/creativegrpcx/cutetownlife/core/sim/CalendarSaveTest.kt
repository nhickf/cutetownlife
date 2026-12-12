package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-821: the festival days are core:model's calendar, not save data; an older save drops its `festivalDays`. */
class CalendarSaveTest {
    @Test
    fun aVersion13SaveLoadsWithoutFestivalDays() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject - "calendar" +
            ("festivalDays" to JsonArray(listOf(JsonPrimitive(14), JsonPrimitive(28))))
        val v13 = JsonObject(
            mapOf("version" to JsonPrimitive(13), "state" to JsonObject(state + ("tunables" to JsonObject(tunables)))),
        ).toString()

        val result = SaveCodec.decode(v13)

        assertIs<DecodeResult.Ok>(result)
        assertEquals(13, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(CalendarTunables(), result.state.tunables.calendar)
        assertEquals(86, SaveCodec.CURRENT_VERSION)
        assertFalse("festivalDays" in SaveCodec.encode(result.state))
    }
}
