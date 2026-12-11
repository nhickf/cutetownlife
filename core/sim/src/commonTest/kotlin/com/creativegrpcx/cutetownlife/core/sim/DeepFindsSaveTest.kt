package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-839: a world saved before the deep floors' own multiplier keeps the finds it had (deepFindPercent 100). */
class DeepFindsSaveTest {
    /** [played] as a version 14 save wrote it: the same mining tunables, without `deepFindPercent`. */
    private fun asVersion14(played: GameState): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val mining = tunables.getValue("mining").jsonObject - "deepFindPercent"
        val older = JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to JsonObject(mining)))))
        return JsonObject(mapOf("version" to JsonPrimitive(14), "state" to older)).toString()
    }

    @Test
    fun aVersion14SaveKeepsItsDeepFinds() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        assertEquals(38, played.tunables.mining.deepFindPercent)

        val result = SaveCodec.decode(asVersion14(played))

        assertIs<DecodeResult.Ok>(result)
        assertEquals(14, result.fromVersion)
        val kept = played.tunables.copy(mining = played.tunables.mining.copy(deepFindPercent = 100))
        assertEquals(played.copy(tunables = kept), result.state)
        // The deep floors find what mineKgPercent alone gives, as before CTL-839.
        assertEquals(result.state.tunables.mining.mineKgPercent, result.state.tunables.mining.findPercent(15))
        assertEquals(69, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aSaveWithItsOwnDeepFindsKeepsThem() {
        val played = reduce(GameState.new(seed = 5), Action.Sleep).state
        val custom = played.copy(
            tunables = played.tunables.copy(mining = played.tunables.mining.copy(deepFindPercent = 70)),
        )

        assertEquals(DecodeResult.Ok(custom, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(custom)))
        // The migration leaves a mining table that already has the number alone.
        val state = Json.parseToJsonElement(SaveCodec.encode(custom)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.deepFinds(state))
    }
}
