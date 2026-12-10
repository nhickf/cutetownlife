package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds

// The forge's crafted jewelry words (CTL-970, D-1104): one line a piece, the Craft section's heading and intro, and
// the toast. Every line ≤ JEWELRY_MAX_LINE characters (JewelryTextsTest scans them all).

/** The longest line any jewelry text may be. */
const val JEWELRY_MAX_LINE: Int = 70

/** The forge's Craft section heading. */
const val CRAFT_SECTION: String = "Craft"

/** The line under the Craft heading. */
const val CRAFT_INTRO: String = "Ramon lends you the forge. Your Mining makes these."

/** A crafted piece's one line ([com.creativegrpcx.cutetownlife.core.sim.CRAFTED_JEWELRY]); empty for any other id. */
fun craftedLine(itemId: String): String = when (itemId) {
    ItemIds.COPPER_RING -> "A plain copper band, warm and simple."
    ItemIds.SILVER_NECKLACE -> "A fine silver chain with a small pendant."
    ItemIds.JADE_CHARM -> "A green charm on a silver chain."
    ItemIds.RUBY_RING -> "A gold ring set with a deep red ruby."
    else -> ""
}

/** The toast after a craft: "Crafted a jade charm. +16 Mining XP"; [name] is the piece's lower-case name. */
fun craftedToast(name: String, xp: Long): String {
    val article = if (name.firstOrNull()?.lowercaseChar()?.let { it in "aeiou" } == true) "an" else "a"
    return "Crafted $article $name. +$xp Mining XP"
}
