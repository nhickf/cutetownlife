package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.weddingDayRefusal
import com.creativegrpcx.cutetownlife.core.sim.weddingEnds
import com.creativegrpcx.cutetownlife.core.sim.weddingGuests
import com.creativegrpcx.cutetownlife.core.sim.weddingStarts
import com.creativegrpcx.cutetownlife.core.sim.weddingToday
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.short
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.weddingScene

/*
 * The wedding on screen (CTL-904, D-1303): the wedding sheet that sets the day, the Wedding verb on the day, the scene
 * with its guests. Pure functions of the state; the view model keeps the sheet's choices ([WeddingVisit]).
 */

/** The partner's second button in the talk box while engaged (opens the wedding sheet). */
internal const val WEDDING_BUTTON = "Wedding"

/** The bands line: "Bands: in bag", or where to get them. */
internal const val BANDS_IN_BAG = "Bands: in bag"
internal const val BANDS_MISSING = "Make or order the bands at Ramon's forge"

/** The footer button's reasons. */
internal const val WEDDING_PICK_A_DAY = "Pick a day"
internal const val WEDDING_NEEDS_BANDS = "Needs the wedding bands"
internal const val WEDDING_ALREADY_SET = "Already set"

/** The toast after the wedding is held. */
internal const val MARRIED_TOAST = "Married! You both wear the wedding bands now."

/** The map the Village Hall wedding is held in. */
internal const val HALL_MAP = "village-hall"

/** The place as a short word in a date line: "plaza", "Village Hall". */
internal val WeddingPlace.short: String
    get() = when (this) {
        WeddingPlace.PLAZA -> "plaza"
        WeddingPlace.VILLAGE_HALL -> "Village Hall"
    }

/** The toast after the day is set: "Wedding set: Rainy 12, plaza". */
internal fun weddingSetToast(day: GameDate, place: WeddingPlace): String =
    "Wedding set: ${day.dayLabel}, ${place.short}"

/** The wedding's line on the Calendar and the phone: "Your wedding with Ivy · 10:00, plaza". */
internal fun GameState.weddingLine(villagerId: String, place: WeddingPlace, today: Boolean = false): String {
    val name = Roster.byId(villagerId)?.name ?: "them"
    val day = if (today) " today" else ""
    return "Your wedding with $name$day · ${tunables.relationships.weddingStarts}, ${place.short}"
}

/** One place chip on the wedding sheet: "The plaza", "The Village Hall". */
data class WeddingPlaceRow(val place: WeddingPlace, val label: String, val selected: Boolean)

/**
 * A cell of the sheet's month grid: the absolute [day], its [number] in the season, whether it is [allowed] (else dimmed
 * with [why] for a tap), [today], the [selected] day and the day the wedding is already [set] for.
 */
data class WeddingDayUi(
    val day: Int,
    val number: Int,
    val allowed: Boolean,
    val why: String?,
    val today: Boolean,
    val selected: Boolean,
    val set: Boolean,
)

/**
 * The wedding sheet (CTL-904, D-1303): "Your wedding with Ivy", the [places] chips, the month grid ([season] on
 * [page], `<` and `>` as the Calendar's), the [note] a tapped dimmed day shows (its why), the [bands] line, and the
 * footer [button] ("Set · Rainy 12, plaza"), Disabled with [blocked].
 */
data class WeddingSheetUi(
    val villagerId: String,
    val name: String,
    val title: String,
    val places: List<WeddingPlaceRow>,
    val place: WeddingPlace,
    val season: String,
    val page: Int,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val weekdays: List<String>,
    val days: List<WeddingDayUi>,
    val selected: Int?,
    val note: String?,
    val bands: String,
    val hasBands: Boolean,
    val button: String,
    val blocked: String?,
)

/** The sheet's choices (the view model's): the [place], the grid's [page], the [selected] day and the [tapped] dimmed one. */
internal data class WeddingVisit(
    val place: WeddingPlace = WeddingPlace.PLAZA,
    val page: Int = 0,
    val selected: Int? = null,
    val tapped: Int? = null,
)

/** Why [day] can't hold [player]'s wedding with [villagerId] (the lead, a festival, a birthday, another wedding), or null. */
internal fun GameState.weddingDayWhy(player: Player, villagerId: String, day: Int): String? {
    val earliest = date.day + tunables.relationships.weddingLeadDays
    if (day < earliest) return "Too soon: from ${GameDate(earliest).dayLabel}"
    return when (val refusal = weddingDayRefusal(player.id, villagerId, GameDate(day))) {
        null -> null
        is Rejection.FestivalDay -> "Festival: ${refusal.festival}"
        is Rejection.BirthdayDay -> "${Roster.byId(villagerId)?.name ?: "Their"}'s birthday"
        is Rejection.DayTaken -> "Another wedding that day"
        else -> "Not that day"
    }
}

