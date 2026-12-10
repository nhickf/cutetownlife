package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * Heart events' and dating's numbers ([Tunables.relationships], design doc Relationships, CTL-894, CTL-899):
 * a villager has a heart event at each of [heartEventHearts]; watching one takes [heartEventMinutes] (no stamina) and
 * gives [heartEventPoints], plus [goodReplyPoints] for each beat answered with the better reply.
 *
 * Dating (CTL-899, Dating.kt): jewelry given to a romance candidate at [askOutHearts] hearts or more asks them out;
 * jewelry given to the partner gives [courtingGiftPercent] of its points. A date starts from [dateStartHour] until
 * [dateEndHour], takes [dateMinutes] (no stamina) and gives [datePoints] + [goodReplyPoints] a better reply; dinner at
 * the eatery costs [dinnerPesos]. Ramon sells the friendship bracelet for [braceletPesos]; with Mining
 * [braceletMiningLevel] a player makes one from a quartz and [braceletThreadPesos] in [braceletMinutes]. Prices are
 * before inflation.
 *
 * Rings and the proposal (CTL-901, Rings.kt): Ramon sells the simple ring for [simpleRingPesos] and the fine one for
 * [fineRingPesos]; with Mining [ringMiningLevel] a player makes a simple ring (a silver bar, an amethyst and
 * [ringMakePesos]) or the wedding bands (two silver bars and [bandsMakePesos]) in [ringMakeMinutes]; anyone orders the
 * bands for [bandsOrderPesos], ready the next morning. A ring given to the partner at [proposeHearts] hearts proposes.
 *
 * The wedding (CTL-902, Wedding.kt): set at least [weddingLeadDays] days out, held from [weddingStartHour] and before
 * [weddingEndHour] for [weddingMinutes]; reputation [simpleWeddingReputation] / [fineWeddingReputation] and
 * [simpleWeddingGuests] / [fineWeddingGuests] guests by the ring; a fine ring's day lifts the village's demand to
 * [fineWeddingDemandPercent]; a missed wedding moves at least [weddingMissedDays] days on.
 *
 * Married life (CTL-905, Chore.kt): a moved-in spouse does the chore asked at [choreHour] (06:00) each morning.
 *
 * Jewelry crafting (CTL-969, Crafting.kt): [crafted] holds what each piece made at the forge takes ([CraftSpec]).
 */
@Serializable
data class RelationshipTunables(
    val heartEventHearts: List<Int> = listOf(2, 4, 6, 8, 10),
    val heartEventMinutes: Int = 30,
    val heartEventPoints: Int = 20,
    val goodReplyPoints: Int = 30,
    val askOutHearts: Int = 8,
    val courtingGiftPercent: Int = 150,
    val datePoints: Int = 80,
    val dateMinutes: Int = 120,
    val dateStartHour: Int = 18,
    val dateEndHour: Int = 21,
    val dinnerPesos: Long = 190,
    val braceletPesos: Long = 250,
    val braceletThreadPesos: Long = 60,
    val braceletMinutes: Int = 10,
    val braceletMiningLevel: Int = 2,
    val proposeHearts: Int = 10,
    val simpleRingPesos: Long = 3_000,
    val fineRingPesos: Long = 6_000,
    val ringMiningLevel: Int = 5,
    val ringMakePesos: Long = 300,
    val ringMakeMinutes: Int = 30,
    val bandsMakePesos: Long = 200,
    val bandsOrderPesos: Long = 2_500,
    val weddingLeadDays: Int = 7,
    val weddingStartHour: Int = 10,
    val weddingEndHour: Int = 12,
    val weddingMinutes: Int = 120,
    val simpleWeddingReputation: Int = 10,
    val fineWeddingReputation: Int = 20,
    val simpleWeddingGuests: Int = 12,
    val fineWeddingGuests: Int = 24,
    val fineWeddingDemandPercent: Int = 115,
    val weddingMissedDays: Int = 3,
    val choreHour: Int = 6,
    val crafted: Map<String, CraftSpec> = CraftSpec.DEFAULTS,
)

