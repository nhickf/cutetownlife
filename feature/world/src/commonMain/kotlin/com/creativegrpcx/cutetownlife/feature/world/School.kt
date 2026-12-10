package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.SCHOOL_SUBJECTS
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.atSchool
import com.creativegrpcx.cutetownlife.core.sim.choreTime
import com.creativegrpcx.cutetownlife.core.sim.inSchool
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.schoolEnds
import com.creativegrpcx.cutetownlife.core.sim.teachRefusal
import com.creativegrpcx.cutetownlife.core.sim.teenChoreRefusal
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.HELPER_CHORE_NOTE
import com.creativegrpcx.cutetownlife.core.ui.HELPER_FEED_NOTE
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.title

/*
 * School and teaching on screen (CTL-919, D-1304): the child's and teen's talk box gets Teach (and the teen Chore), the
 * teach sheet, the profile's school rows, the teen's morning line and the child's absence while school is on. The
 * rules are core:sim's (School.kt, Chore.kt there).
 */

/** The child's and teen's **Teach** button in the talk box (CTL-919). */
internal const val TEACH_BUTTON = "Teach"

/** The teach sheet's row button. */
internal const val TEACH_ROW_BUTTON = "Teach"

/** Shown when the player has no started skill to teach. */
internal const val TEACH_NOTHING = "Nothing to teach yet."

/** A teen's answer after being asked for a chore (the box line). */
internal const val TEEN_CHORE_ASKED = "Okay, I'll do it."

/** The reasons a Teach row or a school talk says. */
internal const val TAUGHT_TODAY = "Taught today"

/** One skill on the teach sheet: the child's [level] ("Lv 1"), [progress] line and bar [fraction], the [cost]. */
data class TeachRowUi(
    val skill: Skill,
    val name: String,
    val level: String,
    val progress: String,
    val fraction: Float,
    val cost: String,
    val button: String = TEACH_ROW_BUTTON,
    /** Why **Teach** is Disabled ("Taught today", "At school until 15:00", "Too late"); null when it works. */
    val blocked: String?,
)

/**
 * The teach sheet (CTL-919) over a child's talk box: "Teach Luz", a row for each skill the player has started, or the
 * [empty] line.
 */
data class TeachSheetUi(
    val childId: String,
    val name: String,
    val title: String,
    val rows: List<TeachRowUi>,
    val empty: String?,
)

/** What a school talk and sheet say about when school ends: "At school until 15:00". */
internal fun Rejection.AtSchool.words(): String = "At school until $until"

/** The engine's school refusals as the screen says them; null for any other rejection (use [message]). */
internal fun Rejection.schoolReason(): String? = when (this) {
    is Rejection.AtSchool -> words()
    is Rejection.TaughtToday -> TAUGHT_TODAY
    is Rejection.NotSchoolAge -> "Not old enough for school."
    is Rejection.NothingToTeach -> "You haven't started ${skill.title}."
    is Rejection.NotATeen -> "Only teens do chores"
    is Rejection.TooLate -> "Too late"
    else -> null
}

/** The child of [player] with [childId], or null. */
private fun Player.childOf(childId: String): Child? = family.children.firstOrNull { it.id == childId }

/** True while [childId] is one of [player]'s children and away at school now. */
internal fun GameState.childAtSchool(player: Player, childId: String): Boolean =
    player.childOf(childId)?.atSchool(date, player.clock, tunables.family) == true

/** "At school until 15:00": the toast when you talk to a child who is at school. */
internal fun GameState.atSchoolLine(): String = "At school until ${tunables.family.schoolEnds}"

/** The reason why [player] can't teach [child] now, or null: the engine's refusal, then the clock. */
private fun GameState.teachBlocked(player: Player, child: Child, skill: Skill): String? {
    teachRefusal(player, child.id, skill)?.let { return it.schoolReason() ?: it.message() }
    val ends = player.clock.minutes + tunables.family.teachMinutes
    return "Too late".takeIf { ends > Clock.DAY_LENGTH }
}

/** The teach sheet for [player]'s child [childId], or null when it isn't one (or isn't of school age). */
internal fun GameState.teachSheet(player: Player, childId: String): TeachSheetUi? {
    val child = player.childOf(childId)?.takeIf { it.inSchool(date) } ?: return null
    val family = tunables.family
    val started = Skill.entries.filter { player.xp(it) > 0 }
    return TeachSheetUi(
        childId = childId,
        name = child.name,
        title = "Teach ${child.name}",
        rows = started.map { skill ->
            val (progress, fraction) = progressOf(child.xp(skill).toLong(), child.level(skill))
            TeachRowUi(
                skill = skill,
                name = skill.title,
                level = "Lv ${child.level(skill)}",
                progress = progress,
                fraction = fraction,
                cost = "+${family.teachXp} XP · ${family.teachMinutes} min",
                blocked = teachBlocked(player, child, skill),
            )
        },
        empty = TEACH_NOTHING.takeIf { started.isEmpty() },
    )
}

