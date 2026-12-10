package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Pet
import com.creativegrpcx.cutetownlife.core.sim.PetKind
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.careRefusal
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.isPetFood
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.eldersLine
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/*
 * The pet on screen (CTL-908, D-1304): the pet at home, the care sheet, the stray's card, the morning lines, Pilar's
 * **Take home** and the People app's Family group. The rules are core:sim's (Pets.kt there); these are the screen's
 * words and models. Pets are never in the village map: they live in the player's own house.
 */

/** An interactable's `use` for the pet at home (synthesised from the pet's tile, and the placed pet bed's own). */
internal const val PET = "pet"

/** The pet's sprites (our art, 16 x 16; no walk frames yet). */
internal fun PetKind.sprite(): String = when (this) {
    PetKind.CAT -> "Pet/Cat"
    PetKind.DOG -> "Pet/Dog"
}

/** "Cat" / "Dog". */
internal fun PetKind.label(): String = when (this) {
    PetKind.CAT -> "Cat"
    PetKind.DOG -> "Dog"
}

/** The pet's treat sprite on the care sheet and the cooperative's row (our art v27). */
internal const val PET_TREAT_SPRITE = "Item/Pet treat"

/** Words of the pet screens. */
internal const val PET_CARED_TODAY = "Cared today"
internal const val PET_NO_FOOD = "No pet food"
internal const val PET_NEEDS_TREAT = "Needs a pet treat"
internal const val PET_WITH_PILAR = "With Grandma Pilar"
internal const val PET_CARE_BUTTON = "Feed and pet"
internal const val STRAY_ADOPT = "Name it"
internal const val STRAY_LATER = "Not now"
internal const val STRAY_LAST_CALL = "It won't wait another day."
internal const val STRAY_NAME_LABEL = "Name"

/**
 * The pet drawn at home (CTL-908): [name], [kind], the [sprite] on [tile] ([at]: the tile's bottom centre, where its
 * feet are and the love emote pops over), and whether it was [caredToday]. One still frame; it never blocks walking
 * (it is not in the collision grid).
 */
data class HomePetUi(
    val name: String,
    val kind: PetKind,
    val sprite: String,
    val tile: Tile,
    val at: PixelPoint,
    val caredToday: Boolean,
)

/**
 * [player]'s pet as it stands in their house on [map] ([grid] its collision), or null: no pet, it stays with Grandma
 * Pilar, or [map] isn't the player's own house. It stands on the first free tile in front of the placed pet bed (the
 * row below, then the sides, then above), or, while the bed is in the box, the first free tile beside the player's bed
 * that isn't the one they wake on. No free tile: none drawn.
 */
internal fun Player.homePet(map: TiledMap, grid: CollisionGrid, today: Int): HomePetUi? {
    val pet = pet ?: return null
    if (pet.atPilar || map.id != furniture.room.map) return null
    val placed = furniture.placed
    fun free(tile: Tile) = grid.isWalkable(tile) && grid.doorAt(tile) == null
    val petBed = placed.firstOrNull { it.kind == FurnitureKind.PET_BED }
    val tile = if (petBed != null) {
        petBedTiles(petBed).firstOrNull(::free)
    } else {
        val bed = placed.firstOrNull { it.kind == FurnitureKind.BED }
        val wake = map.spawns[WorldViewModel.WAKE_SPAWN]?.let { map.tileAt(it) }
        bed?.let(::bedSideTiles)?.filter(::free)?.let { tiles ->
            tiles.firstOrNull { it != wake } ?: tiles.firstOrNull()
        }
    } ?: return null
    return HomePetUi(
        name = pet.name,
        kind = pet.kind,
        sprite = pet.kind.sprite(),
        tile = tile,
        at = PixelPoint(tile.x * map.tileWidth + map.tileWidth / 2, (tile.y + 1) * map.tileHeight),
        caredToday = pet.caredOn == today,
    )
}

/** The tiles around the pet bed's footprint, the row in front (below) first. */
internal fun petBedTiles(bed: Placement): List<Tile> {
    val left = bed.tileX - 1
    val right = bed.tileX + bed.kind.width
    val top = bed.tileY - 1
    val bottom = bed.tileY + bed.kind.depth
    val xs = bed.tileX until right
    val ys = bed.tileY until bottom
    return xs.map { Tile(it, bottom) } +
        ys.map { Tile(left, it) } + ys.map { Tile(right, it) } +
        xs.map { Tile(it, top) } +
        listOf(Tile(left, bottom), Tile(right, bottom), Tile(left, top), Tile(right, top))
}

