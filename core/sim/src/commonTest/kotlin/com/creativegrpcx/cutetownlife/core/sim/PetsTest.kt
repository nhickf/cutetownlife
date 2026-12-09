package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CTL-907: the pet in the engine: the choice at a new game, the stray, care and its refusals, the find's own stream
 * and odds, neglect and bringing the pet home, pet treats, the pet bed, the save.
 */
class PetsTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** No storms and no rain, so nights are plain. */
    private fun GameState.calm() = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
        ),
    )

    /** A farmer alone, calm, with no pet. */
    private fun farmer(seed: Int = 1) = GameState.newFarmer(seed).calm()

    /** A farmer with a pet of [kind] that came home on day 1, at [clock], with [bag] in the bag. */
    private fun owner(
        kind: PetKind = PetKind.CAT,
        clock: Clock = Clock.at(9, 0),
        seed: Int = 1,
        bag: Inventory = Inventory(),
    ) = farmer(seed).withPlayer { it.withNewPet(kind, "Mochi", 1).copy(clock = clock, inventory = bag) }

    private fun GameState.nights(count: Int): GameState = (1..count).fold(this) { state, _ -> state.act(Action.Sleep) }

    @Test
    fun thePetsNumbers() {
        assertEquals(PetTunables(40, 5, 10, 7, 3, 300), Balance.DEFAULT.pets)
        val treat = Catalog.item(ItemIds.PET_TREAT)
        assertEquals(40, treat.basePrice)
        assertEquals(30, treat.shelfDays)
        // Never traded: not in the village demand.
        assertFalse(ItemIds.PET_TREAT in Balance.DEFAULT.villageDemand)
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-915, CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun aPetChosenAtANewGameComesWithItsBed() {
        val cat = GameState.newSolo(seed = 1, role = Role.FARMER, pet = PetChoice.CAT, petName = "  Luna  ")
        val human = cat.players.single { it.human }
        assertEquals(Pet(PetKind.CAT, "Luna", caredOn = null, lastCaredOn = 1), human.pet)
        assertEquals(1, human.furniture.box[FurnitureKind.PET_BED])
        // The neighbours never keep pets.
        assertTrue(
            cat.players.filter {
                !it.human
            }.all { it.pet == null && FurnitureKind.PET_BED !in it.furniture.box },
        )

        // A name the rules refuse gives the kind's default.
        val dog = GameState.newSolo(seed = 1, role = Role.WORKER, pet = PetChoice.DOG, petName = "")
        assertEquals("Bantay", dog.p().pet!!.name)
        assertEquals("Mochi", petName(PetKind.CAT, "123"))

        val none = GameState.newSolo(seed = 1, role = Role.FARMER)
        assertNull(none.p().pet)
        assertFalse(FurnitureKind.PET_BED in none.p().furniture.box)
        // Everything else is the world it was.
        assertEquals(none, cat.withPlayer { it.copy(pet = null, furniture = none.p().furniture) })
    }

    @Test
    fun theStrayComesOnThePlayersThirdPlayDay() {
        val start = farmer()
        val day2 = start.nights(1)
        assertNull(day2.p().strayOffer)
        val day3 = day2.nights(1)
        assertEquals(GameDate(3), day3.date)
        assertEquals(start.strayKind("p1"), day3.p().strayOffer)
        // It waits until answered.
        assertEquals(day3.p().strayOffer, day3.nights(2).p().strayOffer)

        // A player who joined on day 5 gets theirs on day 7.
        val late = start.withPlayer { it.copy(joinedDay = 5) }.nights(5)
        assertNull(late.p().strayOffer)
        assertNotNull(late.nights(1).p().strayOffer)

        // A player with a pet, or an AI neighbour, never gets one.
        assertNull(owner().nights(3).p().strayOffer)
        assertNull(start.withPlayer { it.copy(human = false) }.nights(3).p().strayOffer)
    }

    @Test
    fun theStrayKindIsItsOwnStream() {
        val kinds = (1..40).map { seed -> GameState.newFarmer(seed).strayKind("p1") }.toSet()
        assertEquals(PetKind.entries.toSet(), kinds)
        // The game's shared stream doesn't move it.
        val state = farmer(seed = 7)
        assertEquals(state.strayKind("p1"), state.copy(rngState = 12345).strayKind("p1"))
    }

    @Test
    fun adoptingTheStrayMakesItThePetWithABed() {
        val offered = farmer().nights(2)
        val kind = offered.p().strayOffer!!
        val adopted = offered.act(Action.AdoptStray("Kuting"))
        val player = adopted.p()
        assertEquals(Pet(kind, "Kuting", lastCaredOn = 3), player.pet)
        assertNull(player.strayOffer)
        assertTrue(player.strayAnswered)
        assertEquals(1, player.furniture.box[FurnitureKind.PET_BED])
        assertEquals(offered.p().clock, player.clock)

        assertEquals(Rejection.BadPetName(NameProblem.EMPTY), offered.refused(Action.AdoptStray(" ")))
        assertEquals(Rejection.NoStray, adopted.refused(Action.AdoptStray("Again")))
        assertEquals(Rejection.NoStray, farmer().refused(Action.AdoptStray("Early")))
    }

    @Test
    fun decliningTheStrayIsForGood() {
        val offered = farmer().nights(2)
        val declined = offered.act(Action.DeclineStray)
        assertNull(declined.p().strayOffer)
        assertTrue(declined.p().strayAnswered)
        assertNull(declined.nights(5).p().strayOffer)
        assertEquals(Rejection.NoStray, declined.refused(Action.DeclineStray))
    }

    @Test
    fun caringTakesOneFoodFiveMinutesAndNoStamina() {
        val bag = Inventory().add(ItemIds.PET_TREAT, 1, GameDate(1)).add(ItemIds.PET_TREAT, 2, GameDate(1))
        val state = owner(bag = bag)
        val cared = state.act(Action.CarePet(ItemIds.PET_TREAT, Quality.NORMAL))
        val player = cared.p()
        assertEquals(2L, player.inventory.count(ItemIds.PET_TREAT))
        assertEquals(Clock.at(9, 5), player.clock)
        assertEquals(state.p().stamina, player.stamina)
        assertEquals(1, player.pet!!.caredOn)
        assertEquals(1, player.pet!!.lastCaredOn)
        assertEquals(Rejection.CaredToday("Mochi"), cared.refused(Action.CarePet(ItemIds.PET_TREAT)))
        // Once a day: tomorrow again.
        val tomorrow = cared.nights(1).withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertNull(tomorrow.refused(Action.CarePet(ItemIds.PET_TREAT)))
    }

    @Test
    fun petsEatTreatsFishChickenAndPork() {
        val day = GameDate(1)
        listOf(
            ItemIds.PET_TREAT,
            ItemIds.TILAPIA,
            ItemIds.MILKFISH,
            ItemIds.CHICKEN_MEAT,
            ItemIds.PORK,
        ).forEach { food ->
            val state = owner(bag = Inventory().add(food, 2, day))
            assertEquals(1L, state.act(Action.CarePet(food)).p().inventory.count(food), food)
        }
        // The quality asked for, the oldest of it.
        val mixed = Inventory().add(ItemIds.TILAPIA, 1, GameDate(1), Quality.GOLD)
            .add(ItemIds.TILAPIA, 1, GameDate(1))
        val cared = owner(bag = mixed).act(Action.CarePet(ItemIds.TILAPIA, Quality.GOLD)).p().inventory
        assertEquals(0L, cared.countOf(ItemIds.TILAPIA, Quality.GOLD))
        assertEquals(1L, cared.countOf(ItemIds.TILAPIA, Quality.NORMAL))
    }

    @Test
    fun everyCareRefusal() {
        val day = GameDate(1)
        assertEquals(Rejection.NoPet, farmer().refused(Action.CarePet(ItemIds.PET_TREAT)))
        val fed = owner(bag = Inventory().add(ItemIds.PET_TREAT, 1, day).add(ItemIds.EGG, 1, day))
        assertEquals(Rejection.NotFood(ItemIds.EGG), fed.refused(Action.CarePet(ItemIds.EGG)))
        assertEquals(Rejection.NotFood(ItemIds.RICE), fed.refused(Action.CarePet(ItemIds.RICE)))
        assertEquals(Rejection.NotFood("nothing"), fed.refused(Action.CarePet("nothing")))
        assertEquals(
            Rejection.NotInBag(ItemIds.PORK, Quality.NORMAL),
            fed.refused(Action.CarePet(ItemIds.PORK)),
        )
        assertEquals(
            Rejection.NotInBag(ItemIds.PET_TREAT, Quality.GOLD),
            fed.refused(Action.CarePet(ItemIds.PET_TREAT, Quality.GOLD)),
        )
        val away = fed.withPlayer { it.copy(pet = it.pet!!.copy(atPilar = true)) }
        assertEquals(Rejection.PetAway("Mochi"), away.refused(Action.CarePet(ItemIds.PET_TREAT)))
        val late = fed.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 2)) }
        assertEquals(
            Rejection.TooLate(Clock.DAY_LENGTH + 3),
            late.refused(Action.CarePet(ItemIds.PET_TREAT)),
        )
    }

    @Test
    fun theFindIsItsOwnStreamNearTenPercent() {
        val state = owner(kind = PetKind.DOG, seed = 3)
        val days = 1..3_000
        val finds = days.map { state.copy(date = GameDate(it)).petFind("p1", PetKind.DOG) }
        // The same seed finds the same; the game's stream doesn't move it.
        assertEquals(finds, days.map { state.copy(date = GameDate(it), rngState = 99).petFind("p1", PetKind.DOG) })
        val found = finds.filterNotNull()
        assertTrue(found.size in 240..360, "${found.size} finds in ${days.last} mornings")
        // The dog: quartz, copper ore or amethyst, each about a third.
        assertEquals(DOG_FINDS.toSet(), found.toSet())
        DOG_FINDS.forEach { item -> assertTrue(found.count { it == item } in 70..130, item) }
        // The cat: tilapia, on the same mornings (same stream, same chance roll).
        val cat = days.map { state.copy(date = GameDate(it)).petFind("p1", PetKind.CAT) }
        assertEquals(finds.map { it?.let { CAT_FIND } }, cat)
        // Another player rolls their own.
        assertTrue(finds != days.map { state.copy(date = GameDate(it)).petFind("p2", PetKind.DOG) })
    }

    @Test
    fun aCaredPetFindsItTheNextMorning() {
        // A seed whose day 2 morning finds something.
        val seed = (1..500).first {
            owner(kind = PetKind.DOG, seed = it).copy(date = GameDate(2)).petFind("p1", PetKind.DOG) != null
        }
        val treats = Inventory().add(ItemIds.PET_TREAT, 3, GameDate(1))
        val cared = owner(kind = PetKind.DOG, seed = seed, bag = treats).act(Action.CarePet(ItemIds.PET_TREAT))
        val morning = cared.nights(1)
        val find = morning.copy(date = GameDate(2)).petFind("p1", PetKind.DOG)!!
        assertEquals(find, morning.p().morning?.petFind)
        assertEquals(1L, morning.p().inventory.count(find))
        // Not cared yesterday: nothing, even on a finding morning.
        val uncared = owner(kind = PetKind.DOG, seed = seed, bag = treats).nights(1)
        assertNull(uncared.p().morning)
        assertEquals(0L, uncared.p().inventory.count(find))
    }

    @Test
    fun sevenNightsWithoutCareAndThePetStaysWithPilar() {
        val home = owner(bag = Inventory().add(ItemIds.PET_TREAT, 2, GameDate(1)))
            .act(Action.CarePet(ItemIds.PET_TREAT))
        // Cared on day 1; nights 2 to 7 uncared: still home on day 8.
        val day8 = home.nights(7)
        assertEquals(GameDate(8), day8.date)
        assertFalse(day8.p().pet!!.atPilar)
        assertTrue(day8.p().inbox.none { it.kind == NoticeKind.PET_AT_PILAR })
        // The 7th night without care (day 8's): with Pilar on day 9, and a notice.
        val day9 = day8.nights(1)
        assertTrue(day9.p().pet!!.atPilar)
        assertEquals(
            Notice(9, NoticeFrom.VILLAGE_HALL, NoticeKind.PET_AT_PILAR, listOf("Mochi")),
            day9.p().inbox.single { it.kind == NoticeKind.PET_AT_PILAR },
        )
        // Once: no second notice while away.
        assertEquals(1, day9.nights(3).p().inbox.count { it.kind == NoticeKind.PET_AT_PILAR })
    }

    @Test
    fun aTreatBringsThePetHomeFromPilar() {
        // Never cared since it came home on day 1: with Pilar from day 9.
        val away = owner(bag = Inventory().add(ItemIds.PET_TREAT, 1, GameDate(1))).nights(8)
        assertTrue(away.p().pet!!.atPilar)
        val noon = away.withPlayer { it.copy(clock = Clock.at(12, 0)) }
        val back = noon.act(Action.BringPetHome)
        val pet = back.p().pet!!
        assertFalse(pet.atPilar)
        assertEquals(9, pet.caredOn) // counts as today's care
        assertEquals(9, pet.lastCaredOn)
        assertEquals(0L, back.p().inventory.count(ItemIds.PET_TREAT))
        assertEquals(Clock.at(12, 5), back.p().clock)
        assertEquals(Rejection.CaredToday("Mochi"), back.refused(Action.CarePet(ItemIds.TILAPIA)))

        assertEquals(Rejection.PetNotAway("Mochi"), back.refused(Action.BringPetHome))
        assertEquals(Rejection.NoPet, farmer().refused(Action.BringPetHome))
        val noTreat = noon.withPlayer { it.copy(inventory = Inventory()) }
        assertEquals(Rejection.NotInBag(ItemIds.PET_TREAT, Quality.NORMAL), noTreat.refused(Action.BringPetHome))
    }

    @Test
    fun petTreatsAtTheCooperative() {
        val open = farmer().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        val bought = open.act(Action.BuyPetTreat(3))
        val player = bought.p()
        assertEquals(open.p().cash - 120L, player.cash)
        assertEquals(3L, player.inventory.count(ItemIds.PET_TREAT))
        assertEquals(-120L, player.flowsToday[MoneyFlow.PETS])
        assertEquals(FlowClass.SINK, MoneyFlow.PETS.flowClass)
        assertEquals(open.p().clock + Balance.DEFAULT.errandCost.minutes, player.clock)
        // After inflation.
        val dearer = open.copy(priceIndexPermille = 1_100).act(Action.BuyPetTreat(1))
        assertEquals(open.p().cash - 44L, dearer.p().cash)

        assertEquals(Rejection.CooperativeClosed, farmer().refused(Action.BuyPetTreat(1))) // 05:00
        assertEquals(Rejection.InvalidQuantity(0), open.refused(Action.BuyPetTreat(0)))
        val poor = open.withPlayer { it.copy(cash = 50) }
        assertEquals(Rejection.NotEnoughCash(needed = 80, available = 50), poor.refused(Action.BuyPetTreat(2)))
    }

    @Test
    fun thePetBedIsSoldAndPlaced() {
        val shop = farmer().withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertEquals(300L, shop.furniturePrice(FurnitureKind.PET_BED))
        val custom = shop.copy(tunables = shop.tunables.copy(pets = PetTunables(petBedPesos = 450)))
        assertEquals(450L, custom.furniturePrice(FurnitureKind.PET_BED))
        val bought = shop.act(Action.BuyFurniture(FurnitureKind.PET_BED))
        assertEquals(shop.p().cash - 300L, bought.p().cash)
        assertEquals(1, bought.p().furniture.box[FurnitureKind.PET_BED])
        assertEquals(1, FurnitureKind.PET_BED.width)
        assertEquals(1, FurnitureKind.PET_BED.depth)
        assertTrue(FurnitureKind.PET_BED.hasUse)
        val placed = bought.act(Action.PlaceFurniture(FurnitureKind.PET_BED, 1, 4))
        assertEquals(Placement(FurnitureKind.PET_BED, 1, 4), placed.p().furniture.placed.last())
        // Bought, it counts in net worth like other furniture.
        assertEquals(300L, placed.p().furniture.bought(placed.tunables))
    }

    @Test
    fun petsSurviveASave() {
        val state = owner(bag = Inventory().add(ItemIds.PET_TREAT, 1, GameDate(1)))
            .act(Action.CarePet(ItemIds.PET_TREAT))
            .withPlayer { it.copy(strayAnswered = true) }
            .copy(tunables = Balance.DEFAULT.copy(pets = PetTunables(findChancePercent = 25)))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        val offered = farmer().nights(2)
        assertEquals(DecodeResult.Ok(offered, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(offered)))
    }

    @Test
    fun aVersion34SaveLoadsWithNoPetAndGetsTheStray() {
        assertEquals(46, SaveCodec.CURRENT_VERSION)
        // A world on day 10 whose player never had a stray offered.
        val state = farmer().copy(date = GameDate(10))
        val text = SaveCodec.encode(state)
            .replace(
                ",\"pets\":{\"treatPesos\":40,\"careMinutes\":5,\"findChancePercent\":10,\"neglectDays\":7," +
                    "\"strayDay\":3,\"petBedPesos\":300}",
                "",
            )
            .replace(",\"pet\":null,\"strayOffer\":null,\"strayAnswered\":false", "")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":34")
        assertFalse("\"pet" in text)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(34, result.fromVersion)
        assertEquals(state, result.state)
        assertEquals(PetTunables(), result.state.tunables.pets)
        // The first morning after the migration offers the stray (its day passed).
        assertEquals(state.strayKind("p1"), result.state.nights(1).p().strayOffer)
    }
}
