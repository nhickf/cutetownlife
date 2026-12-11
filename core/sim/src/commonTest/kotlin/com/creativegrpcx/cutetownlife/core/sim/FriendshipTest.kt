package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-862: villagers' tastes, talk and gifts, friendship points and hearts, birthdays. */
class FriendshipTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    /** Rainy 11 is Mel's birthday; Dry 3 (day 3) is nobody's. */
    private val melsBirthday = GameDate(28 + 11)

    private fun farmerOn(day: Int = 3) = GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(day))
        .withPlayer {
            it.copy(
                inventory = Inventory.of(
                    ItemIds.TOMATO to 5L,
                    ItemIds.CLAY to 3L,
                    ItemIds.FRUIT_SHAKE to 2L,
                    ItemIds.BAIT to 2L,
                    on = GameDate(1),
                ).add(ItemIds.TOMATO, 2, GameDate(2), Quality.GOLD),
            )
        }

    private fun villager(id: String) = Villagers.byId(id)!!

    private fun Player.points(id: String) = friendshipWith(id).points

    @Test
    fun eachPresentVillagersReactions() {
        fun check(id: String, itemId: String, expected: GiftReaction, quality: Quality = Quality.NORMAL) =
            assertEquals(expected, reactionTo(villager(id), itemId, quality), "$id $itemId $quality")

        check("pilar", ItemIds.JADE, GiftReaction.LOVED)
        check("pilar", ItemIds.AMETHYST, GiftReaction.LIKED) // CTL-963: jade took its place
        check("pilar", ItemIds.RICE, GiftReaction.LIKED) // CTL-924: the sweet rice cake took its place
        check("pilar", ItemIds.SWEET_RICE_CAKE, GiftReaction.LOVED)
        check("pilar", ItemIds.FRIED_EGG_RICE, GiftReaction.LIKED)
        check("pilar", ItemIds.TOMATO, GiftReaction.NEUTRAL)
        check("teddy", ItemIds.IRON_BAR, GiftReaction.LOVED)
        check("teddy", ItemIds.STONE, GiftReaction.LIKED)
        check("teddy", ItemIds.TILAPIA, GiftReaction.DISLIKED)
        check("rudy", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED)
        check("rudy", ItemIds.TOMATO, GiftReaction.LIKED)
        check("rudy", ItemIds.EGG, GiftReaction.NEUTRAL)
        check("carmen", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED)
        check("carmen", ItemIds.CORN, GiftReaction.LIKED)
        check("carmen", ItemIds.STONE, GiftReaction.NEUTRAL)
        check("mel", ItemIds.EGG, GiftReaction.LIKED)
        check("mel", ItemIds.CLAY, GiftReaction.DISLIKED)
        check("ramon", ItemIds.GOLD_BAR, GiftReaction.LOVED)
        // CTL-928: the silver bar, the gold bar's stand-in, is a like now.
        check("ramon", ItemIds.SILVER_BAR, GiftReaction.LIKED)
        check("ramon", ItemIds.COAL, GiftReaction.LIKED)
        check("ramon", ItemIds.TOMATO, GiftReaction.NEUTRAL)
        check("joel", ItemIds.GRILLED_FISH, GiftReaction.LOVED)
        check("joel", ItemIds.QUARTZ, GiftReaction.LIKED)
        check("joel", ItemIds.PUMPKIN, GiftReaction.DISLIKED)
    }

    @Test
    fun theLastSevensTastes() {
        // CTL-920's table: loves, likes and dislikes (stand-ins: bibingka, the fruit shake, amethyst and quartz).
        val table = listOf(
            Triple("rosa", ItemIds.BIBINGKA, GiftReaction.LIKED), // CTL-924: the sweet rice cake took its place
            Triple("rosa", ItemIds.SWEET_RICE_CAKE, GiftReaction.LOVED),
            Triple("rosa", ItemIds.RICE, GiftReaction.LIKED),
            Triple("rosa", ItemIds.VEGETABLE_STEW, GiftReaction.LIKED),
            Triple("rosa", ItemIds.COPPER_ORE, GiftReaction.DISLIKED),
            Triple("rosa", ItemIds.IRON_ORE, GiftReaction.DISLIKED),
            Triple("rosa", ItemIds.COAL, GiftReaction.DISLIKED),
            Triple("rosa", ItemIds.SILVER_ORE, GiftReaction.NEUTRAL),
            Triple("rosa", ItemIds.HALO_HALO, GiftReaction.LIKED),
            Triple("ben", ItemIds.BRAISED_PORK, GiftReaction.LOVED),
            Triple("ben", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED),
            Triple("ben", ItemIds.PORK, GiftReaction.LIKED),
            Triple("ben", ItemIds.PORK_BBQ, GiftReaction.LIKED),
            Triple("ben", ItemIds.PUMPKIN, GiftReaction.DISLIKED),
            Triple("ben", ItemIds.TOMATO, GiftReaction.NEUTRAL),
            Triple("lita", ItemIds.CHICKEN_SOUP, GiftReaction.LOVED),
            Triple("lita", ItemIds.VEGETABLE_STEW, GiftReaction.LIKED),
            Triple("lita", ItemIds.GRILLED_FISH, GiftReaction.LIKED),
            Triple("lita", ItemIds.EGG, GiftReaction.LIKED),
            Triple("lita", ItemIds.FRIED_EGG_RICE, GiftReaction.DISLIKED),
            Triple("lita", ItemIds.PORK_BBQ, GiftReaction.DISLIKED),
            Triple("lita", ItemIds.BIBINGKA, GiftReaction.LIKED),
            Triple("tomas", ItemIds.GRILLED_FISH, GiftReaction.LOVED),
            Triple("tomas", ItemIds.TILAPIA, GiftReaction.LIKED),
            Triple("tomas", ItemIds.PORK, GiftReaction.LIKED),
            Triple("tomas", ItemIds.HALO_HALO, GiftReaction.DISLIKED),
            Triple("tomas", ItemIds.BIBINGKA, GiftReaction.DISLIKED),
            Triple("tomas", ItemIds.PORK_BBQ, GiftReaction.DISLIKED),
            Triple("tomas", ItemIds.TOMATO, GiftReaction.NEUTRAL),
            Triple("iris", ItemIds.SHELL_FOSSIL, GiftReaction.LOVED),
            Triple("iris", ItemIds.FERN_FOSSIL, GiftReaction.LOVED),
            Triple("iris", ItemIds.AMETHYST, GiftReaction.LIKED),
            Triple("iris", ItemIds.QUARTZ, GiftReaction.LIKED),
            Triple("iris", ItemIds.CHICKEN_SOUP, GiftReaction.LIKED),
            Triple("iris", ItemIds.COAL, GiftReaction.NEUTRAL),
            Triple("joy", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED),
            Triple("joy", ItemIds.HALO_HALO, GiftReaction.LIKED),
            Triple("joy", ItemIds.EGG, GiftReaction.LIKED),
            Triple("joy", ItemIds.COAL, GiftReaction.DISLIKED),
            Triple("joy", ItemIds.TOMATO, GiftReaction.NEUTRAL),
            Triple("nora", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED),
            Triple("nora", ItemIds.GRILLED_FISH, GiftReaction.LIKED),
            Triple("nora", ItemIds.PUTO_BUMBONG, GiftReaction.LIKED),
            Triple("nora", ItemIds.STONE, GiftReaction.NEUTRAL),
        )
        table.forEach { (id, itemId, expected) ->
            assertEquals(expected, reactionTo(villager(id), itemId), "$id $itemId")
        }
        listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora").forEach { id ->
            assertTrue(villager(id).present, id)
            assertTrue(Villagers.ROMANCE.none { it.id == id }, id)
        }
    }

    @Test
    fun theRomanceCandidatesTastes() {
        // CTL-897's table: loves, likes and dislikes; a festival snack is liked unless loved or disliked.
        val table = listOf(
            Triple("dante", ItemIds.TOMATO, GiftReaction.NEUTRAL),
            Triple("dante", ItemIds.STONE, GiftReaction.LIKED),
            Triple("dante", ItemIds.CLAY, GiftReaction.LIKED),
            Triple("dante", ItemIds.IRON_BAR, GiftReaction.LIKED),
            Triple("dante", ItemIds.VEGETABLE_STEW, GiftReaction.LIKED),
            Triple("dante", ItemIds.TILAPIA, GiftReaction.DISLIKED),
            Triple("ivy", ItemIds.CHICKEN_SOUP, GiftReaction.LOVED),
            Triple("ivy", ItemIds.FRIED_EGG_RICE, GiftReaction.LIKED),
            Triple("ivy", ItemIds.EGG, GiftReaction.LIKED),
            Triple("ivy", ItemIds.COAL, GiftReaction.DISLIKED),
            Triple("ivy", ItemIds.STONE, GiftReaction.NEUTRAL),
            Triple("paolo", ItemIds.FRUIT_SHAKE, GiftReaction.LOVED),
            Triple("paolo", ItemIds.BRAISED_PORK, GiftReaction.LIKED),
            Triple("paolo", ItemIds.CLAY, GiftReaction.DISLIKED),
            Triple("paolo", ItemIds.TOMATO, GiftReaction.NEUTRAL),
            Triple("celine", ItemIds.EGG, GiftReaction.LOVED),
            Triple("celine", ItemIds.RICE, GiftReaction.LIKED),
            Triple("celine", ItemIds.CORN, GiftReaction.LIKED),
            Triple("celine", ItemIds.TILAPIA, GiftReaction.DISLIKED),
            Triple("celine", ItemIds.GRILLED_FISH, GiftReaction.NEUTRAL),
            Triple("raf", ItemIds.GRILLED_FISH, GiftReaction.LOVED),
            Triple("raf", ItemIds.TILAPIA, GiftReaction.LIKED),
            Triple("raf", ItemIds.PORK, GiftReaction.LIKED),
            Triple("raf", ItemIds.CLAY, GiftReaction.DISLIKED),
            Triple("mika", ItemIds.JADE, GiftReaction.LOVED),
            Triple("mika", ItemIds.AMETHYST, GiftReaction.LIKED),
            Triple("mika", ItemIds.QUARTZ, GiftReaction.LIKED),
            Triple("mika", ItemIds.COAL, GiftReaction.DISLIKED),
            Triple("mika", ItemIds.TOMATO, GiftReaction.NEUTRAL),
        )
        table.forEach { (id, itemId, expected) ->
            assertEquals(expected, reactionTo(villager(id), itemId), "$id $itemId")
        }
        Villagers.ROMANCE.forEach { assertTrue(it.present, it.id) }
    }

    @Test
    fun theDeepFindsRetireTheStandIns() {
        // CTL-963: jade, gold ore and the fossils exist now; the stand-ins became likes.
        val table = listOf(
            Triple("pilar", ItemIds.JADE, GiftReaction.LOVED),
            Triple("pilar", ItemIds.AMETHYST, GiftReaction.LIKED),
            Triple("mika", ItemIds.JADE, GiftReaction.LOVED),
            Triple("mika", ItemIds.AMETHYST, GiftReaction.LIKED),
            Triple("iris", ItemIds.SHELL_FOSSIL, GiftReaction.LOVED),
            Triple("iris", ItemIds.FERN_FOSSIL, GiftReaction.LOVED),
            Triple("iris", ItemIds.AMETHYST, GiftReaction.LIKED),
            Triple("iris", ItemIds.QUARTZ, GiftReaction.LIKED),
            Triple("ramon", ItemIds.GOLD_BAR, GiftReaction.LOVED),
            Triple("ramon", ItemIds.GOLD_ORE, GiftReaction.LIKED),
            // DEFAULT_LIKES has jade; a dislike still wins, and the fossils are nobody else's.
            Triple("teddy", ItemIds.JADE, GiftReaction.LIKED),
            Triple("rudy", ItemIds.JADE, GiftReaction.LIKED),
            Triple("rudy", ItemIds.SHELL_FOSSIL, GiftReaction.NEUTRAL),
            Triple("rudy", ItemIds.GOLD_ORE, GiftReaction.NEUTRAL),
        )
        table.forEach { (id, itemId, expected) ->
            assertEquals(expected, reactionTo(villager(id), itemId), "$id $itemId")
        }
        listOf(ItemIds.JADE, ItemIds.GOLD_ORE, ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL).forEach {
            assertEquals(GiftReaction.DISLIKED, childReactionTo(it), "a child dislikes $it")
        }
    }

    @Test
    fun melLovesAnyCropOfGoldQualityOnly() {
        val mel = villager("mel")
        assertEquals(GiftReaction.LOVED, reactionTo(mel, ItemIds.TOMATO, Quality.GOLD))
        assertEquals(GiftReaction.LOVED, reactionTo(mel, ItemIds.PUMPKIN, Quality.GOLD))
        assertEquals(GiftReaction.NEUTRAL, reactionTo(mel, ItemIds.TOMATO, Quality.SILVER))
        assertEquals(GiftReaction.NEUTRAL, reactionTo(mel, ItemIds.TOMATO, Quality.NORMAL))
        // An egg isn't a crop: gold or not, she likes it.
        assertEquals(GiftReaction.LIKED, reactionTo(mel, ItemIds.EGG, Quality.GOLD))
    }

    @Test
    fun talkingMeetsAndGivesPointsOnlyOnceADay() {
        val talked = farmerOn().act(Action.Talk("teddy"))
        assertTrue(talked.player.friendshipWith("teddy").met)
        assertEquals(20, talked.player.points("teddy"))
        assertEquals(3, talked.player.friendshipWith("teddy").talkedOn)

        val again = talked.act(Action.Talk("teddy"))
        assertEquals(20, again.player.points("teddy"))

        val tomorrow = again.copy(date = GameDate(4)).act(Action.Talk("teddy"))
        assertEquals(40, tomorrow.player.points("teddy"))
        // Talking costs no time or stamina.
        assertEquals(farmerOn().player.clock, tomorrow.player.clock)
        assertEquals(farmerOn().player.stamina, tomorrow.player.stamina)
    }

    @Test
    fun aGiftGivesItsReactionsPointsAndLeavesTheBag() {
        val state = farmerOn()
        val outcome = reduce(state, Action.GiveGift("rudy", ItemIds.TOMATO))
        assertNull(outcome.rejection)
        val player = outcome.state.player
        assertEquals(45, player.points("rudy"))
        assertEquals(6L, player.inventory.count(ItemIds.TOMATO))
        // The normal tomatoes went, the gold ones stayed.
        assertEquals(
            2L,
            player.inventory.batches.getValue(ItemIds.TOMATO).single {
                it.quality == Quality.GOLD
            }.quantity,
        )
        val friendship = player.friendshipWith("rudy")
        assertTrue(friendship.met)
        assertEquals(3, friendship.giftedOn)
        assertEquals(mapOf(ItemIds.TOMATO to GiftReaction.LIKED), friendship.seen)
        assertEquals(
            GiftResult(
                "rudy",
                ItemIds.TOMATO,
                GiftReaction.LIKED,
                45,
                heartsBefore = 0,
                heartsAfter = 0,
                birthday = false,
            ),
            outcome.gift,
        )
        assertEquals(state.player.clock, player.clock)
    }

    @Test
    fun oneGiftAVillagerADay() {
        val gifted = farmerOn().act(Action.GiveGift("rudy", ItemIds.TOMATO))
        assertEquals(Rejection.AlreadyGifted("rudy"), reduce(gifted, Action.GiveGift("rudy", ItemIds.TOMATO)).rejection)
        // Someone else still can have one today, and Rudy again tomorrow.
        assertNull(reduce(gifted, Action.GiveGift("carmen", ItemIds.FRUIT_SHAKE)).rejection)
        val tomorrow = gifted.copy(date = GameDate(4)).act(Action.GiveGift("rudy", ItemIds.TOMATO))
        assertEquals(90, tomorrow.player.points("rudy"))
    }

    @Test
    fun aBirthdayDoublesAPositiveGiftButNotADislikedOne() {
        val birthday = farmerOn(melsBirthday.day)
        val loved = reduce(birthday, Action.GiveGift("mel", ItemIds.TOMATO, Quality.GOLD))
        assertEquals(160, loved.state.player.points("mel"))
        assertEquals(true, loved.gift?.birthday)
        assertEquals(GiftReaction.LOVED, loved.gift?.reaction)
        assertEquals(1, loved.gift?.heartsAfter)

        val neutral = reduce(birthday, Action.GiveGift("mel", ItemIds.TOMATO))
        assertEquals(40, neutral.state.player.points("mel"))

        val fond = birthday.withPlayer { it.copy(friendship = mapOf("mel" to Friendship(points = 500))) }
        val disliked = reduce(fond, Action.GiveGift("mel", ItemIds.CLAY))
        assertEquals(400, disliked.state.player.points("mel"))
        assertEquals(-100, disliked.gift?.pointsChange)
        assertEquals(5, disliked.gift?.heartsBefore)
        assertEquals(4, disliked.gift?.heartsAfter)

        // The day before, the same loved gift is 80.
        val eve = reduce(farmerOn(melsBirthday.day - 1), Action.GiveGift("mel", ItemIds.TOMATO, Quality.GOLD))
        assertEquals(80, eve.state.player.points("mel"))
        assertEquals(false, eve.gift?.birthday)
    }

    @Test
    fun pointsStayBetween0And1000() {
        val low = reduce(farmerOn(), Action.GiveGift("mel", ItemIds.CLAY))
        assertEquals(0, low.state.player.points("mel"))
        assertEquals(0, low.gift?.pointsChange)

        val high = farmerOn().withPlayer { it.copy(friendship = mapOf("rudy" to Friendship(points = 990, met = true))) }
        val loved = reduce(high, Action.GiveGift("rudy", ItemIds.FRUIT_SHAKE))
        assertEquals(1_000, loved.state.player.points("rudy"))
        assertEquals(10, loved.gift?.pointsChange)
        assertEquals(9, loved.gift?.heartsBefore)
        assertEquals(10, loved.gift?.heartsAfter)
        assertEquals(1_000, loved.state.act(Action.Talk("rudy")).player.points("rudy"))
    }

    @Test
    fun everyRefusal() {
        val state = farmerOn()
        // CTL-920: all twenty stand in the world, so only an unknown id is not here.
        assertNull(reduce(state, Action.Talk("rosa")).rejection)
        assertEquals(Rejection.NotHere("nobody"), reduce(state, Action.Talk("nobody")).rejection)
        assertEquals(Rejection.NotHere("nobody"), reduce(state, Action.GiveGift("nobody", ItemIds.TOMATO)).rejection)
        assertEquals(Rejection.CantGive(ItemIds.BAIT), reduce(state, Action.GiveGift("mel", ItemIds.BAIT)).rejection)
        assertEquals(
            Rejection.NotInBag(ItemIds.TOMATO, Quality.SILVER),
            reduce(state, Action.GiveGift("mel", ItemIds.TOMATO, Quality.SILVER)).rejection,
        )
        assertEquals(
            Rejection.NotInBag(ItemIds.EGG, Quality.NORMAL),
            reduce(state, Action.GiveGift("mel", ItemIds.EGG)).rejection,
        )
        // A refusal changes nothing.
        assertEquals(state, reduce(state, Action.GiveGift("mel", ItemIds.BAIT)).state)
    }

    @Test
    fun neitherTalkNorGiftsRollAnything() {
        val state = farmerOn()
        val after = state.act(Action.Talk("pilar")).act(Action.GiveGift("pilar", ItemIds.TOMATO))
        assertEquals(state.rngState, after.rngState)
    }

    @Test
    fun aMetVillagersBirthdayIsToldOnItsEve() {
        // The night of Rainy 9 writes the notice dated Rainy 10, Mel's birthday's eve.
        val night = melsBirthday.day - 2
        val met = farmerOn(night).act(Action.Talk("mel")).act(Action.Sleep)
        assertEquals(
            listOf(Notice(melsBirthday.day - 1, NoticeFrom.VILLAGE_HALL, NoticeKind.BIRTHDAY_TOMORROW, listOf("mel"))),
            met.player.inbox.filter { it.kind == NoticeKind.BIRTHDAY_TOMORROW },
        )
        // Not met: no notice; and none the night after (only on the eve).
        val unmet = farmerOn(night).act(Action.Talk("teddy")).act(Action.Sleep)
        assertTrue(unmet.player.inbox.none { it.kind == NoticeKind.BIRTHDAY_TOMORROW })
        val eveNight = farmerOn(night + 1).act(Action.Talk("mel")).act(Action.Sleep)
        assertTrue(eveNight.player.inbox.none { it.kind == NoticeKind.BIRTHDAY_TOMORROW })
    }

    @Test
    fun friendshipAndReputationSurviveASave() {
        val state = farmerOn().act(Action.Talk("mel")).act(Action.GiveGift("rudy", ItemIds.TOMATO))
            .withPlayer { it.copy(reputation = 4) }
            .let { it.copy(tunables = it.tunables.copy(friendship = FriendshipTunables(talk = 25))) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion20SaveLoadsWithNoFriendships() {
        assertEquals(76, SaveCodec.CURRENT_VERSION)
        val state = farmerOn()
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":20")
            .replace(Regex("\"friendship\":\\{[^{}]*(\\{[^{}]*\\}[^{}]*)*\\},?"), "")
            .replace(Regex("\"reputation\":0,?"), "")
            // A version 20 save has no contest numbers either (CTL-867; they carry a "reputation" of their own).
            .replace(Regex("\"contest\":\\{[^{}]*(\\{[^{}]*\\}[^{}]*)*\\},?"), "")
            .replace(",}", "}")
        assertFalse("friendship" in text || "reputation" in text, text)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(20, result.fromVersion)
        assertEquals(state, result.state)
        assertTrue(result.state.players.all { it.friendship.isEmpty() && it.reputation == 0 })
        assertEquals(FriendshipTunables(), result.state.tunables.friendship)
    }
}
