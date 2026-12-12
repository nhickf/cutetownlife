package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.math.floor
import kotlinx.serialization.Serializable

/** The livestock numbers ([Tunables.livestock], CTL-609): what a butcher starts with, animals, feed and yields. */
@Serializable
data class LivestockTunables(
    /** A new butcher's cash; the butcher also starts with a coop and pen lease and a meat stall. */
    val butcherStartingCash: Long = 9_000,
    /** Adult laying hens a new butcher starts with, so it has eggs to sell from day 2 (Design Review M11). */
    val butcherStartingHens: Int = 2,
    /** Chickens a leased coop holds. */
    val coopCapacity: Int = 8,
    /**
     * Pigs a leased pen holds. CTL-830: 2 → 4, the butcher's pork is its income and 2 pigs a ~22-day batch held it at
     * ₱924 a day against Roles even's ₱1,212–1,818 (more hens or cheaper feed don't reach it).
     */
    val penCapacity: Int = 4,
    /** The livestock permit, needed to buy animals; a new butcher starts holding it ([withRolePermit]). */
    val livestockPermitPrice: Long = 2_500,
    /** Renewing the livestock permit: charged on the last night of every season, for the next one. */
    val livestockPermitRenewal: Long = 250,
    /** A chick, on sale from day 1. */
    val chickPrice: Long = 120,
    /** A piglet, on sale from Livestock level [pigletLivestockLevel] (Design Review E1: ₱1,000). */
    val pigletPrice: Long = 1_000,
    /** The Livestock level a player needs to buy a piglet. */
    val pigletLivestockLevel: Int = 2,
    /** Animal feed at the cooperative, per kg. */
    val feedPricePerKg: Int = 25,
    /**
     * Grams of feed one kg of corn stands for: 2,000 = 1 kg of corn feeds like 2 kg of feed (CTL-801; CTL-881 raised
     * it from 1,400, the design doc's "Feed corn is richer").
     */
    val cornFeedPermille: Long = 2_000,
    /** The butcher's core perk: feed costs this many percent less. */
    val butcherFeedDiscountPercent: Int = 15,
    /** A chicken eats this much feed a day, in grams (0.2 kg). */
    val chickenFeedGrams: Long = 200,
    /** A pig eats this much feed a day, in grams (2 kg). */
    val pigFeedGrams: Long = 2_000,
    /** Fed days until a chick is an adult that lays (one egg a fed day) and can be butchered. */
    val chickenAdultFedDays: Int = 7,
    /** Fed days until a pig is ready to butcher. */
    val pigReadyFedDays: Int = 21,
    /** An adult hen lays this many eggs on a fed day (not on a typhoon day). */
    val eggsPerHenPerDay: Int = 1,
    /** Butchering an adult chicken yields this much chicken meat (kg). */
    val chickenMeatYield: Long = 1,
    /** Butchering a ready pig yields this much pork (kg), the prototype's tuned value. */
    val porkYield: Long = 32,
)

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
 * [fedToday] is set by [Action.FeedAnimals] and cleared at night, when it moves to [fedYesterday] (CTL-1028, for the
 * regional fair's prize animal). [happiness] runs 0..100. Animals never die.
 */
@Serializable
data class Animal(
    val id: Int,
    val kind: AnimalKind,
    val fedDays: Int = 0,
    val fedToday: Boolean = false,
    val happiness: Int = Balance.DEFAULT.startingHappiness,
    val fedYesterday: Boolean = false,
) {
    /** A chicken that lays, or a pig ready to butcher. */
    fun grown(tunables: Tunables): Boolean = fedDays >= when (kind) {
        AnimalKind.CHICKEN -> tunables.livestock.chickenAdultFedDays
        AnimalKind.PIG -> tunables.livestock.pigReadyFedDays
    }

    /** What it eats a day, in grams. */
    fun feedGrams(tunables: Tunables): Long = when (kind) {
        AnimalKind.CHICKEN -> tunables.livestock.chickenFeedGrams
        AnimalKind.PIG -> tunables.livestock.pigFeedGrams
    }
}

/**
 * What a business permit listed at [price] costs [player]: the worker's first one costs
 * [Tunables.workerFirstPermitPercent] of it (rounded half up), every other one the full price.
 */
fun Tunables.permitPrice(player: Player, price: Long): Long = if (player.role == Role.WORKER &&
    player.permitsBought == 0
) {
    (price * workerFirstPermitPercent + 50) / 100
} else {
    price
}

/** What [kg] of feed costs [player] at the cooperative: ₱25 a kg, 15% less for the butcher, rounded half up once. */
fun Tunables.feedPrice(player: Player, kg: Long): Long {
    val percent = if (player.role == Role.BUTCHER) 100 - livestock.butcherFeedDiscountPercent else 100
    return (kg * livestock.feedPricePerKg * percent + 50) / 100
}

/**
 * A new player whose core role needs a permit starts holding it, free (Design Review E1): the butcher's livestock
 * permit. The season renewal still applies; [Action.BuyPermit] is for a player adding a second role.
 */
fun Player.withRolePermit(): Player = when (role) {
    Role.BUTCHER -> copy(livestockPermit = true)
    Role.FISHER -> copy(fishing = fishing.copy(license = true))
    else -> this
}

internal fun GameState.buyPermit(actor: String): Outcome {
    val player = player(actor)
    if (player.livestockPermit) return reject(Rejection.AlreadyHasPermit)
    val price = livestockPermitPrice(player)
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, livestockPermit = true, permitsBought = it.permitsBought + 1)
            .flow(MoneyFlow.PERMITS, -price)
    }
}

