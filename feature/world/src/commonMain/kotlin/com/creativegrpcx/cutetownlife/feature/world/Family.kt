package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.common.Names
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.PreparedLook
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Expecting
import com.creativegrpcx.cutetownlife.core.sim.FamilyKind as Birth
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.FamilyTunables
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.atSchool
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.inSchool
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.retireRefusal
import com.creativegrpcx.cutetownlife.core.sim.startFamilyRefusal
import com.creativegrpcx.cutetownlife.core.ui.HELPER_ROLE
import com.creativegrpcx.cutetownlife.core.ui.RETIRE_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.RETIRE_INTRO
import com.creativegrpcx.cutetownlife.core.ui.RETIRE_IN_OFFICE
import com.creativegrpcx.cutetownlife.core.ui.RETIRE_RECALL_OPEN
import com.creativegrpcx.cutetownlife.core.ui.arrivalCard
import com.creativegrpcx.cutetownlife.core.ui.childGiftLine
import com.creativegrpcx.cutetownlife.core.ui.childGreeting
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.livesInVillageLine
import com.creativegrpcx.cutetownlife.core.ui.retireAsButton
import com.creativegrpcx.cutetownlife.core.ui.siblingLine
import com.creativegrpcx.cutetownlife.core.ui.stageUpLine
import com.creativegrpcx.cutetownlife.core.ui.startFamilyCard
import com.creativegrpcx.cutetownlife.core.ui.title

/*
 * Children on screen (CTL-917, D-1304): the Family button at the bed and the start-family card, the arrival card with
 * its rename, the baby in its crib and the child at home, the talk box and gifts, the People app's Family rows and
 * profile, and the morning card's lines. The rules are core:sim's (Family.kt there) and the words core:ui's
 * (FamilyTexts.kt); these are the screen's models.
 */

/** The button beside the context button at your bed once your spouse has moved in (CTL-917). */
internal const val FAMILY_BUTTON = "Family"

/** The start-family card's title while a child is on the way (the name is only rolled the night before). */
internal const val FAMILY_EXPECTING_TITLE = "Your family"

/** The expecting card's only button. */
internal const val FAMILY_CLOSE = "Close"

/** The card's button when it holds only Retire (CTL-974). */
internal const val FAMILY_NOT_NOW = "Not now"

/** The arrival card's buttons and the name field's label. */
internal const val RENAME_BUTTON = "Rename"
internal const val CHILD_NAME_LABEL = "Name"

/** An interactable's `use` for a child at home (synthesised from their tile, or the baby's crib). */
internal const val CHILD_KIND = "child"

/** The property naming the child on a [CHILD_KIND] interactable. */
internal const val CHILD_PROPERTY = "child"

/** Every child's id starts with this ("child-1"). */
internal const val CHILD_ID_PREFIX = "child-"

/** The child a [CHILD_KIND] interactable stands for. */
val Interactable.childId: String? get() = if (kind == CHILD_KIND) properties[CHILD_PROPERTY] else null

/** A child's number from their id: "child-2" is 2. */
private fun Child.number(): Int = id.removePrefix(CHILD_ID_PREFIX).toIntOrNull() ?: 1

/**
 * The atlas look [child] wears at [stage] (CTL-977c: Cozy People looks from characters-v1.json, drawn with
 * core:render's CharacterFigure / characterSprites): [CHILD_GIRL_LOOK] or [CHILD_BOY_LOOK] for a CHILD,
 * [TEEN_GIRL_LOOK] or [TEEN_BOY_LOOK] for a TEEN and a YOUNG_ADULT; the girl's for odd child numbers, the boy's for
 * even ones. Null for a baby (the crib holds the baby).
 */
internal fun Child.figure(stage: FamilyStage): String? {
    val plain = number() % 2 == 1
    return when (stage) {
        FamilyStage.BABY -> null
        FamilyStage.CHILD -> if (plain) CHILD_GIRL_LOOK else CHILD_BOY_LOOK
        FamilyStage.TEEN, FamilyStage.YOUNG_ADULT -> if (plain) TEEN_GIRL_LOOK else TEEN_BOY_LOOK
    }
}

/**
 * The picture of [child] in the talk box and the People app: the figure's look, or the crib's sprite for a baby
 * ([isLookPicture] tells them apart).
 */
