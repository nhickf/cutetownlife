package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Post
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The public posts' words (CTL-968). */
class PostTextsTest {
    @Test
    fun theTicketsWords() {
        assertEquals("Village Watch", Post.WATCH.title)
        assertEquals("Health Worker", Post.HEALTH_WORKER.title)
        assertEquals("Night patrols keep thieves away. ₱300 a shift from the Fund.", postLine(Post.WATCH, 300))
        assertEquals(
            "A morning or afternoon at the health desk keeps colds away.",
            postLine(Post.HEALTH_WORKER, 300),
        )
        assertEquals("Reputation 5 needed", postNeedLine(5))
        assertEquals("Tomas and you", postHoldersLine(listOf("Tomas", "you")))
        assertEquals("Ivy, Mara and you", postHoldersLine(listOf("Ivy", "Mara", "you")))
        assertEquals("Watch shift (Fund)", postPayLabel(Post.WATCH))
        assertEquals("Health desk (Fund)", postPayLabel(Post.HEALTH_WORKER))
        assertEquals("The Watch was on duty: no thefts tonight.", WATCH_ON_DUTY_LINE)
        assertEquals("Your Watch shift: 18:00", postShiftTodayLine(Post.WATCH, listOf("18:00")))
        assertEquals("You left the Village Watch.", leftToast(Post.WATCH))
    }

    @Test
    fun everyLineFitsSeventyCharacters() {
        val lines = Post.entries.flatMap { post ->
            listOf(
                post.title,
                post.shiftName,
                postLine(post, 99_999),
                appliedToast(post, "13:00"),
                leftToast(post),
                leavePostTitle(post),
                postPayLabel(post),
                postShiftTodayLine(post, listOf("08:00", "13:00")),
            )
        } + listOf(LEAVE_POST_LINE, WATCH_ON_DUTY_LINE, HEALTH_DESK_OPEN_LINE, YOUR_POST, postNeedLine(10))
        lines.forEach { assertTrue(it.length <= POST_MAX_LINE, "\"$it\" is ${it.length} characters") }
    }
}
