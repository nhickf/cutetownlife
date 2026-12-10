package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.CollectionProgress
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.CollectionTunables
import com.creativegrpcx.cutetownlife.core.sim.NewFind
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.sim.collectionSetOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CollectionTextsTest {
    private val defaults = CollectionTunables()

    private val everyEntry: List<Pair<CollectionSet, String>>
        get() = CollectionSet.entries.flatMap { set -> collectionEntries(set).map { set to it } }

    @Test
    fun everySetHasATitle() {
        assertEquals(
            listOf("Crop log", "Fish log", "Mined log", "Dish log"),
            CollectionSet.entries.map { it.title() },
        )
    }

    @Test
    fun everyEntryHasAKindAndAHint() {
        assertTrue(everyEntry.size >= 31, "7 crops, 7 fish, 9 mined, 8 dishes")
        everyEntry.forEach { (set, id) ->
            val kind = entryKind(id)
            val prefix = when (set) {
                CollectionSet.CROPS -> "Crop · "
                CollectionSet.FISH -> "Fish · "
                CollectionSet.MINED -> "Mined · "
                CollectionSet.DISHES -> "Dish · "
            }
            assertTrue(kind.startsWith(prefix), "$id: $kind")
            assertTrue(kind.length > prefix.length, "$id: $kind")
            assertTrue(notFoundHint(id).isNotBlank(), id)
        }
    }

    @Test
    fun noHintNamesItsItem() {
        everyEntry.forEach { (_, id) ->
            val hint = notFoundHint(id).lowercase()
            val name = itemName(id).lowercase()
            assertFalse(name in hint, "$id's hint names it: $hint")
            name.split(' ').filter { it.length > 3 }.forEach { word ->
                assertFalse(word in hint, "$id's hint has '$word': $hint")
            }
        }
    }

    @Test
    fun kindsReadTheTables() {
        assertEquals("Crop · 4 days to grow", entryKind("tomato"))
        assertEquals("Crop · 26 days to grow", entryKind("rice"))
        assertEquals("Fish · pond and river", entryKind("tilapia"))
        assertEquals("Fish · river traps", entryKind("crab"))
        assertEquals("Fish · coast at night", entryKind("squid"))
        assertEquals("Mined · quarry rocks", entryKind("clay"))
        assertEquals("Mined · quarry rocks, floors 1–10", entryKind("stone"))
        // CTL-962: iron ore and amethyst are found on floors 21–30 too.
        assertEquals("Mined · floors 11–30", entryKind("iron_ore"))
        assertEquals("Mined · floors 11–14", entryKind("quartz"))
        assertEquals("Mined · floors 15–30", entryKind("amethyst"))
        assertEquals("Mined · floors 21–40", entryKind("gold_ore"))
        assertEquals("Mined · floors 31–40", entryKind("ruby"))
        // CTL-963: the deep finds.
        assertEquals("Mined · floors 21–40", entryKind("jade"))
        assertEquals("Mined · floors 31–40", entryKind("shell_fossil"))
        assertEquals("Mined · floors 31–40", entryKind("fern_fossil"))
        assertEquals("Dish · Cooking 4", entryKind("sweet_rice_cake"))
        assertEquals("Dish · Cooking 8", entryKind("whole_roast_pig"))
    }

    @Test
    fun hintsSayWhereAndWhatItNeeds() {
        assertEquals("Plant its seeds on one of your plots", notFoundHint("pumpkin"))
        assertEquals("Pond · any rod", notFoundHint("tilapia"))
        assertEquals("River · Fishing 2 and a bangka", notFoundHint("milkfish"))
        assertEquals("Coast and pier · needs the fishing pier", notFoundHint("round_scad"))
        assertEquals("Deep sea · Fishing 8", notFoundHint("tuna"))
        assertEquals("???", notFoundHint("giant_grouper"))
        assertEquals("River traps · Fishing 5", notFoundHint("crab"))
        assertEquals("Cave floors 11–30", notFoundHint("iron_ore"))
        assertEquals("Quarry rocks or cave floors 1–10", notFoundHint("stone"))
        assertEquals("A recipe at Cooking 6", notFoundHint("seafood_platter"))
        // CTL-963: the deep finds; a fossil never says where exactly.
        assertEquals("Cave floors 21–40", notFoundHint("gold_ore"))
        assertEquals("Cave floors 21–40", notFoundHint("jade"))
        assertEquals("Something old, deep down.", notFoundHint("shell_fossil"))
        assertEquals("Something old, deep down.", notFoundHint("fern_fossil"))
    }

    @Test
    fun theDeepFindsHaveNamesAndShortLines() {
        // CTL-963: the four new goods by name; every line about them within COLLECTION_MAX_LINE.
        assertEquals("Gold ore", itemName("gold_ore"))
        assertEquals("Jade", itemName("jade"))
        assertEquals("Shell fossil", itemName("shell_fossil"))
        assertEquals("Fern fossil", itemName("fern_fossil"))
        listOf("gold_ore", "jade", "shell_fossil", "fern_fossil", "ruby").forEach { id ->
            assertEquals(CollectionSet.MINED, collectionSetOf(id), id)
            listOf(entryKind(id), notFoundHint(id), firstFindToast(id)).forEach { line ->
                assertTrue(line.length <= COLLECTION_MAX_LINE, "$id: $line")
            }
        }
    }

    @Test
    fun bonusLinesFollowTheTunables() {
        assertEquals("Seeds cost 5% less", setBonusLine(CollectionSet.CROPS, defaults))
        assertEquals("Rare fish bite 5% more often", setBonusLine(CollectionSet.FISH, defaults))
        assertEquals("10% more from every rock", setBonusLine(CollectionSet.MINED, defaults))
        assertEquals("Meals restore 10% more stamina", setBonusLine(CollectionSet.DISHES, defaults))
        val other = CollectionTunables(
            cropSeedDiscountPercent = 8,
            fishRarePercent = 7,
            minedFindPercent = 125,
            dishStaminaPercent = 115,
        )
        assertEquals("Seeds cost 8% less", setBonusLine(CollectionSet.CROPS, other))
        assertEquals("Rare fish bite 7% more often", setBonusLine(CollectionSet.FISH, other))
        assertEquals("25% more from every rock", setBonusLine(CollectionSet.MINED, other))
        assertEquals("Meals restore 15% more stamina", setBonusLine(CollectionSet.DISHES, other))
        assertEquals(
            SetCompleteCard("Crop log complete!", "From now on seeds cost 8% less"),
            setCompleteCard(CollectionSet.CROPS, other),
        )
    }

    @Test
    fun toastAndCards() {
        assertEquals("New in your book: milkfish", firstFindToast("milkfish"))
        val card = firstFindCard(
            NewFind("milkfish", CollectionSet.FISH, Quality.SILVER),
            CollectionProgress(found = 2, total = 7, gold = 0),
        )
        assertEquals(
            FirstFindCard("New find: Milkfish", "Fish · river", "Quality: silver", "Fish log 2 of 7"),
            card,
        )
        assertEquals(
            SetCompleteCard("Crop log complete!", "From now on seeds cost 5% less"),
            setCompleteCard(CollectionSet.CROPS, defaults),
        )
    }

    @Test
    fun theAppsLines() {
        assertEquals("Crop log · 5 of 7", bookSetLine(CollectionSet.CROPS, 5, 7))
        assertEquals("Complete: seeds cost 5% less", bookCompleteLine(CollectionSet.CROPS, defaults))
        assertEquals("First found Dry 9, year 1", firstFoundLine(9))
        assertEquals("You have grown 120 kg", bookCountLine("tomato", 120))
        assertEquals("You have caught 12 kg", bookCountLine("tilapia", 12))
        assertEquals("You have cooked 8", bookCountLine("vegetable_stew", 8))
    }

    @Test
    fun everyLineFits() {
        val lines = CollectionSet.entries.flatMap { set ->
            listOf(set.title(), setBonusLine(set, defaults), bookCompleteLine(set, defaults), BOOK_NOT_YET) +
                setCompleteCard(set, defaults).let { listOf(it.title, it.bonus) }
        } + everyEntry.flatMap { (set, id) ->
            val card = firstFindCard(NewFind(id, set, Quality.GOLD), CollectionProgress(99, 99, 99))
            listOf(
                entryKind(id),
                bookCountLine(id, 999_999),
                firstFoundLine(448),
                bookSetLine(set, 99, 99),
                notFoundHint(id),
                firstFindToast(id),
                card.title,
                card.where,
                card.quality,
                card.progress,
            )
        }
        lines.forEach { assertTrue(it.length <= COLLECTION_MAX_LINE, "too long (${it.length}): $it") }
        lines.forEach { assertEquals(it.trim(), it) }
    }
}
