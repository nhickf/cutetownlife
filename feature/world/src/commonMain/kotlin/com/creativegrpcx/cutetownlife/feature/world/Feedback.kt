package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * The kinds of floating text (D-601): each has its colour, and its sign and label say what it is. [Stamina] is
 * stamina gained by eating (D-1301: "+25 stamina" over the player).
 */
enum class FloatKind { Item, Xp, Money, Cost, Stamina }

/**
 * One floating text (D-601): [amount] of [label] ("Tomato", "Farming XP"). Items, XP and stamina gained rise over the
 * player, money under the wallet, a stamina cost under the stamina bar. The same kind and label within 0.5 s merge
 * (the screen adds the amounts).
 */
data class FloatText(val kind: FloatKind, val amount: Long, val label: String = "") {
    val text: String
        get() = when (kind) {
            FloatKind.Item -> "+$amount $label"
            FloatKind.Xp -> "+$amount $label"
            FloatKind.Money -> if (amount >= 0) "+${pesos(amount)}" else pesos(amount)
            FloatKind.Cost -> "−${-amount}"
            FloatKind.Stamina -> "+$amount stamina"
        }

    /** True when [other] adds to this one instead of showing as its own line. */
    fun mergesWith(other: FloatText): Boolean = kind == other.kind && label == other.label
}

/** A tool or farm effect (D-602): the atlas strip [sprite] played once on [tile]. */
data class Fx(val sprite: String, val tile: Tile)

/** What one action showed in the world: its floats and its effect. [id] makes each one new. */
data class Feedback(val id: Int, val floats: List<FloatText>, val fx: Fx? = null)

/** The effect strip each farm verb plays (D-602): splash on watering, seeds on planting, a pop on harvesting. */
internal fun Verb.fx(): String? = when (this) {
    Verb.Water -> "FX/Splash"
    Verb.Plant -> "FX/Seed"
    Verb.Harvest, Verb.PickEarly -> "FX/Pop"
    else -> null
}

/**
 * The floats for what changed between [before] and [after] one action: goods gained (by quality: "Tomato (silver)"),
 * XP per skill in whole points, money, and the stamina spent or (eating) gained.
 */
fun floatsOf(before: Player, after: Player): List<FloatText> {
    val items = after.inventory.batches.flatMap { (id, batches) ->
        Quality.entries.mapNotNull { quality ->
            val had = before.inventory.batches[id].orEmpty().filter { it.quality == quality }.sumOf { it.quantity }
            val has = batches.filter { it.quality == quality }.sumOf { it.quantity }
            val name = if (quality == Quality.NORMAL) itemName(id) else "${itemName(id)} (${quality.name.lowercase()})"
            if (has > had) FloatText(FloatKind.Item, has - had, name) else null
        }
    }
    val xp = Skill.entries.mapNotNull { skill ->
        val gained = after.xp(skill) - before.xp(skill)
        if (gained > 0) FloatText(FloatKind.Xp, gained, "${skill.label()} XP") else null
    }
    val money = (after.cash - before.cash).takeIf { it != 0L }?.let { FloatText(FloatKind.Money, it) }
    val change = (after.stamina - before.stamina).toLong()
    val stamina = when {
        change < 0 -> FloatText(FloatKind.Cost, change)
        change > 0 -> FloatText(FloatKind.Stamina, change)
        else -> null
    }
    return items + xp + listOfNotNull(money, stamina)
}

/** The skills [after] reached a new level in since [before]: "Farming 2!". */
fun levelUps(before: Player, after: Player): List<String> = Skill.entries
    .filter { after.level(it) > before.level(it) }
    .map { "${it.label()} ${after.level(it)}!" }

/** "Farming", "Public service". */
internal fun Skill.label(): String = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
