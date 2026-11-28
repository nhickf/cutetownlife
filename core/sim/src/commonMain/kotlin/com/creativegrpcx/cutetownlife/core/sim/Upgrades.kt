package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock

/** What the Hardware Store sells (CTL-311); each is bought once. */
enum class Upgrade {
    /** Buyers weigh the stall × [Tunables.stallDisplayWeightPercent]; needs a stall. */
    STALL_DISPLAY,

    /** Goods keep [Tunables.iceBoxExtraDays] longer before they spoil. */
    ICE_BOX,
}

/** [upgrade]'s price. */
fun Tunables.price(upgrade: Upgrade): Long = when (upgrade) {
    Upgrade.STALL_DISPLAY -> stallDisplayPrice
    Upgrade.ICE_BOX -> iceBoxPrice
}

/** True while the Hardware Store takes an [Tunables.errandCost]-long visit starting at [clock] (08:00, ending by 18:00). */
fun Tunables.hardwareStoreOpen(clock: Clock): Boolean =
    clock >= hardwareOpens && clock.minutes + errandCost.minutes <= hardwareCloses.minutes

/** Whether [Player] owns [upgrade]. */
fun Player.owns(upgrade: Upgrade): Boolean = when (upgrade) {
    Upgrade.STALL_DISPLAY -> stallDisplay
    Upgrade.ICE_BOX -> iceBox
}

/** Buys [upgrade] at the Hardware Store: its price ([MoneyFlow.UPGRADES]), 10 minutes, no stamina. */
internal fun GameState.buyUpgrade(actor: String, upgrade: Upgrade): Outcome {
    val player = player(actor)
    val price = tunables.price(upgrade)
    return when {
        !tunables.hardwareStoreOpen(player.clock) -> reject(Rejection.HardwareStoreClosed)

        player.owns(upgrade) -> reject(Rejection.AlreadyOwned(upgrade))

        upgrade == Upgrade.STALL_DISPLAY && player.stall == null -> reject(Rejection.NoStall)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            val bought = when (upgrade) {
                Upgrade.STALL_DISPLAY -> it.copy(stallDisplay = true)
                Upgrade.ICE_BOX -> it.copy(iceBox = true)
            }
            bought.copy(cash = it.cash - price).flow(MoneyFlow.UPGRADES, -price)
        }
    }
}
