package com.creativegrpcx.cutetownlife.core.render

import kotlin.test.Test
import kotlin.test.assertEquals

class CameraAndDepthTest {
    @Test
    fun the_camera_centres_on_its_focus() {
        assertEquals(PixelPoint(400, 300), cameraOrigin(PixelPoint(500, 400), 200, 200, 1024, 768))
    }

    @Test
    fun the_camera_stops_at_the_map_edges() {
        assertEquals(PixelPoint(0, 0), cameraOrigin(PixelPoint(10, 10), 200, 100, 1024, 768))
        assertEquals(PixelPoint(824, 668), cameraOrigin(PixelPoint(1020, 760), 200, 100, 1024, 768))
    }

    @Test
    fun a_map_smaller_than_the_view_is_centred() {
        // house-1 is 128 x 112 art px.
        assertEquals(PixelPoint(-36, -44), cameraOrigin(PixelPoint(64, 56), 200, 200, 128, 112))
    }

    @Test
    fun a_lower_foot_is_drawn_behind() {
        val tree = MapSprite(1, "tree", "tree/round", PixelRect(100, 40, 32, 48)) // foot 88
        val player = MapSprite(2, "player", "player", PixelRect(108, 60, 16, 24)) // foot 84
        assertEquals(listOf(player, tree), depthOrder(listOf(tree, player)))

        val below = player.copy(rect = PixelRect(108, 70, 16, 24)) // foot 94
        assertEquals(listOf(tree, below), depthOrder(listOf(below, tree)))
    }

    @Test
    fun animation_frames_follow_frame_ms() {
        val splash = AtlasSprite(0, 88, 32, 8, frames = 4, frameMs = 80)
        assertEquals(0, splash.frameAt(0))
        assertEquals(1, splash.frameAt(80))
        assertEquals(3, splash.frameAt(319))
        assertEquals(0, splash.frameAt(320))
        assertEquals(0, AtlasSprite(0, 0, 16, 16).frameAt(1_000))
    }
}
