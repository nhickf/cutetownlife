package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite

/** Test tag of a day cell on the Calendar (its absolute day). */
internal fun calendarDayTag(day: Int) = "phone:calendar:day:$day"

internal const val CALENDAR_DETAIL_TAG = "phone:calendar:detail"

/** The side panel's width for the Calendar (art px): the grid and the day detail side by side (D-301 landscape). */
internal const val CALENDAR_SIDE_WIDTH = 340

/** From this width (art px) the grid and the detail sit side by side. */
private const val TWO_COLUMNS_FROM = 300

// CTL-977c: the pack's marks are 16 x 16 (the birthday heart 7 x 7): the cell holds the number and a 16 px mark row.
private const val CELL_HEIGHT = 28

/** The day detail's mark column: as wide as the widest pack mark, so the entries' words line up. */
private const val DETAIL_MARK_SLOT = 16

/**
 * The Calendar app (CTL-822, D-301): `<` the season `>`, the Mo–Su header, 4 rows of 7 day cells (number and up to
 * two markers; past days shaded, today outlined in `selected/border`, the selected day in `selected/fill`), the
 * legend, then the selected day's detail and the next payday. Wide (the landscape and desktop side panel): grid
 * left, detail right.
 */
@Composable
internal fun PhoneCalendarView(calendar: PhoneCalendar, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= scale.dp(TWO_COLUMNS_FROM)
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    SeasonGrid(calendar, atlas, onAction)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    DayDetail(calendar, atlas)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                SeasonGrid(calendar, atlas, onAction)
                DayDetail(calendar, atlas)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonGrid(calendar: PhoneCalendar, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelButton(
            "<",
            { onAction(WorldAction.PageCalendar(-1)) },
            enabled = calendar.canPrevious,
            contentDescription = "Previous season",
        )
        PixelText(
            calendar.title,
            Modifier.weight(1f).padding(horizontal = scale.dp(Spacing.Space1)),
            style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
        )
        PixelButton(
            ">",
            { onAction(WorldAction.PageCalendar(1)) },
            enabled = calendar.canNext,
            contentDescription = "Next season",
        )
    }
    Row(Modifier.fillMaxWidth()) {
        calendar.weekdays.forEach {
            PixelText(
                it,
                Modifier.weight(1f),
                style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                color = colors.textSecondary,
            )
        }
    }
    calendar.days.chunked(DAYS_PER_WEEK).forEach { week ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(scale.dp(1))) {
            week.forEach { day ->
                DayCell(day, atlas, Modifier.weight(1f)) { onAction(WorldAction.SelectCalendarDay(day.day)) }
            }
        }
    }
    // CTL-904: the legend wraps (a fifth mark, the wedding, doesn't fit a phone's row).
    FlowRow(
        Modifier.fillMaxWidth().padding(top = scale.dp(1)),
        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
    ) {
        calendar.legend.forEach { mark ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                Marker(mark, atlas)
                PixelText(mark.label, color = colors.textSecondary)
            }
        }
    }
}

@Composable
internal fun DayCell(day: CalendarDayUi, atlas: Atlas, modifier: Modifier, onClick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val fill = when {
        day.selected -> colors.selectedFill
        day.past -> colors.insetFillShade
        else -> colors.insetFill
    }
    val border = if (day.today) {
        Modifier.border(
            scale.dp(2),
            colors.selectedBorder,
        )
    } else {
        Modifier.border(scale.dp(1), colors.insetBorder)
    }
    val description = buildString {
        append("Day ${day.number}")
        if (day.today) append(", today")
        day.marks.forEach { append(", ${it.label}") }
    }
    Box(
        modifier
            .height(scale.dp(CELL_HEIGHT))
            .background(fill)
            .then(border)
            .testTag(calendarDayTag(day.day))
            .clickable(onClickLabel = "Day ${day.number}", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(scale.dp(2)),
    ) {
        PixelText(
            day.number.toString(),
            Modifier.align(Alignment.TopStart),
            color = if (day.past) colors.textDisabled else colors.textPrimary,
            maxLines = 1,
        )
        // CTL-977c: the marks at their own size, centred at the cell's foot; two that can't sit side by side overlap.
        MarkRow(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            day.marks.forEach { Marker(it, atlas) }
        }
    }
}

@Composable
private fun DayDetail(calendar: PhoneCalendar, atlas: Atlas) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    calendar.detail?.let { detail ->
        PixelPanel(Modifier.fillMaxWidth().testTag(CALENDAR_DETAIL_TAG), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelText(detail.header, color = colors.textSecondary)
                detail.entries.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    ) {
                        val mark = entry.kind.mark
                        Box(Modifier.width(scale.dp(DETAIL_MARK_SLOT)), contentAlignment = Alignment.TopCenter) {
                            if (mark != null) Marker(mark, atlas)
                        }
                        Column(Modifier.weight(1f)) {
                            PixelText(entry.title, color = entry.kind.color())
                            entry.detail?.let {
                                PixelText(it, color = colors.textSecondary)
                            }
                        }
                    }
                }
                detail.empty?.let { PixelText(it, color = colors.textSecondary) }
            }
        }
    }
    PixelText(calendar.nextPayday, color = colors.textSecondary)
}

