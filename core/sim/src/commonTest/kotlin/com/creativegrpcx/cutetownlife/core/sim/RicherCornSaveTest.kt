package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-881: feed corn is richer (2,000); a world saved at the old default (1,400) moves, a what-if value stays. */
class RicherCornSaveTest {
    /** [played] as a version 21 save wrote it, its `cornFeedPermille` set to [permille]. */
    private fun asVersion21(played: GameState, permille: Long): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val livestock = tunables.getValue("livestock").jsonObject + ("cornFeedPermille" to JsonPrimitive(permille))
        val older = JsonObject(state + ("tunables" to JsonObject(tunables + ("livestock" to JsonObject(livestock)))))
        return JsonObject(mapOf("version" to JsonPrimitive(21), "state" to older)).toString()
    }

    @Test
    fun theDefaultIsTwoKilosOfFeedAKiloOfCorn() {
        assertEquals(2_000, Balance.DEFAULT.livestock.cornFeedPermille)
        assertEquals(55, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aVersion21SaveAtTheOldDefaultMovesToTheNewOne() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state

        val result = SaveCodec.decode(asVersion21(played, permille = 1_400))

        assertIs<DecodeResult.Ok>(result)
        assertEquals(21, result.fromVersion)
        assertEquals(2_000, result.state.tunables.livestock.cornFeedPermille)
        assertEquals(played, result.state)
    }

    @Test
    fun aVersion21SaveWithAWhatIfValueKeepsIt() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state

        val result = SaveCodec.decode(asVersion21(played, permille = 1_700))

        assertIs<DecodeResult.Ok>(result)
        val kept = played.tunables.copy(livestock = played.tunables.livestock.copy(cornFeedPermille = 1_700))
        assertEquals(played.copy(tunables = kept), result.state)
    }

    @Test
    fun aSaveRoundTripsWithItsOwnCornNumber() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        // 1,400 saved at version 22 is a what-if now: it stays.
        val old = played.copy(
            tunables = played.tunables.copy(livestock = played.tunables.livestock.copy(cornFeedPermille = 1_400)),
        )
        assertEquals(DecodeResult.Ok(old, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(old)))
        // The migration leaves a world without the old default alone.
        val state = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.richerCorn(state))
    }
}
