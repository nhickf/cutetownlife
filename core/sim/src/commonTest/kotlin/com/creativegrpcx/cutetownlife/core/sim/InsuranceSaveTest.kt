package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-843: a world saved before crop insurance loads with no policy and the insurance numbers at their defaults. */
class InsuranceSaveTest {
    /** [played] as a version 15 save wrote it: no insurance tunables, no policy or claim on its players. */
    private fun asVersion15(played: GameState): String {
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject - "insurance"
        val players = (state.getValue("players") as JsonArray).map {
            JsonObject(it.jsonObject - "insuredSeason" - "insuranceClaim")
        }
        val older = JsonObject(state + ("tunables" to JsonObject(tunables)) + ("players" to JsonArray(players)))
        return JsonObject(mapOf("version" to JsonPrimitive(15), "state" to older)).toString()
    }

    @Test
    fun aVersion15SaveLoadsUninsuredWithDefaultNumbers() {
        val played = reduce(GameState.newFarmer(seed = 3), Action.Sleep).state

        val result = SaveCodec.decode(asVersion15(played))

        assertIs<DecodeResult.Ok>(result)
        assertEquals(15, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(InsuranceTunables(), result.state.tunables.insurance)
        assertEquals(null, result.state.players.single().insuredSeason)
        assertEquals(38, SaveCodec.CURRENT_VERSION)
    }

    @Test
    fun aPolicyAndItsOwnNumbersSurviveASave() {
        val played = reduce(GameState.newFarmer(seed = 3), Action.Sleep).state
        val custom = played.copy(
            tunables = played.tunables.copy(
                insurance = InsuranceTunables(premiumPerPlot = mapOf(Season.TYPHOON to 90), payoutPercent = 60),
            ),
            players = played.players.map {
                it.copy(insuredSeason = GameDate(1), insuranceClaim = mapOf("rice" to 12L))
            },
        )

        assertEquals(DecodeResult.Ok(custom, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(custom)))
        val state = Json.parseToJsonElement(SaveCodec.encode(custom)).jsonObject.getValue("state").jsonObject
        assertEquals(state, SaveCodec.cropInsurance(state))
    }
}
