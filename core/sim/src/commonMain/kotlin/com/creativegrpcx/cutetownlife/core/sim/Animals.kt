package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/** The kinds of livestock. Chickens live in a coop, pigs in a pen. */
@Serializable
enum class AnimalKind {
    /** Eats 0.2 kg a day; an adult lays an egg every fed day and butchers into chicken meat. */
    CHICKEN,

    /** Eats 2 kg a day; ready to butcher into pork after 21 fed days. */
    PIG,
}

/**
 * One animal a player keeps. [fedDays] counts the days it was fed (growth only happens on fed days);
 * [fedToday] is set by [Action.FeedAnimals] and cleared at night. [happiness] runs 0..100. Animals never die.
 */
@Serializable
data class Animal(
    val id: Int,
    val kind: AnimalKind,
    val fedDays: Int = 0,
    val fedToday: Boolean = false,
    val happiness: Int = Balance.STARTING_HAPPINESS,
) {
    /** A chicken that lays, or a pig ready to butcher. */
    val grown: Boolean
        get() = fedDays >= when (kind) {
            AnimalKind.CHICKEN -> Balance.CHICKEN_ADULT_FED_DAYS
            AnimalKind.PIG -> Balance.PIG_READY_FED_DAYS
        }

    /** What it eats a day, in grams. */
    val feedGrams: Long
        get() = when (kind) {
            AnimalKind.CHICKEN -> Balance.CHICKEN_FEED_GRAMS
            AnimalKind.PIG -> Balance.PIG_FEED_GRAMS
        }
}

/** What [kg] of feed costs [player] at the cooperative: ₱25 a kg, 15% less for the butcher, rounded half up once. */
fun feedPrice(player: Player, kg: Long): Long {
    val percent = if (player.role == Role.BUTCHER) 100 - Balance.BUTCHER_FEED_DISCOUNT_PERCENT else 100
    return (kg * Balance.FEED_PRICE_PER_KG * percent + 50) / 100
}

internal fun GameState.buyPermit(actor: String): Outcome {
    val player = player(actor)
    if (player.livestockPermit) return reject(Rejection.AlreadyHasPermit)
    val price = Balance.LIVESTOCK_PERMIT_PRICE
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(Balance.ERRAND, actor) {
        it.copy(cash = it.cash - price, livestockPermit = true).flow(MoneyFlow.PERMITS, -price)
    }
}

internal fun GameState.buyAnimal(actor: String, kind: AnimalKind): Outcome {
    val player = player(actor)
    if (!player.livestockPermit) return reject(Rejection.NoLivestockPermit)
    if (kind == AnimalKind.PIG && player.level(Skill.LIVESTOCK) < Balance.PIGLET_LIVESTOCK_LEVEL) {
        return reject(Rejection.SkillTooLow(Skill.LIVESTOCK, needed = Balance.PIGLET_LIVESTOCK_LEVEL))
    }
    val room = when (kind) {
        AnimalKind.CHICKEN -> player.coopCapacity
        AnimalKind.PIG -> player.penCapacity
    }
    if (player.animals.count { it.kind == kind } >= room) return reject(Rejection.NoRoom(kind, capacity = room))
    val price = when (kind) {
        AnimalKind.CHICKEN -> Balance.CHICK_PRICE
        AnimalKind.PIG -> Balance.PIGLET_PRICE
    }
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    val animal = Animal(id = (player.animals.maxOfOrNull { it.id } ?: 0) + 1, kind = kind)
    return spend(Balance.ERRAND, actor) {
        it.copy(cash = it.cash - price, animals = it.animals + animal).flow(MoneyFlow.ANIMALS, -price)
    }
}

internal fun GameState.buyFeed(actor: String, kg: Long): Outcome {
    val player = player(actor)
    if (kg < 1) return reject(Rejection.InvalidQuantity(kg))
    val price = feedPrice(player, kg)
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(Balance.ERRAND, actor) {
        it.copy(cash = it.cash - price, feedGrams = it.feedGrams + kg * 1_000).flow(MoneyFlow.FEED_AND_SEED, -price)
    }
}

/** Feeds every animal not yet fed today, from the feed stock; one action for all of them. */
internal fun GameState.feedAnimals(actor: String): Outcome {
    val player = player(actor)
    if (player.animals.isEmpty()) return reject(Rejection.NothingToFeed)
    val hungry = player.animals.filter { !it.fedToday }
    if (hungry.isEmpty()) return reject(Rejection.AlreadyFed)
    val needed = hungry.sumOf { it.feedGrams }
    if (player.feedGrams <
        needed
    ) {
        return reject(Rejection.NotEnoughFeed(neededGrams = needed, availableGrams = player.feedGrams))
    }
    return spend(Balance.FEED_ANIMALS, actor) {
        it.copy(feedGrams = it.feedGrams - needed, animals = it.animals.map { animal -> animal.copy(fedToday = true) })
            .gainXp(XpAction.FEED)
    }
}

/** Butchers a grown animal into meat in the inventory (dated today); the animal is gone. */
internal fun GameState.butcher(actor: String, animalId: Int): Outcome {
    val player = player(actor)
    val animal = player.animals.firstOrNull { it.id == animalId } ?: return reject(Rejection.NoSuchAnimal(animalId))
    if (!animal.grown) return reject(Rejection.NotGrown(animalId))
    val (meat, units) = when (animal.kind) {
        AnimalKind.CHICKEN -> ItemIds.CHICKEN_MEAT to Balance.CHICKEN_MEAT_YIELD
        AnimalKind.PIG -> ItemIds.PORK to Balance.PORK_YIELD
    }
    return spend(Balance.BUTCHER, actor) {
        it.copy(animals = it.animals - animal, inventory = it.inventory.add(meat, units, on = date))
            .gainXp(XpAction.BUTCHER)
    }
}

/**
 * The night for a player's animals on [night]: a fed animal grows a day and gets happier, and an adult chicken
 * lays an egg (dated [night]) unless [lay] is false (a typhoon day); an unfed one gets sadder and produces nothing.
 * Nobody dies.
 */
internal fun Player.animalsOvernight(night: GameDate, lay: Boolean = true): Player {
    val eggs = if (!lay) 0L else animals.count { it.fedToday && it.kind == AnimalKind.CHICKEN && it.grown }.toLong()
    val next = animals.map { animal ->
        if (animal.fedToday) {
            animal.copy(
                fedDays = animal.fedDays + 1,
                fedToday = false,
                happiness = (animal.happiness + Balance.FED_DAY_HAPPINESS).coerceAtMost(Balance.MAX_HAPPINESS),
            )
        } else {
            animal.copy(happiness = (animal.happiness + Balance.UNFED_DAY_HAPPINESS).coerceAtLeast(0))
        }
    }
    val inventory = if (eggs > 0) inventory.add(ItemIds.EGG, eggs, on = night) else inventory
    return copy(animals = next, inventory = inventory)
}
