package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import kotlin.test.Test
import kotlin.test.assertEquals

/** CTL-311: actors.csv's upgrades_bought and the UPGRADE milestones count leased plots and Hardware Store upgrades. */
class UpgradesBoughtTest {
    @Test
    fun leasedPlotsAndUpgradesCountButTheStartingKitDoesNot() {
        val farmer = GameState.newFarmer(seed = 1).players.single()
        assertEquals(emptyList(), farmer.upgradesBought(startPlots = farmer.plots.size))
        val grown = farmer.copy(plots = farmer.plots + Plot.Empty + Plot.Empty, iceBox = true)
        assertEquals(listOf("plot 1", "plot 2", "ice_box"), grown.upgradesBought(startPlots = farmer.plots.size))
        val vendor = GameState.newVendor(seed = 1).players.single().copy(stallDisplay = true)
        assertEquals(listOf("stall_display"), vendor.upgradesBought(startPlots = 0))
    }
}
