package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Post

// The public posts' words (CTL-968, D-1401): the Offices sheet's Posts section, the jobs board's post card, the toasts,
// the night summary's pay and village lines, Today's shift line. Every line ≤ POST_MAX_LINE.

/** The longest line these words may write. */
const val POST_MAX_LINE = 70

/** "Village Watch", "Health Worker". */
val Post.title: String
    get() = when (this) {
        Post.WATCH -> "Village Watch"
        Post.HEALTH_WORKER -> "Health Worker"
    }

/**
 * What the post does: "Night patrols keep thieves away. ₱300 a shift from the Fund." / "A morning or afternoon at the
 * health desk keeps colds away." ([pay]: a shift's pay today, after the wage index).
 */
fun postLine(post: Post, pay: Long): String = when (post) {
    Post.WATCH -> "Night patrols keep thieves away. ${pesos(pay)} a shift from the Fund."
    Post.HEALTH_WORKER -> "A morning or afternoon at the health desk keeps colds away."
}

/** "Reputation 5 needed". */
fun postNeedLine(reputation: Int): String = "Reputation $reputation needed"

/** Who holds the post: "Tomas and you", "Ivy, Mara and you", "Tomas". */
fun postHoldersLine(names: List<String>): String = when (names.size) {
    0 -> "Nobody yet"
    1 -> names.first()
    else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
}

/** "You joined the Village Watch. Patrols start at 18:00." */
fun appliedToast(post: Post, firstStart: String): String = when (post) {
    Post.WATCH -> "You joined the Village Watch. Patrols start at $firstStart."
    Post.HEALTH_WORKER -> "You're a Health Worker now. The desk opens at $firstStart."
}

/** "You left the Village Watch." */
fun leftToast(post: Post): String = "You left the ${post.title}."

/** The Leave question's title and line (a ConfirmDialog). */
fun leavePostTitle(post: Post): String = "Leave the ${post.title}?"

/** What leaving keeps: the shifts already counted. */
const val LEAVE_POST_LINE = "Your shifts so far still count. You can apply again any time."

/** The post shift's name on the jobs board: "Watch patrol", "Health desk". */
val Post.shiftName: String
    get() = when (this) {
        Post.WATCH -> "Watch patrol"
        Post.HEALTH_WORKER -> "Health desk"
    }

/** The jobs board's header over the post's card. */
const val YOUR_POST = "Your post"

/** The post card's pay line: "₱300 from the Fund". */
fun postPayLine(pay: Long): String = "${pesos(pay)} from the Fund"

/** The night summary's pay line: "Watch shift (Fund)" / "Health desk (Fund)"; [post] null: "Post shift (Fund)". */
fun postPayLabel(post: Post?): String = when (post) {
    Post.WATCH -> "Watch shift (Fund)"
    Post.HEALTH_WORKER -> "Health desk (Fund)"
    null -> "Post shift (Fund)"
}

/** The night summary's village line on a night the Watch patrolled. */
const val WATCH_ON_DUTY_LINE = "The Watch was on duty: no thefts tonight."

/** The night summary's village line on a night the health desk was open. */
const val HEALTH_DESK_OPEN_LINE = "The health desk was open: no colds tonight."

/** Today in the village while the post's shift today is unworked: "Your Watch shift: 18:00". */
fun postShiftTodayLine(post: Post, starts: List<String>): String = when (post) {
    Post.WATCH -> "Your Watch shift: ${starts.joinToString(" or ")}"
    Post.HEALTH_WORKER -> "Your health desk shift: ${starts.joinToString(" or ")}"
}