/** The toast after teaching: "Taught Luz Farming · +15 XP". */
internal fun taughtToast(name: String, skill: Skill, xp: Int): String = "Taught $name ${skill.title} · +$xp XP"

// The teen's chore.

/** True when [childId] is one of [player]'s teens (the talk box offers **Chore**). */
internal fun GameState.canAskTeen(player: Player, childId: String): Boolean =
    player.childOf(childId)?.let { it.stage(date) == FamilyStage.TEEN || it.isHelper(date) } == true

/** "Water the crops · every day": the chore [child] was asked, or null. */
internal fun Child.choreLine(): String? =
    chore?.let { "${it.label()} · ${if (choreEveryDay) "every day" else "just today"}" }

/** The chore sheet for [player]'s teen [child], as the spouse's but sending to the teen. */
internal fun GameState.teenChoreSheet(
    player: Player,
    child: Child,
    selected: Chore?,
    everyDay: Boolean?,
): ChoreSheetUi {
    val reasons = Chore.entries.associateWith { chore ->
        teenChoreRefusal(player, chore, child.id, date)?.let { it.choreReason() ?: it.message() }
    }
    val chosen = selected ?: child.chore ?: Chore.entries.firstOrNull { reasons[it] == null } ?: Chore.entries.first()
    val today = player.clock < tunables.relationships.choreTime && child.choreDoneOn != date
    return ChoreSheetUi(
        villagerId = child.id,
        name = child.name,
        title = "A chore for ${child.name}",
        options = Chore.entries.map { ChoreOptionUi(it, it.label(), reasons[it], it == chosen) },
        selected = chosen,
        everyDay = everyDay ?: child.chore?.let { child.choreEveryDay } ?: true,
        asked = child.choreLine()?.let { "Asked: $it" },
        runs = if (today) CHORE_TODAY else CHORE_TOMORROW,
        blocked = reasons[chosen],
        // CTL-972: a helper does everything left after the spouse's and the teens' chores.
        note = if (child.isHelper(date)) {
            if (chosen == Chore.WATER_CROPS) HELPER_CHORE_NOTE else HELPER_FEED_NOTE
        } else {
            null
        },
    )
}

/** The morning card's line for a teen's chore: "Luz watered 3 plots.", "Luz fed 1 animal, 2 without feed." */
internal fun teenChoreMorningLine(name: String, result: ChoreResult): String = when {
    result.short > 0 -> "$name fed ${count(result.done, "animal", "animals")}, ${result.short} without feed."
    result.done == 0 && result.chore == Chore.WATER_CROPS -> "$name found the crops already watered."
    result.done == 0 -> "$name found the animals already fed."
    result.chore == Chore.WATER_CROPS -> "$name watered ${count(result.done, "plot", "plots")}."
    else -> "$name fed ${count(result.done, "animal", "animals")}."
}

// The profile.

/** One school skill row on a child's profile: [name], [level] ("Lv 1"), [progress] line and bar [fraction]. */
data class SchoolSkillRow(val name: String, val level: String, val progress: String, val fraction: Float)

/**
 * A child's school lines in the People app (CTL-919): the skill [rows], the [fee] ("School fee ₱300 a season"; school
 * age only), the teen's [chore] line ("Chore: Water the crops · every day" / "No chore asked") and the [future] line.
 */
data class SchoolProfileUi(val rows: List<SchoolSkillRow>, val fee: String?, val chore: String?, val future: String?)

/** The profile's school lines for [child], or null for a baby with none to show. */
internal fun GameState.schoolProfile(child: Child): SchoolProfileUi? {
    val stage = child.stage(date)
    if (stage == FamilyStage.BABY) return null
    val inSchool = child.inSchool(date)
    val skills = if (inSchool) {
        SCHOOL_SUBJECTS + child.skills.filter { it.value > 0 }.keys.filter { it !in SCHOOL_SUBJECTS }
    } else {
        child.skills.filter { it.value > 0 }.keys.toList()
    }
    val rows = skills.map { skill ->
        val (progress, fraction) = progressOf(child.xp(skill).toLong(), child.level(skill))
        SchoolSkillRow(skill.title, "Lv ${child.level(skill)}", progress, fraction)
    }
    return SchoolProfileUi(
        rows = rows,
        fee = if (inSchool) "School fee ${pesos(inflated(tunables.family.schoolFeePesos))} a season" else null,
        chore = if (stage == FamilyStage.TEEN || child.isHelper(date)) {
            child.choreLine()?.let { "Chore: $it" } ?: "No chore asked"
        } else {
            null
        },
        // CTL-972: a young adult's (or a moved-out child's) future line.
        future = if (inSchool) {
            "At young adult: helper or ${child.pronoun.possessive} own life"
        } else {
            child.futureLine(
                date,
            )
        },
    )
}
