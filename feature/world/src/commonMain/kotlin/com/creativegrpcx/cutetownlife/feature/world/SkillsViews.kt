package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The bag's Skills tab (CTL-811, D-204): the core skill's header, then a row a skill (a started one with its level,
 * bar, "Got" and "Next" lines; one at 0 XP a single "not started" line); a tap opens the skill's detail, which **Back**
 * closes. The detail replaces the list inside the sheet (the side panel is too narrow to show both).
 */
@Composable
internal fun ColumnScope.SkillsContent(panel: SkillsPanel, onAction: (WorldAction) -> Unit) {
    val detail = panel.detail
    if (detail != null) {
        SkillDetailView(detail, onAction)
        return
    }
    val colors = CuteTown.colors
    panel.header?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusPositive) }
    panel.rows.forEach { row -> SkillRowView(row, onAction) }
}

/** One skill: name (and "(core)"), level, the XP bar and line, Got and Next; a tap opens the detail. */
@Composable
private fun SkillRowView(row: SkillRow, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val name = if (row.core) "${row.name} (core)" else row.name
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (row.core) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (row.core) colors.selectedBorder else colors.insetBorder)
            .clickable(role = Role.Button) { onAction(WorldAction.OpenSkill(row.skill)) }
            .semantics(mergeDescendants = true) { contentDescription = "$name, ${row.level}" }
            .padding(scale.dp(Spacing.Space1))
            .testTag("$SKILL_ROW_TAG-${row.skill.name}"),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(name, Modifier.weight(1f))
            PixelText(
                row.level,
                style = CuteTown.type.label,
                color = if (row.started) colors.textPrimary else colors.textDisabled,
            )
        }
        if (!row.started) return@Column
        row.progress?.let {
            PixelProgressBar(row.fraction, it)
            PixelText(it, style = CuteTown.type.label, color = colors.textSecondary)
        }
        row.got?.let { PixelText(it, style = CuteTown.type.label, color = colors.statusPositive) }
        row.next?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
    }
}

/** A skill's card: level and bar, what gives its XP, and every unlock (reached ones bright); **Back**. */
@Composable
private fun SkillDetailView(detail: SkillDetail, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(SKILL_DETAIL_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(if (detail.core) "${detail.name} (core)" else detail.name, Modifier.weight(1f))
            PixelText(detail.level)
        }
        PixelProgressBar(detail.fraction, detail.progress)
        PixelText(detail.progress, style = CuteTown.type.label, color = colors.textSecondary)
        PixelText("Earns XP", color = colors.textSecondary)
        detail.xp.forEach { PixelText(it, style = CuteTown.type.label) }
        detail.repeats?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        detail.noXp?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        PixelText("Unlocks", color = colors.textSecondary)
        detail.unlocks.forEach { line ->
            PixelText(
                line.text,
                style = CuteTown.type.label,
                color = if (line.reached) colors.statusPositive else colors.textPrimary,
            )
        }
        detail.noUnlocks?.let { PixelText(it, style = CuteTown.type.label, color = colors.textSecondary) }
        PixelButton("Back", { onAction(WorldAction.OpenSkill(null)) }, Modifier.fillMaxWidth())
    }
}

/** A skill's row and the detail card (UI tests). */
const val SKILL_ROW_TAG = "skill-row"
const val SKILL_DETAIL_TAG = "skill-detail"
