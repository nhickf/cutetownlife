package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

/** The skills panel through the world screen, on the real engine (CTL-811, D-204). */
@OptIn(ExperimentalCoroutinesApi::class)
class SkillsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private suspend fun fresh(role: Role, xp: Map<Skill, Long> = emptyMap()) {
        game.newGame(1, NewGame(role = role))
        val milli = xp.mapValues { (_, v) -> v * 1_000 }
        game.update { it.copy(players = it.players.map { p -> if (p.human) p.copy(skillMilliXp = milli) else p }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = game.game.value!!.player

    private fun WorldViewModel.openSkills(): SkillsPanel {
        onAction(WorldAction.OpenBag)
        assertEquals(BagTab.Food, assertNotNull(ui.bag).tab)
        assertNull(ui.skills)
        onAction(WorldAction.ChooseBagTab(BagTab.Skills))
        assertEquals(BagTab.Skills, assertNotNull(ui.bag).tab)
        return assertNotNull(ui.skills)
    }

    @Test
    fun aWorkersLaborRowIsMarkedCore() = runTest {
        fresh(Role.WORKER, mapOf(Skill.LABOR to 112))
        val panel = world().openSkills()
        assertEquals("Core skill Labor gets +25% XP", panel.header)
        assertEquals(Skill.entries, panel.rows.map { it.skill })
        val labor = panel.rows.single { it.skill == Skill.LABOR }
        assertTrue(labor.core)
        assertTrue(labor.started)
        assertEquals("Lv ${player.level(Skill.LABOR)}", labor.level)
        assertEquals("Lv 2", labor.level)
        assertEquals("112 / ${Balance.XP_FOR_LEVEL[2]} XP to Lv 3", labor.progress)
        assertEquals("Got: Shifts now cost 10% less stamina", labor.got)
        assertEquals("Next Lv 4: Foreman rate: ₱535 a shift", labor.next)
        assertEquals(listOf(Skill.LABOR), panel.rows.filter { it.core }.map { it.skill })
    }

    @Test
    fun aSkillAtZeroXpSaysNotStarted() = runTest {
        fresh(Role.WORKER, mapOf(Skill.LABOR to 40))
        val panel = world().openSkills()
        assertEquals(0L, player.xp(Skill.TRADES))
        Skill.entries.filter { it != Skill.LABOR }.forEach { skill ->
            val row = panel.rows.single { it.skill == skill }
            assertFalse(row.started, skill.name)
            assertEquals(NOT_STARTED, row.level, skill.name)
            assertNull(row.progress, skill.name)
            assertNull(row.got, skill.name)
            assertNull(row.next, skill.name)
        }
        // Started, below its first unlock: the next one, nothing got yet.
        val labor = panel.rows.single { it.skill == Skill.LABOR }
        assertEquals("Lv 1", labor.level)
        assertNull(labor.got)
        assertEquals("Next Lv 2: Shifts now cost 10% less stamina", labor.next)
    }

    @Test
    fun tradesNamesItsUnlocksOnceStarted() = runTest {
        // Trades has unlocks since CTL-1019: the course, then each piece it builds (500 XP is Lv 3).
        fresh(Role.FARMER, mapOf(Skill.TRADES to 500, Skill.COOKING to 10, Skill.FARMING to 120))
        val panel = world().openSkills()
        val trades = panel.rows.single { it.skill == Skill.TRADES }
        assertTrue(trades.started)
        assertEquals("Next Lv 4: Build a wardrobe", trades.next)
        assertNotNull(trades.got)
        // Cooking has recipes since CTL-886: the next level's are named.
        val cooking = panel.rows.single { it.skill == Skill.COOKING }
        assertEquals("Next Lv 2: Recipes: Vegetable stew and grilled fish", cooking.next)
        val farming = panel.rows.single { it.skill == Skill.FARMING }
        assertTrue(farming.core)
        assertEquals("Got: Carrot and pumpkin seeds", farming.got)
        assertEquals("Next Lv 3: Gold-quality harvests", farming.next)
    }

    @Test
    fun aTapOpensTheDetailAndBackClosesIt() = runTest {
        fresh(Role.WORKER, mapOf(Skill.LABOR to 112))
        val vm = world()
        vm.openSkills()
        vm.onAction(WorldAction.OpenSkill(Skill.LABOR))
        val detail = assertNotNull(vm.ui.skills?.detail)
        // CTL-1008: a passenger driven gives Labor XP too.
        assertEquals(
            listOf(
                "Side-job shift: 47 XP, +25% as your core skill",
                "A passenger driven: 6 XP, +25% as your core skill",
            ),
            detail.xp,
        )
        assertNull(detail.noXp)
        assertEquals(
            listOf(
                UnlockLine("Lv 2: Shifts now cost 10% less stamina", reached = true),
                UnlockLine("Lv 4: Foreman rate: ₱535 a shift", reached = false),
            ),
            detail.unlocks,
        )
        vm.onAction(WorldAction.OpenSkill(Skill.TECH))
        val tech = assertNotNull(vm.ui.skills?.detail)
        // CTL-1023: Tech has XP (photos); CTL-1034: its levels unlock things now.
        assertNull(tech.noXp)
        assertEquals("A photo: 2 XP, the first 5 a day", tech.xp.first())
        assertNull(tech.noUnlocks)
        assertEquals(UnlockLine("Lv 2: Photo XP for the first 8 photos a day", reached = false), tech.unlocks.first())
        vm.onAction(WorldAction.OpenSkill(Skill.HEALTH))
        val health = assertNotNull(vm.ui.skills?.detail)
        assertNull(health.noUnlocks)
        assertEquals(
            listOf(
                UnlockLine("Lv 2: Healer fees 20% less", reached = false),
                UnlockLine("Lv 3: Colds last 1 night less", reached = false),
                UnlockLine("Lv 5: Health desk shifts pay 20% more", reached = false),
                UnlockLine("Lv 7: The healer wakes you with +10 stamina", reached = false),
            ),
            health.unlocks,
        )
        vm.onAction(WorldAction.OpenSkill(Skill.MINING))
        assertEquals("Unlocks come in a later update.", assertNotNull(vm.ui.skills?.detail).noUnlocks)
        vm.onAction(WorldAction.OpenSkill(null))
        assertNull(vm.ui.skills?.detail)
        // Back to Food closes the panel; closing the sheet forgets the tab.
        vm.onAction(WorldAction.ChooseBagTab(BagTab.Food))
        assertNull(vm.ui.skills)
        vm.onAction(WorldAction.CloseSheet)
        assertNull(vm.ui.bag)
    }
}
