package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-891: the engine posts fix requests; until CTL-892 draws them, the screens show only BRINGs. */
class FixRequestsHiddenTest {
    private fun fix(id: Int, takenBy: String? = null) = Request(
        id = id,
        kind = RequestKind.FIX,
        requester = "rudy",
        itemId = "",
        count = 0,
        pay = 450,
        postedOn = 3,
        dueDay = 5,
        takenBy = takenBy,
        place = "market-roof",
    )

    private val bring = Request(
        id = 3,
        requester = "mel",
        itemId = ItemIds.TOMATO,
        count = 3,
        pay = 300,
        postedOn = 3,
        dueDay = 5,
    )

    private val state = GameState.newFarmer(seed = 1).copy(
        date = GameDate(3),
        requests = listOf(fix(1), fix(2, takenBy = SOLO_PLAYER_ID), bring),
        nextRequestId = 4,
    )

    @Test
    fun theBoardTheMarksAndGiveSkipFixRequests() {
        val player = state.players.first()
        val view = state.requestsView(player)
        assertEquals(listOf(3), view.open.map { it.requestId })
        assertTrue(view.mine.isEmpty())
        assertEquals(setOf("mel"), state.requestMarks(player))
        assertNull(state.giveOffer(player, "rudy"))
        assertEquals(listOf("1 request on the board"), state.villageToday(player).take(1))
    }
}
