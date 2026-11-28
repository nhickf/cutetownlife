package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SaveRoundTripTest {
    @Test
    fun tenDaysOfTheFarmerBotRoundTrip() {
        val state = FarmerBrain(seed = 42).apply { play(days = 10) }.state
        assertEquals(11, state.date.day)
        assertNotEquals(Balance.DEFAULT.farmerStartingCash, state.players.single().cash)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }
}
