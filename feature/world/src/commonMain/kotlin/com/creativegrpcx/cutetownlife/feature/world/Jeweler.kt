package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.JEWELER_GOODS
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.jewelerPrice
import com.creativegrpcx.cutetownlife.core.sim.jewelerRefusal
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/** The map object kind of the traveling jeweler's stand on the plaza (CTL-929, `use: jeweler`, `festival: cart`). */
internal const val JEWELER = "jeweler"

/** The stand's sprite while the object is a placeholder on the map (CTL-929, CTL-913; our art v31). */
internal const val JEWELER_STAND_SPRITE = "Prop/Jeweler stand"

/** The ruby's picture (CTL-929, our art v31). */
internal const val RUBY_SPRITE = "Item/Ruby"

/** The gold bar's picture (our art v11). */
internal const val GOLD_BAR_SPRITE = "Item/Gold bar"

/** The atlas's named look of the jeweler (CTL-929, characters-v1.json); nothing is drawn when it is missing. */
internal const val JEWELER_LOOK = "jeweler"

/** The most of one good a visit buys (the stepper's top). */
internal const val MAX_JEWELS = 10

/** "Ramon makes these for less. Mining 2 and 5 make your own." under the Rings tab. */
internal const val JEWELER_RINGS_NOTE = "Ramon makes these for less. Mining 2 and 5 make your own."

/** CTL-964: the note once the player has been down to the deep floors ("Gems and gold come from floors 21–40 too."). */
internal fun Tunables.jewelerDeepNote(): String = "Gems and gold come from floors $DEEP_FLOOR–${mining.floors} too."

/**
 * The jeweler's stand drawn while it is a placeholder (CTL-929): each `use: jeweler` object marked `placeholder` gets
 * [JEWELER_STAND_SPRITE] on its rectangle. Once Nhick places the stand with his own art the mark goes and so does this.
 */
internal fun jewelerSprites(interactables: List<Interactable>): List<MapSprite> =
    interactables.filter { it.kind == JEWELER && it.properties["placeholder"] == "true" }.map {
        MapSprite(it.id, it.name, JEWELER_STAND_SPRITE, it.rect)
    }

/**
 * Where the jeweler stands (CTL-929): behind the stand, the middle of the tile above the stand's rectangle, while the
 * stand is on the (dressed) [map]; null otherwise. Not a villager: no talk box, never in the collision grid.
 */
internal fun jewelerFeet(map: TiledMap): PixelPoint? =
    map.interactables.firstOrNull { it.kind == JEWELER }?.let { PixelPoint(it.rect.x + it.rect.w / 2, it.rect.y) }

/** The jeweler's tabs (CTL-929). */
enum class JewelerTab(val label: String, val goods: List<String>) {
    Rings(
        "Rings",
        listOf(ItemIds.FRIENDSHIP_BRACELET, ItemIds.SIMPLE_RING, ItemIds.FINE_RING, ItemIds.WEDDING_BANDS),
    ),
    Gems("Gems", listOf(ItemIds.GOLD_BAR, ItemIds.RUBY)),
}

/** What the player chose on the jeweler's sheet (CTL-929): the tab, the good (null: the tab's first) and the amount. */
data class JewelerView(val tab: JewelerTab = JewelerTab.Rings, val itemId: String? = null, val amount: Int = 1)

/** One good on the jeweler's menu: [name], what it is for ([purpose]), the unit [price] after inflation, its picture. */
data class JewelRow(
    val itemId: String,
    val name: String,
    val purpose: String,
    val price: String,
    val unitPrice: Long,
    val sprite: String,
)

/**
 * The jeweler's sheet (D-904, D-1104): the [tab]'s [rows], the [selected] good, the stepper's [amount] of 1..[max]
 * (what cash allows, at most [MAX_JEWELS]), **Buy · ₱N** as [button], [why] the engine's reason when [canBuy] is false,
 * and the [note] under the Rings tab (null on Gems).
 */
data class JewelerSheet(
    val tab: JewelerTab,
    val rows: List<JewelRow>,
    val selected: String?,
    val amount: Int,
    val max: Int,
    val button: String,
    val canBuy: Boolean,
    val why: String?,
    val note: String?,
)

/** A good's picture on the jeweler's sheet. */
internal fun jewelSprite(itemId: String): String = when (itemId) {
    ItemIds.FRIENDSHIP_BRACELET -> BRACELET_SPRITE
    ItemIds.SIMPLE_RING -> SIMPLE_RING_SPRITE
    ItemIds.FINE_RING -> FINE_RING_SPRITE
    ItemIds.WEDDING_BANDS -> BANDS_SPRITE
    ItemIds.GOLD_BAR -> GOLD_BAR_SPRITE
    else -> RUBY_SPRITE
}

/** What a good is for, as the row says it. */
internal fun jewelPurpose(itemId: String): String = when (itemId) {
    ItemIds.FRIENDSHIP_BRACELET -> "Ask someone out"
    ItemIds.SIMPLE_RING, ItemIds.FINE_RING -> "Propose"
    ItemIds.WEDDING_BANDS -> "For the wedding"
    ItemIds.GOLD_BAR -> "A gift Ramon loves"
    else -> "A gift Celine and Ivy love"
}

/**
 * The jeweler's sheet for [player] with [view]'s choice (the tab's first good when none, the amount clamped to cash
 * and [MAX_JEWELS]). Prices are [jewelerPrice] whatever the hour, so the sheet reads the same when it is closed; the
 * button is then Disabled with [jewelerRefusal]'s words.
 */
fun GameState.jewelerSheet(player: Player, view: JewelerView): JewelerSheet {
    val rows = view.tab.goods.filter { it in JEWELER_GOODS }.map { id ->
        JewelRow(id, itemName(id), jewelPurpose(id), pesos(jewelerPrice(id)), jewelerPrice(id), jewelSprite(id))
    }
    val chosen = rows.firstOrNull { it.itemId == view.itemId } ?: rows.firstOrNull()
    val unit = chosen?.unitPrice ?: 0L
    val max = if (unit > 0) (player.cash / unit).coerceIn(1L, MAX_JEWELS.toLong()).toInt() else 1
    val amount = view.amount.coerceIn(1, max)
    val why = chosen?.let { jewelerRefusal(player, it.itemId, amount.toLong())?.message() }
    return JewelerSheet(
        tab = view.tab,
        rows = rows,
        selected = chosen?.itemId,
        amount = amount,
        max = max,
        button = if (chosen != null) "Buy · ${pesos(unit * amount)}" else "Buy",
        canBuy = chosen != null && why == null,
        why = why,
        // CTL-964: once the player has been to floor 21 the note points at the deep floors, on either tab.
        note = if (reachedDeepFloors(player)) {
            tunables.jewelerDeepNote()
        } else {
            JEWELER_RINGS_NOTE.takeIf { view.tab == JewelerTab.Rings }
        },
    )
}

/**
 * The toast after a purchase (CTL-929): "Bought a simple ring for ₱4,500." for one, "Bought 2 simple rings for
 * ₱9,000." for more (a plural adds an s), "an" before a vowel.
 */
internal fun jewelerBoughtToast(itemId: String, amount: Int, total: Long): String {
    val name = itemName(itemId).lowercase()
    val what = if (amount == 1) {
        (if (name.first() in "aeiou") "an " else "a ") + name
    } else {
        "$amount " + plural(name)
    }
    return "Bought $what for ${pesos(total)}."
}

private fun plural(name: String): String = when {
    name.endsWith("s") -> name
    name.endsWith("y") -> name.dropLast(1) + "ies"
    else -> name + "s"
}
