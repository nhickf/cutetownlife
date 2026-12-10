package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * What one piece of jewelry crafted at Ramon's forge takes (CTL-969, design doc Jewelry table, D-1104; DECISIONS
 * 2026-12-10): [ingredients] (oldest first), [pesos] before inflation ([craftPrice]), [minutes] at the forge and
 * Mining [miningLevel]. No stamina.
 */
@Serializable
data class CraftSpec(val ingredients: List<Ingredient>, val pesos: Long, val minutes: Int, val miningLevel: Int) {
    companion object {
        private fun one(itemId: String, units: Long = 1) = Ingredient(listOf(itemId), units)

        /** The four pieces ([RelationshipTunables.crafted]'s default), in menu order. */
        val DEFAULTS: Map<String, CraftSpec> = mapOf(
            ItemIds.COPPER_RING to CraftSpec(listOf(one(ItemIds.COPPER_BAR), one(ItemIds.QUARTZ)), 50, 30, 3),
            ItemIds.SILVER_NECKLACE to CraftSpec(listOf(one(ItemIds.SILVER_BAR, 2)), 100, 30, 5),
            ItemIds.JADE_CHARM to CraftSpec(listOf(one(ItemIds.JADE), one(ItemIds.SILVER_BAR)), 150, 30, 6),
            ItemIds.RUBY_RING to CraftSpec(listOf(one(ItemIds.RUBY), one(ItemIds.GOLD_BAR)), 200, 45, 6),
        )
    }
}

/**
 * The crafted jewelry's ids (CTL-969): copper ring, silver necklace, jade charm and ruby ring. Fixed (tastes and the
 * festival stalls' pools read it); [RelationshipTunables.crafted] holds their recipes.
 */
val CRAFTED_JEWELRY: List<String> = listOf(
    ItemIds.COPPER_RING,
    ItemIds.SILVER_NECKLACE,
    ItemIds.JADE_CHARM,
    ItemIds.RUBY_RING,
)

/** True for a piece of crafted jewelry ([CRAFTED_JEWELRY]). */
fun isCraftedJewelry(itemId: String): Boolean = itemId in CRAFTED_JEWELRY

/** What crafting [itemId] costs today besides its goods: its [CraftSpec.pesos] after inflation (0 when not crafted). */
fun GameState.craftPrice(itemId: String): Long = inflated(tunables.relationships.crafted[itemId]?.pesos ?: 0)

/**
 * Why [Action.CraftJewelry] of [itemId] would be refused for [player] now, or null when it goes through. In order:
 * [Rejection.NotOnMenu] (not in [RelationshipTunables.crafted]), [Rejection.BlacksmithClosed],
 * [Rejection.SkillTooLow] (Mining), [Rejection.NotEnoughGoods] (the first ingredient short), [Rejection.NotEnoughCash],
 * [Rejection.TooLate] (the work would end after the forge closes).
 */
fun GameState.craftRefusal(player: Player, itemId: String): Rejection? {
    val spec = tunables.relationships.crafted[itemId] ?: return Rejection.NotOnMenu(itemId)
    val short = spec.ingredients.firstOrNull { it.held(player.inventory) < it.units }
    val price = craftPrice(itemId)
    val endsAt = player.clock.minutes + spec.minutes
    return when {
        !tunables.blacksmithOpen(player.clock) -> Rejection.BlacksmithClosed
        player.level(Skill.MINING) < spec.miningLevel -> Rejection.SkillTooLow(Skill.MINING, spec.miningLevel)
        short != null -> Rejection.NotEnoughGoods(short.anyOf.first(), short.held(player.inventory))
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        endsAt > tunables.mining.blacksmithCloses.minutes -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/**
 * [Action.CraftJewelry]: one piece of [itemId] at the forge ([craftRefusal]): its goods taken oldest first,
 * [craftPrice] paid ([MoneyFlow.JEWELRY]), [CraftSpec.minutes] on the clock and no stamina; the piece into the bag and
 * [XpAction.MINE] × 2 Mining XP ([gainXp]).
 */
internal fun GameState.craftJewelry(actor: String, itemId: String): Outcome {
    craftRefusal(player(actor), itemId)?.let { return reject(it) }
    val spec = tunables.relationships.crafted.getValue(itemId)
    val price = craftPrice(itemId)
    return spend(Cost(spec.minutes, 0), actor) {
        val used = spec.ingredients.fold(it.inventory) { bag, line -> bag.takeAnyOf(line).first }
        it.copy(cash = it.cash - price, inventory = used.add(itemId, 1, date))
            .flow(MoneyFlow.JEWELRY, -price)
            .gainXp(tunables, XpAction.MINE, units = CRAFT_XP_UNITS)
    }
}

/** A crafted piece gives [XpAction.MINE]'s XP this many times (DECISIONS 2026-12-10). */
private const val CRAFT_XP_UNITS = 2