/** The first day (absolute) the wedding can be on: [weddingLeadDays][com.creativegrpcx.cutetownlife.core.sim.RelationshipTunables.weddingLeadDays] out or later, skipping the refused days. */
internal fun GameState.earliestWeddingDay(player: Player, villagerId: String): Int {
    var day = date.day + tunables.relationships.weddingLeadDays
    val last = day + WEDDING_SEARCH_DAYS
    while (day < last && weddingDayWhy(player, villagerId, day) != null) day++
    return day
}

private const val WEDDING_SEARCH_DAYS = 4 * GameDate.DAYS_PER_SEASON

/** The season page (0..[CALENDAR_LAST_PAGE]) that holds the absolute [day]. */
internal fun GameState.weddingPageOf(day: Int): Int =
    ((day - calendarPageStart(date, 0)) / GameDate.DAYS_PER_SEASON).coerceIn(0, CALENDAR_LAST_PAGE)

/** The sheet's choices when it opens: the set day and place (moving it), else the earliest allowed day at the plaza. */
internal fun GameState.openWeddingVisit(player: Player): WeddingVisit? {
    val engaged = player.engaged ?: return null
    val set = engaged.day
    val day = set?.day ?: earliestWeddingDay(player, engaged.villagerId)
    return WeddingVisit(engaged.place ?: WeddingPlace.PLAZA, weddingPageOf(day), day)
}

/** The wedding sheet for [player]'s engagement with [visit]'s choices; null when they aren't engaged. */
internal fun GameState.weddingSheet(player: Player, visit: WeddingVisit): WeddingSheetUi? {
    val engaged = player.engaged ?: return null
    val villager = Roster.byId(engaged.villagerId) ?: return null
    val page = visit.page.coerceIn(0, CALENDAR_LAST_PAGE)
    val start = calendarPageStart(date, page)
    val days = (start until start + GameDate.DAYS_PER_SEASON).map { day ->
        val why = weddingDayWhy(player, villager.id, day)
        WeddingDayUi(
            day = day,
            number = day - start + 1,
            allowed = why == null,
            why = why,
            today = day == date.day,
            selected = day == visit.selected,
            set = day == engaged.day?.day,
        )
    }
    val selected = visit.selected
    val hasBands = player.inventory.count(ItemIds.WEDDING_BANDS) >= 1
    val why = selected?.let { weddingDayWhy(player, villager.id, it) }
    val blocked = when {
        selected == null -> WEDDING_PICK_A_DAY
        why != null -> why
        !hasBands -> WEDDING_NEEDS_BANDS
        engaged.day?.day == selected && (engaged.place ?: WeddingPlace.PLAZA) == visit.place -> WEDDING_ALREADY_SET
        else -> null
    }
    val first = GameDate(start)
    return WeddingSheetUi(
        villagerId = villager.id,
        name = villager.name,
        title = "Your wedding with ${villager.name}",
        places = WeddingPlace.entries.map { WeddingPlaceRow(it, it.title(), it == visit.place) },
        place = visit.place,
        season = "${first.season.label} · Year ${first.year}",
        page = page,
        canPrevious = page > 0,
        canNext = page < CALENDAR_LAST_PAGE,
        weekdays = Weekday.entries.map { it.short.take(2) },
        days = days,
        selected = selected,
        note = visit.tapped?.let { weddingDayWhy(player, villager.id, it) },
        bands = if (hasBands) BANDS_IN_BAG else BANDS_MISSING,
        hasBands = hasBands,
        button = if (selected == null) "Set the day" else "Set · ${GameDate(selected).dayLabel}, ${visit.place.short}",
        blocked = blocked,
    )
}

/** The engine's wedding refusals as the screen says them; null for any other. */
internal fun Rejection.weddingMessage(): String? = when (this) {
    Rejection.NotEngaged -> "You aren't engaged."
    is Rejection.TooSoon -> "Too soon: the wedding can be from ${earliest.dayLabel}."
    is Rejection.FestivalDay -> "That's the $festival: pick another day."
    is Rejection.BirthdayDay -> "That's ${Roster.byId(villagerId)?.name ?: "their"} birthday: pick another day."
    is Rejection.DayTaken -> "Another wedding is that day."
    Rejection.NeedBands -> "You need the wedding bands. Ramon's forge makes them."
    is Rejection.NotWeddingDay -> "Your wedding isn't today."
    is Rejection.NotHere -> "Your wedding is somewhere else."
    is Rejection.TooEarlyForWedding -> "The wedding starts at $starts."
    is Rejection.TooLateForWedding -> "The wedding was before $ends."
    else -> null
}

