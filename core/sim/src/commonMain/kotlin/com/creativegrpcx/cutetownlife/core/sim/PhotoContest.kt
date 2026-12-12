package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.model.Weekday
import kotlinx.serialization.Serializable

/** One entry in today's photo contest (CTL-951): [playerId]'s [photoId], scored [score] at entry, entered at [at]. */
@Serializable
data class PhotoEntry(val playerId: String, val photoId: String, val score: Int, val at: Clock)

/**
 * The photo that hangs at the Village Hall (CTL-951): the last judged photo contest's winner, [playerId] (a player id,
 * or [MIKA] for the villager photographer, whose [photoId] is null), won at [festival] on [day].
 */
@Serializable
data class HallPhoto(val playerId: String, val photoId: String?, val festival: String, val day: Int)

/** A photo sent to the Village Daily this week (CTL-951, [Action.SendToDaily]): [playerId]'s [photoId], sent on [day]. */
@Serializable
data class DailyEntry(val playerId: String, val photoId: String, val day: Int)

/** The reader's photo the Village Daily picked (CTL-951): [playerId]'s [photoId], printed on [day] (a Saturday). */
@Serializable
data class ReaderPhoto(val playerId: String, val photoId: String, val day: Int)

/** The villager photographer who enters every judged photo contest while present (CTL-951). */
const val MIKA = "mika"

/** The photo contest's name in its [ContestResult] and notice. */
const val PHOTO_CONTEST = "Photo contest"

/** The places that win a prize, reputation and a ribbon. */
private const val PHOTO_PLACES = 3

/** Salt for a photo's score roll (CTL-951), so it never moves any other roll. */
private const val PHOTO_SCORE_STREAM = 0x0F07_05C0

/** Salt for Mika's photo contest score. */
private const val MIKA_STREAM = 0x0F07_A11A

/** Salt for the Village Daily's weekly reader photo pick. */
private const val READER_STREAM = 0x0F07_DA17

private fun hash(text: String, salt: Int): Int = text.fold(salt) { h, ch -> h * 31 + ch.code }

/** True when today has a photo contest (CTL-951): a festival with its food carts ([foodCartsToday]'s rule). */
fun GameState.photoContestToday(): Boolean = photoFestivalDay() != null

/** [playerId]'s entry in today's photo contest, or null. */
fun GameState.photoEntryOf(playerId: String): PhotoEntry? = photoEntries.firstOrNull { it.playerId == playerId }

/** [playerId]'s photo sent to the Village Daily this week, or null. */
fun GameState.dailyEntryOf(playerId: String): DailyEntry? = dailyEntries.firstOrNull { it.playerId == playerId }

/**
 * A photo's score (CTL-951, D-1204), from its metadata only: [PhotoTunables.festivalPoints] when it shows a festival,
 * [PhotoTunables.personPoints] a person (the pet isn't one) up to [PhotoTunables.maxPeople], its frame's and filter's
 * points, and a roll 0..[PhotoTunables.rollMax] from its own stream (world seed, today, [playerId], the photo's id).
 * The same all day, so the screen can preview it.
 */
fun GameState.photoScore(playerId: String, photo: Photo): Int {
    val t = tunables.photos
    val people = photo.people.count { it != Photo.PET }.coerceAtMost(t.maxPeople)
    val seed =
        mix(mix(mix(worldSeed, PHOTO_SCORE_STREAM), date.day), hash(playerId, hash(photo.id, PHOTO_SCORE_STREAM)))
    val roll = SeededRandom(seed).nextInt(0, t.rollMax + 1)
    return (if (photo.festival != null) t.festivalPoints else 0) + t.personPoints * people +
        (t.framePoints[photo.frame] ?: 0) + (t.filterPoints[photo.filter] ?: 0) + roll
}

/**
 * True while [photoId] of [playerId] can't be deleted (CTL-950, CTL-951): framed or on order, entered in today's photo
 * contest, sent to this week's Daily or printed in it, or hanging at the Village Hall.
 */