internal fun GameState.buyAnimal(actor: String, kind: AnimalKind): Outcome {
    val player = player(actor)
    if (!player.livestockPermit) return reject(Rejection.NoLivestockPermit)
    if (kind == AnimalKind.PIG && player.level(Skill.LIVESTOCK) < tunables.livestock.pigletLivestockLevel) {
        return reject(Rejection.SkillTooLow(Skill.LIVESTOCK, needed = tunables.livestock.pigletLivestockLevel))
    }
    val room = when (kind) {
        AnimalKind.CHICKEN -> player.coopCapacity
        AnimalKind.PIG -> player.penCapacity
    }
    if (player.animals.count { it.kind == kind } >= room) return reject(Rejection.NoRoom(kind, capacity = room))
    val price = when (kind) {
        AnimalKind.CHICKEN -> tunables.livestock.chickPrice
        AnimalKind.PIG -> tunables.livestock.pigletPrice
    }
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    val id = (player.animals.maxOfOrNull { it.id } ?: 0) + 1
    val animal = Animal(id = id, kind = kind, happiness = tunables.startingHappiness)
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, animals = it.animals + animal).flow(MoneyFlow.ANIMALS, -price)
    }
}

internal fun GameState.buyFeed(actor: String, kg: Long): Outcome {
    val player = player(actor)
    if (kg < 1) return reject(Rejection.InvalidQuantity(kg))
    val price = feedPrice(player, kg)
    if (player.cash < price) return reject(Rejection.NotEnoughCash(needed = price, available = player.cash))
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - price, feedGrams = it.feedGrams + kg * 1_000).flow(MoneyFlow.FEED_AND_SEED, -price)
    }
}

/**
 * Feeds every animal not yet fed today; one action for all of them. The feed stock goes first; what it lacks comes
 * from corn in the inventory (CTL-801: 1 kg of corn = [LivestockTunables.cornFeedPermille] g of feed, whole kilos,
 * oldest first, any grams left over go into the feed stock). Feed first is deliberate: it is already paid for.
 */
internal fun GameState.feedAnimals(actor: String): Outcome {
    val player = player(actor)
    if (player.animals.isEmpty()) return reject(Rejection.NothingToFeed)
    val hungry = player.animals.filter { !it.fedToday }
    if (hungry.isEmpty()) return reject(Rejection.AlreadyFed)
    val needed = hungry.sumOf { it.feedGrams(tunables) }
    val perKg = tunables.livestock.cornFeedPermille
    val cornKg = ((needed - player.feedGrams + perKg - 1) / perKg).coerceAtLeast(0)
    val corn = player.inventory.count(ItemIds.CORN)
    if (corn < cornKg) {
        return reject(Rejection.NotEnoughFeed(neededGrams = needed, availableGrams = player.feedGrams + corn * perKg))
    }
    return spend(tunables.feedAnimalsCost, actor) {
        it.copy(
            feedGrams = it.feedGrams + cornKg * perKg - needed,
            inventory = if (cornKg > 0) it.inventory.take(ItemIds.CORN, cornKg).first else it.inventory,
            animals = it.animals.map { animal -> animal.copy(fedToday = true) },
        ).gainXp(tunables, XpAction.FEED, units = hungry.size)
    }
}

/** The meat [kind] butchers into, and how many units. */
private fun Tunables.meatOf(kind: AnimalKind): Pair<String, Long> = when (kind) {
    AnimalKind.CHICKEN -> ItemIds.CHICKEN_MEAT to livestock.chickenMeatYield
    AnimalKind.PIG -> ItemIds.PORK to livestock.porkYield
}

