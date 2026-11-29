package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.loanLeft
import com.creativegrpcx.cutetownlife.core.sim.money
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LedgerTest {
    /**
     * Each day's [MoneyFlow] totals ([PlayerNight.flows]) against the player's change over the day, both views:
     * every flow moves [money] (cash + savings − debt); every flow but loan principal moves money less [loanLeft].
     */
    private fun checkDay(label: String, before: Player, after: Player, flows: Map<MoneyFlow, Long>) {
        assertEquals(after.money - before.money, flows.values.sum(), "$label: $flows")
        assertEquals(
            (after.money - after.loanLeft) - (before.money - before.loanLeft),
            flows.filterKeys { !it.isLoanPrincipal }.values.sum(),
            "$label: $flows",
        )
    }

    @Test
    fun everyBotsFlowsAddUpToItsMoneyEveryDay() {
        SEEDS.forEach { seed ->
            bots(seed).forEach { bot ->
                repeat(GameDate.DAYS_PER_YEAR) {
                    val before = bot.state.players.single()
                    bot.play(1)
                    val night = bot.state.lastNight!!.players.single()
                    checkDay("${bot.name} seed $seed day ${it + 1}", before, bot.state.players.single(), night.flows)
                }
            }
        }
    }

    @Test
    fun everyActorsFlowsAddUpInASharedWorld() {
        val world = World(Scenarios.named("server-8").actors, seed = 1)
        var before = world.state.players
        world.play(GameDate.DAYS_PER_YEAR) {
            val night = it.state.lastNight!!
            it.state.players.forEachIndexed { i, player ->
                val flows = night.players.first { p -> p.playerId == player.id }.flows
                checkDay("${player.id} day ${night.night.day}", before[i], player, flows)
                // No player-to-player trade exists yet, so this is 0 every day; the check is ready for when it does.
                assertEquals(
                    0,
                    night.players.sumOf { p -> p.flows[MoneyFlow.PLAYER_TO_PLAYER] ?: 0 },
                    "day ${night.night.day}",
                )
            }
            before = it.state.players
        }
    }

    @Test
    fun aQuickSoloRunWritesTheCsvs() {
        val dir = Files.createTempDirectory("sim").toFile()
        val files = writeCsvs(runWorld(Scenarios.named("solo"), seeds = 1, years = 1), dir)
        assertEquals(
            listOf("actors.csv", "town.csv", "goods.csv", "milestones.csv", "events.csv"),
            files.map { it.name },
        )

        // Each file starts with the overrides used: none here.
        files.forEach { assertEquals("# overrides: {}", it.readLines().first(), it.name) }
        fun firstLines(name: String) = File(dir, name).readLines().drop(1).take(2)
        assertEquals(ACTORS, firstLines("actors.csv"))
        assertEquals(TOWN, firstLines("town.csv"))
        assertEquals(GOODS, firstLines("goods.csv"))
        assertEquals(MILESTONES, firstLines("milestones.csv"))

        // One row per actor per season, per good per season, per season.
        assertEquals(2 + 5 * 4, File(dir, "actors.csv").readLines().size)
        assertEquals(2 + 4, File(dir, "town.csv").readLines().size)
    }

    @Test
    fun theSameSeedWritesTheSameBytes() {
        fun run(): Map<String, ByteArray> {
            val dir = Files.createTempDirectory("sim").toFile()
            return writeCsvs(runWorld(Scenarios.named("server-4"), seeds = 2, years = 1, daily = true), dir)
                .associate { it.name to it.readBytes() }
        }
        val first = run()
        val second = run()
        assertEquals(
            listOf("actors.csv", "town.csv", "goods.csv", "milestones.csv", "events.csv", "days.csv", "prices.csv"),
            first.keys.toList(),
        )
        first.forEach { (name, bytes) -> assertTrue(bytes.contentEquals(second.getValue(name)), name) }
    }

    @Test
    fun dailyRowsCoverEveryActorEveryDay() {
        val run = runWorld(Scenarios.named("server-4"), seeds = 1, years = 1, daily = true).single()
        assertEquals(5 * GameDate.DAYS_PER_YEAR, run.recorder.days.rows.size)
        assertEquals(Recorder.DAYS_HEADER, run.recorder.days.header)
    }

    private companion object {
        val ACTORS = listOf(
            "scenario,seed,year,season,actor,kind,role,style,difficulty,cash,savings,loans,debt,net_worth," +
                "gained_net_worth,income,active_hours,income_per_hour,upgrades_bought,level_farming,level_livestock," +
                "level_business,level_fishing,level_mining,level_labor,level_trades,level_tech,level_public_service," +
                "level_health,level_cooking,milestones,core_xp,flow_town_buyers,flow_wholesale_sell,flow_salary," +
                "flow_loan_out,flow_savings_interest,flow_wholesale_buy,flow_sales_tax,flow_rent,flow_permits," +
                "flow_animals,flow_feed_and_seed,flow_upgrades,flow_loan_interest,flow_loan_repay,flow_hilot," +
                "flow_player_to_player,flow_other,flow_join_grant,flow_animal_sales,flow_land_tax,flow_repairs",
            // CTL-407: two tier 2 tools bought (8 upgrades), repairs and the land tax; the season's flows by kind.
            "solo,1,1,DRY,p1,HUMAN,FARMER,CAREFUL,,24512,0,0,0,25792,23292,22012,32.33,680.78,8," +
                "5,1,1,1,1,1,1,1,1,1,1,14,6125,0,36458,0,0,0,0,0,-1100,0,0,-2130,-10600,0,0,0,0,0,0,0,-216,-400",
        )
        val TOWN = listOf(
            "scenario,seed,year,season,money_supply,debt,population,size_factor,prosperity,wage_index,faucets,sinks," +
                "transfers,flow_town_buyers,flow_wholesale_sell,flow_salary,flow_loan_out,flow_savings_interest," +
                "flow_wholesale_buy,flow_sales_tax,flow_rent,flow_permits,flow_animals,flow_feed_and_seed," +
                "flow_upgrades,flow_loan_interest,flow_loan_repay,flow_hilot,flow_player_to_player,flow_other," +
                "flow_join_grant,flow_animal_sales,flow_land_tax,flow_repairs",
            "solo,1,1,DRY,144819,0,120,1.00,100,1000,263613,136294,0,161007,79192,23414,0,0,-89225,-3215," +
                "-7800,-250,-4960,-7788,-21200,0,0,0,0,0,0,0,-1056,-800",
        )
        val GOODS = listOf(
            "scenario,seed,year,season,good,demand,players_listed,players_sold,npc_brought,npc_sold," +
                "avg_price_to_base,npc_share_sold",
            "solo,1,1,DRY,cabbage,2520,15,15,2600,2595,0.999,0.994",
        )
        val MILESTONES = listOf("scenario,seed,day,actor,kind,what", "solo,1,1,p1,SKILL_LEVEL,farming 2")
    }
}
