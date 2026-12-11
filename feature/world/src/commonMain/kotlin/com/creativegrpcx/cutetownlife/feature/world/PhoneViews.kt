package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.decodePng

internal const val PHONE_SHEET_TAG = "phone:sheet"

/** Test tag of the home's "Today" line for the newest notice of the day (CTL-858). */
internal const val PHONE_TODAY_MESSAGE_TAG = "phone:today:message"

/** Test tag of an app's tile on the phone's home. */
internal fun phoneTileTag(app: PhoneApp) = "phone:tile:${app.name}"

/**
 * The phone (CTL-819, D-202): its home (the date and time, six app tiles, "Today") or the Village Daily, in an
 * [AdaptiveSheet] (a bottom sheet in portrait, the right side panel in landscape and on desktop; [layout] forces one,
 * for the headless screenshots).
 */
@Composable
internal fun PhoneSheetView(
    sheet: PhoneSheet,
    atlas: Atlas = Atlas.Placeholder,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    when (sheet) {
        is PhoneSheet.Home -> AdaptiveSheet(
            title = "Phone",
            onDismiss = { onAction(WorldAction.CloseSheet) },
            modifier = Modifier.testTag(PHONE_SHEET_TAG),
            layout = layout,
        ) {
            PhoneHomeView(sheet.home, onAction)
        }

        is PhoneSheet.Paper -> AdaptiveSheet(
            title = "Village Daily",
            onDismiss = { onAction(WorldAction.CloseSheet) },
            modifier = Modifier.testTag(PHONE_SHEET_TAG),
            layout = layout,
            tabs = { PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back") },
        ) {
            VillageDailyView(sheet.paper, atlas)
        }

        is PhoneSheet.MapApp -> AdaptiveSheet(
            title = "Map",
            onDismiss = { onAction(WorldAction.CloseSheet) },
            modifier = Modifier.testTag(PHONE_SHEET_TAG),
            layout = layout,
            tabs = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back")
                    PixelTabs(
                        MapTab.entries.map { it.label },
                        sheet.map.tab.ordinal,
                        { onAction(WorldAction.SelectMapTab(MapTab.entries[it])) },
                    )
                }
            },
        ) {
            val region = sheet.map.region
            if (sheet.map.tab == MapTab.Region && region != null) {
                RegionMapView(region, onAction)
            } else {
                PhoneMapView(sheet.map, onAction, atlas)
            }
        }

        is PhoneSheet.CalendarApp -> AdaptiveSheet(
            title = "Calendar",
            onDismiss = { onAction(WorldAction.CloseSheet) },
            modifier = Modifier.testTag(PHONE_SHEET_TAG),
            layout = layout,
            sideWidth = CALENDAR_SIDE_WIDTH,
            tabs = { PixelButton("Back", { onAction(WorldAction.PhoneBackToHome) }, contentDescription = "Back") },
        ) {
            PhoneCalendarView(sheet.calendar, atlas, onAction)
        }

        is PhoneSheet.MarketApp -> PhoneMarketSheetView(sheet.market, layout, atlas, onAction)

        is PhoneSheet.BankApp -> PhoneBankSheetView(sheet.bank, layout, onAction)

        is PhoneSheet.GuideApp -> PhoneGuideSheetView(sheet.guide, atlas, layout, onAction)

        is PhoneSheet.MessagesApp -> PhoneMessagesSheetView(sheet.messages, layout, onAction)

        is PhoneSheet.PeopleApp -> PhonePeopleSheetView(sheet.people, atlas, layout, onAction)

        is PhoneSheet.NotebookApp -> PhoneNotebookSheetView(sheet.notebook, layout, onAction)

        is PhoneSheet.CollectionApp -> PhoneCollectionSheetView(sheet.book, atlas, layout, onAction)

        is PhoneSheet.FundBoardApp -> FundBoardSheetView(sheet.board, phone = true, layout, onAction)
    }
}