internal fun Child.picture(stage: FamilyStage): String = figure(stage) ?: FurnitureKind.CRIB.sprite

/** Whether a child's [picture] names an atlas look (a figure) rather than a sprite: sprite names hold a slash. */
internal fun isLookPicture(picture: String): Boolean = '/' !in picture

/** The children's atlas looks (characters-v1.json; CTL-977c). */
internal const val CHILD_GIRL_LOOK = "child-girl"
internal const val CHILD_BOY_LOOK = "child-boy"
internal const val TEEN_GIRL_LOOK = "teen-girl"
internal const val TEEN_BOY_LOOK = "teen-boy"

// The start-family card.

/**
 * The start-family card (CTL-917) from core:ui's [startFamilyCard]: [title], the [lines], then [notNow] / [haveBaby] /
 * [adopt], each of the last two Disabled with the engine's refusal for that way ([babyBlocked], [adoptBlocked]:
 * "Needs a bigger house", "Family is full", "Not enough cash", "Moves in tonight"). While a child is on the way
 * ([expecting]) the
 * card says so instead ("Your baby arrives in 5 days."; no name yet: it is rolled the night before) and offers only
 * [close].
 */
data class StartFamilyUi(
    val title: String,
    val lines: List<String>,
    val notNow: String,
    val haveBaby: String,
    val adopt: String,
    val babyBlocked: String?,
    val adoptBlocked: String?,
    val expecting: String? = null,
    val close: String = FAMILY_CLOSE,
    /** CTL-974: false without a spouse (a card for Retire alone): no Have a baby / Adopt. */
    val canStart: Boolean = true,
    /** CTL-974: the line over the retire buttons; null with no young adult to retire as. */
    val retireIntro: String? = null,
    /** CTL-974: a button a young adult at home who could take over, in family order. */
    val retire: List<RetireOptionUi> = emptyList(),
)

/** One retire button on the Family card (CTL-974): its [label], and why it is Disabled ([blocked], null: it works). */
data class RetireOptionUi(val childId: String, val label: String, val blocked: String?)

/** The children [this] player could retire as today (CTL-974): at home, not moved out, YOUNG_ADULT. */
internal fun Player.retireCandidates(today: GameDate): List<Child> =
    family.children.filter { !it.movedOut && it.stage(today) == FamilyStage.YOUNG_ADULT }

/** The engine's reason Retire is refused, as the screen says it (CTL-974). */
internal fun Rejection.retireReason(): String = when (this) {
    Rejection.InOffice -> RETIRE_IN_OFFICE
    Rejection.RecallOpen -> RETIRE_RECALL_OPEN
    else -> familyReason() ?: message()
}

/** "Your baby arrives in 5 days." / "Your child comes home tomorrow.": [expecting] seen on day [today]. */
internal fun expectingLine(expecting: Expecting, today: Int): String {
    val days = (expecting.arrivesOn - today).coerceAtLeast(1)
    val timing = if (days == 1) "tomorrow" else "in $days days"
    return if (expecting.kind == Birth.BABY) "Your baby arrives $timing." else "Your child comes home $timing."
}

/** "Your baby arrives" / "Your child comes home": the Calendar's detail row on the arrival day. */
internal fun Expecting.arrivalTitle(): String = if (kind == Birth.BABY) "Your baby arrives" else "Your child comes home"

/**
 * The start-family card for [player] (spouse's name, the engine's days, fee and refusals), with Retire (CTL-974) for
 * each young adult at home; null when there is neither a spouse nor a young adult to retire as.
 */