/**
 * One heart event (CTL-894): [villagerId]'s scene at [hearts] hearts, with [beats] moments where the player picks one
 * of two replies; [better] holds, per beat, the index (0 or 1) of the better reply. The words are core:ui's
 * (CTL-895), written to match [better].
 */
data class HeartEvent(val villagerId: String, val hearts: Int, val beats: Int = 2, val better: List<Int>) {
    init {
        require(better.size == beats && better.all { it == 0 || it == 1 }) { "one 0/1 a beat: $this" }
    }
}

/** Every villager's heart events (CTL-894): fixed data, no rolls. */
object HeartEvents {
    /** Per villager id, the better reply of each beat at 2, 4, 6, 8 and 10 hearts. */
    private val BETTER: Map<String, List<List<Int>>> = mapOf(
        "pilar" to listOf(listOf(0, 1), listOf(1, 0), listOf(0, 0), listOf(1, 1), listOf(0, 1)),
        "teddy" to listOf(listOf(1, 0), listOf(0, 1), listOf(1, 1), listOf(0, 0), listOf(1, 0)),
        "rudy" to listOf(listOf(0, 0), listOf(1, 0), listOf(0, 1), listOf(1, 1), listOf(0, 1)),
        "carmen" to listOf(listOf(1, 1), listOf(0, 0), listOf(1, 0), listOf(0, 1), listOf(1, 0)),
        "mel" to listOf(listOf(0, 1), listOf(0, 0), listOf(1, 0), listOf(1, 1), listOf(0, 1)),
        "ramon" to listOf(listOf(1, 0), listOf(1, 1), listOf(0, 1), listOf(0, 0), listOf(1, 0)),
        "joel" to listOf(listOf(0, 0), listOf(1, 0), listOf(1, 1), listOf(0, 1), listOf(0, 1)),
        // CTL-897: the six romance candidates (their words are CTL-898's).
        "dante" to listOf(listOf(1, 0), listOf(0, 1), listOf(0, 0), listOf(1, 1), listOf(1, 0)),
        "ivy" to listOf(listOf(0, 1), listOf(1, 1), listOf(1, 0), listOf(0, 0), listOf(0, 1)),
        "paolo" to listOf(listOf(1, 1), listOf(0, 1), listOf(1, 0), listOf(0, 1), listOf(1, 0)),
        "celine" to listOf(listOf(0, 0), listOf(1, 0), listOf(0, 1), listOf(1, 1), listOf(0, 0)),
        "raf" to listOf(listOf(1, 0), listOf(0, 0), listOf(1, 1), listOf(0, 1), listOf(1, 1)),
        "mika" to listOf(listOf(0, 1), listOf(1, 0), listOf(0, 0), listOf(1, 0), listOf(1, 1)),
        // CTL-920: the last seven, friendship events (their words are CTL-923's).
        "rosa" to listOf(listOf(1, 0), listOf(0, 0), listOf(1, 1), listOf(0, 1), listOf(1, 0)),
        "ben" to listOf(listOf(0, 1), listOf(1, 1), listOf(0, 0), listOf(1, 0), listOf(0, 1)),
        "lita" to listOf(listOf(1, 1), listOf(0, 1), listOf(1, 0), listOf(0, 0), listOf(1, 1)),
        "tomas" to listOf(listOf(0, 0), listOf(1, 0), listOf(0, 1), listOf(1, 1), listOf(0, 0)),
        "iris" to listOf(listOf(1, 0), listOf(1, 1), listOf(0, 0), listOf(0, 1), listOf(1, 0)),
        "joy" to listOf(listOf(0, 1), listOf(0, 0), listOf(1, 1), listOf(1, 0), listOf(0, 1)),
        "nora" to listOf(listOf(1, 1), listOf(1, 0), listOf(0, 1), listOf(0, 0), listOf(1, 0)),
    )

