package com.creativegrpcx.cutetownlife.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** The four Philippine seasons, in calendar order. Each lasts [GameDate.DAYS_PER_SEASON] days. */
enum class Season {
    DRY,
    RAINY,
    TYPHOON,
    COOL,
}

/** The days of the week. Day 1 of every season is a Monday, so a season is four weeks, Monday to Sunday. */
enum class Weekday {
    MONDAY,
    TUESDAY,
    WEDNESDAY,
    THURSDAY,
    FRIDAY,
    SATURDAY,
    SUNDAY,
    ;

    companion object {
        /** The weekday of [dayOfSeason] (1-based), the La Niña / El Niño extra week (days 29–35) included. */
        fun ofDayOfSeason(dayOfSeason: Int): Weekday {
            require(dayOfSeason >= 1) { "dayOfSeason starts at 1, was $dayOfSeason" }
            return entries[(dayOfSeason - 1) % entries.size]
        }
    }
}

/**
 * A day in the game, counted from day 1 of year 1. A year is 4 seasons of 28 days (112 days),
 * and a season is four 7-day weeks. Paydays are the 15th and 28th of every season.
 * Serializes as its day number.
 */
@Serializable(with = GameDateSerializer::class)
data class GameDate(val day: Int) : Comparable<GameDate> {
    init {
        require(day >= 1) { "day starts at 1, was $day" }
    }

    val year: Int get() = (day - 1) / DAYS_PER_YEAR + 1

    val season: Season get() = Season.entries[((day - 1) % DAYS_PER_YEAR) / DAYS_PER_SEASON]

    /** 1..28 within the season. */
    val dayOfSeason: Int get() = (day - 1) % DAYS_PER_SEASON + 1

    val isPayday: Boolean get() = dayOfSeason == FIRST_PAYDAY || dayOfSeason == SECOND_PAYDAY

    /** The day of the week, derived (not saved): every season starts on a Monday. */
    val weekday: Weekday get() = Weekday.ofDayOfSeason(dayOfSeason)

    fun next(): GameDate = GameDate(day + 1)

    override fun compareTo(other: GameDate): Int = day.compareTo(other.day)

    companion object {
        const val DAYS_PER_SEASON = 28
        const val DAYS_PER_YEAR = DAYS_PER_SEASON * 4
        const val FIRST_PAYDAY = 15
        const val SECOND_PAYDAY = 28

        val FIRST = GameDate(1)
    }
}

/** Writes a [GameDate] as its day number, so saves read `"date": 31`. */
object GameDateSerializer : KSerializer<GameDate> {
    override val descriptor = PrimitiveSerialDescriptor("GameDate", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: GameDate) = encoder.encodeInt(value.day)

    override fun deserialize(decoder: Decoder): GameDate = GameDate(decoder.decodeInt())
}