/** The pet's tile as a one-tile [PET] interactable, what [inReach] sees of it (like a standing villager). */
internal fun TiledMap.petThings(pet: HomePetUi?): List<Interactable> = listOfNotNull(
    pet?.let {
        Interactable(PET_ID, it.name, PET, rectOf(it.tile), mapOf("use" to PET))
    },
)

/** The pet as a depth-sorted actor (one still frame), clear of every other actor id. */
internal fun TiledMap.petActor(pet: HomePetUi?): List<MapSprite> = listOfNotNull(
    pet?.let { MapSprite(PET_SPRITE_ID, it.name, it.sprite, rectOf(it.tile)) },
)

private const val PET_ID = 1_900_000
private const val PET_SPRITE_ID = -3_000

/** The context button's verb at the pet (Disabled "Cared today" once cared for; the sheet handles food). */
internal fun GameState.petVerb(player: Player): InReach {
    val pet = player.pet ?: return InReach(Verb.Pet)
    val blocked = Blocked(PET_CARED_TODAY, "${pet.name} has been petted and fed today.")
        .takeIf { pet.caredOn == date.day }
    return InReach(Verb.Pet, blocked = blocked, cost = "${tunables.pets.careMinutes} min")
}

/** The engine's pet refusals as the screen says them; null for any other rejection (use [message]). */
internal fun Rejection.petReason(): String? = when (this) {
    Rejection.NoPet -> "You have no pet."
    is Rejection.PetAway -> "$name is with Grandma Pilar."
    is Rejection.PetNotAway -> "$name is home."
    is Rejection.CaredToday -> PET_CARED_TODAY
    is Rejection.NotFood -> "That isn't pet food."
    Rejection.NoStray -> "No stray is waiting."
    is Rejection.BadPetName -> "Use 1 to 16 letters and spaces."
    else -> null
}

/** One kind of pet food in the bag: [name], [count] held, the [sprite] when we have art for it, [selected] for the button. */
data class PetFoodRow(
    val itemId: String,
    val quality: Quality,
    val name: String,
    val count: Long,
    val sprite: String?,
    val selected: Boolean,
)

/**
 * The care sheet (CTL-908): "Mochi" with its [kindLine] ("Cat"), a row per pet food in the bag ([rows]: pet treats first,
 * then fish, then chicken meat and pork; one [selected]), and the [button] ("Feed and pet · 5 min"), Disabled while
 * [blocked] says why ("Cared today", "No pet food", or the engine's refusal).
 */
data class PetCareUi(
    val name: String,
    val kindLine: String,
    val sprite: String,
    val rows: List<PetFoodRow>,
    val button: String,
    val blocked: String?,
)

/** The open care sheet's choice (null: the first row). */
data class PetCareView(val selected: Pair<String, Quality>? = null)

/** True for what a pet eats and where it sorts: treats, fish, then meat. */
private fun foodOrder(itemId: String): Int = when {
    itemId == ItemIds.PET_TREAT -> 0
    Catalog.all.firstOrNull { it.id == itemId }?.category == ItemCategory.FISH -> 1
    else -> 2
}

/** The pet foods [player]'s bag holds, a row per item and quality; [selected] (else the first) is the chosen one. */
internal fun Player.petFoods(selected: Pair<String, Quality>?): List<PetFoodRow> {
    val cells = Catalog.all.filter { isPetFood(it.id) }
        .sortedBy { foodOrder(it.id) }
        .flatMap { item ->
            val held = inventory.batches[item.id].orEmpty()
            Quality.entries.mapNotNull { quality ->
                val count = held.filter { it.quality == quality }.sumOf { it.quantity }
                if (count > 0) Triple(item.id, quality, count) else null
            }
        }
    val chosen =
        cells.firstOrNull { it.first == selected?.first && it.second == selected.second } ?: cells.firstOrNull()
    return cells.map { cell ->
        PetFoodRow(
            itemId = cell.first,
            quality = cell.second,
            name = itemName(cell.first),
            count = cell.third,
            sprite = PET_TREAT_SPRITE.takeIf { cell.first == ItemIds.PET_TREAT },
            selected = cell == chosen,
        )
    }
}

