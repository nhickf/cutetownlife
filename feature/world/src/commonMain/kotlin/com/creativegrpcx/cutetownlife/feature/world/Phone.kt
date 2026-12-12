package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NewsKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMiddle
import com.creativegrpcx.cutetownlife.core.sim.yesterdayMiddle
import com.creativegrpcx.cutetownlife.core.ui.CAMERA_APP
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * The phone's apps (CTL-819, D-202): the tiles of its home, three to a row. [VillageDaily], [Calendar] (CTL-822),
 * [Map] (CTL-820), [MarketBoard] (CTL-825), [Bank] (CTL-827), [VillageGuide] (CTL-857), [Messages] (CTL-858),
 * [People] (CTL-864), [Notebook] (CTL-943, for a reporter) and [Collection] (CTL-946) open so far.
 */
enum class PhoneApp(val label: String, val opens: Boolean = false) {
    VillageDaily("Village Daily", opens = true),
    Calendar("Calendar", opens = true),
    MarketBoard("Market board", opens = true),
    Bank("Bank", opens = true),
    Map("Map", opens = true),
    Messages("Messages", opens = true),
    VillageGuide("Village Guide", opens = true),
    People("People", opens = true),

    /** CTL-943: the reporter's Notebook; muted ("Coming soon") until the player takes Nora's job. */
    Notebook("Notebook", opens = true),

    /** CTL-946: the collection book; the tenth tile (the grid grows a fourth row), NEW while something was found. */
    Collection("Collection", opens = true),

    /** CTL-953: the Camera; the eleventh tile. It closes the phone and opens photo mode (D-1203). */
    Camera(CAMERA_APP, opens = true),
}

/**
 * An app's tile: a [badge] ("NEW" on the paper while unread, and on the Village Guide while a reached day is unread;
 * the Calendar's count of today's entries), [muted] while
 * the app doesn't open yet.
 */
data class PhoneTile(
    val app: PhoneApp,
    val badge: String?,
    val muted: Boolean,
    /** The Camera tile's picture (CTL-954): the newest photo, small; null for the glyph. */
    val picture: PhotoBytes? = null,
)

/** A storm warning as the home and the paper print it: [title] "Storm warning · level 2", then what to do. */
data class StormWarningUi(val title: String, val detail: String)

/** The phone's home: the date and time, the apps, and the "Today" lines ([empty] when there are none). */
data class PhoneHome(
    val title: String,
    val tiles: List<PhoneTile>,
    val storms: List<StormWarningUi>,
    val news: String?,
    val empty: String?,
    /** Today's newest notice (CTL-858), one line. */
    val message: String? = null,
    /** "Today in the village" (CTL-880): a few short lines, see [villageToday]. */
    val village: List<String> = emptyList(),
)

/** Tomorrow's weather in the paper: the [icon] and one line on what it means for crops. */
data class WeatherTomorrow(val icon: WeatherIcon, val line: String)

/** How a price moved since yesterday: [Up] and [Down] take the status colours, [Flat] none. */
enum class PriceMove { Up, Down, Flat }

/** A crop's row under "Market today": today's middle [price] and the [change] since yesterday (null: unknown). */
data class MarketRowUi(
    val itemId: String,
    val name: String,
    val price: String,
    val change: String?,
    val move: PriceMove,
)

/** The Village Daily (D-202): the [header] edition line, tomorrow's [weather], the [storms], the market and the news. */
data class VillageDaily(
    val header: String,
    val weather: WeatherTomorrow?,
    val storms: List<StormWarningUi>,
    val market: List<MarketRowUi>,
    val news: List<String>,
    val newsEmpty: String?,
    /** CTL-943: the stories that run today, page one first (CTL-941's Story); empty on most mornings. */
    val stories: List<PaperStoryUi> = emptyList(),
    /** CTL-955: Saturday's reader photo, first in the paper; null on every other day or when none was picked. */
    val readerPhoto: ReaderPhotoUi? = null,
)

/** What the phone sheet shows: its home, or an app over it (`WorldAction.PhoneBackToHome` goes back). */
sealed interface PhoneSheet {
    data class Home(val home: PhoneHome) : PhoneSheet

    data class Paper(val paper: VillageDaily) : PhoneSheet

    /** The Map app (CTL-820). */
    data class MapApp(val map: PhoneMap) : PhoneSheet

    /** The Calendar app (CTL-822). */
    data class CalendarApp(val calendar: PhoneCalendar) : PhoneSheet

    /** The Market board app (CTL-825). */
    data class MarketApp(val market: PhoneMarket) : PhoneSheet

    /** The Bank app (CTL-827). */
    data class BankApp(val bank: PhoneBank) : PhoneSheet

    /** The Village Guide (CTL-857). */
    data class GuideApp(val guide: PhoneGuide) : PhoneSheet

    /** The Messages app (CTL-858). */
    data class MessagesApp(val messages: PhoneMessages) : PhoneSheet

    /** The People app (CTL-864). */
    data class PeopleApp(val people: PhonePeople) : PhoneSheet

    /** The reporter's Notebook (CTL-943). */
    data class NotebookApp(val notebook: PhoneNotebook) : PhoneSheet

    /** The Collection app (CTL-946). */
    data class CollectionApp(val book: PhoneBook) : PhoneSheet

    /** The Fund board, opened from the Bank app's Village Fund row (CTL-935). */
    data class FundBoardApp(val board: FundBoardUi) : PhoneSheet
}

internal const val PHONE_EMPTY_TODAY = "Nothing new today."
internal const val PHONE_EMPTY_NEWS = "No news today."
internal const val PHONE_COMING_SOON = "Coming soon"

