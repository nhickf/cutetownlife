package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-894: heart events at 2, 4, 6, 8 and 10 hearts: when one is due, playing it, its points, once a day, saves. */
class HeartEventsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private val t = Balance.DEFAULT.relationships

    /** A farmer on day 3 with [points] friendship with [villager] and the thresholds [seen] already seen. */
    private fun withPoints(points: Int, villager: String = "teddy", seen: Set<Int> = emptySet()) =
        GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(3)).withPlayer {
            it.copy(friendship = mapOf(villager to Friendship(points = points, met = true, heartEventsSeen = seen)))
        }

    private fun GameState.due(villager: String = "teddy") = tunables.heartEventDue(player, villager)?.hearts

    /** Replies to [villager]'s due event with [better] of its 2 beats answered with the better reply. */
    private fun GameState.replies(better: Int, villager: String = "teddy"): List<Int> {
        val event = assertNotNull(tunables.heartEventDue(player, villager))
        return event.better.mapIndexed { i, b -> if (i < better) b else 1 - b }
    }

    @Test
    fun theDefaults() {
        assertEquals(listOf(2, 4, 6, 8, 10), t.heartEventHearts)
        assertEquals(30, t.heartEventMinutes)
        assertEquals(20, t.heartEventPoints)
        assertEquals(30, t.goodReplyPoints)
        // 2 beats: 20..80 points, at most a loved gift.
        assertEquals(Balance.DEFAULT.friendship.loved, t.heartEventPoints + 2 * t.goodReplyPoints)
    }

    @Test
    fun everyPresentVillagerHasFiveEventsOfTwoBeats() {
        val present = Villagers.ALL.filter { it.present }.map { it.id }
        // CTL-920: all twenty (the seven, the six romance candidates and the last seven).
        assertEquals(20, present.size)
        assertEquals(present.toSet(), HeartEvents.BY_VILLAGER.keys)
        present.forEach { id ->
            val events = HeartEvents.of(id)
            assertEquals(listOf(2, 4, 6, 8, 10), events.map { it.hearts }, id)
            events.forEach { event ->
                assertEquals(id, event.villagerId)
                assertEquals(2, event.beats)
                assertEquals(2, event.better.size)
                assertTrue(event.better.all { it == 0 || it == 1 }, "$event")
            }
        }
        assertTrue(HeartEvents.of("nobody").isEmpty())
        // CTL-920: none of the last seven is a romance candidate; their events are friendship events.
        listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora").forEach { id ->
            assertTrue(Villagers.ROMANCE.none { it.id == id }, id)
            assertEquals(5, HeartEvents.of(id).size, id)
        }
    }

    @Test
    fun aRomanceCandidatesEventIsDueAndPlays() {
        val state = withPoints(200, villager = "ivy")
        assertEquals(2, state.due("ivy"))
        val played = state.act(Action.PlayHeartEvent("ivy", state.replies(better = 2, villager = "ivy")))
        assertEquals(200 + t.heartEventPoints + 2 * t.goodReplyPoints, played.player.friendshipWith("ivy").points)
        assertEquals(setOf(2), played.player.friendshipWith("ivy").heartEventsSeen)
    }

    @Test
    fun whichEventIsDue() {
        // None below 2 hearts.
        assertNull(withPoints(0).due())
        assertNull(withPoints(199).due())
        // The lowest unseen at or below the hearts.
        assertEquals(2, withPoints(200).due())
        assertEquals(4, withPoints(450, seen = setOf(2)).due())
        assertNull(withPoints(399, seen = setOf(2)).due())
        // Jumped two thresholds: the lower first, then the next.
        assertEquals(2, withPoints(480).due())
        assertEquals(4, withPoints(480, seen = setOf(2)).due())
        assertNull(withPoints(480, seen = setOf(2, 4)).due())
        // Ten hearts with all seen but 10.
        assertEquals(10, withPoints(1_000, seen = setOf(2, 4, 6, 8)).due())
        assertNull(withPoints(1_000, seen = setOf(2, 4, 6, 8, 10)).due())
        // Never met, or a villager with no events.
        assertNull(withPoints(500, villager = "mel").due("teddy"))
        assertNull(withPoints(500, villager = "nobody").due("nobody"))
        // CTL-920: the last seven have theirs too.
        assertEquals(2, withPoints(500, villager = "rosa").due("rosa"))
    }

    @Test
    fun pointsForZeroOneOrTwoBetterReplies() {
        listOf(0 to 20, 1 to 50, 2 to 80).forEach { (better, points) ->
            val state = withPoints(210)
            val outcome = reduce(state, Action.PlayHeartEvent("teddy", state.replies(better)))
            assertNull(outcome.rejection)
            val result = assertNotNull(outcome.heartEvent)
            assertEquals(HeartEventResult("teddy", 2, points, 2, 2, better), result)
            assertEquals(210 + points, outcome.state.player.friendshipWith("teddy").points)
            assertEquals((210 + points) / 100, result.heartsAfter)
            assertEquals(setOf(2), outcome.state.player.friendshipWith("teddy").heartEventsSeen)
            assertEquals(3, outcome.state.player.heartEventOn)
        }
    }

    @Test
    fun itTakesHalfAnHourAndNoStamina() {
        val state = withPoints(200).withPlayer { it.copy(clock = Clock.at(17, 0)) }
        val after = state.act(Action.PlayHeartEvent("teddy", state.replies(2))).player
        assertEquals(Clock.at(17, 30), after.clock)
        assertEquals(state.player.stamina, after.stamina)
        assertEquals(state.player.activeMinutesToday + 30, after.activeMinutesToday)
    }

    @Test
    fun theCapApplies() {
        // 9 hearts with 8 unseen: 80 points would pass the 1,000 cap.
        val state = withPoints(990, seen = setOf(2, 4, 6))
        val outcome = reduce(state, Action.PlayHeartEvent("teddy", state.replies(2)))
        assertEquals(8, assertNotNull(outcome.heartEvent).threshold)
        assertEquals(10, outcome.heartEvent!!.pointsChange)
        assertEquals(1_000, outcome.state.player.friendshipWith("teddy").points)
        assertEquals(9, outcome.heartEvent!!.heartsBefore)
        assertEquals(10, outcome.heartEvent!!.heartsAfter)
    }

    @Test
    fun theRefusals() {
        val state = withPoints(480)
        fun refused(s: GameState, action: Action) = reduce(s, action).rejection

        assertEquals(Rejection.NoHeartEventDue("rosa"), refused(state, Action.PlayHeartEvent("rosa", listOf(0, 0))))
        assertEquals(Rejection.NotHere("nobody"), refused(state, Action.PlayHeartEvent("nobody", listOf(0, 0))))
        assertEquals(Rejection.NoHeartEventDue("mel"), refused(state, Action.PlayHeartEvent("mel", listOf(0, 0))))
        assertEquals(Rejection.InvalidReplies(2), refused(state, Action.PlayHeartEvent("teddy", listOf(0))))
        assertEquals(Rejection.InvalidReplies(2), refused(state, Action.PlayHeartEvent("teddy", listOf(0, 0, 1))))
        assertEquals(Rejection.InvalidReplies(2), refused(state, Action.PlayHeartEvent("teddy", listOf(0, 2))))
        assertEquals(Rejection.InvalidReplies(2), refused(state, Action.PlayHeartEvent("teddy", listOf(-1, 0))))
        // The clock rule: 30 minutes must end by 02:00.
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 29)) }
        assertIs<Rejection.TooLate>(refused(late, Action.PlayHeartEvent("teddy", listOf(0, 0))))
        // A refused event changes nothing.
        assertEquals(state, reduce(state, Action.PlayHeartEvent("teddy", listOf(0))).state)
    }

    @Test
    fun oneHeartEventADay() {
        // Teddy's 2 and 4 are both due, and Mel's 2: only one of them today.
        val state = withPoints(480).withPlayer {
            it.copy(friendship = it.friendship + ("mel" to Friendship(points = 300, met = true)))
        }
        val once = state.act(Action.PlayHeartEvent("teddy", listOf(0, 0)))
        assertEquals(4, once.due())
        assertEquals(Rejection.HeartEventToday, reduce(once, Action.PlayHeartEvent("teddy", listOf(0, 0))).rejection)
        assertEquals(Rejection.HeartEventToday, reduce(once, Action.PlayHeartEvent("mel", listOf(0, 0))).rejection)
        // Tomorrow the next one plays.
        val tomorrow = once.act(Action.Sleep)
        assertEquals(GameDate(4), tomorrow.date)
        val next = reduce(tomorrow, Action.PlayHeartEvent("teddy", listOf(1, 1)))
        assertNull(next.rejection)
        assertEquals(4, next.heartEvent!!.threshold)
        assertEquals(setOf(2, 4), next.state.player.friendshipWith("teddy").heartEventsSeen)
    }

    @Test
    fun heartsNeverWaitForAnEvent() {
        // Gifts and talk fill hearts past an unseen threshold as before.
        val state = withPoints(190)
        val talked = state.act(Action.Talk("teddy"))
        assertEquals(210, talked.player.friendshipWith("teddy").points)
        assertFalse(2 in talked.player.friendshipWith("teddy").heartEventsSeen)
    }

    @Test
    fun heartEventsSurviveASave() {
        val state = withPoints(480).act(Action.PlayHeartEvent("teddy", listOf(1, 0)))
            .let { it.copy(tunables = it.tunables.copy(relationships = RelationshipTunables(heartEventMinutes = 45))) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion29SaveLoadsWithNoEventsSeen() {
        assertEquals(44, SaveCodec.CURRENT_VERSION)
        val state = withPoints(480)
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":29")
            .replace(Regex(",\"heartEventsSeen\":\\[[^\\]]*\\]"), "")
            .replace(Regex(",\"heartEventOn\":null"), "")
            .replace(Regex(",\"relationships\":\\{[^{}]*\\}"), "")
        assertFalse("heartEvent" in text || "relationships" in text, text)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(29, result.fromVersion)
        assertEquals(state, result.state)
        assertTrue(result.state.players.all { p -> p.heartEventOn == null })
        assertEquals(emptySet(), result.state.player.friendshipWith("teddy").heartEventsSeen)
        assertEquals(RelationshipTunables(), result.state.tunables.relationships)
    }
}