internal fun GameState.startFamilyUi(player: Player): StartFamilyUi? {
    val candidates = player.retireCandidates(date)
    val retire = candidates.map { child ->
        RetireOptionUi(
            childId = child.id,
            label = if (candidates.size == 1) RETIRE_BUTTON else retireAsButton(child),
            blocked = retireRefusal(player, child.id)?.retireReason(),
        )
    }
    val intro = RETIRE_INTRO.takeIf { retire.isNotEmpty() }
    val spouse = player.spouse
    if (spouse == null) {
        if (retire.isEmpty()) return null
        return StartFamilyUi(
            title = FAMILY_EXPECTING_TITLE,
            lines = emptyList(),
            notNow = FAMILY_NOT_NOW,
            haveBaby = "",
            adopt = "",
            babyBlocked = null,
            adoptBlocked = null,
            canStart = false,
            retireIntro = intro,
            retire = retire,
        )
    }
    val name = Roster.byId(spouse.villagerId)?.name ?: spouse.villagerId
    val card = startFamilyCard(name, tunables.family, inflated(tunables.family.adoptionFeePesos))
    val expecting = player.family.expecting
    fun blocked(kind: Birth) = startFamilyRefusal(player, kind)?.let { it.familyReason() ?: it.message() }
    return if (expecting != null) {
        StartFamilyUi(
            title = FAMILY_EXPECTING_TITLE,
            lines = listOf(expectingLine(expecting, date.day)),
            notNow = card.notNow,
            haveBaby = card.haveBaby,
            adopt = card.adopt,
            babyBlocked = null,
            adoptBlocked = null,
            expecting = expectingLine(expecting, date.day),
            retireIntro = intro,
            retire = retire,
        )
    } else {
        StartFamilyUi(
            title = card.title,
            lines = card.lines,
            notNow = card.notNow,
            haveBaby = card.haveBaby,
            adopt = card.adopt,
            babyBlocked = blocked(Birth.BABY),
            adoptBlocked = blocked(Birth.ADOPT),
            retireIntro = intro,
            retire = retire,
        )
    }
}

/**
 * True when the **Family** button shows (CTL-917): [reach] is your own bed in your own house and your spouse has moved
 * in, or (CTL-974, with [today] given) a young adult at home could be retired as. It never shows at the house door
 * (that Sleep has no thing).
 */
internal fun Player.familyButtonShown(map: TiledMap?, reach: InReach?, today: GameDate? = null): Boolean =
    map?.id == furniture.room.map && reach?.verb == Verb.Sleep && reach.interactable != null &&
        (spouse?.movedIn == true || (today != null && retireCandidates(today).isNotEmpty()))

// The arrival.

/**
 * What the arrival card remembers (not saved: after a restart a child that arrived today shows it again): the arrivals
 * already [answered] by **Welcome**, the typed [name] (null: the child's own), its [error], and which cribs went to the
 * box (from the night's [cribBoxed], by child id; else derived from the placed pieces).
 */
data class ArrivalView(
    val answered: Set<String> = emptySet(),
    val name: String? = null,
    val error: String? = null,
    val cribBoxed: Map<String, Boolean> = emptyMap(),
)

/**
 * The arrival card (CTL-917) for [childId], the morning a child comes home: core:ui's [headline], the [rename] line,
 * the [crib] line for a baby, the name field ([name] prefilled with the child's, [error] under it after a refused name)
 * and the buttons **Rename** and **Welcome, Luz** ([welcome]).
 */
data class ArrivalUi(
    val childId: String,
    val headline: String,
    val rename: String,
    val crib: String?,
    val name: String,
    val error: String?,
    val welcome: String,
    val renameButton: String = RENAME_BUTTON,
    /** The child's picture (the crib for a baby), drawn beside the headline. */
    val picture: String? = null,
)

/** The arrival card for the child who came home today and wasn't welcomed yet, or null. */
internal fun Player.arrivalFor(view: ArrivalView, today: GameDate, crib: (Child) -> Boolean): ArrivalUi? {
    val child = family.children.firstOrNull { it.birthday == today && it.id !in view.answered } ?: return null
    val card = arrivalCard(child, child.adopted, cribBoxed = crib(child))
    return ArrivalUi(
        childId = child.id,
        headline = card.headline,
        rename = card.rename,
        crib = card.crib,
        name = view.name ?: child.name,
        error = view.error,
        welcome = "Welcome, ${child.name}",
        picture = child.picture(child.stage(today)),
    )
}

/** True when [child]'s crib is in the furniture box: the night said so, else no crib is placed. */
internal fun Player.cribBoxed(child: Child, view: ArrivalView): Boolean =
    view.cribBoxed[child.id] ?: (furniture.placed.none { it.kind == FurnitureKind.CRIB })

/** The toast after a rename: "Renamed to Mara." */
internal fun renamedToast(name: String): String = "Renamed to $name."

