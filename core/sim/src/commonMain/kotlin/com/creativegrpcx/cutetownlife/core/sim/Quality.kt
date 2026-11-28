package com.creativegrpcx.cutetownlife.core.sim

/** What [quality] goods sell for, as a multiple of normal ones (silver 1.25, gold 1.5). */
fun Tunables.qualityFactor(quality: Quality): Double = when (quality) {
    Quality.NORMAL -> 1.0
    Quality.SILVER -> silverPricePercent / 100.0
    Quality.GOLD -> goldPricePercent / 100.0
}

/** A harvest's chances at Farming [level], in percent: (silver, gold). */
fun Tunables.qualityChances(level: Int): Pair<Double, Double> {
    val silver = silverBasePercent + silverPerLevelPercent * level.toDouble()
    val gold = if (level < goldFromLevel) {
        0.0
    } else {
        val span = (MAX_LEVEL - goldFromLevel).coerceAtLeast(1)
        goldFirstPercent +
            (goldMaxPercent - goldFirstPercent).toDouble() * (level - goldFromLevel).coerceAtMost(span) / span
    }
    return silver to gold
}

/** One harvest's quality at Farming [level], rolled from [random]: gold first, then silver, else normal. */
internal fun Tunables.rollQuality(random: SeededRandom, level: Int): Quality {
    val (silver, gold) = qualityChances(level)
    val roll = random.nextDouble() * 100
    return when {
        roll < gold -> Quality.GOLD
        roll < gold + silver -> Quality.SILVER
        else -> Quality.NORMAL
    }
}

/**
 * Pesos for [batches] at [unitPrice] a normal unit: each quality's units at its factor, rounded half up once per
 * quality (so an all-normal lot is exactly `total(unitPrice, units)`).
 */
fun Tunables.valueOf(batches: List<Batch>, unitPrice: Double): Long =
    batches.groupBy { it.quality }.entries.sumOf { (quality, ofQuality) ->
        total(unitPrice * qualityFactor(quality), ofQuality.sumOf { it.quantity })
    }

/** Skills level 1..10; quality chances are fixed at the top level. */
private const val MAX_LEVEL = 10