    /** The thresholds the events are written for, in order (the default [RelationshipTunables.heartEventHearts]). */
    private val THRESHOLDS = listOf(2, 4, 6, 8, 10)

    /** Every heart event, by villager id, lowest threshold first. */
    val BY_VILLAGER: Map<String, List<HeartEvent>> = BETTER.mapValues { (id, betters) ->
        THRESHOLDS.zip(betters) { hearts, better -> HeartEvent(id, hearts, better = better) }
    }

    /** [villagerId]'s heart events, lowest first; none for a villager without any. */
    fun of(villagerId: String): List<HeartEvent> = BY_VILLAGER[villagerId].orEmpty()

    /** [villagerId]'s event at [hearts], or null. */
    fun at(villagerId: String, hearts: Int): HeartEvent? = of(villagerId).firstOrNull { it.hearts == hearts }
}

/**
 * The heart event [player] has due with [villagerId] (CTL-894): the lowest threshold of
 * [RelationshipTunables.heartEventHearts] at or below their hearts that has an event and isn't seen yet, or null.
 * Hearts never wait for an event: a player who jumped two thresholds sees the lower one first, the next another day.
 */
fun Tunables.heartEventDue(player: Player, villagerId: String): HeartEvent? {
    val friendship = player.friendshipWith(villagerId)
    val hearts = friendship.hearts(this)
    return relationships.heartEventHearts.sorted()
        .filter { it <= hearts && it !in friendship.heartEventsSeen }
        .firstNotNullOfOrNull { HeartEvents.at(villagerId, it) }
}

/**
 * What a heart event did (CTL-894, [Outcome.heartEvent]): [villagerId]'s event at [threshold] hearts, the points it
 * changed by ([pointsChange], after the cap), whole hearts [heartsBefore] and [heartsAfter], and the [betterReplies]
 * picked.
 */
@Serializable
data class HeartEventResult(
    val villagerId: String,
    val threshold: Int,
    val pointsChange: Int,
    val heartsBefore: Int,
    val heartsAfter: Int,
    val betterReplies: Int,
)

/**
 * [Action.PlayHeartEvent]: the due event with [villagerId] played with [replies] (one 0/1 a beat), once a day a
 * player; [RelationshipTunables.heartEventMinutes] on the clock, no stamina; [RelationshipTunables.heartEventPoints]
 * + [RelationshipTunables.goodReplyPoints] a better reply, capped; the threshold seen.
 */
internal fun GameState.playHeartEvent(actor: String, villagerId: String, replies: List<Int>): Outcome {
    presentVillager(villagerId) ?: return reject(Rejection.NotHere(villagerId))
    val player = player(actor)
    val t = tunables.relationships
    val event = tunables.heartEventDue(player, villagerId) ?: return reject(Rejection.NoHeartEventDue(villagerId))
    if (player.heartEventOn == date.day) return reject(Rejection.HeartEventToday)
    if (replies.size != event.beats || replies.any { it != 0 && it != 1 }) {
        return reject(Rejection.InvalidReplies(event.beats))
    }
    val betterReplies = replies.indices.count { replies[it] == event.better[it] }
    val before = player.friendshipWith(villagerId)
    val after = before.copy(
        points = (before.points + t.heartEventPoints + t.goodReplyPoints * betterReplies)
            .coerceIn(0, tunables.friendship.maxPoints),
        met = true,
        heartEventsSeen = before.heartEventsSeen + event.hearts,
    )
    val today = date.day
    val outcome = spend(Cost(t.heartEventMinutes, 0), actor) {
        it.copy(friendship = it.friendship + (villagerId to after), heartEventOn = today)
    }
    if (!outcome.accepted) return outcome
    return outcome.copy(
        heartEvent = HeartEventResult(
            villagerId = villagerId,
            threshold = event.hearts,
            pointsChange = after.points - before.points,
            heartsBefore = before.hearts(tunables),
            heartsAfter = after.hearts(tunables),
            betterReplies = betterReplies,
        ),
    )
}
