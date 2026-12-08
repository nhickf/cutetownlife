package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/**
 * The teach sheet (CTL-919, D-1304): "Teach Luz", a row for each skill you have started with the child's level and
 * XP bar, the cost ("+15 XP · 15 min") and **Teach**, Disabled with why ("Taught today", "At school until 15:00",
 * "Too late"). [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun TeachSheetView(sheet: TeachSheetUi, onAction: (WorldAction) -> Unit, layout: SheetLayout? = null) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseTeach) },
        modifier = Modifier.testTag(TEACH_SHEET_TAG),
        layout = layout,
    ) {
        sheet.empty?.let { PixelText(it, Modifier.testTag(TEACH_EMPTY_TAG), color = colors.textSecondary) }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.rows.forEach { row ->
                PixelPanel(
                    Modifier.fillMaxWidth().testTag("$TEACH_ROW_TAG-${row.skill.name}"),
                    style = PanelStyle.Inset,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PixelText(row.name)
                            PixelText(row.level, color = colors.textSecondary)
                        }
                        PixelProgressBar(row.fraction, "${row.name} ${row.progress}", widthArtPx = TEACH_BAR_WIDTH)
                        PixelText(row.progress, color = colors.textSecondary)
                        PixelText(row.cost, Modifier.testTag("$TEACH_COST_TAG-${row.skill.name}"))
                        row.blocked?.let {
                            PixelText(
                                it,
                                Modifier.testTag("$TEACH_BLOCKED_TAG-${row.skill.name}"),
                                color = colors.statusWarning,
                            )
                        }
                        PixelButton(
                            row.button,
                            { onAction(WorldAction.TeachSkill(row.skill)) },
                            Modifier.fillMaxWidth().testTag("$TEACH_BUTTON_TAG-${row.skill.name}"),
                            enabled = row.blocked == null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A child's school lines on the People profile (CTL-919): a row for each school skill with its level and bar, the
 * fee, the teen's chore and the future line.
 */
@Composable
internal fun SchoolProfileView(school: SchoolProfileUi) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(SCHOOL_PROFILE_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        school.rows.forEach { row ->
            PixelPanel(Modifier.fillMaxWidth().testTag("$SCHOOL_SKILL_TAG-${row.name}"), style = PanelStyle.Inset) {
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        PixelText(row.name)
                        PixelText(row.level, color = colors.textSecondary)
                    }
                    PixelProgressBar(row.fraction, "${row.name} ${row.progress}", widthArtPx = TEACH_BAR_WIDTH)
                    PixelText(row.progress, color = colors.textSecondary)
                }
            }
        }
        school.fee?.let { PixelText(it, Modifier.testTag(SCHOOL_FEE_TAG), color = colors.textSecondary) }
        school.chore?.let { PixelText(it, Modifier.testTag(SCHOOL_CHORE_TAG), color = colors.textSecondary) }
        school.future?.let { PixelText(it, Modifier.testTag(SCHOOL_FUTURE_TAG), color = colors.textSecondary) }
    }
}

private const val TEACH_BAR_WIDTH = 120

/** The teach sheet's and the profile's school nodes (UI tests, screenshots). */
const val TEACH_SHEET_TAG = "teach-sheet"
const val TEACH_EMPTY_TAG = "teach-empty"
const val TEACH_ROW_TAG = "teach-row"
const val TEACH_COST_TAG = "teach-cost"
const val TEACH_BLOCKED_TAG = "teach-blocked"
const val TEACH_BUTTON_TAG = "teach-button"
const val SCHOOL_PROFILE_TAG = "phone:people:child:school"
const val SCHOOL_SKILL_TAG = "phone:people:child:school:skill"
const val SCHOOL_FEE_TAG = "phone:people:child:school:fee"
const val SCHOOL_CHORE_TAG = "phone:people:child:school:chore"
const val SCHOOL_FUTURE_TAG = "phone:people:child:school:future"
