package com.creativegrpcx.cutetownlife.core.render

/**
 * The camera: the top-left map pixel of a [viewWidth] x [viewHeight] view (art px) centred on [focus], clamped so
 * it never shows past the map's edges. A map smaller than the view is centred instead (negative offsets).
 */
fun cameraOrigin(focus: PixelPoint, viewWidth: Int, viewHeight: Int, mapWidth: Int, mapHeight: Int): PixelPoint =
    PixelPoint(axis(focus.x, viewWidth, mapWidth), axis(focus.y, viewHeight, mapHeight))

private fun axis(focus: Int, view: Int, map: Int): Int =
    if (map <= view) -((view - map) / 2) else (focus - view / 2).coerceIn(0, map - view)