/** Fed days [animal] still needs to be grown (0 when it is). */
fun Tunables.fedDaysNeeded(animal: Animal): Int = (
    when (animal.kind) {
        AnimalKind.CHICKEN -> livestock.chickenAdultFedDays
        AnimalKind.PIG -> livestock.pigReadyFedDays
    } - animal.fedDays
    ).coerceAtLeast(0)

/**
 * What the butcher shop pays today for a grown animal of [kind] (CTL-315), for the UI before selling: its meat
 * yield × today's wholesale sell price of that meat (the market's stock as it is now) ×
 * [Tunables.liveSaleSharePercent], rounded down to whole pesos. A glut of meat lowers it, a shortage raises it.
 */
fun GameState.livePrice(kind: AnimalKind): Long {
    val (meat, units) = tunables.meatOf(kind)
    val stock = wholesaleStock[meat] ?: Wholesale.normalStock(tunables, population, meat)
    val perUnit = Wholesale.sellPrice(tunables, population, meat, stock, wholesaleSellFactor(meat))
    return floor(units * perUnit * tunables.liveSaleSharePercent / 100).toLong()
}

/**
 * Sells a grown animal live to the butcher shop: paid [livePrice] at once ([MoneyFlow.ANIMAL_SALES]), Livestock XP
 * as for butchering. The animal doesn't add to the meat market's stock.
 */
internal fun GameState.sellAnimal(actor: String, animalId: Int): Outcome {
    val player = player(actor)
    val animal = player.animals.firstOrNull { it.id == animalId } ?: return reject(Rejection.NoSuchAnimal(animalId))
    val needed = tunables.fedDaysNeeded(animal)
    if (needed > 0) return reject(Rejection.StillGrowing(animalId, needed))
    if (animalAtTheFair(actor, animalId)) return reject(Rejection.AtTheFair(animalId))
    if (salesBlocked(actor, animal.kind.meat())) return reject(Rejection.SalesBlocked(animal.kind.meat()))
    val price = livePrice(animal.kind)
    return spend(tunables.liveSaleCost, actor) {
        it.copy(animals = it.animals - animal, cash = it.cash + price).flow(MoneyFlow.ANIMAL_SALES, price)
            .gainXp(tunables, XpAction.BUTCHER).butchered()
    }
}

/** Butchers a grown animal into meat in the inventory (dated today); the animal is gone. */
internal fun GameState.butcher(actor: String, animalId: Int): Outcome {
    val player = player(actor)
    val animal = player.animals.firstOrNull { it.id == animalId } ?: return reject(Rejection.NoSuchAnimal(animalId))
    if (!animal.grown(tunables)) return reject(Rejection.NotGrown(animalId))
    if (animalAtTheFair(actor, animalId)) return reject(Rejection.AtTheFair(animalId))
    val (meat, units) = tunables.meatOf(animal.kind)
    return spend(tunables.butcherCost, actor) {
        it.copy(animals = it.animals - animal, inventory = it.inventory.add(meat, units, on = date))
            .gainXp(tunables, XpAction.BUTCHER).butchered()
    }
}

/** One more animal butchered or sold live, for the first-season goals ([Tally.animalsButchered]). */
private fun Player.butchered(): Player = copy(tally = tally.copy(animalsButchered = tally.animalsButchered + 1))

/**
 * The night for a player's animals on [night]: a fed animal grows a day and gets happier, and an adult chicken
 * lays an egg (dated [night]) unless [lay] is false (a typhoon day); an unfed one gets sadder and produces nothing.
 * Nobody dies.
 */
internal fun Player.animalsOvernight(t: Tunables, night: GameDate, lay: Boolean = true): Player {
    val hens = animals.count { it.fedToday && it.kind == AnimalKind.CHICKEN && it.grown(t) }
    val eggs = if (!lay) 0L else hens.toLong() * t.livestock.eggsPerHenPerDay
    val next = animals.map { animal ->
        if (animal.fedToday) {
            animal.copy(
                fedDays = animal.fedDays + 1,
                fedToday = false,
                fedYesterday = true,
                happiness = (animal.happiness + t.fedDayHappiness).coerceAtMost(Balance.MAX_HAPPINESS),
            )
        } else {
            animal.copy(
                fedYesterday = false,
                happiness = (animal.happiness + t.unfedDayHappiness).coerceAtLeast(0),
            )
        }
    }
    val inventory = if (eggs > 0) inventory.add(ItemIds.EGG, eggs, on = night) else inventory
    return copy(animals = next, inventory = inventory, tally = tally.copy(eggsCollected = tally.eggsCollected + eggs))
        .gainXp(t, XpAction.COLLECT, units = eggs.toInt())
}
