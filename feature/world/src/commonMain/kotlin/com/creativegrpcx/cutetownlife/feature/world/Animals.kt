package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.fedDaysNeeded

/** An interactable's `use` for the butcher's coop door on the village map (CTL-808). */
internal const val COOP = "coop"

/** An interactable's `use` for the butcher's pen gate on the village map (CTL-808). */
internal const val PEN = "pen"

/** Which of the butcher's two places has its sheet open: the coop (chickens) or the pen (pigs). */
enum class AnimalPlace(val title: String, val kind: AnimalKind, val use: String) {
    Coop("Coop", AnimalKind.CHICKEN, COOP),
    Pen("Pen", AnimalKind.PIG, PEN),
}

/** The place whose map object covers [tile] on this map, or null. */
internal fun TiledMap.animalPlaceAt(tile: Tile): AnimalPlace? {
    val tileRect = rectOf(tile)
    return AnimalPlace.entries.firstOrNull { place ->
        interactables.any { it.kind == place.use && it.rect.intersects(tileRect) }
    }
}

/**
 * One animal in the sheet: its [name] ("Hen 3", "Chick 3", "Pig 1"), its [age] ("5 of 7 fed days", "Lays an egg each
 * fed day", "Ready to butcher"), whether it was [fed] today ([fedLine]: "Fed today" or "Not fed yet") and its
 * [hearts] (0..5, from happiness; [heartsText] is the same as text: "♥♥♥♡♡").
 */
data class AnimalRowUi(
    val id: Int,
    val name: String,
    val age: String,
    val fed: Boolean,
    val fedLine: String,
    val hearts: Int,
    val heartsText: String,
)

/**
 * The coop's or pen's sheet (D-203): each animal of the place's kind ([rows], or [empty] when there is none), the
 * [needs] line ("Coop needs 0.8 kg a day"), the [feedHeld] line ("Feed 3.4 kg · corn 5 kg"), the coop's [note] ("Eggs
 * come in overnight"), and the pinned **Feed all** button: its [feedAllCost] and [feedAllBlocked], the reason it can't
 * be pressed now (null when it can).
 */
data class AnimalsSheet(
    val place: AnimalPlace,
    val title: String,
    val rows: List<AnimalRowUi>,
    val empty: String?,
    val needs: String?,
    val feedHeld: String,
    val note: String?,
    val feedAllCost: String,
    val feedAllBlocked: Blocked?,
)

/** Hearts out of five for [happiness] (0..100): one a 20, rounded to the nearest. */
internal fun heartsOf(happiness: Int): Int = ((happiness + 10) / 20).coerceIn(0, 5)

private fun GameState.rowOf(animal: Animal): AnimalRowUi {
    val grown = animal.grown(tunables)
    val hearts = heartsOf(animal.happiness)
    val name = when (animal.kind) {
        AnimalKind.CHICKEN -> if (grown) "Hen" else "Chick"
        AnimalKind.PIG -> "Pig"
    }
    val age = when {
        !grown -> "${animal.fedDays} of ${animal.fedDays + tunables.fedDaysNeeded(animal)} fed days"
        animal.kind == AnimalKind.CHICKEN -> "Lays an egg each fed day"
        else -> "Ready to butcher"
    }
    return AnimalRowUi(
        id = animal.id,
        name = "$name ${animal.id}",
        age = age,
        fed = animal.fedToday,
        fedLine = if (animal.fedToday) "Fed today" else "Not fed yet",
        hearts = hearts,
        heartsText = "♥".repeat(hearts) + "♡".repeat(MAX_HEARTS - hearts),
    )
}

/** The sheet for [place] as [player] keeps it: only a butcher keeps animals, the view is made for those. */
fun GameState.animalsSheet(player: Player, place: AnimalPlace): AnimalsSheet {
    val animals = player.animals.filter { it.kind == place.kind }
    val corn = player.inventory.count(ItemIds.CORN)
    val l = tunables.livestock
    return AnimalsSheet(
        place = place,
        title = place.title,
        rows = animals.map { rowOf(it) },
        empty = when {
            animals.isNotEmpty() -> null
            place == AnimalPlace.Coop -> "No hens yet: Carmen sells chicks at the cooperative."
            else -> "No pigs yet: Carmen sells piglets from ${Skill.LIVESTOCK.label()} ${l.pigletLivestockLevel}."
        },
        needs = animals.takeIf { it.isNotEmpty() }
            ?.let { "${place.title} needs ${kgOf(it.sumOf { a -> a.feedGrams(tunables) })} kg a day" },
        feedHeld = "Feed ${kgOf(player.feedGrams)} kg · corn $corn kg",
        note = "Eggs come in overnight".takeIf { place == AnimalPlace.Coop },
        feedAllCost = costLabel(tunables.feedAnimalsCost),
        feedAllBlocked = feedAllBlocked(player),
    )
}

/**
 * Why **Feed all** can't be pressed for [player] now, in the engine's order (null when it can): not a butcher,
 * nothing to feed, everyone fed, not enough feed (the stock plus corn at the engine's rate), then Too late and Too
 * tired from the action's own cost.
 */
fun GameState.feedAllBlocked(player: Player): Blocked? {
    if (player.role != Role.BUTCHER) return Blocked("Not yours", "Butchers keep animals.")
    if (player.animals.isEmpty()) return Blocked("Nothing to feed", "No animals to feed.")
    val hungry = player.animals.filter { !it.fedToday }
    if (hungry.isEmpty()) return Blocked("Fed", "Everyone is fed today.")
    val needed = hungry.sumOf { it.feedGrams(tunables) }
    val available = player.feedGrams + player.inventory.count(ItemIds.CORN) * tunables.livestock.cornFeedPermille
    if (available < needed) {
        return Blocked(
            "Not enough feed",
            "Feed all needs ${kgOf(needed)} kg; you have ${kgOf(available)} kg of feed and corn.",
        )
    }
    val cost = tunables.feedAnimalsCost
    return when {
        player.clock.minutes + cost.minutes > Clock.DAY_LENGTH ->
            Blocked("Too late", "It's too late to work. Go to bed.")

        cost.stamina > player.stamina ->
            Blocked("Too tired", "Feeding needs ${cost.stamina} stamina, you have ${player.stamina}.")

        else -> null
    }
}

/** The coop's and pen's context button: **Feed all** (15 min, 5 stamina), or Disabled with the reason. */
fun GameState.feedAllVerb(player: Player): InReach =
    InReach(Verb.FeedAll, blocked = feedAllBlocked(player), cost = costLabel(tunables.feedAnimalsCost))

/**
 * The morning after a night that laid [eggs] (D-1704's edit 4): the card's first line names them ("Your hens laid 3
 * eggs"), ahead of any other line (so ahead of [withBars]' line when both apply, if it is applied before this), the
 * lines still at most [MORNING_LINES].
 */
internal fun MorningCard.withEggs(eggs: Long): MorningCard {
    if (eggs <= 0) return this
    val laid = "Your hens laid $eggs ${if (eggs == 1L) "egg" else "eggs"}"
    return copy(today = (listOf(laid) + today).take(MORNING_LINES))
}

private const val MAX_HEARTS = 5