/** What a refused name says under the field (the creator's words). */
internal fun NameProblem.nameWords(): String = when (this) {
    NameProblem.EMPTY -> "Type a name."
    NameProblem.TOO_LONG -> "${Names.MAX_LENGTH} letters at most."
    NameProblem.NOT_LETTERS -> "Letters and spaces only."
    NameProblem.BLOCKED -> "Please choose another name."
}

/** The engine's family refusals as the screen says them; null for any other rejection (use [message]). */
internal fun Rejection.familyReason(): String? = when (this) {
    Rejection.NotMarried -> "Not married"

    is Rejection.NotMovedIn -> "Moves in tonight"

    Rejection.AlreadyExpecting -> "Already expecting"

    Rejection.FamilyFull -> "Family is full"

    Rejection.NeedBiggerHouse -> "Needs a bigger house"

    is Rejection.NotEnoughCash -> "Not enough cash"

    is Rejection.NoSuchChild -> "No such child."

    is Rejection.InvalidName -> problem.nameWords()

    is Rejection.TooOldToRename -> "Too old to rename."

    is Rejection.TooYoung -> "Too young for gifts."

    is Rejection.AlreadyGifted ->
        "Already had a gift today.".takeIf { villagerId.startsWith(CHILD_ID_PREFIX) }

    else -> null
}

// The morning card.

/**
 * The morning card's family lines (CTL-917): the headline of the child who came home today, then core:ui's
 * [stageUpLine] for each other child whose stage today differs from yesterday's. They come first, the lines at most
 * [MORNING_LINES].
 */
internal fun MorningCard.withFamily(player: Player, date: GameDate): MorningCard {
    if (date.day <= 1) return this
    val yesterday = GameDate(date.day - 1)
    val children = player.family.children
    val arrived = children.filter { it.birthday == date }.map {
        arrivalCard(it, it.adopted, cribBoxed = false).headline
    }
    val grown = children.filter { it.birthday != date }.mapNotNull { child ->
        val stage = child.stage(date)
        if (stage != child.stage(yesterday)) stageUpLine(child, stage) else null
    }
    val lines = arrived + grown
    return if (lines.isEmpty()) this else copy(today = (lines + today).take(MORNING_LINES))
}

// At home.

/**
 * A child of the house as the map shows them (CTL-917): the atlas [look] they wear (CTL-977c; null for a baby: the
 * placed crib's own sprite holds it) standing on [tile] ([at]: the tile's bottom centre, where the feet are and the
 * emote pops), and [tiles] the footprint a tap or a reach touches (the crib's for a baby). Never in the collision grid,
 * so it never blocks walking.
 */
data class HomeChildUi(
    val childId: String,
    val name: String,
    val stage: FamilyStage,
    val look: String?,
    val tile: Tile,
    val tiles: List<Tile>,
    val at: PixelPoint,
)

/**
 * [player]'s children as they stand in their house on [map] ([grid] its collision) today, or none elsewhere. A BABY
 * lies in the first placed crib not taken (none placed: not shown, the crib is in the box). The Nth child past BABY
 * stands on the first free tile around the Nth placed child bed (in front, below, first; see [petBedTiles]) or,
 * without one, beside the player's bed (not the tile they wake on); never on [petTile] or another child's tile. A
 * child at school ([atSchool]) is
 * not drawn.
 */
