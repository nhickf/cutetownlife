package com.creativegrpcx.cutetownlife.core.ai

/** How an actor plays its role: a brain setting layered on the role's brain ([Bot] describes each). */
enum class Style {
    /** A full day, the role's brain as it is. */
    CAREFUL,

    /** About half the day, skips a day a week, and lists some goods at the wrong tier. */
    CASUAL,

    /** A full day, and borrows whenever a loan pays more than its interest. */
    GREEDY,

    /** Logs in one day a week for a short morning. */
    IDLE,

    /**
     * Plays the brain as it is, but waits at 05:00 until every other actor has acted that day (the last in real
     * time), then buys: the shared stock is what the others left, at the dawn price (Design Review B4).
     */
    WAIT_AT_DAWN,
}

/** How well a neighbor decides (used from CTL-312). */
enum class Difficulty { EASY, NORMAL, HARD }