/** The care sheet for [player], or null with no pet at home. */
internal fun GameState.petCareSheet(player: Player, view: PetCareView): PetCareUi? {
    val pet = player.pet?.takeIf { !it.atPilar } ?: return null
    val rows = player.petFoods(view.selected)
    val chosen = rows.firstOrNull { it.selected }
    val blocked = when {
        pet.caredOn == date.day -> PET_CARED_TODAY
        chosen == null -> PET_NO_FOOD
        else -> careRefusal(player, chosen.itemId, chosen.quality)?.let { it.petReason() ?: it.message() }
    }
    return PetCareUi(
        name = pet.name,
        kindLine = pet.kind.label(),
        sprite = pet.kind.sprite(),
        rows = rows,
        button = "$PET_CARE_BUTTON · ${tunables.pets.careMinutes} min",
        blocked = blocked,
    )
}

/** The toast after care: "Mochi purrs. Petted and fed today: happy." (a dog wags). */
internal fun petCaredToast(pet: Pet): String =
    "${pet.name} ${if (pet.kind == PetKind.CAT) "purrs" else "wags"}. Petted and fed today: happy."

/** The toast after Pilar gives the pet back. */
internal fun petHomeToast(pet: Pet): String = "${pet.name} is home again."

/** "a tilapia", "an amethyst": [itemId]'s name lower case with its article. */
internal fun withArticle(itemId: String): String {
    val name = itemName(itemId).lowercase()
    return (if (name.first() in "aeiou") "an " else "a ") + name
}

/**
 * The morning card's pet lines (CTL-908): what the pet found ("Bantay dug up an amethyst.", "Mochi brought you a
 * tilapia.", from [Player.morning] of today) and, every morning while the pet stays with Grandma Pilar, where it is
 * (not just the morning its stay began).
 */
internal fun Player.petMorningLines(date: GameDate): List<String> {
    val pet = pet ?: return emptyList()
    val find = morning?.takeIf { it.date == date }?.petFind?.let { id ->
        val verb = if (pet.kind == PetKind.DOG) "dug up" else "brought you"
        "${pet.name} $verb ${withArticle(id)}."
    }
    val away = "${pet.name} is staying with Grandma Pilar. Bring a pet treat to take ${pet.name} home."
        .takeIf { pet.atPilar }
    return listOfNotNull(find, away)
}

/** The pet's lines come after the others' and before the chore's (the chore is added after this). */
internal fun MorningCard.withPet(player: Player, date: GameDate): MorningCard {
    val lines = player.petMorningLines(date)
    return if (lines.isEmpty()) this else copy(today = (lines + today).take(MORNING_LINES))
}

/** The morning line for a stray at the door: "A stray dog is waiting by your door." */
internal fun strayLine(kind: PetKind): String = "A stray ${kind.label().lowercase()} is waiting by your door."

/** It comes first (CTL-908), the lines at most [MORNING_LINES]. */
internal fun MorningCard.withStray(player: Player): MorningCard {
    val kind = player.strayOffer?.takeIf { player.pet == null } ?: return this
    return copy(today = (listOf(strayLine(kind)) + today).take(MORNING_LINES))
}

/**
 * The stray's card (CTL-908): the [sprite] and [title] ("A stray dog is waiting by your door."), the name field
 * ([name], prefilled with the kind's default; [error] under it after a name the engine refused), [adopt] **Name it** and
 * [later] **Not now**, with [note] on the second showing ("It won't wait another day.").
 */
data class StrayUi(
    val kind: PetKind,
    val sprite: String,
    val title: String,
    val name: String,
    val error: String?,
    val note: String?,
    val adopt: String = STRAY_ADOPT,
    val later: String = STRAY_LATER,
)

/**
 * What the stray's card remembers (not saved: after a restart it shows again as for the first time): the typed [name]
 * (null: the default), its [error], and [postponedOn], the day **Not now** was first answered. The card stays away that
 * day and comes back the next morning; then **Not now** sends DeclineStray.
 */
data class StrayView(val name: String? = null, val error: String? = null, val postponedOn: Int? = null) {
    /** True on a later day than the first **Not now**: the next one is the last. */
    fun lastCall(today: Int): Boolean = postponedOn != null && postponedOn < today
}

/** The stray's card for [player] on day [today], or null: none waiting, or it was put off for today. */
internal fun strayCard(player: Player, view: StrayView, today: Int): StrayUi? {
    val kind = player.strayOffer?.takeIf { player.pet == null } ?: return null
    if (view.postponedOn == today) return null
    return StrayUi(
        kind = kind,
        sprite = kind.sprite(),
        title = strayLine(kind),
        name = view.name ?: kind.defaultName,
        error = view.error,
        note = STRAY_LAST_CALL.takeIf { view.lastCall(today) },
    )
}