internal fun Player.homeChildren(
    map: TiledMap,
    grid: CollisionGrid,
    today: GameDate,
    petTile: Tile?,
    school: FamilyTunables = FamilyTunables(),
): List<HomeChildUi> {
    if (map.id != furniture.room.map) return emptyList()
    val placed = furniture.placed
    fun free(tile: Tile) = grid.isWalkable(tile) && grid.doorAt(tile) == null
    val cribs = placed.filter { it.kind == FurnitureKind.CRIB }
    val beds = placed.filter { it.kind == FurnitureKind.CHILD_BED }
    val playerBed = placed.firstOrNull { it.kind == FurnitureKind.BED }
    val wake = map.spawns[WorldViewModel.WAKE_SPAWN]?.let { map.tileAt(it) }
    val taken = mutableSetOf<Tile>().apply { petTile?.let { add(it) } }
    var babies = 0
    var grown = 0
    val shown = mutableListOf<HomeChildUi>()
    // CTL-972: a child who moved out lives in the village, not here (and frees their bed).
    for (child in family.atHome) {
        val stage = child.stage(today)
        if (stage == FamilyStage.BABY) {
            val crib = cribs.getOrNull(babies++)
            if (crib == null) continue
            val tiles = (crib.tileY until crib.tileY + crib.kind.depth).flatMap { y ->
                (crib.tileX until crib.tileX + crib.kind.width).map { Tile(it, y) }
            }
            val bottom = crib.tileY + crib.kind.depth
            shown += HomeChildUi(
                childId = child.id,
                name = child.name,
                stage = stage,
                look = null,
                tile = Tile(crib.tileX, crib.tileY),
                tiles = tiles,
                at = PixelPoint(
                    (crib.tileX * map.tileWidth) + crib.kind.width * map.tileWidth / 2,
                    bottom * map.tileHeight,
                ),
            )
            continue
        }
        val bed = beds.getOrNull(grown++)
        if (child.atSchool(today, clock, school)) continue
        val around = bed?.let(::petBedTiles).orEmpty() + playerBed?.let(::bedSideTiles).orEmpty()
        val open = around.filter { free(it) && it !in taken }
        val tile = open.firstOrNull { it != wake } ?: open.firstOrNull() ?: continue
        taken += tile
        shown += HomeChildUi(
            childId = child.id,
            name = child.name,
            stage = stage,
            look = child.figure(stage),
            tile = tile,
            tiles = listOf(tile),
            at = PixelPoint(tile.x * map.tileWidth + map.tileWidth / 2, (tile.y + 1) * map.tileHeight),
        )
    }
    return shown
}

/** Each child's footprint as one [CHILD_KIND] interactable, what [inReach] sees of them (Talk). */
internal fun TiledMap.childThings(children: List<HomeChildUi>): List<Interactable> = children.mapIndexed { index, c ->
    val left = c.tiles.minOf { it.x }
    val top = c.tiles.minOf { it.y }
    val right = c.tiles.maxOf { it.x }
    val bottom = c.tiles.maxOf { it.y }
    Interactable(
        id = CHILD_THING_ID + index,
        name = c.name,
        kind = CHILD_KIND,
        rect = PixelRect(
            left * tileWidth,
            top * tileHeight,
            (right - left + 1) * tileWidth,
            (bottom - top + 1) * tileHeight,
        ),
        properties = mapOf("use" to CHILD_KIND, CHILD_PROPERTY to c.childId),
    )
}

/**
 * The standing children as depth-sorted actors (CTL-977c: their atlas look's idle frame facing down, feet at [at],
 * as the neighbours are drawn); babies are in the crib. [looks] are the prepared looks by name (see [childLookNames]).
 */
internal fun childActors(children: List<HomeChildUi>, looks: Map<String, PreparedLook>): List<MapSprite> =
    children.withIndex().flatMap { (index, c) ->
        val look = c.look?.let { looks[it] } ?: return@flatMap emptyList()
        characterSprites(CHILD_SPRITE_ID - index, c.name, look, CharacterPose.Idle, CharacterFacing.Down, c.at)
    }

/** The looks [children] wear, by name, for [childActors] (a missing look draws placeholder boxes). */
internal fun childLookNames(children: List<HomeChildUi>): List<String> = children.mapNotNull { it.look }.distinct()

private const val CHILD_THING_ID = 1_910_000
private const val CHILD_SPRITE_ID = -3_100

// The talk box.

/**
 * The talk box for [childId] (CTL-917): the child's [name], their stage as the role ("Child"), "2 of 10" hearts and
 * the bar from the friendship kept under the child's id, the line (core:ui's [childGreeting] by the day's weather, or
 * [childGiftLine] after a gift), **Gift** (not for a BABY, not after today's gift) and **Bye**: no Shop, Date or Chore.
 * [TalkUi.figure] is the portrait; null when [childId] isn't one of [player]'s children.
 */