private fun Storm.level(): Int = when (strength) {
    StormStrength.STORM -> 1
    StormStrength.TYPHOON -> 2
    StormStrength.SUPER_TYPHOON -> 3
}

internal fun GameState.stormLines(): List<StormWarningUi> = stormWarnings.map {
    StormWarningUi(
        title = "Storm warning · level ${it.level()}",
        detail = "Lands on ${it.landsOn.dayLabel}. Harvest before then.",
    )
}

/** "Rainy 9 · Year 1 · 6:10": the season and day, the year and the player's clock (no leading zero). */
internal fun GameState.phoneTitle(player: Player): String {
    val clock = player.clock
    return "${date.dayLabel} · Year ${date.year} · ${clock.hour}:${clock.minute.toString().padStart(2, '0')}"
}

/**
 * The phone's home for [player] ([unread]: today's paper hasn't been opened; [guideUnread]: a reached tutorial day
 * isn't opened in the Village Guide yet).
 */
internal fun GameState.phoneHome(
    player: Player,
    unread: Boolean,
    guideUnread: Boolean = false,
    bookUnread: Boolean = false,
    cameraPhoto: PhotoBytes? = null,
): PhoneHome {
    val storms = stormLines()
    val news = eventChip()
    val message = player.noticeToday(date)
    return PhoneHome(
        title = phoneTitle(player),
        tiles = PhoneApp.entries.map {
            val badge = when (it) {
                PhoneApp.VillageDaily -> "NEW".takeIf { unread }
                PhoneApp.Calendar -> calendarBadge(player)
                PhoneApp.VillageGuide -> "NEW".takeIf { guideUnread }
                PhoneApp.Collection -> "NEW".takeIf { bookUnread }
                PhoneApp.Messages -> messagesBadge(player)
                else -> null
            }
            PhoneTile(
                it,
                badge = badge,
                muted = !it.opens || (it == PhoneApp.Notebook && player.reporter == null),
                picture = cameraPhoto.takeIf { _ -> it == PhoneApp.Camera },
            )
        },
        storms = storms,
        news = news,
        empty = PHONE_EMPTY_TODAY.takeIf { storms.isEmpty() && news == null && message == null },
        message = message,
        village = villageToday(player),
    )
}

/** The Village Daily: the morning edition printed from today's state and last night's summary. */
internal fun GameState.villageDaily(): VillageDaily {
    val tomorrow = date.next()
    val weather = forecast.firstOrNull { it.date == tomorrow }?.let {
        when (it.weather) {
            Weather.RAIN -> WeatherTomorrow(WeatherIcon.Rain, "Rain all day · crops get watered for free")
            Weather.CLEAR -> WeatherTomorrow(WeatherIcon.Clear, "Clear")
        }
    }
    val news = newsLines() + projectNews() + painNews() + upkeepNews()
    return VillageDaily(
        header = "${date.dayLabel} · Year ${date.year} · morning edition",
        weather = weather,
        storms = stormLines(),
        market = marketRows(),
        news = news,
        newsEmpty = PHONE_EMPTY_NEWS.takeIf { news.isEmpty() },
        stories = paperStories(),
    )
}

/** One row per crop the wholesale market trades: today's middle and the move since last night's. */
internal fun GameState.marketRows(): List<MarketRowUi> {
    val traded = Wholesale.goods(tunables)
    return Catalog.all.filter { it.id in traded && it.category == ItemCategory.CROP }.map { item ->
        val price = wholesaleMiddle(item.id)
        val diff = yesterdayMiddle(item.id)?.let { price - it }
        MarketRowUi(
            itemId = item.id,
            name = itemName(item.id),
            price = pesos(price),
            change = changeLine(diff),
            move = moveOf(diff),
        )
    }
}

/** A price change as the phone writes it: "+₱3", "−₱2", "±₱0", or null when there is no yesterday. */
internal fun changeLine(diff: Long?): String? = diff?.let {
    when {
        it > 0 -> "+${pesos(it)}"
        it < 0 -> "−${pesos(-it)}"
        else -> "±₱0"
    }
}

/** How a price moved: no yesterday and no change are [PriceMove.Flat]. */
internal fun moveOf(diff: Long?): PriceMove = when {
    diff == null || diff == 0L -> PriceMove.Flat
    diff > 0 -> PriceMove.Up
    else -> PriceMove.Down
}

/** The night's event news, then the festival day: today's, or the next one this season. */
internal fun GameState.newsLines(): List<String> {
    val lines = lastNight?.news.orEmpty()
        // The calendar's festival is told below, once, from the calendar itself.
        .filter { it.event.kind != EconomyEventKind.FESTIVAL_BOOM }
        .map { news ->
            val event = news.event
            when (news.what) {
                NewsKind.ANNOUNCED -> "${event.title()} from ${GameDate(event.startDay).dayLabel}: ${event.change()}"
                NewsKind.STARTS -> "${event.title()} starts today: ${event.change()}"
                NewsKind.ENDS -> "${event.title()} is over."
            }
        }
    return lines + listOfNotNull(festivalLine())
}

private fun GameState.festivalLine(): String? {
    // No calendar events in a world with economy events off (Tunables.calendarEvents): no festival either.
    if (tunables.economyEvents == EventFrequency.OFF) return null
    Calendar.festivalOn(date)?.let { today ->
        return "${today.name} today: ${EconomyEvent(EconomyEventKind.FESTIVAL_BOOM, date.day, 1, 0).change()}"
    }
    val next = Calendar.festivalsIn(date.season).firstOrNull { it.day > date.dayOfSeason } ?: return null
    return "${next.name} on ${GameDate(date.day + next.day - date.dayOfSeason).dayLabel}"
}
