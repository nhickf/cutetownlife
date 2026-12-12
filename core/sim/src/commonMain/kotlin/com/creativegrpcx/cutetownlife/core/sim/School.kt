package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Weekday

// School and teaching (CTL-918, design doc "Children go to the village school, which raises their own skills"; D-1304
// "Growing up"; DECISIONS 2026-12-08): school days, the hours, the day's subject, the season's fee, Action.Teach.

/** The subjects a Friday may roll (CTL-918): the four weekday subjects. */
val SCHOOL_SUBJECTS: List<Skill> = listOf(Skill.FARMING, Skill.FISHING, Skill.BUSINESS, Skill.COOKING)

/** True when [date] is a school day: Monday to Friday, never on a festival day (core:model's [Calendar]). */
fun isSchoolDay(date: GameDate): Boolean = date.weekday <= Weekday.FRIDAY && Calendar.festivalOn(date) == null

/** True on [today] for a child of school age: CHILD or TEEN. */
fun Child.inSchool(today: GameDate): Boolean = stage(today).let { it == FamilyStage.CHILD || it == FamilyStage.TEEN }

/** When school ends on a school day ([FamilyTunables.schoolEndHour]:00). */
val FamilyTunables.schoolEnds: Clock get() = Clock.at(schoolEndHour, 0)

/** True while the child is at school: of school age, a school day, from 08:00 up to (not at) 15:00. */
fun Child.atSchool(date: GameDate, clock: Clock, t: FamilyTunables): Boolean =
    inSchool(date) && isSchoolDay(date) && clock >= Clock.at(t.schoolStartHour, 0) && clock < t.schoolEnds

/**
 * The subject at school on [date] for [playerId]'s children (CTL-918), or null on a day without school: Monday
 * FARMING, Tuesday FISHING, Wednesday BUSINESS, Thursday COOKING, Friday one of [SCHOOL_SUBJECTS] from its own
 * stream (world seed, the day and the player), never the game's.
 */
fun GameState.schoolSubject(date: GameDate, playerId: String): Skill? {
    if (!isSchoolDay(date)) return null
    return when (date.weekday) {
        Weekday.MONDAY -> Skill.FARMING

        Weekday.TUESDAY -> Skill.FISHING

        Weekday.WEDNESDAY -> Skill.BUSINESS

        Weekday.THURSDAY -> Skill.COOKING

        else -> {
            val salt = playerId.fold(SCHOOL_SALT) { h, c -> h * 31 + c.code }
            val random = SeededRandom(mix(mix(mix(worldSeed, SCHOOL_STREAM), date.day), salt))
            SCHOOL_SUBJECTS[random.nextInt(0, SCHOOL_SUBJECTS.size)]
        }
    }
}

/**
 * [player]'s school fees for the season starting on [date]: [FamilyTunables.schoolFeePesos] after inflation a pupil; none
 * while the public school is closed for want of upkeep (CTL-1030).
 */
fun GameState.schoolFee(player: Player, date: GameDate = this.date): Long =
    if (buildingClosed(TownProject.PUBLIC_SCHOOL)) {
        0L
    } else {
        inflated(tunables.family.schoolFeePesos) *
            player.family.children.count { it.inSchool(date) }
    }

/**
 * The night after a school day (CTL-918, [NightStep.OVERNIGHT_JOBS]): each of [player]'s pupils gains
 * [FamilyTunables.schoolXp] in the day's [schoolSubject].
 */
internal fun GameState.withSchoolDay(player: Player): Player {
    // A public school closed for want of upkeep holds no lessons (CTL-1030).
    if (buildingClosed(TownProject.PUBLIC_SCHOOL)) return player
    val subject = schoolSubject(date, player.id) ?: return player
    if (player.family.children.none { it.inSchool(date) }) return player
    val children = player.family.children.map {
        if (it.inSchool(date)) it.gainedXp(subject, tunables.family.schoolXp) else it
    }
    return player.copy(family = player.family.copy(children = children))
}

private fun Child.gainedXp(skill: Skill, xp: Int): Child = copy(skills = skills + (skill to xp(skill) + xp))

/**
 * Why [player] can't teach [childId] [skill] now (CTL-918), or null when they can, checked in this order:
 * [Rejection.NoSuchChild], [Rejection.MovedOut] (CTL-971), [Rejection.NotSchoolAge] (a baby or a young adult), [Rejection.AtSchool],
 * [Rejection.TaughtToday], [Rejection.NothingToTeach] (the player hasn't started [skill]: 0 XP, the skills panel's
 * "not started"). [Rejection.TooLate] comes from the clock when the action runs.
 */
fun GameState.teachRefusal(player: Player, childId: String, skill: Skill): Rejection? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return Rejection.NoSuchChild(childId)
    return when {
        child.movedOut -> Rejection.MovedOut(childId)
        !child.inSchool(date) -> Rejection.NotSchoolAge(childId)
        child.atSchool(date, player.clock, tunables.family) -> Rejection.AtSchool(childId, tunables.family.schoolEnds)
        child.taughtOn == date.day -> Rejection.TaughtToday(childId)
        player.xp(skill) <= 0 -> Rejection.NothingToTeach(skill)
        else -> null
    }
}

/**
 * [Action.Teach]: [FamilyTunables.teachMinutes], no stamina; the child gains [FamilyTunables.teachXp] in [skill], and
 * it counts as the day's talk with them ([talkedWithChild]: its points unless they talked today already).
 */
internal fun GameState.teach(actor: String, childId: String, skill: Skill): Outcome {
    teachRefusal(player(actor), childId, skill)?.let { return reject(it) }
    val family = tunables.family
    return spend(Cost(family.teachMinutes, 0), actor) { player ->
        val children = player.family.children.map {
            if (it.id == childId) it.gainedXp(skill, family.teachXp).copy(taughtOn = date.day) else it
        }
        player.copy(family = player.family.copy(children = children)).talkedWithChild(tunables, childId, date.day)
    }
}

/** Salts for the Friday subject's own stream (CTL-918). */
private const val SCHOOL_STREAM = 0x5C40_0918
private const val SCHOOL_SALT = 0x0918_5C40
