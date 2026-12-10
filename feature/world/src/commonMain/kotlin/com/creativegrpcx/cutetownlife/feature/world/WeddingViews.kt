package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas

/**
 * The wedding sheet (CTL-904, D-1303): "Your wedding with Ivy", the place chips, the Calendar's month grid (Mo-Su, 28
 * cells, `<` `>`; days that can't hold the wedding are dimmed, a tap on one says why), the bands line, and **Set ·
 * Rainy 12, plaza** pinned in the footer (Disabled with why). [layout] forces one sheet layout, for the screenshots.
 */
@Composable
internal fun WeddingSheetView(
    sheet: WeddingSheetUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    AdaptiveSheet(
        title = sheet.title,
        onDismiss = { onAction(WorldAction.CloseWedding) },
        modifier = Modifier.testTag(WEDDING_SHEET_TAG),
        layout = layout,
        footer = {
            sheet.blocked?.let { PixelText(it, Modifier.testTag(WEDDING_BLOCKED_TAG), color = colors.statusWarning) }
            PixelButton(
                sheet.button,
                { onAction(WorldAction.SetWedding) },
                Modifier.fillMaxWidth().testTag(WEDDING_SET_TAG),
                enabled = sheet.blocked == null,
            )
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            sheet.places.forEach { row ->
                Box(Modifier.weight(1f)) {
                    ChoiceRow(
                        selected = row.selected,
                        description = row.label,
                        onClick = { onAction(WorldAction.ChooseWeddingPlace(row.place)) },
                    ) {
                        PixelText(row.label, Modifier.testTag("$WEDDING_PLACE_TAG-${row.place.name}"))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PixelButton(
                "<",
                { onAction(WorldAction.PageWedding(-1)) },
                enabled = sheet.canPrevious,
                contentDescription = "Previous season",
            )
            PixelText(
                sheet.season,
                Modifier.weight(1f).padding(horizontal = scale.dp(Spacing.Space1)),
                style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
            )
            PixelButton(
                ">",
                { onAction(WorldAction.PageWedding(1)) },
                enabled = sheet.canNext,
                contentDescription = "Next season",
            )
        }
        Row(Modifier.fillMaxWidth()) {
            sheet.weekdays.forEach {
                PixelText(
                    it,
                    Modifier.weight(1f),
                    style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                    color = colors.textSecondary,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
            sheet.days.chunked(WEDDING_DAYS_PER_WEEK).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(scale.dp(1))) {
                    week.forEach { day ->
                        // A dimmed day draws as a past one (shaded, grey number); the set day keeps its heart.
                        val cell = CalendarDayUi(
                            day = day.day,
                            number = day.number,
                            marks = if (day.set) listOf(CalendarMark.Wedding) else emptyList(),
                            past = !day.allowed,
                            today = day.today,
                            selected = day.selected,
                        )
                        DayCell(cell, atlas, Modifier.weight(1f)) { onAction(WorldAction.SelectWeddingDay(day.day)) }
                    }
                }
            }
        }
        sheet.note?.let { PixelText(it, Modifier.testTag(WEDDING_NOTE_TAG), color = colors.statusWarning) }
        PixelText(
            sheet.bands,
            Modifier.testTag(WEDDING_BANDS_TAG),
            color = if (sheet.hasBands) colors.statusPositive else colors.textSecondary,
        )
    }
}

private const val WEDDING_DAYS_PER_WEEK = 7

/** The wedding sheet's nodes (UI tests). */
const val WEDDING_SHEET_TAG = "wedding-sheet"
const val WEDDING_BLOCKED_TAG = "wedding-blocked"
const val WEDDING_SET_TAG = "wedding-set"
const val WEDDING_PLACE_TAG = "wedding-place"
const val WEDDING_NOTE_TAG = "wedding-note"
const val WEDDING_BANDS_TAG = "wedding-bands"
