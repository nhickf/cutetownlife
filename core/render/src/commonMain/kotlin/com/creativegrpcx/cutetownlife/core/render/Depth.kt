package com.creativegrpcx.cutetownlife.core.render

/** Something drawn in depth order: a sprite or a tall tile, standing at [footY] (its bottom edge, map px). */
interface Depth {
    val footY: Int
    val footX: Int
}

/** Back to front: a lower foot y is further back and drawn first; ties go left to right, then in list order. */
fun <T : Depth> depthOrder(items: List<T>): List<T> = items.sortedWith(compareBy<T>({ it.footY }, { it.footX }))
