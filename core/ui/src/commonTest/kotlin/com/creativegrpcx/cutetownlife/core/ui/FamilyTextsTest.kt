package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.FamilyTunables
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FamilyTextsTest {
    private fun child(name: String, pronoun: Pronoun, adopted: Boolean = false) =
        Child("child-1", name, pronoun, GameDate(10), adopted, if (adopted) 1 else 0)

    private val luz = child("Luz", Pronoun.SHE)
    private val paco = child("Paco", Pronoun.HE)

    /** The longest name Names allows (16 letters and spaces), so every line fits a renamed child too. */
    private val longest = Pronoun.entries.map { child("Maria Clara Isab", it) }

    /** Every line a [child] can say or be named in, at every stage, weather and reaction. */
    private fun linesOf(child: Child): List<String> = FamilyStage.entries.flatMap { stage ->
        GreetingWeather.entries.map { childGreeting(child, stage, it) } +
            GiftReaction.entries.mapNotNull { childGiftLine(child, stage, it) } +
            listOfNotNull(stageUpLine(child, stage))
    } + listOf(false, true).flatMap { boxed ->
        arrivalCard(child, adopted = false, cribBoxed = boxed).all + arrivalCard(child, adopted = true).all
    } + needsBedNotice(child.name)

    private val words = Regex("[A-Za-z]+")

    private fun wordsOf(line: String) = words.findAll(line).map { it.value.lowercase() }.toSet()

    @Test
    fun everyLineFitsAndIsSentenceCase() {
        val lines = (listOf(luz, paco) + longest).flatMap { linesOf(it) } +
            startFamilyCard("Celine").all + FamilyStage.entries.map { it.title() }
        for (line in lines) {
            assertTrue(line.isNotBlank(), "an empty line")
            assertTrue(line.length <= VillagerLines.MAX_LINE, "too long (${line.length}): $line")
            assertFalse(line.contains('{') || line.contains('}'), "a template left: $line")
            val first = line.trimStart('(').first()
            assertTrue(first.isUpperCase(), "sentence case: $line")
        }
    }

    @Test
    fun everyStageHasGreetingsAndEveryStageButBabyHasEveryReaction() {
        for (stage in FamilyStage.entries) {
            val greetings = GreetingWeather.entries.map { childGreeting(luz, stage, it) }
            assertEquals(GreetingWeather.entries.size, greetings.toSet().size, "$stage greetings differ by weather")
        }
        assertEquals(FamilyStage.entries - FamilyStage.BABY, STAGES_WITH_GIFT_LINES)
        for (stage in STAGES_WITH_GIFT_LINES) {
            val lines = GiftReaction.entries.map { assertNotNull(childGiftLine(luz, stage, it), "$stage $it") }
            assertEquals(GiftReaction.entries.size, lines.toSet().size, "$stage reactions differ")
        }
        for (reaction in GiftReaction.entries) assertNull(childGiftLine(luz, FamilyStage.BABY, reaction))
        assertEquals("(Luz giggles and reaches for you.)", childGreeting(luz, FamilyStage.BABY, GreetingWeather.CLEAR))
    }

    @Test
    fun theTemplatedLinesUseTheChildsPronoun() {
        val she = setOf("she", "her")
        val he = setOf("he", "him", "his")
        for (stage in FamilyStage.entries) {
            for (weather in GreetingWeather.entries) {
                assertTrue(wordsOf(childGreeting(luz, stage, weather)).none { it in he }, "$stage $weather")
                assertTrue(wordsOf(childGreeting(paco, stage, weather)).none { it in she }, "$stage $weather")
            }
        }
        val templated = { c: Child ->
            listOfNotNull(stageUpLine(c, FamilyStage.CHILD)) + arrivalCard(c).headline + arrivalCard(c).rename
        }
        for (line in templated(luz)) {
            assertTrue(wordsOf(line).any { it in she }, "she: $line")
            assertTrue(wordsOf(line).none { it in he }, "no he: $line")
        }
        for (line in templated(paco)) {
            assertTrue(wordsOf(line).any { it in he }, "he: $line")
            assertTrue(wordsOf(line).none { it in she }, "no she: $line")
        }
        val babyLines = GreetingWeather.entries.map { childGreeting(luz, FamilyStage.BABY, it) }
        assertNotEquals(babyLines, GreetingWeather.entries.map { childGreeting(paco, FamilyStage.BABY, it) })
        for (line in linesOf(luz)) assertTrue(wordsOf(line).none { it in he }, "Luz: $line")
        for (line in linesOf(paco)) assertTrue(wordsOf(line).none { it in she }, "Paco: $line")
    }

    @Test
    fun theCardsSayTheTicketsWords() {
        assertEquals("A baby girl! Her name is Luz.", arrivalCard(luz).headline)
        assertEquals("A baby boy! His name is Paco.", arrivalCard(paco).headline)
        assertEquals("You can rename her until her first birthday.", arrivalCard(luz).rename)
        assertEquals("You can rename him until his first birthday.", arrivalCard(paco).rename)
        assertEquals("A crib was added to the house.", arrivalCard(luz).crib)
        assertEquals("A crib is in your furniture box.", arrivalCard(luz, cribBoxed = true).crib)
        val tala = child("Tala", Pronoun.SHE, adopted = true)
        assertEquals("Tala is home. Welcome to the family!", arrivalCard(tala).headline)
        assertNull(arrivalCard(tala).crib)

        assertEquals("Luz is a child now. She'll need a bed of her own.", stageUpLine(luz, FamilyStage.CHILD))
        assertEquals("Paco is a child now. He'll need a bed of his own.", stageUpLine(paco, FamilyStage.CHILD))
        assertEquals("Luz is a teen now.", stageUpLine(luz, FamilyStage.TEEN))
        assertEquals("Luz is a young adult now.", stageUpLine(luz, FamilyStage.YOUNG_ADULT))
        assertNull(stageUpLine(luz, FamilyStage.BABY))

        assertEquals(
            listOf("Baby", "Child", "Teen", "Young adult"),
            FamilyStage.entries.map { it.title() },
        )
        val notice = Notice(9, NoticeFrom.VILLAGE_HALL, NoticeKind.NEEDS_BED, listOf("child-1", "Luz")).text()
        assertEquals(needsBedNotice("Luz"), notice)
        assertTrue(notice.startsWith("Luz is a child now"))
    }

    @Test
    fun theStartCardReadsItsDaysAndFeeFromTheTunables() {
        val card = startFamilyCard("Ivy")
        assertEquals("Start a family with Ivy?", card.title)
        assertEquals(
            listOf("A baby arrives in 14 days.", "Or adopt through the Village Hall: a child comes home in 7."),
            card.lines,
        )
        assertEquals(listOf("Not now", "Have a baby", "Adopt · ₱500"), listOf(card.notNow, card.haveBaby, card.adopt))
        val other = startFamilyCard("Ivy", FamilyTunables(babyDays = 10, adoptDays = 5), adoptionFee = 550)
        assertEquals("A baby arrives in 10 days.", other.lines[0])
        assertTrue(other.lines[1].endsWith("comes home in 5."))
        assertEquals("Adopt · ₱550", other.adopt)
    }

    @Test
    fun theYoungAdultsChoiceWordsFitAndUseThePronoun() {
        val lines = (listOf(luz, paco) + longest).flatMap { c ->
            futureChoiceCard(c).all + listOf(
                helperChosenToast(c),
                ownLifeChosenToast(c),
                futureUnchosenLine(c),
                movedOutNotice(c),
                familyLetterNotice(c, 1_250),
                letterMorningLine(c, 1_250),
                letterNightLine(c.name),
                livesInVillageLine("Rainy 4"),
            )
        } + listOf(HELPER_ROLE, HELPER_CHORE_NOTE, HELPER_FEED_NOTE, HELPS_AT_HOME, MOVES_OUT_TONIGHT)
        for (line in lines) {
            assertTrue(line.length <= VillagerLines.MAX_LINE, "too long (${line.length}): $line")
            assertFalse(line.contains('{') || line.contains('}'), "a template left: $line")
            assertTrue(line.first().isUpperCase(), "sentence case: $line")
        }
        val card = futureChoiceCard(luz)
        assertEquals("Luz is a young adult now.", card.headline)
        assertEquals("Stay and help at home, or a life of her own in the village?", card.question)
        assertEquals(listOf("Later", "Help at home", "Own life"), listOf(card.later, card.help, card.ownLife))
        assertEquals("Luz moves out tonight. She'll write each season.", card.confirm)
        assertEquals("Paco moves out tonight. He'll write each season.", futureChoiceCard(paco).confirm)
        assertEquals("A letter from Luz with ₱300.", letterMorningLine(luz, 300))
        assertEquals("Letter from Luz", letterNightLine("Luz"))
        assertEquals("Paco moved into his own home in the village.", movedOutNotice(paco))
        assertEquals("A letter from Luz with ₱300. She sends her love.", familyLetterNotice(luz, 300))
    }

    @Test
    fun theNextGenerationWordsFitAndReadTheTunables() {
        // CTL-974: the Family card's Retire, the retire card, the look sheet, the new generation card, People, Pilar.
        val lines = (listOf(luz, paco) + longest).flatMap { c ->
            retireCard(c).all + listOf(
                retireAsButton(c),
                newLookTitle(c.name),
                newGenerationHeadline(12, c.name),
                pilarNewGenerationGreeting(c.name, 12),
                eldersLine(c.name),
            )
        } + listOf(
            RETIRE_BUTTON,
            RETIRE_INTRO,
            RETIRE_IN_OFFICE,
            RETIRE_RECALL_OPEN,
            NEW_LOOK_LINE,
            NEW_LOOK_DONE,
            PARENTS_RETIRED,
            NEW_GENERATION_OK,
            eldersLine(null),
        ) + FamilyStage.entries.map { siblingLine(it) }
        for (line in lines) {
            assertTrue(line.length <= VillagerLines.MAX_LINE, "too long (${line.length}): $line")
            assertFalse(line.contains('{') || line.contains('}'), "a template left: $line")
            assertTrue(line.first().isUpperCase(), "sentence case: $line")
        }
        val card = retireCard(luz)
        assertEquals("Retire and play as Luz?", card.title)
        assertTrue("Skills: Luz's, plus a quarter of yours" in card.changes)
        assertTrue("Friends remember the family: half the hearts" in card.changes)
        assertEquals(listOf("Not now", "Retire"), listOf(card.notNow, card.retire))
        val other = retireCard(luz, FamilyTunables(inheritPercent = 30, retireFriendshipPercent = 75))
        assertTrue("Skills: Luz's, plus 30% of yours" in other.changes)
        assertTrue("Friends remember the family: three quarters the hearts" in other.changes)
        assertEquals("Generation 2 · Luz", newGenerationHeadline(2, "Luz"))
        assertEquals("Retired · with Ivy", eldersLine("Ivy"))
        assertEquals("Luz, generation 2! Your parents must be proud.", pilarNewGenerationGreeting("Luz", 2))
    }
}