internal fun GameState.childTalkUi(
    player: Player,
    childId: String,
    reaction: ReactionUi?,
    askLine: String? = null,
): TalkUi? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return null
    val stage = child.stage(date)
    val friend = player.friendshipWith(childId)
    val per = tunables.friendship.pointsPerHeart
    val max = tunables.friendship.maxPoints
    val line = askLine ?: reaction?.let { childGiftLine(child, stage, it.reaction) }
        ?: childGreeting(child, stage, greetingWeather())
    return TalkUi(
        villagerId = childId,
        name = child.name,
        role = if (child.isHelper(date)) HELPER_ROLE else stage.title(),
        look = childId,
        counter = null,
        hearts = "${friend.hearts(tunables)} of ${max / per}",
        heartProgress = if (friend.points >= max) 1f else (friend.points % per).toFloat() / per,
        line = line,
        gift = stage != FamilyStage.BABY && friend.giftedOn != date.day,
        shop = null,
        reaction = reaction,
        figure = child.picture(stage),
        teach = TEACH_BUTTON.takeIf { child.inSchool(date) },
        chore = CHORE_BUTTON.takeIf { stage == FamilyStage.TEEN || child.isHelper(date) },
        // CTL-972: a young adult who hasn't chosen yet (after Later) is asked again here.
        future = FUTURE_BUTTON.takeIf { child.choosing(date) },
    )
}

// The People app.

/** The People app's Family rows for children (CTL-917): "Child · born Dry 3", "Adopted · Child", "2 of 10". */
internal fun GameState.childRows(player: Player): List<FamilyRowUi> = player.family.children.map { child ->
    val stage = child.stage(date)
    val (hearts, _) = player.friendshipWith(child.id).heartsLine(tunables)
    FamilyRowUi(
        kind = FamilyKind.Child,
        title = child.name,
        line = if (child.movedOutOn != null) {
            // CTL-972: "Lives in the village · since Rainy 4".
            livesInVillageLine(GameDate(child.movedOutOn!!).dayLabel)
        } else if (player.elders != null && child.birthday.day < player.elders!!.since.day) {
            // CTL-974: a child of the retired parents is a sibling.
            siblingLine(stage)
        } else if (child.isHelper(date)) {
            "$HELPER_ROLE · ${stage.title()}"
        } else if (child.adopted) {
            "Adopted · ${stage.title()}"
        } else {
            "${stage.title()} · born ${child.birthday.dayLabel}"
        },
        sprite = child.picture(stage),
        villagerId = null,
        status = hearts,
        childId = child.id,
    )
}

/**
 * A child's profile in the People app (CTL-917): the [name], [stage] ("Child"), the [birthday] line ("Born Dry 3"
 * or "Came home Dry 3"), the [hearts] ("2 of 10") with its [heartProgress] bar, and [growsUp] ("Grows up on Rainy
 * 4"; null for a young adult).
 */
data class ChildProfile(
    val childId: String,
    val name: String,
    val stage: String,
    val sprite: String,
    val birthday: String,
    val hearts: String,
    val heartProgress: Float,
    val growsUp: String?,
    /** CTL-919: school skills (see [SchoolProfileUi]); null for a baby. */
    val school: SchoolProfileUi? = null,
)

/** "Rainy 7, Year 2": a profile's date (a birthday falls on the same season day every year). */
internal fun GameDate.withYear(): String = "$dayLabel, Year $year"

/** The day [child] reaches the next stage: their birthday plus the years they have had at home, plus one. */
internal fun Child.growsUpOn(today: GameDate): GameDate? {
    if (stage(today) == FamilyStage.YOUNG_ADULT) return null
    return GameDate(birthday.day + (ageYears(today) - ageAtArrival + 1) * GameDate.DAYS_PER_YEAR)
}

/** [childId]'s profile for [player], or null when it isn't one of their children. */
internal fun GameState.childProfile(player: Player, childId: String): ChildProfile? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return null
    val stage = child.stage(date)
    val (hearts, progress) = player.friendshipWith(childId).heartsLine(tunables)
    return ChildProfile(
        childId = childId,
        name = child.name,
        stage = stage.title(),
        sprite = child.picture(stage),
        birthday = (if (child.adopted) "Came home " else "Born ") + child.birthday.withYear(),
        hearts = hearts,
        heartProgress = progress,
        growsUp = child.growsUpOn(date)?.let { "Grows up on ${it.withYear()}" },
        school = schoolProfile(child),
    )
}