/** The toast after adopting: "Bantay is home." */
internal fun strayHomeToast(pet: Pet): String = "${pet.name} is home."

/** The toast after the last **Not now**. */
internal const val STRAY_GONE_TOAST = "The stray wandered off."

/** The pet's own love emote, popped over it once per [serial] after care. */
data class PetEmoteUi(val serial: Int)

/** The cooperative's pet treat row (CTL-908): the [price] a treat after inflation and what the bag has. */
data class CoopTreats(
    val name: String,
    val icon: String,
    val price: String,
    val has: String,
    val quantity: Long,
    val maxQuantity: Long,
    val total: String,
)

internal fun GameState.coopTreats(player: Player, quantity: Long): CoopTreats {
    val price = inflated(tunables.pets.treatPesos)
    return CoopTreats(
        name = itemName(ItemIds.PET_TREAT),
        icon = PET_TREAT_SPRITE,
        price = "${pesos(price)} each",
        has = "Have ${player.inventory.count(ItemIds.PET_TREAT)}",
        quantity = quantity,
        maxQuantity = (if (price > 0) player.cash / price else 0).coerceAtLeast(1),
        total = pesos(price * quantity),
    )
}

/** Pilar's button in the talk box while the pet stays with her (CTL-908): "Take Mochi home". */
internal fun Player.takeHomeButton(villagerId: String): String? =
    pet?.takeIf { it.atPilar && villagerId == PILAR_ID }?.let { "Take ${it.name} home" }

/** Why **Take home** is Disabled: no pet treat in the bag. */
internal fun Player.takeHomeBlocked(): String? = PET_NEEDS_TREAT.takeIf { inventory.count(ItemIds.PET_TREAT) < 1 }

internal const val PILAR_ID = "pilar"

/** A People row for the pet (CTL-908): the Family group's second kind of row. */
data class FamilyRowUi(
    val kind: FamilyKind,
    val title: String,
    val line: String,
    /** The pet's sprite; null for the spouse (shown by their portrait [villagerId]). */
    val sprite: String?,
    val villagerId: String?,
    val status: String?,
    /** CTL-917: the child's id on a [FamilyKind.Child] row (a tap opens their profile); null otherwise. */
    val childId: String? = null,
)

/** What a Family row is: the spouse, a child (CTL-917), the pet or the retired parents (CTL-974). */
enum class FamilyKind { Spouse, Child, Pet, Elders }

/** The People app's Family group: the spouse (CTL-906) first, then the children (CTL-917), then the pet; empty with none. */
internal fun GameState.familyRows(player: Player): List<FamilyRowUi> {
    val rows = mutableListOf<FamilyRowUi>()
    player.spouse?.let { spouse ->
        val villager = Roster.byId(spouse.villagerId)
        rows += FamilyRowUi(
            kind = FamilyKind.Spouse,
            title = villager?.name ?: spouse.villagerId,
            line = "Married · since ${spouse.since.dayLabel}",
            sprite = null,
            villagerId = spouse.villagerId,
            status = null,
        )
    }
    // CTL-974: the retired parents, after the spouse.
    player.elders?.let { elders ->
        rows += FamilyRowUi(
            kind = FamilyKind.Elders,
            title = elders.name,
            line = eldersLine(elders.spouseVillagerId?.let { Roster.byId(it)?.name ?: it }),
            sprite = null,
            villagerId = null,
            status = null,
        )
    }
    rows += childRows(player)
    player.pet?.let { pet ->
        rows += FamilyRowUi(
            kind = FamilyKind.Pet,
            title = pet.name,
            line = pet.kind.label(),
            sprite = pet.kind.sprite(),
            villagerId = null,
            status = petStatus(pet, date.day),
        )
    }
    return rows
}

/** "With Grandma Pilar", "Cared today", "Home since today" (not cared for yet), "1 day since care", "3 days since care". */
internal fun petStatus(pet: Pet, today: Int): String {
    val days = (today - pet.lastCaredOn).coerceAtLeast(0)
    return when {
        pet.atPilar -> PET_WITH_PILAR
        pet.caredOn == today -> PET_CARED_TODAY
        days == 0 -> "Home since today"
        days == 1 -> "1 day since care"
        else -> "$days days since care"
    }
}