@Composable
private fun PhoneHomeView(home: PhoneHome, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelText(home.title, color = colors.textSecondary)
    home.tiles.chunked(TILES_PER_ROW).forEach { row ->
        // Every tile in a row as tall as the tallest (a two-line label), so the grid stays even.
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            row.forEach { tile ->
                AppTile(tile, Modifier.weight(1f).fillMaxHeight()) { onAction(WorldAction.OpenPhoneApp(tile.app)) }
            }
            // A short last row keeps three columns: empty cells, not wider tiles (CTL-822; ten tiles, CTL-946).
            repeat(TILES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (home.village.isNotEmpty()) {
        PixelText("Today in the village", color = colors.textSecondary)
        PixelPanel(Modifier.fillMaxWidth().testTag(PHONE_VILLAGE_TODAY_TAG), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                home.village.forEach { PixelText(it) }
            }
        }
    }
    PixelText("Today", color = colors.textSecondary)
    home.storms.forEach { StormCard(it) }
    home.news?.let { PixelText(it) }
    home.message?.let { PixelText(it, Modifier.testTag(PHONE_TODAY_MESSAGE_TAG), maxLines = 1) }
    home.empty?.let { PixelText(it, color = colors.textSecondary) }
}

@Composable
private fun AppTile(tile: PhoneTile, modifier: Modifier, onClick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val tone = if (tile.muted) colors.textDisabled else colors.textPrimary
    val description = tile.app.label + when {
        tile.badge == null -> ""
        tile.app == PhoneApp.Calendar -> ", ${tile.badge} today"
        tile.app == PhoneApp.Messages -> ", ${tile.badge} unread"
        else -> ", new"
    }
    Box(
        modifier
            .testTag(phoneTileTag(tile.app))
            .clickable(onClickLabel = tile.app.label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        PixelPanel(Modifier.fillMaxSize(), style = PanelStyle.Inset) {
            Column(
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                val picture = remember(tile.picture) { tile.picture?.png?.let { decodePng(it) } }
                if (picture != null) {
                    Image(
                        bitmap = picture,
                        contentDescription = "Your newest photo",
                        modifier = Modifier.size(scale.dp(CAMERA_PICTURE)).testTag(PHONE_CAMERA_PICTURE_TAG),
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.None,
                    )
                } else {
                    Glyph(tile.app.icon(), tone)
                }
                PixelText(
                    tile.app.label,
                    style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                    color = tone,
                    maxLines = 2,
                )
            }
        }
        tile.badge?.let {
            PixelPanel(Modifier.align(Alignment.TopEnd).padding(scale.dp(1)), padding = 1) {
                PixelText(it, color = colors.statusWarning)
            }
        }
    }
}

@Composable
private fun StormCard(storm: StormWarningUi) {
    val scale = CuteTown.scale
    PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(storm.title, color = CuteTown.colors.statusWarning)
            PixelText(storm.detail, color = CuteTown.colors.textSecondary)
        }
    }
}

@Composable
private fun VillageDailyView(paper: VillageDaily, atlas: Atlas = Atlas.Placeholder) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelText(paper.header, color = colors.textSecondary)
    // CTL-955: Saturday's reader photo first.
    paper.readerPhoto?.let { ReaderPhotoView(it, atlas) }
    // CTL-943: the day's stories open the paper: page one, then the inside story.
    paper.stories.forEachIndexed { index, story -> PaperStoryView(story, index) }
    paper.weather?.let { weather ->
        Section("Weather tomorrow")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(scale.dp(2))) {
            WeatherGlyph(weather.icon)
            PixelText(weather.line, Modifier.weight(1f))
        }
    }
    paper.storms.forEach { StormCard(it) }
    Section("Market today")
    paper.market.forEach { row ->
        Row(
            Modifier.fillMaxWidth().testTag("phone:market:${row.itemId}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelText(row.name, Modifier.weight(1f))
            PixelText(row.price)
            PixelText(
                row.change.orEmpty(),
                Modifier.padding(start = scale.dp(Spacing.Space1)),
                color = row.move.color(),
            )
        }
    }
    Section("News")
    paper.news.forEach { PixelText(it) }
    paper.newsEmpty?.let { PixelText(it, color = colors.textSecondary) }
}

/** A story in the paper (CTL-943): the section, the headline (the Title font, in capitals when bold), byline, body. */
@Composable
private fun PaperStoryView(story: PaperStoryUi, index: Int) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(Modifier.fillMaxWidth().testTag("$PAPER_STORY_TAG-$index"), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(story.section, color = colors.textSecondary)
            PixelText(
                story.headline,
                Modifier.testTag("$PAPER_HEADLINE_TAG-$index"),
                style = CuteTown.type.title,
                color = if (story.bold) colors.statusDanger else colors.textPrimary,
            )
            PixelText(story.byline, color = colors.textSecondary)
            story.body.forEach { PixelText(it) }
        }
    }
}

@Composable
private fun Section(title: String) {
    PixelText(title, Modifier.padding(top = CuteTown.scale.dp(Spacing.Space1)))
}