@Composable
private fun CalendarEntryKind.color(): Color = when (this) {
    CalendarEntryKind.Storm -> CuteTown.colors.statusWarning
    CalendarEntryKind.LandTax, CalendarEntryKind.Loan -> CuteTown.colors.statusDanger
    else -> CuteTown.colors.textPrimary
}

/**
 * A day marker: the atlas's `Mark/` sprite at its own size (CTL-977c: the pack's marks, 16 x 16; the birthday heart
 * 7 x 7; never scaled), or a 7 x 7 glyph in its colour while the atlas lacks it.
 */
@Composable
private fun Marker(mark: CalendarMark, atlas: Atlas) {
    val scale = CuteTown.scale
    val sprite = atlas.sprites[mark.sprite]
    if (sprite != null) {
        Sprite(atlas, mark.sprite, Modifier.size(scale.dp(sprite.frameWidth), scale.dp(sprite.h)))
    } else {
        val (rows, color) = when (mark) {
            CalendarMark.Festival, CalendarMark.Election, CalendarMark.Fair -> FLAG to Primitives.Gold500
            CalendarMark.Payday -> COIN_MARK to CuteTown.colors.statusPositive
            CalendarMark.Storm -> BOLT to CuteTown.colors.statusInfo
            CalendarMark.Birthday -> CAKE to CuteTown.colors.statusDanger
            CalendarMark.Wedding, CalendarMark.Arrival -> HEART to CuteTown.colors.statusDanger
        }
        Glyph(rows, color)
    }
}

private const val DAYS_PER_WEEK = 7

/**
 * A day cell's marks side by side and centred, 1 px apart (CTL-977c); when the cell is narrower than that they overlap
 * evenly, the first leftmost, so every mark keeps its own size and shows at least in part.
 */
@Composable
private fun MarkRow(modifier: Modifier, content: @Composable () -> Unit) {
    val gap = CuteTown.scale.dp(1)
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val width = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val natural = placeables.sumOf { it.width } + gapPx * (placeables.size - 1).coerceAtLeast(0)
        layout(width, height) {
            if (placeables.isEmpty()) return@layout
            if (natural <= width || placeables.size == 1) {
                var x = (width - natural) / 2
                placeables.forEach {
                    it.place(x, height - it.height)
                    x += it.width + gapPx
                }
            } else {
                val step = (width - placeables.last().width).coerceAtLeast(0) / (placeables.size - 1)
                placeables.forEachIndexed { i, it -> it.place(i * step, height - it.height) }
            }
        }
    }
}

private val HEART = listOf(
    ".##.##.",
    "#######",
    "#######",
    "#######",
    ".#####.",
    "..###..",
    "...#...",
)

private val FLAG = listOf(
    "#......",
    "#####..",
    "######.",
    "#####..",
    "#......",
    "#......",
    "#......",
)

private val COIN_MARK = listOf(
    "..###..",
    ".#...#.",
    "#..#..#",
    "#.###.#",
    "#..#..#",
    ".#...#.",
    "..###..",
)

private val CAKE = listOf(
    "...#...",
    "...#...",
    ".#####.",
    ".#...#.",
    "#######",
    "#.....#",
    "#######",
)

private val BOLT = listOf(
    "...###.",
    "..###..",
    ".###...",
    "######.",
    "...##..",
    "..##...",
    ".#.....",
)
