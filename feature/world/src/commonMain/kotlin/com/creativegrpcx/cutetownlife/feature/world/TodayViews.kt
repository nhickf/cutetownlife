package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing

/** The HUD's Today chip under the clock: "Today 1/3"; a tap opens the Today sheet. */
@Composable
internal fun TodayChip(today: TodayUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PixelPanel(
        modifier
            .testTag(TODAY_CHIP_TAG)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${today.chip}: today's goals" },
        padding = Spacing.Space1,
    ) {
        PixelText(today.chip, style = CuteTown.type.label)
    }
}

/**
 * Today's goals (CTL-880): a row each with where to go, the progress bar and the reward, the bonus line, and in the
 * first season Grandma Pilar's goals under them (CTL-607).
 */
@Composable
internal fun TodaySheet(today: TodayUi, onDismiss: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(title = "Today", onDismiss = onDismiss) {
        today.goals.forEach { goal ->
            Column(
                Modifier.testTag("today:goal:${goal.index}"),
                verticalArrangement = Arrangement.spacedBy(scale.dp(2)),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    PixelText(goal.label, Modifier.weight(1f))
                    PixelText(
                        when {
                            goal.claimed -> "Done"
                            goal.complete -> "Ready"
                            else -> goal.progress
                        },
                        color = if (goal.complete) colors.statusPositive else colors.textSecondary,
                    )
                }
                PixelText(goal.where, style = CuteTown.type.label, color = colors.textSecondary)
                PixelProgressBar(goal.fraction, contentDescription = "${goal.label}: ${goal.progress}")
                PixelText("Reward: ${goal.reward}", style = CuteTown.type.label, color = colors.textSecondary)
            }
        }
        PixelText(today.bonus, Modifier.testTag("today:bonus"))
        today.season?.let { season ->
            PixelText("This season (Grandma Pilar)", color = colors.textSecondary)
            season.rows.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(2))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                        PixelText(row.label, Modifier.weight(1f))
                        PixelText(
                            if (row.complete) "Done" else row.progress,
                            color = if (row.complete) colors.statusPositive else colors.textSecondary,
                        )
                    }
                    PixelProgressBar(row.fraction, contentDescription = "${row.label}: ${row.progress}")
                }
            }
            PixelText(season.gift, color = colors.textSecondary)
        }
        PixelButton("Close", onDismiss)
    }
}

/** The Today chip's node (UI tests). */
const val TODAY_CHIP_TAG = "today-chip"
