package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.FishingTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.upgradePrice

/**
 * Something a brain may buy to grow (CTL-312): a plot lease, a Hardware Store upgrade, a crab trap, the quarry pass,
 * an animal.
 */
sealed interface Purchase {
    /** The action that buys it. */
    val action: Action

    /** What it costs in [state] (today's prices, inflation included). */
    fun price(state: GameState): Long

    /** Bought at the Hardware Store, so only in its hours. */
    val atHardwareStore: Boolean get() = false

    /** One more plot at the Village Hall. */
    data object Plot : Purchase {
        override val action: Action = Action.LeasePlot

        override fun price(state: GameState): Long = state.tunables.plotLeasePrice
    }

    /** A Hardware Store upgrade. */
    data class Store(val upgrade: Upgrade) : Purchase {
        override val action: Action = Action.BuyUpgrade(upgrade)
        override val atHardwareStore: Boolean get() = true

        override fun price(state: GameState): Long = state.upgradePrice(upgrade)
    }

    /** A crab trap (CTL-702), from Fishing 5, at most [FishingTunables.maxTraps]. */
    data object Trap : Purchase {
        override val action: Action = Action.BuyTrap
        override val atHardwareStore: Boolean get() = true

        override fun price(state: GameState): Long = state.inflated(state.tunables.fishing.trapPrice)
    }

    /** The quarry pass at the village hall (CTL-704), for a miner ([Brain.miner]) once the quarry road is built. */
    data object QuarryPass : Purchase {
        override val action: Action = Action.BuyQuarryPass

        override fun price(state: GameState): Long = state.inflated(state.tunables.mining.passPrice)
    }

    /** A chick or a piglet. */
    data class Animal(val kind: AnimalKind) : Purchase {
        override val action: Action = Action.BuyAnimal(kind)

        override fun price(state: GameState): Long = when (kind) {
            AnimalKind.CHICKEN -> state.tunables.livestock.chickPrice
            AnimalKind.PIG -> state.tunables.livestock.pigletPrice
        }

        /** What it eats a day, in grams. */
        fun feedGrams(tunables: Tunables): Long = when (kind) {
            AnimalKind.CHICKEN -> tunables.livestock.chickenFeedGrams
            AnimalKind.PIG -> tunables.livestock.pigFeedGrams
        }

        /** Fed days before it earns anything: a chick lays from adulthood, a pig is ready to butcher. */
        fun fedDaysToEarn(tunables: Tunables): Int = when (kind) {
            AnimalKind.CHICKEN -> tunables.livestock.chickenAdultFedDays
            AnimalKind.PIG -> tunables.livestock.pigReadyFedDays
        }
    }
}

/**
 * The one purchase rule every brain shares (CTL-312): buy when the expected payback, price ÷ expected extra profit a
 * day, is within the difficulty's limit, and a week of costs (plus the feed for the animals, [Brain.feedReserve])
 * stays in cash after buying.
 */
object PurchaseRule {
    /**
     * The payback limit in days on [date]: Easy [Tunables.easyPaybackDays], Normal (and a human bot, [difficulty]
     * null) [Tunables.normalPaybackDays], Hard anything that pays back within the season (the days left in it).
     */
    fun paybackLimitDays(tunables: Tunables, difficulty: Difficulty?, date: GameDate): Int = when (difficulty) {
        Difficulty.EASY -> tunables.easyPaybackDays
        Difficulty.NORMAL, null -> tunables.normalPaybackDays
        Difficulty.HARD -> GameDate.DAYS_PER_SEASON - date.dayOfSeason + 1
    }

    /** Whether to buy for [price] with [gainPerDay] expected, holding [cash], when [reserve] must stay in cash. */
    fun shouldBuy(price: Long, gainPerDay: Double, cash: Long, reserve: Long, limitDays: Int): Boolean =
        gainPerDay > 0 && price / gainPerDay <= limitDays && cash - price >= reserve
}
