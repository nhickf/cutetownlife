package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.Names
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * The pet's numbers (CTL-907, design doc "Pets", D-1304; DECISIONS 2026-12-08): a pet treat's price
 * ([treatPesos], at the cooperative), care's minutes a day ([careMinutes]), the chance a cared pet finds something the
 * next morning ([findChancePercent]), the nights without care before the pet stays with Grandma Pilar
 * ([neglectDays]), the play day a stray comes to a player with no pet ([strayDay]) and the pet bed's price at the
 * Hardware Store ([petBedPesos], read through [furnitureBasePrice]).
 */
@Serializable
data class PetTunables(
    val treatPesos: Long = 40,
    val careMinutes: Int = 5,
    val findChancePercent: Int = 10,
    val neglectDays: Int = 7,
    val strayDay: Int = 3,
    val petBedPesos: Long = 300,
)

/** What kind of pet (CTL-907). */
@Serializable
enum class PetKind(
    /** The name character creation offers first (CTL-908), and the one a pet gets when the name given can't be used. */
    val defaultName: String,
) {
    CAT("Mochi"),
    DOG("Bantay"),
}

/** The pet chosen at character creation (CTL-907): a cat, a dog, or none (then a stray may come, [PetTunables.strayDay]). */
enum class PetChoice(val kind: PetKind?) {
    CAT(PetKind.CAT),
    DOG(PetKind.DOG),
    NONE(null),
}

/**
 * The player's pet (CTL-907): [kind] and [name]; [caredOn] the day ([com.creativegrpcx.cutetownlife.core.model.GameDate.day])
 * it was last cared for (null: never; once a day, and the morning after it may find something), [lastCaredOn] the day
 * neglect counts from (the last care, or the day it came home), and [atPilar] while it stays with Grandma Pilar after
 * [PetTunables.neglectDays] nights without care. Pets never die or get hurt.
 */
@Serializable
data class Pet(
    val kind: PetKind,
    val name: String,
    val caredOn: Int? = null,
    val lastCaredOn: Int,
    val atPilar: Boolean = false,
)

/** What the dog may dig up the morning after a care day (CTL-907): one of these, equal odds. */
val DOG_FINDS: List<String> = listOf(ItemIds.QUARTZ, ItemIds.COPPER_ORE, ItemIds.AMETHYST)

/** What the cat brings the morning after a care day (CTL-907): 1 kg of tilapia. */
val CAT_FIND: String = ItemIds.TILAPIA

/** True for what a pet eats (CTL-907): a pet treat, any fish, chicken meat or pork. */
fun isPetFood(itemId: String): Boolean {
    val item = Catalog.all.firstOrNull { it.id == itemId } ?: return false
    return item.category == ItemCategory.PET_FOOD ||
        item.category == ItemCategory.FISH ||
        itemId == ItemIds.CHICKEN_MEAT ||
        itemId == ItemIds.PORK
}

/** [name] as a pet keeps it ([Names.clean]), or [kind]'s [PetKind.defaultName] when it can't be used. */
internal fun petName(kind: PetKind, name: String): String =
    if (Names.problem(name) == null) Names.clean(name) else kind.defaultName

/** A new pet of [kind] named [name] that came home on [day]: it comes with a pet bed in the box. */
internal fun Player.withNewPet(kind: PetKind, name: String, day: Int): Player {
    val box = furniture.box
    return copy(
        pet = Pet(kind, petName(kind, name), lastCaredOn = day),
        strayOffer = null,
        furniture = furniture.copy(box = box + (FurnitureKind.PET_BED to (box[FurnitureKind.PET_BED] ?: 0) + 1)),
    )
}

/** The day [today] ([GameDate.day]) as this player's play day: 1 on the day they joined ([Player.joinedDay]). */
internal fun Player.playDay(today: Int): Int = today - joinedDay + 1

/** [Action.BuyPetTreat]: [amount] pet treats at the cooperative's animals counter, after inflation ([MoneyFlow.PETS]). */
internal fun GameState.buyPetTreat(actor: String, amount: Long): Outcome {
    val player = player(actor)
    val price = inflated(tunables.pets.treatPesos) * amount
    return when {
        amount < 1 -> reject(Rejection.InvalidQuantity(amount))

        !tunables.cooperativeOpen(player.clock) -> reject(Rejection.CooperativeClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, inventory = it.inventory.add(ItemIds.PET_TREAT, amount, date))
                .flow(MoneyFlow.PETS, -price)
        }
    }
}

/**
 * Why [player] can't care for the pet with one [itemId] of [quality] (CTL-907), or null when they can (the clock is
 * [spend]'s: [Rejection.TooLate]).
 */
fun GameState.careRefusal(player: Player, itemId: String, quality: Quality): Rejection? {
    val pet = player.pet ?: return Rejection.NoPet
    return when {
        pet.atPilar -> Rejection.PetAway(pet.name)
        pet.caredOn == date.day -> Rejection.CaredToday(pet.name)
        !isPetFood(itemId) -> Rejection.NotFood(itemId)
        player.inventory.countOf(itemId, quality) < 1 -> Rejection.NotInBag(itemId, quality)
        else -> null
    }
}

/**
 * [Action.CarePet]: beside the pet (the screen sends it there), one [itemId] of [quality] from the bag (oldest
 * first), [PetTunables.careMinutes] on the clock, no stamina; once a day. The morning after, the pet may find
 * something ([withPetMornings]).
 */
