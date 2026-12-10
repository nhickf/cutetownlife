package com.creativegrpcx.cutetownlife.core.netplay

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class AnnouncementTest {
    private fun announcement(
        worldName: String = "Bagong Nayon",
        hostName: String = "Nhick",
        players: Int = 2,
        maxPlayers: Int = 4,
        gameVersion: String = "0.1.0",
        password: Boolean = false,
    ) = Announcement("world-1", worldName, hostName, players, maxPlayers, gameVersion, password = password, port = 4040)

    @Test
    fun roundTrips() {
        val one = announcement(password = true)
        assertEquals(one, Announcement.decode(one.encode()))
    }

    @Test
    fun theLargestAnnouncementFitsInADatagram() {
        // Three UTF-8 bytes a character, the most any character takes; every text at its cap.
        val name = "€".repeat(Announcement.MAX_NAME_CHARS)
        val biggest = Announcement(
            worldId = "€".repeat(Announcement.MAX_ID_CHARS),
            worldName = name,
            hostName = name,
            players = 99,
            maxPlayers = 99,
            gameVersion = "€".repeat(Announcement.MAX_VERSION_CHARS),
            protocolVersion = 9_999,
            password = true,
            port = 65_535,
        )
        val size = biggest.encode().size
        assertTrue(size <= MAX_ANNOUNCEMENT_BYTES, "$size bytes")
        assertEquals(biggest, Announcement.decode(biggest.encode()))
        val quotes = announcement(worldName = "\"".repeat(24), hostName = "\\".repeat(24))
        assertTrue(quotes.encode().size <= MAX_ANNOUNCEMENT_BYTES)
        assertEquals(quotes, Announcement.decode(quotes.encode()))
    }

    @Test
    fun aNameTooLongIsRefusedAndFitNameCutsIt() {
        assertFailsWith<IllegalArgumentException> { announcement(worldName = "x".repeat(25)) }
        assertFailsWith<IllegalArgumentException> { announcement(hostName = "a\nb") }
        assertEquals("x".repeat(24), Announcement.fitName("x".repeat(40)))
        assertEquals("ab", Announcement.fitName("a\u0007b"))
        // An emoji is two chars: the cut never leaves half of one.
        assertEquals("x".repeat(23), Announcement.fitName("x".repeat(23) + "😀"))
    }

    @Test
    fun whatIsNotAnAnnouncementDecodesToNull() {
        assertNull(Announcement.decode(ByteArray(0)))
        assertNull(Announcement.decode("hello".encodeToByteArray()))
        assertNull(Announcement.decode(ByteArray(MAX_ANNOUNCEMENT_BYTES + 1) { ' '.code.toByte() }))
        val other = announcement().encode().decodeToString().replace("\"cutetownlife\"", "\"othergame\"")
        assertNull(Announcement.decode(other.encodeToByteArray()))
        val badPort = announcement().encode().decodeToString().replace("4040", "70000")
        assertNull(Announcement.decode(badPort.encodeToByteArray()))
    }

    @Test
    fun unknownKeysFromANewerGameAreIgnored() {
        val newer = announcement().encode().decodeToString().replace("{", "{\"mode\":\"pvp\",")
        assertEquals(announcement(), Announcement.decode(newer.encodeToByteArray()))
    }

    @Test
    fun theTagsFollowD1002() {
        val here = Versions("0.1.0")
        assertNull(announcement().tagFor(here))
        assertEquals(NearbyTag.Password, announcement(password = true).tagFor(here))
        assertEquals(NearbyTag.Full, announcement(players = 4, password = true).tagFor(here))
        assertEquals(NearbyTag.NeedsVersion("0.2.0"), announcement(gameVersion = "0.2.0", players = 4).tagFor(here))
        assertEquals(NearbyTag.NeedsVersion("0.1.0"), announcement().tagFor(Versions("0.1.0", PROTOCOL_VERSION + 1)))
        assertTrue(NearbyTag.Password.joinable)
        assertTrue(!NearbyTag.Full.joinable && !NearbyTag.NeedsVersion("0.2.0").joinable)
    }
}

class GamesNearbyTest {
    private fun heard(address: String, world: String = "Bagong Nayon", players: Int = 1, port: Int = 4040) =
        Heard(address, Announcement("id-$world", world, "Host", players, 4, "0.1.0", port = port))

    @Test
    fun startsEmpty() = assertEquals(emptyList(), GamesNearby().list(0))

    @Test
    fun aGameIsAddedAndRefreshed() {
        val one = GamesNearby().heard(heard("10.0.0.2"), now = 1_000)
        assertEquals(listOf("10.0.0.2"), one.list(1_000).map { it.address })
        val two = one.heard(heard("10.0.0.2", players = 3), now = 2_000)
        val game = two.list(2_000).single()
        assertEquals(3, game.announcement.players)
        assertEquals(2_000, game.lastHeard)
    }

    @Test
    fun aGameGoesFiveSecondsAfterItsLastAnnouncement() {
        val games = GamesNearby().heard(heard("10.0.0.2"), now = 1_000).heard(heard("10.0.0.3", "Ilog"), now = 3_000)
        assertEquals(2, games.list(5_999).size)
        assertEquals(listOf("10.0.0.3"), games.list(6_000).map { it.address })
        assertEquals(emptyList(), games.list(8_000))
        // Refreshed in time, it stays.
        val refreshed = games.heard(heard("10.0.0.2"), now = 5_500)
        assertEquals(2, refreshed.list(7_000).size)
    }

    @Test
    fun expiredDropsWhatTheListNoLongerShows() {
        val games = GamesNearby().heard(heard("10.0.0.2"), now = 0)
        assertSame(games, games.expired(4_999))
        assertEquals(GamesNearby(), games.expired(5_000))
    }

    @Test
    fun aGameIsItsHostAndPortSortedByWorldName() {
        val games = GamesNearby()
            .heard(heard("10.0.0.9", "Bukid"), now = 0)
            .heard(heard("10.0.0.2", "Ilog"), now = 0)
            .heard(heard("10.0.0.2", "Aplaya", port = 4050), now = 0)
        assertEquals(listOf("Aplaya", "Bukid", "Ilog"), games.list(0).map { it.announcement.worldName })
    }
}

class GamesNearbyFlowTest {
    private fun heard(address: String) = Heard(address, Announcement("w", "Bagong Nayon", "Host", 1, 4, "0.1.0"))

    @Test
    fun theListGrowsAndGamesExpire() = runTest {
        val announcements = MutableSharedFlow<Heard>()
        val lists = mutableListOf<List<String>>()
        val job = launch {
            gamesNearby(announcements) {
                testScheduler.currentTime
            }.collect { list -> lists += list.map { it.address } }
        }
        runCurrent()
        announcements.emit(heard("10.0.0.2"))
        runCurrent()
        advanceTimeBy(2_000)
        announcements.emit(heard("10.0.0.3"))
        runCurrent()
        // 10.0.0.2 last heard at 0 goes at the 5 s tick, 10.0.0.3 (heard at 2 s) at the 7 s tick.
        advanceTimeBy(4_500)
        runCurrent()
        val shown = lists.last()
        advanceTimeBy(2_000)
        runCurrent()
        job.cancel()
        assertEquals(emptyList(), lists.first())
        assertEquals(listOf("10.0.0.2"), lists[1])
        assertEquals(listOf("10.0.0.2", "10.0.0.3"), lists[2])
        assertEquals(listOf("10.0.0.3"), shown)
        assertEquals(emptyList(), lists.last())
    }
}