/**
 * The Wedding verb (CTL-904): on [player]'s wedding day at its place (the plaza: the player's [tile] in the village
 * map's `Plaza` place; the Village Hall: anywhere in its room), **Wedding** from the start hour and Disabled "From 10:00"
 * before it; null after the end hour, at the other place, or on any other day. The caller puts it before every other
 * target: it wins over what is in reach (a stall, a villager) for its two hours.
 */
internal fun GameState.weddingVerb(player: Player, map: TiledMap, tile: Tile): InReach? {
    val wedding = weddingToday(player.id) ?: return null
    if (!atWeddingPlace(map, tile, wedding.place)) return null
    val t = tunables.relationships
    return when {
        player.clock >= t.weddingEnds -> null

        player.clock < t.weddingStarts ->
            InReach(Verb.Wedding, blocked = Blocked("From 10:00", "The wedding starts at ${t.weddingStarts}."))

        else -> InReach(Verb.Wedding)
    }
}

/** True when [tile] on [map] is at [place]. */
internal fun atWeddingPlace(map: TiledMap, tile: Tile, place: WeddingPlace): Boolean = when (place) {
    WeddingPlace.VILLAGE_HALL -> map.id == HALL_MAP

    WeddingPlace.PLAZA -> map.id == WorldViewModel.VILLAGE && map.places[PLAZA]?.let { plaza ->
        map.rectOf(tile).let { r -> PixelPoint(r.x + r.w / 2, r.y + r.h / 2) in plaza }
    } == true
}

/** One wedding guest: the villager's [look] standing on [tile] of the wedding's map. */
data class WeddingGuestUi(val look: String, val tile: Tile)

/**
 * The tiles [count] guests stand on at [place] on [map] (CTL-904): the open ground (Ambient's rule: walkable, no door,
 * nothing to use, under no standing sprite) nearest the place's centre (the plaza's `pilar` spawn; the hall room's
 * middle), nearest first, never [avoid] (the player's tile). Fewer when the place has less open ground.
 */
internal fun weddingGuestTiles(
    map: TiledMap,
    grid: CollisionGrid,
    place: WeddingPlace,
    count: Int,
    avoid: Tile? = null,
): List<Tile> {
    val centre = when (place) {
        WeddingPlace.PLAZA -> map.spawns[PILAR_SPAWN]?.let(map::tileAt)
        WeddingPlace.VILLAGE_HALL -> null
    } ?: Tile(map.width / 2, map.height / 2)
    return openTiles(map, grid).filter { it != avoid }
        .sortedWith(compareBy({ square(it.x - centre.x) + square(it.y - centre.y) }, { it.y }, { it.x }))
        .take(count)
}

private fun square(n: Int) = n * n

private const val PILAR_SPAWN = "pilar"

/**
 * The villagers who come to [spouse]'s wedding in order: every present villager but the spouse and Grandma Pilar (the
 * officiant, in front), repeated as needed to make [count].
 */
internal fun weddingGuestLooks(spouse: String, count: Int): List<String> {
    val pool = Roster.ALL.filter { it.present && it.id != spouse && it.id != OFFICIANT_LOOK }.map { it.id }
    if (pool.isEmpty()) return emptyList()
    return List(count) { pool[it % pool.size] }
}

/**
 * [player]'s wedding as a scene (CTL-904): core:ui's [weddingScene] with the ring's guest count, and the guests on
 * [map]'s open ground around the place. Null without a wedding today or words for the villager.
 */
internal fun GameState.weddingSceneUi(
    player: Player,
    map: TiledMap?,
    grid: CollisionGrid?,
    tile: Tile?,
    serial: Int,
): HeartSceneUi? {
    val wedding = weddingToday(player.id) ?: return null
    val t = tunables.relationships
    val count = t.weddingGuests(wedding.ring)
    val scene = weddingScene(wedding.villagerId, wedding.place, wedding.ring, count) ?: return null
    val villager = Roster.byId(wedding.villagerId) ?: return null
    val tiles = if (map != null &&
        grid != null
    ) {
        weddingGuestTiles(map, grid, wedding.place, count, tile)
    } else {
        emptyList()
    }
    val looks = weddingGuestLooks(villager.id, tiles.size)
    return HeartSceneUi(
        villagerId = villager.id,
        name = villager.name,
        look = villager.id,
        playerName = player.name,
        threshold = 0,
        scene = scene,
        tint = sceneTint(player.clock),
        serial = serial,
        wedding = wedding.place,
        guests = tiles.mapIndexed { i, at -> WeddingGuestUi(looks[i], at) },
    )
}
