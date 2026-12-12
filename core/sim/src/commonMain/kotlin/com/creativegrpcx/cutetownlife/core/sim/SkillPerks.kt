package com.creativegrpcx.cutetownlife.core.sim

/*
 * Health and Tech level unlocks (CTL-1034, design doc Skills: "each level unlocks something small and useful"). Each
 * reads the player's level in the skill and its numbers from [DramaTunables] (Health) or [PhotoTunables] (Tech).
 */

/** True when [player] has reached Health [level]. */
private fun Player.health(level: Int): Boolean = level(Skill.HEALTH) >= level

/** True when [player] has reached Tech [level]. */
private fun Player.tech(level: Int): Boolean = level(Skill.TECH) >= level

/** [pesos] × [percent] ÷ 100, half up. */
private fun percentOf(pesos: Long, percent: Int): Long = roundDiv(pesos * percent, 100)

/**
 * What the healer charges [player] (pass-out HEALER, [Action.TreatSickness], [Action.TreatInjury]): [healerFee] on
 * [netWorth], × [DramaTunables.healthFeePercent] half up from Health [DramaTunables.healthFeeLevel].
 */
fun Tunables.healerFee(player: Player, netWorth: Long): Long {
    val fee = healerFee(netWorth)
    return if (player.health(drama.healthFeeLevel)) percentOf(fee, drama.healthFeePercent) else fee
}

/** [player]'s healer fee today ([healerFee] on their [netWorth]). */
fun GameState.healerFeeFor(playerId: String): Long = tunables.healerFee(player(playerId), netWorth(playerId))

/**
 * The nights a cold of [player]'s lasts: [DramaTunables.sickDays], less [DramaTunables.healthColdDaysLess] from Health
 * [DramaTunables.healthColdLevel], at least one.
 */
fun Tunables.coldDays(player: Player): Int {
    val less = if (player.health(drama.healthColdLevel)) drama.healthColdDaysLess else 0
    return (drama.sickDays - less).coerceAtLeast(1)
}

/**
 * The stamina the healer wakes [player] with, before the most-stamina cap: [Tunables.healerWakeStamina], plus
 * [DramaTunables.healthWakeBonus] from Health [DramaTunables.healthWakeLevel].
 */
fun Tunables.healerWake(player: Player): Int =
    healerWakeStamina + if (player.health(drama.healthWakeLevel)) drama.healthWakeBonus else 0

/**
 * What one shift of [post] pays [player] today: [postShiftPay], a Health desk shift × [DramaTunables.healthDeskPayPercent]
 * half up from Health [DramaTunables.healthDeskLevel]. The Fund still pays only what it holds ([postPayPaid]).
 */
fun GameState.postShiftPay(player: Player, post: Post): Long {
    val pay = postShiftPay()
    val d = tunables.drama
    return if (post == Post.HEALTH_WORKER &&
        player.health(d.healthDeskLevel)
    ) {
        percentOf(pay, d.healthDeskPayPercent)
    } else {
        pay
    }
}

/**
 * How many photos a day give [player] Tech XP: [PhotoTunables.photoXpPerDay], [PhotoTunables.techPhotoXpPerDay] from
 * Tech [PhotoTunables.techPhotoXpLevel] (never fewer).
 */
fun Tunables.photoXpPerDay(player: Player): Int = if (player.tech(
        photos.techPhotoXpLevel,
    )
) {
    maxOf(photos.photoXpPerDay, photos.techPhotoXpPerDay)
} else {
    photos.photoXpPerDay
}

/**
 * The most stickers on one of [player]'s photos: [PhotoTunables.maxStickers], plus [PhotoTunables.techStickerBonus]
 * from Tech [PhotoTunables.techStickerLevel].
 */
fun Tunables.maxStickers(player: Player): Int =
    photos.maxStickers + if (player.tech(photos.techStickerLevel)) photos.techStickerBonus else 0

/**
 * What the Daily pays [playerId] for a reader photo today: [PhotoTunables.readerPhotoPesos] after inflation, ×
 * [PhotoTunables.techReaderPhotoPercent] half up from Tech [PhotoTunables.techReaderPhotoLevel].
 */
fun GameState.readerPhotoPay(playerId: String): Long {
    val p = tunables.photos
    val pay = inflated(p.readerPhotoPesos)
    return if (player(playerId).tech(p.techReaderPhotoLevel)) percentOf(pay, p.techReaderPhotoPercent) else pay
}

/**
 * [playerId]'s photo contest score for [photo]: [photoScore], plus [PhotoTunables.techContestBonus] from Tech
 * [PhotoTunables.techContestLevel]. The reader photo's pick weighs [photoScore] alone.
 */
fun GameState.photoEntryScore(playerId: String, photo: Photo): Int {
    val p = tunables.photos
    val bonus = if (player(playerId).tech(p.techContestLevel)) p.techContestBonus else 0
    return photoScore(playerId, photo) + bonus
}
