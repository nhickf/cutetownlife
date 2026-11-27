package com.creativegrpcx.cutetownlife.core.model

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * The time of day on the action clock, as [minutes] since 05:00. The day runs 05:00–02:00 (0..1260), so times
 * after midnight are larger than 23:59. Time only moves when a player acts. Serializes as its minute count.
 */
@Serializable
@JvmInline
value class Clock(val minutes: Int) : Comparable<Clock> {
    init {
        require(minutes in 0..DAY_LENGTH) { "clock minutes must be in 0..$DAY_LENGTH, was $minutes" }
    }

    /** The wall-clock hour, 0..23 (05 in the morning, 00 to 02 after midnight). */
    val hour: Int get() = (START_HOUR + minutes / 60) % 24

    /** The minute of the hour, 0..59. */
    val minute: Int get() = minutes % 60

    /** True from midnight until the day ends at 02:00. */
    val isAfterMidnight: Boolean get() = minutes >= MIDNIGHT.minutes

    /** The clock [minutes] later; fails past 02:00, so callers check [DAY_LENGTH] first. */
    operator fun plus(minutes: Int): Clock = Clock(this.minutes + minutes)

    override fun compareTo(other: Clock): Int = minutes.compareTo(other.minutes)

    /** Wall time as `HH:MM`. */
    override fun toString(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

    companion object {
        private const val START_HOUR = 5

        /** 05:00 to 02:00 is 21 hours. */
        const val DAY_LENGTH = 21 * 60

        /** 05:00, when everyone wakes. */
        val DAY_START = Clock(0)

        /** 00:00; going to bed from here on wakes with less stamina. */
        val MIDNIGHT = at(0, 0)

        /** 02:00, when the day ends and anyone still up passes out. */
        val DAY_END = Clock(DAY_LENGTH)

        /** The clock at [hour]:[minute] wall time; hours 0..2 are after midnight, 03:00–04:59 is not on the clock. */
        fun at(hour: Int, minute: Int): Clock {
            require(hour in 0..23 && minute in 0..59) { "not a time: $hour:$minute" }
            val sinceStart = (hour - START_HOUR + 24) % 24 * 60 + minute
            return Clock(sinceStart)
        }
    }
}
