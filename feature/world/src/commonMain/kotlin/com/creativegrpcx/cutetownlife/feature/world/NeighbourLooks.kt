package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.LookOption

/** The atlas's named looks no roster villager wears, handed round when the atlas has no creator (CTL-877). */
internal val SPARE_LOOKS = listOf("lena", "marco", "teen-girl")

/**
 * A stable number for [id] (FNV-1a over its characters): the same player id always gives the same one, on every run
 * and platform. Never `kotlin.random`: a neighbour's look is part of the world, not a roll.
 */
internal fun stableHash(id: String): Int {
    var h = 0x811C9DC5.toInt()
    for (c in id) {
        h = (h xor c.code) * 0x01000193
    }
    return h and Int.MAX_VALUE
}

/**
 * The look of the neighbour [playerId] ([index] among the neighbours): with a creator in [atlas] (CTL-610) a style and
 * colour from each option group, picked by [stableHash] of the id and the group; else the named looks of [SPARE_LOOKS]
 * round by index; else a placeholder box. Draw it through `atlas.prepare(...)`, once (remember it), never per frame.
 */
internal fun neighbourLook(atlas: Atlas, playerId: String, index: Int): CharacterLook {
    if (atlas.creator.isNotEmpty()) {
        val choices = atlas.creator.mapIndexed { family, group ->
            val styles = group.layers.size.coerceAtLeast(1)
            val colours = group.layers.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
            val h = stableHash("$playerId/${group.id}/$family")
            LookOption(group.id, h % styles, (h / styles) % colours)
        }
        val look = CharacterLook.of(atlas.creator, choices)
        if (look.layers.isNotEmpty()) return look
    }
    val named = SPARE_LOOKS[index % SPARE_LOOKS.size]
    return CharacterLook.named(atlas, named) ?: CharacterLook(listOf("look/neighbour-${index % SPARE_LOOKS.size}"))
}