fun GameState.photoInUse(playerId: String, photoId: String): Boolean {
    val week = (date.day - 1) / DAYS_PER_WEEK
    val printed = readerPhoto
    val hung = hallPhoto
    return player(playerId).photoInUse(photoId) ||
        photoEntries.any { it.playerId == playerId && it.photoId == photoId } ||
        dailyEntries.any { it.playerId == playerId && it.photoId == photoId } ||
        (
            printed != null && printed.playerId == playerId && printed.photoId == photoId &&
                (printed.day - 1) / DAYS_PER_WEEK == week
            ) ||
        (hung != null && hung.playerId == playerId && hung.photoId == photoId)
}

private const val DAYS_PER_WEEK = 7

/** Why [actor] can't enter [photoId] in today's photo contest, or null ([Action.EnterPhoto]'s refusals in order). */
fun GameState.enterPhotoRefusal(actor: String, photoId: String): Rejection? {
    val festival = photoFestivalDay() ?: return Rejection.NoContestToday
    val c = tunables.contest
    val player = player(actor)
    val photo = player.photo(photoId)
    return when {
        contestCancelled() -> Rejection.ContestCancelled
        player.clock < c.opens || player.clock >= c.closes -> Rejection.ContestClosed(c.opens, c.closes)
        photoEntryOf(actor) != null -> Rejection.AlreadyEntered
        photo == null -> Rejection.NoSuchPhoto(photoId)
        photo.festival != festival.name || photo.day != date.day -> Rejection.NotTodaysFestival(photoId)
        else -> null
    }
}

/** [Action.EnterPhoto]: free, no clock; one a player a festival, at the main contest's table and hours. */
internal fun GameState.enterPhoto(actor: String, photoId: String): Outcome {
    enterPhotoRefusal(actor, photoId)?.let { return reject(it) }
    val player = player(actor)
    val entry = PhotoEntry(actor, photoId, photoEntryScore(actor, player.photo(photoId)!!), player.clock)
    return Outcome(copy(photoEntries = photoEntries + entry))
}

/** Why [actor] can't send [photoId] to the Village Daily today, or null: [Rejection.NoSuchPhoto], [Rejection.DailyClosed]. */
fun GameState.sendToDailyRefusal(actor: String, photoId: String): Rejection? = when {
    player(actor).photo(photoId) == null -> Rejection.NoSuchPhoto(photoId)
    date.weekday == Weekday.SATURDAY || date.weekday == Weekday.SUNDAY -> Rejection.DailyClosed
    else -> null
}

/** [Action.SendToDaily]: this week's entry, replacing the player's earlier one; no clock, no place. */
internal fun GameState.sendToDaily(actor: String, photoId: String): Outcome {
    sendToDailyRefusal(actor, photoId)?.let { return reject(it) }
    val entry = DailyEntry(actor, photoId, date.day)
    return Outcome(copy(dailyEntries = dailyEntries.filter { it.playerId != actor } + entry))
}

/**
 * Tonight's photo contest ([NightStep.CONTESTS], CTL-951), judged only when a human entered it; [fundLeft] is what the
 * Village Fund holds after the main contest's prizes. Mika enters while present ([PhotoTunables.mikaScoreMin]..
 * [PhotoTunables.mikaScoreMax] from the world seed and the day, at the contest's closing); ranked by score, ties to the
 * earlier entry. Places 1..3 pay [PhotoTunables.contestPrizes] (× [PhotoTunables.fiestaPrizePercent] at the Fiesta;
 * what the fund holds, best place first; Mika takes no prize), reputation, a photo [Ribbon] and
 * [PhotoTunables.contestXp] Tech XP (CTL-1023) to players; the winner
 * hangs at the Village Hall ([GameState.hallPhoto]). Entries clear either way. Prizes are paid by [contestPrizesPaid].
 */
