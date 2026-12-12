package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.Future
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.ui.HELPS_AT_HOME
import com.creativegrpcx.cutetownlife.core.ui.MOVES_OUT_TONIGHT
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.familyLetterNotice
import com.creativegrpcx.cutetownlife.core.ui.futureChoiceCard
import com.creativegrpcx.cutetownlife.core.ui.futureUnchosenLine
import com.creativegrpcx.cutetownlife.core.ui.letterMorningLine
import com.creativegrpcx.cutetownlife.core.ui.livesInVillageLine
import com.creativegrpcx.cutetownlife.core.ui.movedOutNotice
import com.creativegrpcx.cutetownlife.core.ui.text
import com.creativegrpcx.cutetownlife.core.ui.vehicleFixedNotice

/*
 * The young adult's choice on screen (CTL-972, D-1304): the choice card the morning a child turns YOUNG_ADULT (or from
 * the talk box's **Future**), the helper and the moved-out child, the Family thread's words by pronoun, the night
 * summary's and the morning card's letter lines. The rules are core:sim's (Family.kt there, CTL-971), the words
 * core:ui's (FamilyTexts.kt).
 */

/** The talk box's **Future** button for a young adult who hasn't chosen yet (CTL-972). */
internal const val FUTURE_BUTTON = "Future"

/**
 * What the choice card remembers (not saved): the young adults put off with **Later** today ([later], by child id; the
 * talk box's **Future** asks again), the child whose card the talk box [open]ed, and whether the own-life confirm is
 * up ([confirming]).
 */
data class FutureView(val later: Set<String> = emptySet(), val open: String? = null, val confirming: Boolean = false)

/**
 * The young adult's choice (CTL-972): core:ui's [headline] and [question] beside the child's [picture], then
 * **Later** / **Help at home** / **Own life**; while [confirming] the own-life question ([confirm], "Luz moves out
 * tonight. She'll write each season.") with [confirmNo] / [confirmYes] instead.
 */
data class FutureChoiceUi(
    val childId: String,
    val name: String,
    val headline: String,
    val question: String,
    val picture: String?,
    val later: String,
    val help: String,
    val ownLife: String,
    val confirming: Boolean,
    val confirm: String,
    val confirmYes: String,
    val confirmNo: String,
)

/** True while [this] child is a young adult at home who hasn't chosen a future yet: the card and **Future** offer it. */
internal fun Child.choosing(today: GameDate): Boolean =
    !movedOut && future == null && stage(today) == FamilyStage.YOUNG_ADULT

/** True on the morning [this] child reached YOUNG_ADULT (the stage-up line's morning). */
private fun Child.turnedYoungAdult(today: GameDate): Boolean = today.day > 1 &&
    stage(today) == FamilyStage.YOUNG_ADULT && stage(GameDate(today.day - 1)) != FamilyStage.YOUNG_ADULT

/**
 * The choice card for [player] today, or null: the child the talk box's **Future** opened, else the first child who
 * turned YOUNG_ADULT this morning, hasn't chosen and wasn't put off with **Later** ([FutureView.later]).
 */
internal fun Player.futureChoiceFor(view: FutureView, today: GameDate): FutureChoiceUi? {
    val children = family.children.filter { it.choosing(today) }
    val child = view.open?.let { id -> children.firstOrNull { it.id == id } }
        ?: children.firstOrNull { it.turnedYoungAdult(today) && it.id !in view.later }
        ?: return null
    val card = futureChoiceCard(child)
    return FutureChoiceUi(
        childId = child.id,
        name = child.name,
        headline = card.headline,
        question = card.question,
        picture = child.figure(FamilyStage.YOUNG_ADULT),
        later = card.later,
        help = card.help,
        ownLife = card.ownLife,
        confirming = view.confirming,
        confirm = card.confirm,
        confirmYes = card.confirmYes,
        confirmNo = card.confirmNo,
    )
}

/** [childId]'s child of [player] while they can still choose (the talk box's **Future**), or null. */
internal fun Player.choosingChild(childId: String, today: GameDate): Child? =
    family.children.firstOrNull { it.id == childId && it.choosing(today) }

/** The child's future as their profile says it (CTL-972); null below YOUNG_ADULT. */
internal fun Child.futureLine(today: GameDate): String? {
    movedOutOn?.let { return livesInVillageLine(GameDate(it).dayLabel) }
    if (stage(today) != FamilyStage.YOUNG_ADULT) return null
    return when (future) {
        null -> futureUnchosenLine(this)
        Future.HELPER -> HELPS_AT_HOME
        Future.OWN_LIFE -> MOVES_OUT_TONIGHT
    }
}

// The Family thread, the night summary and the morning card.

/** The child a FAMILY notice names (args: child id, name), or null. */
private fun Player.childOf(notice: Notice): Child? =
    notice.args.firstOrNull()?.let { id -> family.children.firstOrNull { it.id == id } }

/** A letter notice's pesos (its third arg). */
private fun Notice.letterPesos(): Long = args.getOrNull(2)?.toLongOrNull() ?: 0L

/**
 * What [notice] says on [this] player's phone (CTL-972): MOVED_OUT and FAMILY_LETTER by the child's pronoun (core:ui's
 * [movedOutNotice] and [familyLetterNotice]) while the child is known, else core:ui's [text].
 */
internal fun Player.noticeText(notice: Notice, nameOf: (String) -> String? = { null }): String {
    val child = childOf(notice)
    return when {
        notice.kind == NoticeKind.VEHICLE_STORM -> stormNoticeText(notice)

        // CTL-1021: the mechanic's name (a player id in the args), "A player" when it can't be looked up.
        notice.kind == NoticeKind.VEHICLE_FIXED -> vehicleFixedNotice(
            VehicleKind.entries.firstOrNull { it.name == notice.args.getOrNull(0) },
            notice.args.getOrNull(1)?.let(nameOf),
            notice.args.getOrNull(2)?.toLongOrNull() ?: 0L,
        )

        child == null -> notice.text()

        notice.kind == NoticeKind.MOVED_OUT -> movedOutNotice(child)

        notice.kind == NoticeKind.FAMILY_LETTER -> familyLetterNotice(child, notice.letterPesos())

        else -> notice.text()
    }
}

/** The letters [this] player got on the morning of [day]: each writer's name and pesos (CTL-972). */
internal fun Player.lettersOn(day: Int): List<Pair<String, Long>> =
    inbox.filter { it.kind == NoticeKind.FAMILY_LETTER && it.day == day }.map { notice ->
        (childOf(notice)?.name ?: notice.args.getOrNull(1).orEmpty()) to notice.letterPesos()
    }

/** The morning card's letter lines (CTL-972): "A letter from Luz with ₱300." each, first of the lines. */
internal fun MorningCard.withLetters(player: Player, date: GameDate): MorningCard {
    val lines = player.inbox.filter { it.kind == NoticeKind.FAMILY_LETTER && it.day == date.day }.mapNotNull { notice ->
        player.childOf(notice)?.let { letterMorningLine(it, notice.letterPesos()) }
    }
    return if (lines.isEmpty()) this else copy(today = (lines + today).take(MORNING_LINES))
}