internal fun GameState.carePet(actor: String, itemId: String, quality: Quality): Outcome {
    val player = player(actor)
    careRefusal(player, itemId, quality)?.let { return reject(it) }
    return spend(Cost(tunables.pets.careMinutes, 0), actor) {
        it.copy(inventory = it.inventory.takeOfQuality(itemId, quality, 1), pet = it.pet!!.cared(date.day))
    }
}

private fun Pet.cared(day: Int): Pet = copy(caredOn = day, lastCaredOn = day, atPilar = false)

/** [Action.AdoptStray]: the stray offered ([Player.strayOffer]) becomes the pet, named [name], with a pet bed. */
internal fun GameState.adoptStray(actor: String, name: String): Outcome {
    val player = player(actor)
    val kind = player.strayOffer ?: return reject(Rejection.NoStray)
    Names.problem(name)?.let { return reject(Rejection.BadPetName(it)) }
    return Outcome(updatePlayer(actor) { it.withNewPet(kind, name, date.day).copy(strayAnswered = true) })
}

/** [Action.DeclineStray]: the stray goes; no other comes ([Player.strayAnswered]). */
internal fun GameState.declineStray(actor: String): Outcome {
    if (player(actor).strayOffer == null) return reject(Rejection.NoStray)
    return Outcome(updatePlayer(actor) { it.copy(strayOffer = null, strayAnswered = true) })
}

/**
 * [Action.BringPetHome]: talking to Grandma Pilar, one pet treat (any quality, the oldest) takes the pet home from
 * her; it counts as the day's care, so it takes [PetTunables.careMinutes] as care does.
 */
internal fun GameState.bringPetHome(actor: String): Outcome {
    val player = player(actor)
    val pet = player.pet ?: return reject(Rejection.NoPet)
    presentVillager(PILAR) ?: return reject(Rejection.NotHere(PILAR))
    return when {
        !pet.atPilar -> reject(Rejection.PetNotAway(pet.name))

        player.inventory.count(ItemIds.PET_TREAT) < 1 -> reject(Rejection.NotInBag(ItemIds.PET_TREAT, Quality.NORMAL))

        else -> spend(Cost(tunables.pets.careMinutes, 0), actor) {
            it.copy(inventory = it.inventory.take(ItemIds.PET_TREAT, 1).first, pet = pet.cared(date.day))
        }
    }
}

/** Grandma Pilar's villager id: a neglected pet stays with her. */
private const val PILAR = "pilar"

/**
 * The night's neglect (CTL-907, the INCIDENTS step): every pet home that went [PetTunables.neglectDays] nights
 * without care, tonight's included, goes to Grandma Pilar. Returns the state and the players whose pet went.
 */
internal fun GameState.neglectedPetsAway(): Pair<GameState, List<Player>> {
    val gone = players.filter { player ->
        val pet = player.pet
        pet != null && !pet.atPilar && date.day - pet.lastCaredOn >= tunables.pets.neglectDays
    }
    if (gone.isEmpty()) return this to emptyList()
    val ids = gone.map { it.id }.toSet()
    val after = copy(players = players.map { if (it.id in ids) it.copy(pet = it.pet!!.copy(atPilar = true)) else it })
    return after to gone
}

/**
 * The pets' morning (CTL-907), after the chores: a pet home that was cared for yesterday finds something at
 * [PetTunables.findChancePercent] ([petFind], into the bag and [MorningSummary.petFind]); a human with no pet, no
 * stray offered and none answered gets one ([Player.strayOffer], [strayKind]) from their [PetTunables.strayDay]-th
 * play day on (a migrated save's player too, the first morning after that day).
 */
internal fun GameState.withPetMornings(): GameState = copy(
    players = players.map { player ->
        val pet = player.pet
        when {
            pet != null -> {
                val find = if (!pet.atPilar && pet.caredOn == date.day - 1) petFind(player.id, pet.kind) else null
                if (find == null) {
                    player
                } else {
                    player.copy(
                        inventory = player.inventory.add(find, 1, date),
                        morning = (player.morning ?: MorningSummary(date)).copy(petFind = find),
                    )
                }
            }

            player.human && player.strayOffer == null && !player.strayAnswered &&
                player.playDay(date.day) >= tunables.pets.strayDay -> player.copy(strayOffer = strayKind(player.id))

            else -> player
        }
    },
)

/**
 * What [actor]'s pet of [kind] finds this morning, or null (CTL-907): at [PetTunables.findChancePercent], a dog one of
 * [DOG_FINDS] (equal odds), a cat [CAT_FIND]. Its own stream: the world seed, the day and the player.
 */
fun GameState.petFind(actor: String, kind: PetKind): String? {
    val random = SeededRandom(mix(mix(mix(worldSeed, FIND_STREAM), date.day), petSalt(actor)))
    if (random.nextInt(0, 100) >= tunables.pets.findChancePercent) return null
    return when (kind) {
        PetKind.DOG -> DOG_FINDS[random.nextInt(0, DOG_FINDS.size)]
        PetKind.CAT -> CAT_FIND
    }
}

/** The stray that comes to [actor] (CTL-907): a cat or a dog from its own stream (the world seed and the player). */
fun GameState.strayKind(actor: String): PetKind =
    PetKind.entries[SeededRandom(mix(mix(worldSeed, STRAY_STREAM), petSalt(actor))).nextInt(0, PetKind.entries.size)]

private fun petSalt(id: String): Int = id.fold(PET_SALT) { h, c -> h * 31 + c.code }

/** Salts for the pet's own streams (CTL-907). */
private const val FIND_STREAM = 0x0FE7_F14D
private const val STRAY_STREAM = 0x057A_4A75
private const val PET_SALT = 0x0BE7_5A17
