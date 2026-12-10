package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Engagement
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.bandsMakePrice
import com.creativegrpcx.cutetownlife.core.sim.bandsOrderPrice
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.ringMakePrice
import com.creativegrpcx.cutetownlife.core.sim.ringPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.SceneSpeaker
import com.creativegrpcx.cutetownlife.core.ui.movedInLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.proposalScene
import com.creativegrpcx.cutetownlife.core.ui.weddingScene
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The proposal on screen (CTL-904, D-1303): the forge's rings, the propose card and scene, break up, the People app. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProposalViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        human { it.copy(cash = 20_000, stamina = 500) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun hold(itemId: String, count: Long = 1) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date, Quality.NORMAL)) }

    private fun mining5() = human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to 100_000_000L)) }

    private fun ivyAt(hearts: Int) = human {
        val friendship = Friendship(hearts * 100, met = true, talkedOn = engine.date.day)
        it.copy(friendship = it.friendship + ("ivy" to friendship))
    }

    private fun datingIvy() = human { it.copy(partner = Partner("ivy", engine.date)) }

    private fun engagedToIvy(ring: RingTier = RingTier.SIMPLE) =
        human { it.copy(partner = Partner("ivy", engine.date), engaged = Engagement("ivy", ring, engine.date)) }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private suspend fun TestScope.talkingToIvy(): WorldViewModel {
        at(Clock.at(8, 30))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(8, 2)))
        world.onAction(WorldAction.Use)
        assertEquals("ivy", world.ui.talk?.villagerId, "the talk box is open with Ivy")
        game.sent.clear()
        return world
    }

    private fun WorldViewModel.giveRing(itemId: String = ItemIds.SIMPLE_RING) {
        onAction(WorldAction.OpenGift)
        onAction(WorldAction.ChooseGiftTab(GiftTab.Goods))
        onAction(WorldAction.SelectGift(itemId, Quality.NORMAL))
        onAction(WorldAction.GiveSelectedGift)
    }

    private fun WorldViewModel.openForge() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_FORGE))
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseForgeTab(ForgeTab.Jewelry))
    }

    private fun rows() = engine.jewelrySheet(player).rows.associateBy { it.item }

    // The forge's rings and bands.

    @Test
    fun theJewelryTabListsTheRingsAndTheBandsAfterTheBracelet() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openForge()
        val jewelry = assertNotNull(world.ui.smelt?.jewelry)
        assertEquals(
            listOf(
                "Simple ring · ₱3,000",
                "Fine ring · ₱6,000",
                "Make a simple ring",
                "Make the bands",
                "Order the bands · ₱2,500",
            ),
            jewelry.rows.map { it.title },
        )
        assertEquals(listOf("Buy", "Buy", "Make", "Make", "Order"), jewelry.rows.map { it.button.label })
        assertEquals(
            listOf(
                null,
                null,
                "Mining 5 · 1 silver bar + 1 amethyst + ₱300",
                "Mining 5 · 2 silver bars + ₱200",
                "Ready tomorrow morning",
            ),
            jewelry.rows.map { it.detail },
        )
        assertEquals(
            listOf(
                "Item/Engagement ring",
                "Item/Fine ring",
                "Item/Engagement ring",
                "Item/Wedding bands",
                "Item/Wedding bands",
            ),
            jewelry.rows.map { it.sprite },
        )
        assertEquals(pesos(engine.ringPrice(RingTier.SIMPLE)), "₱3,000")
        assertEquals(pesos(engine.ringMakePrice()), "₱300")
        assertEquals(pesos(engine.bandsMakePrice()), "₱200")
        assertEquals(pesos(engine.bandsOrderPrice()), "₱2,500")
        assertTrue(jewelry.rows.first().button.enabled)
    }

    @Test
    fun theReasonsFollowTheEnginesOrder() = runTest {
        at(Clock.at(9, 0))
        // Make a ring: the level, the silver bar, the amethyst, the cash.
        assertEquals("Mining 5", rows().getValue(JewelryItem.MakeRing).button.why)
        assertEquals("Mining 5", rows().getValue(JewelryItem.MakeBands).button.why)
        mining5()
        assertEquals("No silver bar", rows().getValue(JewelryItem.MakeRing).button.why)
        assertEquals("No silver bar", rows().getValue(JewelryItem.MakeBands).button.why)
        hold(ItemIds.SILVER_BAR)
        assertEquals("No amethyst", rows().getValue(JewelryItem.MakeRing).button.why)
        assertEquals("Need 2 silver bars", rows().getValue(JewelryItem.MakeBands).button.why)
        hold(ItemIds.AMETHYST)
        hold(ItemIds.SILVER_BAR)
        assertNull(rows().getValue(JewelryItem.MakeRing).button.why)
        assertNull(rows().getValue(JewelryItem.MakeBands).button.why)
        human { it.copy(cash = 250) }
        assertEquals("Need ₱300", rows().getValue(JewelryItem.MakeRing).button.why)
        assertEquals("Need ₱3,000", rows().getValue(JewelryItem.SimpleRing).button.why)
        assertEquals("Need ₱6,000", rows().getValue(JewelryItem.FineRing).button.why)
        assertEquals("Need ₱2,500", rows().getValue(JewelryItem.OrderBands).button.why)
        assertNull(rows().getValue(JewelryItem.MakeBands).button.why, "the bands cost ₱200")
        assertFalse(rows().getValue(JewelryItem.SimpleRing).button.enabled)

        // The hours come first: a made ring takes 30 min, an errand 10.
        human { it.copy(cash = 20_000) }
        at(Clock.at(16, 25))
        assertNull(rows().getValue(JewelryItem.MakeRing).button.why)
        at(Clock.at(16, 35))
        assertEquals("Closed", rows().getValue(JewelryItem.MakeRing).button.why)
        assertNull(rows().getValue(JewelryItem.SimpleRing).button.why, "an errand still fits")
        at(Clock.at(17, 30))
        rows().values.forEach { assertEquals("Closed", it.button.why) }
    }

    @Test
    fun anOrderWaitingReadsOrderedAndTheOtherRowsStayOpen() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(bandsOrder = engine.date.day) }
        val order = rows().getValue(JewelryItem.OrderBands)
        assertEquals("Ordered", order.button.label)
        assertEquals("Ordered", order.button.why)
        assertFalse(order.button.enabled)
        assertEquals("Ready tomorrow morning", order.detail)
        assertNull(rows().getValue(JewelryItem.SimpleRing).button.why)
    }

    @Test
    fun theButtonsSendTheEnginesActions() = runTest {
        at(Clock.at(9, 0))
        mining5()
        hold(ItemIds.SILVER_BAR, 3)
        hold(ItemIds.AMETHYST)
        val world = world()
        world.openForge()
        val cash = player.cash

        world.onAction(WorldAction.BuyRing(RingTier.SIMPLE))
        assertEquals(Action.BuyRing(RingTier.SIMPLE), game.sent.last())
        assertEquals(1, player.inventory.count(ItemIds.SIMPLE_RING))
        assertEquals(cash - 3_000, player.cash)
        assertEquals("Bought a simple ring", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)

        world.onAction(WorldAction.BuyRing(RingTier.FINE))
        assertEquals(Action.BuyRing(RingTier.FINE), game.sent.last())
        assertEquals(1, player.inventory.count(ItemIds.FINE_RING))
        assertEquals("Bought a fine ring", world.ui.toast?.message)

        world.onAction(WorldAction.MakeRing)
        assertEquals(Action.MakeRing, game.sent.last())
        assertEquals(2, player.inventory.count(ItemIds.SIMPLE_RING))
        assertEquals("Made a simple ring", world.ui.toast?.message)

        world.onAction(WorldAction.MakeBands)
        assertEquals(Action.MakeBands, game.sent.last())
        assertEquals(1, player.inventory.count(ItemIds.WEDDING_BANDS))
        assertEquals(0, player.inventory.count(ItemIds.SILVER_BAR))
        assertEquals("Made the wedding bands", world.ui.toast?.message)

        world.onAction(WorldAction.OrderBands)
        assertEquals(Action.OrderBands, game.sent.last())
        assertNotNull(player.bandsOrder)
        assertEquals("Ordered the wedding bands: ready tomorrow morning", world.ui.toast?.message)
        assertEquals("Ordered", world.ui.smelt?.jewelry?.rows?.last()?.button?.why)

        // A Disabled button sends nothing; it toasts why.
        game.sent.clear()
        world.onAction(WorldAction.OrderBands)
        world.onAction(WorldAction.MakeBands)
        assertTrue(game.sent.isEmpty())
        assertEquals("No silver bar", world.ui.toast?.message)
    }

    // Proposing.

    @Test
    fun theCardComesOnlyForThePartnerAtTenHearts() = runTest {
        hold(ItemIds.SIMPLE_RING, 5)
        datingIvy()
        ivyAt(9)
        val world = talkingToIvy()
        assertFalse(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING))
        world.giveRing()
        assertNull(world.ui.propose, "9 hearts: a plain gift")
        assertTrue(game.sent.last() is Action.GiveGift)
        assertNull(player.engaged)

        // 10 hearts, a partner: the card, nothing sent.
        human { it.copy(friendship = it.friendship + ("ivy" to Friendship(1_000, met = true, talkedOn = 1))) }
        assertTrue(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING))
        assertTrue(engine.proposes(player, "ivy", ItemIds.FINE_RING))
        assertFalse(engine.proposes(player, "ivy", ItemIds.EGG))
        assertFalse(engine.proposes(player, "ivy", ItemIds.FRIENDSHIP_BRACELET))
        val again = world()
        again.onAction(WorldAction.Moved(Tile(8, 2)))
        again.onAction(WorldAction.Use)
        game.sent.clear()
        again.giveRing()
        val card = assertNotNull(again.ui.propose)
        assertEquals("Propose to Ivy?", card.title)
        assertEquals(
            "At 10 hearts Ivy says yes. A finer ring makes a bigger wedding: more guests, more reputation.",
            card.body,
        )
        assertEquals("Propose", card.confirm)
        assertEquals("Not now", card.dismiss)
        assertTrue(game.sent.isEmpty())

        // Not now keeps the picker.
        again.onAction(WorldAction.ConfirmPropose(propose = false))
        assertNull(again.ui.propose)
        assertNotNull(again.ui.gift)
        assertTrue(game.sent.isEmpty())
        assertNull(player.engaged)
    }

    @Test
    fun noCardForANonPartnerOrWhenEngaged() = runTest {
        hold(ItemIds.SIMPLE_RING)
        ivyAt(10)
        assertFalse(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING), "not the partner")
        human { it.copy(partner = Partner("dante", engine.date)) }
        assertFalse(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING), "dating someone else")
        engagedToIvy()
        assertFalse(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING), "already engaged")
        val world = talkingToIvy()
        world.giveRing()
        assertNull(world.ui.propose)
        assertTrue(game.sent.last() is Action.GiveGift)
        assertEquals(0, player.inventory.count(ItemIds.SIMPLE_RING), "given as a plain gift")
        assertNull(world.ui.heartScene, "no proposal scene")
    }

    @Test
    fun aRingToAnotherVillagerIsAPlainGift() = runTest {
        hold(ItemIds.SIMPLE_RING)
        human { it.copy(friendship = it.friendship + ("pilar" to Friendship(1_000, met = true, talkedOn = 1))) }
        assertFalse(engine.proposes(player, "pilar", ItemIds.SIMPLE_RING))
        assertFalse(engine.proposes(player, "ivy", ItemIds.SIMPLE_RING))
    }

    @Test
    fun proposeSendsTheRingThenPlaysTheSceneAndToasts() = runTest {
        hold(ItemIds.FINE_RING)
        datingIvy()
        ivyAt(10)
        val world = talkingToIvy()
        world.giveRing(ItemIds.FINE_RING)
        world.onAction(WorldAction.ConfirmPropose(propose = true))

        assertNull(world.ui.propose)
        assertEquals(Action.GiveGift("ivy", ItemIds.FINE_RING, Quality.NORMAL), game.sent.last())
        assertEquals(1, game.sent.size)
        assertEquals(RingTier.FINE, player.engaged?.ring)
        assertEquals(0, player.inventory.count(ItemIds.FINE_RING))

        val scene = assertNotNull(world.ui.heartScene)
        assertEquals(RingTier.FINE, scene.proposal)
        assertEquals(proposalScene("ivy", RingTier.FINE), scene.scene)
        assertEquals("Ivy", scene.name)
        assertNull(world.ui.talk, "the talk box waits behind the scene")
        assertTrue(world.ui.holdsWalking)
        assertNull(world.ui.toast)

        // The scene's last words come after the closing line.
        val run = HeartSceneRun(scene.scene)
        var steps = 0
        while (run.shown != null) {
            when (run.shown) {
                is SceneShown.Beat -> run.reply(0)
                else -> run.advance()
            }
            steps++
        }
        assertEquals(scene.scene.opening.size + 1 + 1 + scene.scene.after.size, steps)

        game.sent.clear()
        world.onAction(WorldAction.FinishHeartScene(listOf(0)))
        assertTrue(game.sent.isEmpty(), "the gift was sent already: the scene sends nothing")
        assertNull(world.ui.heartScene)
        assertEquals("You and Ivy are engaged", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Emote/Love", talk.reaction?.emote)
        assertEquals("Engaged", talk.bond)
        assertTrue(talk.dating)
    }

    @Test
    fun leavingTheProposalSceneKeepsTheEngagement() = runTest {
        hold(ItemIds.SIMPLE_RING)
        datingIvy()
        ivyAt(10)
        val world = talkingToIvy()
        world.giveRing()
        world.onAction(WorldAction.ConfirmPropose(propose = true))
        world.onAction(WorldAction.Back)
        assertEquals(true, world.ui.heartScene?.leaving)
        world.onAction(WorldAction.ConfirmLeaveScene(leave = true))
        assertNull(world.ui.heartScene)
        assertNotNull(player.engaged)
        assertEquals("You and Ivy are engaged", world.ui.toast?.message)
        assertEquals("Engaged", world.ui.talk?.bond)
    }

    // The scene's after lines and the officiant.

    @Test
    fun afterTheClosingTheAfterLinesShowOneATap() {
        val scene = assertNotNull(proposalScene("ivy", RingTier.SIMPLE))
        val run = HeartSceneRun(scene)
        scene.opening.forEach { run.advance() }
        assertIs<SceneShown.Beat>(run.shown)
        run.reply(1)
        val closing = assertIs<SceneShown.Line>(run.shown)
        assertEquals(scene.closing(listOf(1)), closing.text)
        assertFalse(closing.closing, "the after line still follows")
        assertNull(run.advance())
        val last = assertIs<SceneShown.Line>(run.shown)
        assertEquals(scene.after.single().text, last.text)
        assertTrue(last.closing)
        assertEquals(listOf(1), run.advance())
        assertNull(run.shown)
    }

    @Test
    fun aSceneWithoutAfterLinesEndsAtTheClosing() {
        val scene = assertNotNull(com.creativegrpcx.cutetownlife.core.ui.heartScene("pilar", 2))
        assertTrue(scene.after.isEmpty())
        val run = HeartSceneRun(scene)
        scene.opening.forEach { run.advance() }
        scene.beats.forEach { run.reply(0) }
        assertTrue(assertIs<SceneShown.Line>(run.shown).closing)
        assertNotNull(run.advance())
    }

    @Test
    fun theOfficiantSpeaksTheWeddingsBeatAndLines() {
        val scene =
            assertNotNull(
                weddingScene("ivy", com.creativegrpcx.cutetownlife.core.sim.WeddingPlace.PLAZA, RingTier.SIMPLE),
            )
        assertTrue(scene.hasOfficiant())
        val run = HeartSceneRun(scene)
        scene.opening.forEach {
            assertEquals(SceneSpeaker.OFFICIANT, run.shown?.speaker)
            run.advance()
        }
        val beat = assertIs<SceneShown.Beat>(run.shown)
        assertEquals(SceneSpeaker.OFFICIANT, beat.speaker)
        run.reply(0)
        assertEquals(SceneSpeaker.VILLAGER, run.shown?.speaker, "the partner's vow")
        run.advance()
        assertEquals(SceneSpeaker.OFFICIANT, run.shown?.speaker, "Pilar's last line")
        assertFalse(assertNotNull(proposalScene("ivy", RingTier.SIMPLE)).hasOfficiant())
    }

    // Break up.

    @Test
    fun breakUpIsOnTheDatingAndEngagedProfilesOnly() = runTest {
        human {
            it.copy(
                friendship =
                    it.friendship + ("pilar" to Friendship(300, met = true)) + ("ivy" to Friendship(900, met = true)),
            )
        }
        assertNull(engine.phonePeople(player, PeopleTab.All, "ivy").open?.breakUp)
        datingIvy()
        assertEquals("Break up", engine.phonePeople(player, PeopleTab.All, "ivy").open?.breakUp)
        assertNull(engine.phonePeople(player, PeopleTab.All, "pilar").open?.breakUp)
        engagedToIvy()
        assertEquals("Break up", engine.phonePeople(player, PeopleTab.All, "ivy").open?.breakUp)
        human {
            it.copy(
                partner = null,
                engaged = null,
                spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true),
            )
        }
        assertNull(engine.phonePeople(player, PeopleTab.All, "ivy").open?.breakUp, "separation is CTL-906's")
    }

    @Test
    fun breakUpAsksThenSendsTheAction() = runTest {
        ivyAt(8)
        engagedToIvy()
        val world = world()
        world.onAction(WorldAction.AskBreakUp("ivy"))
        val card = assertNotNull(world.ui.breakUp)
        assertEquals("Break up with Ivy?", card.title)
        assertEquals("You stay friends. The ring is not returned.", card.message)
        assertEquals("Break up", card.confirm)
        assertEquals("Not now", card.dismiss)
        assertTrue(game.sent.isEmpty())

        world.onAction(WorldAction.ConfirmBreakUp(breakUp = false))
        assertNull(world.ui.breakUp)
        assertTrue(game.sent.isEmpty())
        assertNotNull(player.engaged)

        world.onAction(WorldAction.AskBreakUp("ivy"))
        world.onAction(WorldAction.Back)
        assertNull(world.ui.breakUp, "Back answers the card first")
        assertTrue(game.sent.isEmpty())

        world.onAction(WorldAction.AskBreakUp("ivy"))
        world.onAction(WorldAction.ConfirmBreakUp(breakUp = true))
        assertEquals(listOf<Action>(Action.BreakUp), game.sent.toList())
        assertNull(world.ui.breakUp)
        assertNull(player.partner)
        assertNull(player.engaged)
        assertEquals("You and Ivy broke up", world.ui.toast?.message)
        assertEquals(800, player.friendshipWith("ivy").points)
    }

    @Test
    fun noBreakUpCardForSomeoneYouAreNotWith() = runTest {
        val world = world()
        world.onAction(WorldAction.AskBreakUp("ivy"))
        assertNull(world.ui.breakUp)
    }

    // People and the hearts row.

    @Test
    fun thePeopleAppPutsTheSpouseFirstAndNamesTheBond() = runTest {
        human {
            it.copy(
                friendship = it.friendship + ("pilar" to Friendship(300, met = true)) +
                    ("ivy" to Friendship(1_000, met = true)) + ("dante" to Friendship(900, met = true)),
            )
        }
        val none = engine.phonePeople(player, PeopleTab.All, null)
        assertEquals(listOf("pilar", "dante", "ivy"), none.rows.map { it.villagerId })

        human { it.copy(partner = Partner("dante", engine.date)) }
        assertEquals("Dating you", engine.phonePeople(player, PeopleTab.All, null).rows.first().dating)

        human { it.copy(engaged = Engagement("dante", RingTier.SIMPLE, engine.date)) }
        val engaged = engine.phonePeople(player, PeopleTab.All, "dante")
        assertEquals("Engaged", engaged.rows.first().dating)
        assertEquals("Engaged · since Dry 1", engaged.open?.datingLines?.first())

        human {
            it.copy(
                partner = null,
                engaged = null,
                spouse = Spouse("ivy", engine.date, RingTier.FINE, movedIn = true),
            )
        }
        val married = engine.phonePeople(player, PeopleTab.All, "ivy")
        assertEquals(listOf("ivy", "pilar", "dante"), married.rows.map { it.villagerId }, "the spouse first")
        assertEquals("Married · since Dry 1", married.rows.first().dating)
        assertEquals(listOf("Married · since Dry 1", "No chore asked"), married.open?.datingLines)
        assertNull(married.rows.last().dating)
    }

    @Test
    fun theHeartsRowReadsEngagedAndMarried() = runTest {
        ivyAt(10)
        val world = talkingToIvy()
        assertNull(world.ui.talk?.bond)
        datingIvy()
        assertEquals("Dating", world.ui.talk?.bond)
        engagedToIvy()
        assertEquals("Engaged", world.ui.talk?.bond)
        human { it.copy(partner = null, engaged = null, spouse = Spouse("ivy", engine.date, RingTier.SIMPLE)) }
        assertEquals("Married", world.ui.talk?.bond)
    }

    // Moving in.

    @Test
    fun theMorningAfterTheSpouseMovesInSaysSo() = runTest {
        human { it.copy(spouse = Spouse("ivy", engine.date, RingTier.SIMPLE)) }
        val world = world()
        game.act(Action.Sleep)
        assertTrue(player.spouse?.movedIn == true)
        assertEquals(movedInLine("ivy"), world.ui.morning?.today?.first())
        assertEquals("Ivy moved in. Her things are in the house.", world.ui.morning?.today?.first())

        world.onAction(WorldAction.DismissMorning)
        game.act(Action.Sleep)
        assertFalse(movedInLine("ivy") in world.ui.morning?.today.orEmpty(), "only the one morning")
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FORGE = Tile(1, 1)
    }
}