internal fun GameState.photoContestResults(fundLeft: Long): Pair<GameState, ContestResult?> {
    val festival = Calendar.festivalOn(date)
    val humans = players.filter { it.human }.map { it.id }.toSet()
    val cleared = copy(photoEntries = emptyList())
    if (festival == null || !photoContestToday() || contestCancelled() || photoEntries.none { it.playerId in humans }) {
        return cleared to null
    }
    val t = tunables.photos
    val mikaPresent = Villagers.ALL.firstOrNull { it.id == MIKA }?.present == true
    val mika = if (mikaPresent) {
        val seed = mix(mix(worldSeed, MIKA_STREAM), date.day)
        listOf(
            PhotoEntry(
                MIKA,
                "",
                SeededRandom(seed).nextInt(t.mikaScoreMin, t.mikaScoreMax + 1),
                tunables.contest.closes,
            ),
        )
    } else {
        emptyList()
    }
    val entries = (photoEntries + mika).withIndex()
        .sortedWith(compareBy({ -it.value.score }, { it.value.at.minutes }, { it.index }))
        .map { it.value }
    val percent = if (festival.contest.fiesta) t.fiestaPrizePercent else 100
    var fund = fundLeft.coerceAtLeast(0)
    val ranking = entries.mapIndexed { i, entry ->
        val isMika = entry.playerId == MIKA
        val prize = if (isMika) 0L else minOf((t.contestPrizes.getOrNull(i) ?: 0L) * percent / 100, fund)
        fund -= prize
        ContestPlace(
            playerId = entry.playerId,
            name = if (isMika) Villagers.ALL.first { it.id == MIKA }.name else player(entry.playerId).name,
            score = entry.score,
            place = i + 1,
            prize = prize,
            reputation = if (isMika) 0 else t.contestReputation.getOrNull(i) ?: 0,
        )
    }
    val winner = entries.first()
    val year = date.year
    val state = cleared.copy(
        hallPhoto = HallPhoto(
            winner.playerId,
            winner.photoId.takeIf {
                winner.playerId != MIKA
            },
            festival.name,
            date.day,
        ),
        players = players.map { player ->
            val place = ranking.firstOrNull { it.playerId == player.id }?.takeIf { it.place <= PHOTO_PLACES }
                ?: return@map player
            player.copy(
                reputation = player.reputation + place.reputation,
                ribbons = player.ribbons + Ribbon(festival.name, year, place.place, photo = true),
            ).gainPlainXp(Skill.TECH, t.contestXp.getOrNull(place.place - 1) ?: 0L)
        },
    )
    return state to ContestResult(festival.name, PHOTO_CONTEST, MIKA, ranking)
}

/**
 * Friday night's reader photo ([NightStep.CASH_FLOWS], CTL-951): the editor picks one of the week's entries, weighted
 * by [photoScore] + [PhotoTunables.readerWeightBonus], from its own stream (world seed, the week); the pick earns
 * [readerPhotoPay] ([PhotoTunables.readerPhotoPesos] after inflation, more from Tech 4; [MoneyFlow.READER_PHOTO], debt first) and becomes
 * [GameState.readerPhoto] for Saturday's paper, and [PhotoTunables.readerPhotoXp] Tech XP (CTL-1023). Entries clear after the pick. Returns the state and the pick (null:
 * not Friday, or no entries).
 */
internal fun GameState.readerPhotoPicked(): Pair<GameState, ReaderPhoto?> {
    if (date.weekday != Weekday.FRIDAY) return this to null
    val entries = dailyEntries.filter { e ->
        players.any { it.id == e.playerId } &&
            player(e.playerId).photo(e.photoId) != null
    }
    if (entries.isEmpty()) return copy(dailyEntries = emptyList()) to null
    val bonus = tunables.photos.readerWeightBonus
    val weights = entries.map { photoScore(it.playerId, player(it.playerId).photo(it.photoId)!!) + bonus }
    val week = (date.day - 1) / DAYS_PER_WEEK
    var roll = SeededRandom(mix(mix(worldSeed, READER_STREAM), week)).nextInt(0, weights.sum())
    val index = weights.indexOfFirst { w -> (roll < w).also { roll -= w } }
    val pick = entries[index]
    val pesos = readerPhotoPay(pick.playerId)
    val photo = ReaderPhoto(pick.playerId, pick.photoId, date.day + 1)
    val paid = updatePlayer(pick.playerId) {
        it.earn(pesos).flow(MoneyFlow.READER_PHOTO, pesos).gainPlainXp(Skill.TECH, tunables.photos.readerPhotoXp)
    }
    return paid.copy(dailyEntries = emptyList(), readerPhoto = photo) to photo
}