@Composable
private fun PriceMove.color(): Color = when (this) {
    PriceMove.Up -> CuteTown.colors.statusPositive
    PriceMove.Down -> CuteTown.colors.statusDanger
    PriceMove.Flat -> CuteTown.colors.textSecondary
}

private const val TILES_PER_ROW = 3

/** The Camera tile's photo, art px: as tall as the glyphs. */
private const val CAMERA_PICTURE = 12

/** The Camera tile's picture (tests). */
internal const val PHONE_CAMERA_PICTURE_TAG = "phone:camera:picture"

private fun PhoneApp.icon(): List<String> = when (this) {
    PhoneApp.VillageDaily -> NEWSPAPER
    PhoneApp.Calendar -> CALENDAR
    PhoneApp.MarketBoard -> BOARD
    PhoneApp.Bank -> COIN
    PhoneApp.Map -> MAP
    PhoneApp.Messages -> ENVELOPE
    PhoneApp.VillageGuide -> BOOK
    PhoneApp.People -> HEART
    PhoneApp.Notebook -> NOTEBOOK
    PhoneApp.Collection -> COLLECTION
    PhoneApp.Camera -> CAMERA
}

// A camera: the body with its bump on top and the lens (CTL-953; the 16 x 16 `Icon/Camera` stays for the atlas).
private val CAMERA = listOf(
    "...####.....",
    "############",
    "#..........#",
    "#...####...#",
    "#..#....#..#",
    "#..#....#..#",
    "#...####...#",
    "#..........#",
    "############",
)

// A book with a star on its cover (CTL-946; the 16 x 16 `Icon/Collection` stays for the atlas).
private val COLLECTION = listOf(
    ".##########.",
    "#.#........#",
    "#.#...##...#",
    "#.#..####..#",
    "#.#...##...#",
    "#.#..#..#..#",
    "#.#........#",
    "#.#........#",
    ".##########.",
)

// The app icons, one colour for now (12 px wide; the 16 x 16 art comes with the atlas).
private val NEWSPAPER = listOf(
    "############",
    "#..........#",
    "#.####.###.#",
    "#.####.....#",
    "#.####.###.#",
    "#.####.....#",
    "#..........#",
    "#.########.#",
    "#..........#",
    "#.########.#",
    "#..........#",
    "############",
)

private val CALENDAR = listOf(
    "..#....#....",
    "############",
    "#..........#",
    "############",
    "#..........#",
    "#.#.#.#.#..#",
    "#..........#",
    "#.#.#.#.##.#",
    "#.......##.#",
    "############",
)

private val BOARD = listOf(
    "############",
    "#..........#",
    "#.##..###..#",
    "#..........#",
    "#.###..##..#",
    "#..........#",
    "#.##.###...#",
    "#..........#",
    "############",
    "....#..#....",
    "....#..#....",
    "....#..#....",
)

private val COIN = listOf(
    "...######...",
    ".##......##.",
    ".#..####..#.",
    "#...#..#...#",
    "#...####...#",
    "#...#......#",
    "#...#......#",
    ".#........#.",
    ".##......##.",
    "...######...",
)

private val MAP = listOf(
    "############",
    "#..#....#..#",
    "#.##.##.#..#",
    "#..#..#.##.#",
    "#..#..#..#.#",
    "#.##.##..#.#",
    "#..#....##.#",
    "############",
)

private val ENVELOPE = listOf(
    "############",
    "##........##",
    "#.#......#.#",
    "#..#....#..#",
    "#...####...#",
    "#..........#",
    "#..........#",
    "############",
)

private val BOOK = listOf(
    ".##########.",
    "#..#.....#.#",
    "#..#.###.#.#",
    "#..#.....#.#",
    "#..#.###.#.#",
    "#..#.....#.#",
    "#..########.",
    ".##########.",
)

private val NOTEBOOK = listOf(
    ".##########.",
    "#.#........#",
    "#.#.######.#",
    "#.#........#",
    "#.#.####...#",
    "#.#........#",
    "#.#.#####..#",
    "#.#........#",
    ".##########.",
)

private val HEART = listOf(
    "..###..###..",
    ".#...##...#.",
    "#..........#",
    "#..........#",
    "#..........#",
    ".#........#.",
    "..#......#..",
    "...#....#...",
    "....#..#....",
    ".....##.....",
)

/** The paper's story panels and headlines (UI tests, screenshots). */
const val PAPER_STORY_TAG = "phone:paper:story"
const val PAPER_HEADLINE_TAG = "phone:paper:headline"

/** The "Today in the village" card (UI tests). */
const val PHONE_VILLAGE_TODAY_TAG = "phone-village-today"
