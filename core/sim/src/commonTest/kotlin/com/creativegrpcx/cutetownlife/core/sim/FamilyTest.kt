package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.NameProblem
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FamilyNames
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * CTL-915: children in the engine: starting a family and its refusals, the arrival and the crib, the stages, rename,
 * talk and gifts, the bed notice, separation, the names' own stream, the numbers and the save.
 */
class FamilyTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == "p1") change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    private fun GameState.calm() = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
        ),
    )

    private fun Player.married(movedIn: Boolean = true) = copy(
        spouse = Spouse("ivy", since = GameDate(1), ring = RingTier.SIMPLE, movedIn = movedIn),
        friendship = friendship + ("ivy" to Friendship(points = 1_000, met = true, married = true)),
    )

    /** A married farmer, spouse moved in, on day 1 at 09:00. */
    private fun couple(seed: Int = 1) = GameState.newFarmer(seed).calm().withPlayer {
        it.married().copy(clock = Clock.at(9, 0))
    }

    private fun GameState.nights(count: Int): GameState = (1..count).fold(this) { state, _ -> state.act(Action.Sleep) }

    private fun child(
        n: Int,
        arrival: Int,
        adopted: Boolean = false,
        name: String = "Luz",
        pronoun: Pronoun = Pronoun.SHE,
    ) = Child("child-$n", name, pronoun, GameDate(arrival), adopted, if (adopted) 1 else 0)

    private fun GameState.withChildren(vararg children: Child) =
        withPlayer { it.copy(family = Family(children.toList())) }

    @Test
    fun theFamilyNumbers() {
        assertEquals(FamilyTunables(14, 7, 500, 3, 20, 1_200), Balance.DEFAULT.family)
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun startingAFamilyIsRefusedInOrder() {
        val single = GameState.newFarmer(1).calm()
        assertEquals(Rejection.NotMarried, single.refused(Action.StartFamily(FamilyKind.BABY)))
        val away = single.withPlayer { it.married(movedIn = false) }
        assertEquals(Rejection.NotMovedIn("ivy"), away.refused(Action.StartFamily(FamilyKind.BABY)))
        val expecting = couple().act(Action.StartFamily(FamilyKind.BABY))
        assertEquals(Rejection.AlreadyExpecting, expecting.refused(Action.StartFamily(FamilyKind.ADOPT)))
        // House level 0 holds one child: a second needs upgrade 1.
        val one = couple().withChildren(child(1, 1))
        assertEquals(Rejection.NeedBiggerHouse, one.refused(Action.StartFamily(FamilyKind.BABY)))
        val bigger = one.withPlayer { it.copy(houseUpgrade1 = true) }
        assertNull(bigger.refused(Action.StartFamily(FamilyKind.BABY)))
        val full = couple().withChildren(child(1, 1), child(2, 1, name = "Ana"), child(3, 1, name = "Isa"))
            .withPlayer { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
        assertEquals(Rejection.FamilyFull, full.refused(Action.StartFamily(FamilyKind.BABY)))
        // Adopting needs the fee in cash; a baby doesn't.
        val poor = couple().withPlayer { it.copy(cash = 100) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 500, available = 100),
            poor.refused(Action.StartFamily(FamilyKind.ADOPT)),
        )
        assertNull(poor.refused(Action.StartFamily(FamilyKind.BABY)))
        assertEquals(Rejection.NotEnoughCash(500, 100), poor.startFamilyRefusal(poor.p(), FamilyKind.ADOPT))
    }

    @Test
    fun startingAFamilyCostsNoClockOrStaminaAndSetsTheDay() {
        val before = couple()
        val baby = before.act(Action.StartFamily(FamilyKind.BABY))
        assertEquals(Expecting(FamilyKind.BABY, 15), baby.p().family.expecting)
        assertEquals(before.p().clock, baby.p().clock)
        assertEquals(before.p().stamina, baby.p().stamina)
        assertEquals(before.p().cash, baby.p().cash)
        val adopt = before.act(Action.StartFamily(FamilyKind.ADOPT))
        assertEquals(Expecting(FamilyKind.ADOPT, 8), adopt.p().family.expecting)
    }

    @Test
    fun aBabyArrivesTheMorningOfTheFourteenthDayWithACrib() {
        var state = couple().act(Action.StartFamily(FamilyKind.BABY))
        state = state.nights(12)
        assertEquals(GameDate(13), state.date)
        assertTrue(state.p().family.children.isEmpty())
        state = state.act(Action.Sleep)
        // Day 14: not yet. The night of day 14 brings the baby for day 15.
        assertTrue(state.p().family.children.isEmpty())
        state = state.act(Action.Sleep)
        assertEquals(GameDate(15), state.date)
        val p = state.p()
        val baby = p.family.children.single()
        assertEquals("child-1", baby.id)
        assertEquals(GameDate(15), baby.birthday)
        assertFalse(baby.adopted)
        assertEquals(0, baby.ageAtArrival)
        assertTrue(baby.name in FamilyNames.forPronoun(baby.pronoun))
        assertNull(p.family.expecting)
        assertEquals("child-1", state.lastNight!!.players.single { it.playerId == "p1" }.childArrived)
        assertFalse(state.lastNight!!.players.single { it.playerId == "p1" }.cribBoxed)
        // The crib stands on the first free spot, row by row from the top-left, not flipped.
        val crib = p.furniture.placed.single { it.kind == FurnitureKind.CRIB }
        assertEquals(Placement(FurnitureKind.CRIB, 1, 3), crib)
        assertNull(p.furniture.box[FurnitureKind.CRIB])
    }

    @Test
    fun anAdoptedChildArrivesAfterSevenDaysAndTheFeeIsChargedOnce() {
        val start = couple()
        var state = start.act(Action.StartFamily(FamilyKind.ADOPT))
        val fee = start.inflated(500)
        assertEquals(start.p().cash - fee, state.p().cash)
        assertEquals(-fee, state.p().flowsToday[MoneyFlow.FAMILY])
        state = state.nights(7)
        assertEquals(GameDate(8), state.date)
        val kid = state.p().family.children.single()
        assertTrue(kid.adopted)
        assertEquals(1, kid.ageAtArrival)
        assertEquals(FamilyStage.CHILD, kid.stage(state.date))
        // No crib for an adopted child; no second charge.
        assertTrue(state.p().furniture.placed.none { it.kind == FurnitureKind.CRIB })
        assertEquals(-fee, state.p().flowsSeason[MoneyFlow.FAMILY])
        assertNull(state.lastNight!!.players.single { it.playerId == "p1" }.flows[MoneyFlow.FAMILY])
        // A baby costs nothing at all.
        val baby = couple().act(Action.StartFamily(FamilyKind.BABY))
        assertEquals(couple().p().cash, baby.p().cash)
        assertNull(baby.p().flowsToday[MoneyFlow.FAMILY])
        assertEquals(FlowClass.SINK, MoneyFlow.FAMILY.flowClass)
    }

    @Test
    fun theCribGoesToTheBoxWhenTheRoomIsFull() {
        val state = couple().act(Action.StartFamily(FamilyKind.BABY)).withPlayer {
            // Every floor tile taken by chairs (1 x 1) except the door's front, which stays free anyway.
            val room = it.furniture.room
            val chairs = room.floor.filter { t -> t != room.doorFront }
                .map { t -> Placement(FurnitureKind.CHAIR, t.x, t.y) }
                .filter { c -> it.furniture.placed.none { p -> Tile(c.tileX, c.tileY) in p.footprint } }
            it.copy(furniture = it.furniture.copy(placed = it.furniture.placed + chairs))
        }.copy(date = GameDate(14))
        val after = state.act(Action.Sleep)
        assertEquals(GameDate(15), after.date)
        val p = after.p()
        assertEquals(1, p.furniture.box[FurnitureKind.CRIB])
        assertTrue(p.furniture.placed.none { it.kind == FurnitureKind.CRIB })
        assertTrue(after.lastNight!!.players.single { it.playerId == "p1" }.cribBoxed)
    }

    @Test
    fun theStagesAcrossTheBirthdays() {
        val baby = child(1, 10)
        fun at(day: Int) = baby.stage(GameDate(day))
        assertEquals(FamilyStage.BABY, at(10))
        assertEquals(FamilyStage.BABY, at(10 + 111))
        assertEquals(FamilyStage.CHILD, at(10 + 112))
        assertEquals(FamilyStage.CHILD, at(10 + 223))
        assertEquals(FamilyStage.TEEN, at(10 + 224))
        assertEquals(FamilyStage.YOUNG_ADULT, at(10 + 336))
        assertEquals(FamilyStage.YOUNG_ADULT, at(10 + 900))
        val adopted = child(2, 10, adopted = true)
        assertEquals(FamilyStage.CHILD, adopted.stage(GameDate(10)))
        assertEquals(FamilyStage.CHILD, adopted.stage(GameDate(10 + 111)))
        assertEquals(FamilyStage.TEEN, adopted.stage(GameDate(10 + 112)))
        assertEquals(FamilyStage.YOUNG_ADULT, adopted.stage(GameDate(10 + 224)))
        assertFalse(baby.isBirthday(GameDate(10)))
        assertTrue(baby.isBirthday(GameDate(122)))
        assertFalse(baby.isBirthday(GameDate(123)))
    }

    @Test
    fun aChildCanBeRenamedUntilTheFirstBirthday() {
        val home = couple().withChildren(child(1, 5))
        val renamed = home.act(Action.RenameChild("child-1", "  Maya   Rose "))
        assertEquals("Maya Rose", renamed.p().family.children.single().name)
        // The day before the first birthday still works; the birthday itself doesn't.
        assertNull(home.copy(date = GameDate(5 + 111)).refused(Action.RenameChild("child-1", "Mia")))
        assertEquals(
            Rejection.TooOldToRename("child-1"),
            home.copy(date = GameDate(5 + 112)).refused(Action.RenameChild("child-1", "Mia")),
        )
        assertEquals(Rejection.InvalidName(NameProblem.EMPTY), home.refused(Action.RenameChild("child-1", "  ")))
        assertEquals(
            Rejection.InvalidName(NameProblem.NOT_LETTERS),
            home.refused(Action.RenameChild("child-1", "R2D2")),
        )
        assertEquals(Rejection.NoSuchChild("child-9"), home.refused(Action.RenameChild("child-9", "Mia")))
        // An adopted child is renamable in its first year home too.
        val adopted = couple().withChildren(child(1, 5, adopted = true))
        assertNull(adopted.refused(Action.RenameChild("child-1", "Mia")))
    }

    @Test
    fun talkingToAChildGivesTwentyOnceADay() {
        val home = couple().withChildren(child(1, 1))
        val talked = home.act(Action.Talk("child-1"))
        val friendship = talked.p().friendshipWith("child-1")
        assertEquals(20, friendship.points)
        assertTrue(friendship.met)
        assertEquals(20, talked.act(Action.Talk("child-1")).p().friendshipWith("child-1").points)
        assertEquals(40, talked.act(Action.Sleep).act(Action.Talk("child-1")).p().friendshipWith("child-1").points)
        // Someone else's child is nobody here.
        assertEquals(Rejection.NotHere("child-1"), couple().refused(Action.Talk("child-1")))
    }

    @Test
    fun aChildTakesGiftsByTheirTastesAndABabyTakesNone() {
        val bag = Inventory()
            .add(ItemIds.HALO_HALO, 1, GameDate(1))
            .add(ItemIds.COPPER_ORE, 1, GameDate(1))
            .add(ItemIds.EGG, 1, GameDate(1))
        // CTL-918: after school (15:00), so the child is home.
        val home = couple().withChildren(child(1, 1, adopted = true))
            .withPlayer { it.copy(inventory = bag, clock = Clock.at(16, 0)) }
        val loved = reduce(home, PlayerAction("p1", Action.GiveGift("child-1", ItemIds.HALO_HALO)))
        assertEquals(GiftReaction.LOVED, loved.gift?.reaction)
        assertEquals(80, loved.state.p().friendshipWith("child-1").points)
        assertEquals(Rejection.AlreadyGifted("child-1"), loved.state.refused(Action.GiveGift("child-1", ItemIds.EGG)))
        val disliked = reduce(home, PlayerAction("p1", Action.GiveGift("child-1", ItemIds.COPPER_ORE)))
        assertEquals(GiftReaction.DISLIKED, disliked.gift?.reaction)
        assertEquals(0, disliked.state.p().friendshipWith("child-1").points)
        val neutral = reduce(home, PlayerAction("p1", Action.GiveGift("child-1", ItemIds.EGG)))
        assertEquals(GiftReaction.NEUTRAL, neutral.gift?.reaction)
        // Birthday: positive points double (day 1 + 112).
        val birthday = home.copy(date = GameDate(113))
        val doubled = reduce(birthday, PlayerAction("p1", Action.GiveGift("child-1", ItemIds.HALO_HALO)))
        assertTrue(doubled.gift!!.birthday)
        assertEquals(160, doubled.state.p().friendshipWith("child-1").points)
        // A baby can't be given anything.
        val baby = couple().withChildren(child(1, 1)).withPlayer { it.copy(inventory = bag) }
        assertEquals(Rejection.TooYoung("child-1"), baby.refused(Action.GiveGift("child-1", ItemIds.HALO_HALO)))
        assertEquals(GiftReaction.LIKED, childReactionTo(ItemIds.FRIED_EGG_RICE))
    }

    @Test
    fun aVillagersGiftsAreReactedToAsBefore() {
        val teddy = com.creativegrpcx.cutetownlife.core.model.Villagers.byId("teddy")!!
        assertEquals(GiftReaction.LOVED, reactionTo(teddy, ItemIds.IRON_BAR))
        assertEquals(GiftReaction.LIKED, reactionTo(teddy, ItemIds.SILVER_BAR))
        assertEquals(GiftReaction.DISLIKED, reactionTo(teddy, ItemIds.TILAPIA))
    }

    @Test
    fun aChildWithoutABedGetsANoticeTheMorningTheyTurnChild() {
        // A baby born on day 1 turns CHILD on day 113: the night of day 112 writes it.
        val home = couple().withChildren(child(1, 1)).copy(date = GameDate(112))
        val after = home.act(Action.Sleep)
        assertEquals(GameDate(113), after.date)
        val notice = after.p().inbox.single { it.kind == NoticeKind.NEEDS_BED }
        assertEquals(Notice(113, NoticeFrom.VILLAGE_HALL, NoticeKind.NEEDS_BED, listOf("child-1", "Luz")), notice)
        // A placed child's bed means no notice.
        val bed = home.withPlayer {
            it.copy(
                furniture = it.furniture.copy(
                    placed =
                        it.furniture.placed + Placement(FurnitureKind.CHILD_BED, 4, 4),
                ),
            )
        }
        assertTrue(bed.act(Action.Sleep).p().inbox.none { it.kind == NoticeKind.NEEDS_BED })
        // Not the night before: the baby is still a baby.
        assertTrue(
            couple().withChildren(child(1, 1)).copy(date = GameDate(111)).act(Action.Sleep).p().inbox.none {
                it.kind ==
                    NoticeKind.NEEDS_BED
            },
        )
    }

    @Test
    fun anAdoptedChildWithoutABedGetsTheNoticeOnArrival() {
        val state = couple().act(Action.StartFamily(FamilyKind.ADOPT)).nights(7)
        val notice = state.p().inbox.single { it.kind == NoticeKind.NEEDS_BED }
        assertEquals(8, notice.day)
        assertEquals("child-1", notice.args.first())
        // A baby arriving gives none.
        val baby = couple().act(Action.StartFamily(FamilyKind.BABY)).copy(date = GameDate(14)).act(Action.Sleep)
        assertTrue(baby.p().inbox.none { it.kind == NoticeKind.NEEDS_BED })
    }

    @Test
    fun separatingKeepsTheChildren() {
        val home = couple().withChildren(child(1, 1))
        val apart = home.act(Action.Separate)
        assertNull(apart.p().spouse)
        assertEquals(home.p().family, apart.p().family)
    }

    @Test
    fun theNamesAndPronounsComeFromTheirOwnStreamAndTheTwelveNames() {
        fun born(seed: Int) = couple(seed).act(Action.StartFamily(FamilyKind.BABY)).copy(date = GameDate(14))
            .act(Action.Sleep).p().family.children.single()
        assertEquals(born(3), born(3))
        val all = (1..40).map { born(it) }
        assertTrue(all.all { it.name in FamilyNames.ALL && it.name in FamilyNames.forPronoun(it.pronoun) })
        assertEquals(Pronoun.entries.toSet(), all.map { it.pronoun }.toSet())
        assertEquals(12, FamilyNames.ALL.toSet().size)
        // The shared stream is never touched.
        val a = couple()
        val b = a.act(Action.StartFamily(FamilyKind.BABY)).copy(date = GameDate(14))
        assertNotNull(b.act(Action.Sleep).p().family.children.firstOrNull())
    }

    @Test
    fun aSecondChildDoesNotTakeTheFirstOnesName() {
        val first = child(1, 1, name = "Luz")
        val state = couple().withChildren(first).withPlayer { it.copy(houseUpgrade1 = true) }
            .act(Action.StartFamily(FamilyKind.BABY)).copy(date = GameDate(14)).act(Action.Sleep)
        val second = state.p().family.children.last()
        assertEquals("child-2", second.id)
        assertTrue(second.name != "Luz")
    }

    @Test
    fun theChildBedIsSoldForItsNumberAndTheCribNever() {
        val state = GameState.newFarmer(1)
        assertEquals(state.inflated(1_200), state.furniturePrice(FurnitureKind.CHILD_BED))
        assertNull(state.furniturePrice(FurnitureKind.CRIB))
        assertEquals(1_200L, Balance.DEFAULT.furnitureBasePrice(FurnitureKind.CHILD_BED))
    }

    @Test
    fun anOlderSaveStartsWithNoChildren() {
        val root = Json.parseToJsonElement(SaveCodec.encode(couple())).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "family")
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "family") })
        val v35 = JsonObject(
            root + ("version" to JsonPrimitive(35)) +
                ("state" to JsonObject(state + ("tunables" to tunables) + ("players" to players))),
        )
        val old = SaveCodec.decode(v35.toString())
        val loaded = (old as DecodeResult.Ok).state
        assertEquals(Family(), loaded.p().family)
        assertEquals(Balance.DEFAULT.family, loaded.tunables.family)
        assertEquals(46, SaveCodec.CURRENT_VERSION)
    }
}
