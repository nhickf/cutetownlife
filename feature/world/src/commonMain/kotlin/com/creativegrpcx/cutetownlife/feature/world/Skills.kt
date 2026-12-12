package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.ui.SkillUnlock
import com.creativegrpcx.cutetownlife.core.ui.UNLOCKS_LATER
import com.creativegrpcx.cutetownlife.core.ui.repeatXpLine
import com.creativegrpcx.cutetownlife.core.ui.skillUnlocks
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.xpSources

/** The bag sheet's tabs (D-1301, D-204): the food held, and the skills panel (CTL-811). */
enum class BagTab(val label: String) {
    Food("Food"),
    Skills("Skills"),

    /** The bicycle: condition, Ride / Get off, repair (CTL-1001). */
    Vehicle("Vehicle"),
}

/**
 * One skill on the skills panel (D-204): its [name], whether it is the role's [core] skill, and, once [started] (any
 * XP), its [level] ("Lv 2"), the [progress] line ("112 / 350 XP to Lv 3", or "Max level") with its bar [fraction], the
 * unlocks it has ([got], "Got: …") and the next level's ([next], "Next Lv 3: …"). A skill at 0 XP is one line: [level]
 * says "not started" and the rest is null.
 */
data class SkillRow(
    val skill: Skill,
    val name: String,
    val core: Boolean,
    val started: Boolean,
    val level: String,
    val progress: String?,
    val fraction: Float,
    val got: String?,
    val next: String?,
)

/** One step of a skill's unlock ladder in its detail: "Lv 2: Shifts now cost 10% less stamina", [reached] or not. */
data class UnlockLine(val text: String, val reached: Boolean)

/**
 * A skill's detail (D-204, a tap on its row): [name], [level], the [progress] line and bar [fraction], what gives its
 * XP ([xp], one line an activity, then the [repeats] rule; [noXp] when nothing does yet) and every unlock ([unlocks];
 * [noUnlocks] when it has none).
 */
data class SkillDetail(
    val skill: Skill,
    val name: String,
    val core: Boolean,
    val level: String,
    val progress: String,
    val fraction: Float,
    val xp: List<String>,
    val repeats: String?,
    val noXp: String?,
    val unlocks: List<UnlockLine>,
    val noUnlocks: String?,
)

/** The skills panel (D-204): the core skill's [header] (none without a role), eleven [rows], the open [detail]. */
data class SkillsPanel(val header: String?, val rows: List<SkillRow>, val detail: SkillDetail?)

/** The skills panel for [player], with [open]'s detail when a row was tapped. */
fun GameState.skillsPanel(player: Player, open: Skill?): SkillsPanel {
    val t = tunables
    val coreSkill = player.role?.let { Balance.CORE_SKILL[it] }
    return SkillsPanel(
        header = coreSkill?.let { "Core skill ${it.title} gets +${t.coreSkillXpBonusPercent}% XP" },
        rows = Skill.entries.map { skill -> skillRow(t, player, skill, core = skill == coreSkill) },
        detail = open?.let { skillDetail(t, player, it, core = it == coreSkill) },
    )
}

private fun skillRow(t: Tunables, player: Player, skill: Skill, core: Boolean): SkillRow {
    val xp = player.xp(skill)
    val level = player.level(skill)
    if (xp <= 0L) {
        return SkillRow(skill, skill.title, core, false, NOT_STARTED, null, 0f, null, null)
    }
    val unlocks = t.skillUnlocks(skill)
    val got = unlocks.filter { it.level <= level }.latestOfEachLadder()
    val nextLevel = unlocks.map { it.level }.filter { it > level }.minOrNull()
    val (progress, fraction) = progressOf(xp, level)
    return SkillRow(
        skill = skill,
        name = skill.title,
        core = core,
        started = true,
        level = "Lv $level",
        progress = progress,
        fraction = fraction,
        got = got.takeIf { it.isNotEmpty() }?.joinToString(" · ", prefix = "Got: ") { it.text },
        next = nextLevel?.let { n ->
            unlocks.filter { it.level == n }.joinToString(" · ", prefix = "Next Lv $n: ") { it.text }
        },
    )
}

private fun skillDetail(t: Tunables, player: Player, skill: Skill, core: Boolean): SkillDetail {
    val xp = player.xp(skill)
    val level = player.level(skill)
    val (progress, fraction) = progressOf(xp, level)
    val sources = t.xpSources(skill, core)
    val unlocks = t.skillUnlocks(skill)
    return SkillDetail(
        skill = skill,
        name = skill.title,
        core = core,
        level = "Lv $level",
        progress = progress,
        fraction = fraction,
        xp = sources,
        repeats = t.repeatXpLine.takeIf { sources.isNotEmpty() },
        noXp = "Nothing gives ${skill.title} XP yet.".takeIf { sources.isEmpty() },
        unlocks = unlocks.map { UnlockLine("Lv ${it.level}: ${it.text}", reached = it.level <= level) },
        noUnlocks = UNLOCKS_LATER.takeIf { unlocks.isEmpty() },
    )
}

/** Of each ladder (the haggle counter's chance) only the highest step reached; the other unlocks as they are. */
private fun List<SkillUnlock>.latestOfEachLadder(): List<SkillUnlock> =
    filter { u -> u.ladder == null || u == last { it.ladder == u.ladder } }

/** "112 / 350 XP to Lv 3" and the bar's fill (total XP over the next level's), or "Max level" and a full bar. */
internal fun progressOf(xp: Long, level: Int): Pair<String, Float> {
    val next = Balance.XP_FOR_LEVEL.getOrNull(level) ?: return "Max level · $xp XP" to 1f
    return "$xp / $next XP to Lv ${level + 1}" to (xp.toFloat() / next).coerceIn(0f, 1f)
}

/** A skill row's line at 0 XP (D-204: one line, so the list stays short). */
internal const val NOT_STARTED = "not started"
