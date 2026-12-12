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
        var traded = 0L
        world.play(GameDate.DAYS_PER_YEAR) {
            val night = it.state.lastNight!!
            it.state.players.forEachIndexed { i, player ->
                val flows = night.players.first { p -> p.playerId == player.id }.flows
                checkDay("${player.id} day ${night.night.day}", before[i], player, flows)
                // Board trades (CTL-408): what one player is paid another pays, so the transfers net to 0 every day.
                assertEquals(
                    0,
                    night.players.sumOf { p ->
                        (p.flows[MoneyFlow.PLAYER_TO_PLAYER] ?: 0) + (p.flows[MoneyFlow.BOARD_PURCHASES] ?: 0)
                    },
                    "day ${night.night.day}",
                )
            }
            traded += night.players.sumOf { p -> p.flows[MoneyFlow.PLAYER_TO_PLAYER] ?: 0 }
            before = it.state.players
        }
        assertTrue(traded > 0, "players traded on the board")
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

    @Test
    fun plotRentIsItsOwnColumnOnASeasonsFirstNight() {
        // CTL-829: the plot rent charged on a season's first night, part of flow_rent; no other night has any.
        val days = runWorld(
            Scenarios.named("solo"),
            seeds = 1,
            years = 1,
            daily = true,
        ).single().recorder.days.records()
        val charged = days.filter { it.num("plot_rent") != 0.0 }
        assertTrue(charged.isNotEmpty(), "the farmer leases plots")
        charged.forEach { row ->
            assertEquals(1, (row.dayNumber - 1) % GameDate.DAYS_PER_SEASON + 1, "a season's first night")
            assertTrue(row.num("plot_rent") < 0 && row.num("flow_rent") <= row.num("plot_rent"), "$row")
        }
    }

    private companion object {
        val ACTORS = listOf(
            "scenario,seed,year,season,actor,kind,role,style,difficulty,cash,savings,loans,debt,net_worth," +
                "gained_net_worth,income,active_hours,income_per_hour,upgrades_bought,level_farming,level_livestock," +
                "level_business,level_fishing,level_mining,level_labor,level_trades,level_tech,level_public_service," +
                "level_health,level_cooking,milestones,core_xp,contract_sales,inputs_kept,miner,mining_hours," +
                "mining_income,mining_trips,mining_injuries,mining_days_lost,quarry_pass,working_hours,shift_hours," +
                "flow_town_buyers," +
                "flow_wholesale_sell,flow_salary,flow_loan_out,flow_savings_interest,flow_wholesale_buy," +
                "flow_sales_tax,flow_rent,flow_permits,flow_animals,flow_feed_and_seed,flow_upgrades," +
                "flow_loan_interest,flow_loan_repay," +
                "flow_hilot,flow_player_to_player,flow_other,flow_join_grant,flow_animal_sales,flow_land_tax," +
                "flow_repairs,flow_board_purchases,flow_board_fee,flow_contract_penalty,flow_meals,flow_goal_gift," +
                "flow_fares,flow_shop_sales,flow_fund_sales,flow_smelting,flow_insurance_premium," +
                "flow_insurance_payout,flow_furniture,flow_request_pay,flow_daily_goal,flow_contest_prize," +
                "flow_jewelry,flow_pets,flow_family,flow_school_fee,flow_pantry,flow_festival_stall_rent," +
                "flow_donation,flow_project_funding,flow_honorarium,flow_story_pay,flow_reader_photo,flow_fiesta," +
                "flow_skim,flow_fine,flow_family_gift,flow_helper_wages,flow_fair_prize," +
                "flow_vehicles,flow_fuel,flow_lease,flow_fares_earned,flow_boundary,flow_materials,flow_courses," +
                "flow_upkeep",
            // CTL-1017: materials and courses columns (no brain buys lumber or takes the Trades course: 0).
            // CTL-1004: fuel and lease columns (no brain rides a motor vehicle or leases one: 0).
            // CTL-998: a regional fair prize column (the fund's, no player carries it: 0).
            // CTL-980: a helper wages column (no brain hires helpers: 0).
            // CTL-971: a family letters column (no brain has children: 0).
            // CTL-958: skim and fine columns (worlds play politics Clean: 0).
            // CTL-951: a reader's photo column (brains never send photos: 0).
            // CTL-947: a fiesta budget column (no player carries it, the Fund book does: 0).
            // CTL-941: a story pay column (no brain reports: 0).
            // CTL-936: an honorarium column (no brain holds an office: 0).
            // CTL-932: donation and project funding columns (brains never donate; no player carries the funding: 0).
            // CTL-926: a festival stall rent column (brains never rent one: 0).
            // CTL-924: a pantry column (brains never buy pantry goods: 0).
            // CTL-918: a school fees column (no brain has children: 0).
            // CTL-899: a jewelry column (brains never buy a bracelet: 0).
            // CTL-867: a contest prize column (brains never enter contests: 0).
            // CTL-880: a Today's goals column (brains never claim them: 0).
            // CTL-865: a requests column (brains never take requests: 0).
            // CTL-854: a furniture column (no brain buys furniture yet: 0).
            // CTL-843: crop insurance columns (no policy in the Dry season: 0).
            // CTL-408: part of the harvest sold to the neighbor vendor on the board (player_to_player), the fee paid.
            // CTL-501: the neighbor vendor's buy orders filled first, so more goes to it and less wholesale.
            // CTL-511: the neighbors' supply contracts move what the farmer sells where (none of its own yet).
            // CTL-515: a farmer holds no inputs (seeds go in the ground as they are bought): inputs_kept 0.
            // CTL-516: the neighbor vendor offers in season and keeps a slot for parts: a little less on the board.
            // CTL-518: the neighbor vendor offers 100% of its day and tops a crop up: the farmer signs one (₱2,800).
            // CTL-606: a meals column (brains don't eat: 0).
            // CTL-607: a goal gift column (brains never claim it: 0).
            // CTL-611: board orders sized by the vendors' best day of the week; on this seed the neighbor vendor's
            // first season goes differently and the farmer signs no contract (the median of 10 seeds is unchanged).
            // CTL-701: a fares column (0); fish in the village demand and the household budget at ₱600: the neighbor
            // vendor resells fish, so the farmer sells more on the board and less wholesale.
            // CTL-702: a fisher neighbor in the stand-in farmer's seat: the farmer alone supplies the vendor, so far
            // more goes through the board and a contract (P2,016), and it buys more (P25,000 more on upgrades).
            // CTL-703: shop sales, fund sales and smelting columns (nobody mines yet: 0).
            // CTL-704: the miner columns and the quarry pass (no miner in solo: 0).
            // CTL-802: fishKgPercent 400 -> 110: the neighbor fisher lands far less, so the farmer's board and contract
            // sales to the vendor grow (P12,910 through contracts).
            // CTL-821: the doc's festival days and paydays at 130%: the farmer's first season sells a little more
            // at the stall and on the board (P185 more income).
            // CTL-832: PLANT, WATER and HARVEST 15 -> 8 XP: the farmer ends the season at Farming 4 (core XP 3,310),
            // so its level-5 seeds come later: fewer plots and upgrades (8), P1,181 less income.
            // CTL-850: the weather rolls from the world seed and the day, so the Dry season's rain falls on other
            // days: the farmer earns P9 less, with 110 core XP less from watering (rain watered other days).
            // CTL-848: deliveries take only tomatoes that keep another night, and spoiling ones go wholesale before a
            // buy order is filled: more through the board and contracts (P2,176 more), P3,897 less wholesale, one
            // upgrade more (P4,000).
            // CTL-881: a kg of corn feeds like 2 kg: the neighbor butcher now buys the farmer's corn (a contract
            // short once, a ₱43 penalty); the farmer sells ₱215 less through contracts, ₱95 less on the board, ₱167
            // more wholesale, and buys one upgrade more (₱1,500): ₱1,501 less cash.
            // CTL-882: the vendor's offers are shortened from the farmer's signing day (tomorrow), so the season's
            // last contract ends on dry 28 one night shorter: ₱1,290 less through contracts, ₱519 more wholesale,
            // ₱671 less cash.
            "solo,1,1,DRY,p1,HUMAN,FARMER,CAREFUL,,12902,0,0,0,37382,34882,10402,35.00,297.20,10," +
                "4,1,1,1,1,1,1,1,1,1,1,15,3245,11405,0,0,0.00,0,0,0,0,0," +
                // CTL-852: the season's working days (first action to bed) and no side-job shifts.
                "42.92,0.00," +
                "0,27744,0,0,0,0,0,-1100,0,0,-2130,-39600,0,0,0,26581,0,0,0," +
                // CTL-907: a pets column (brains never keep pets: 0).
                // CTL-915: a family column (0). CTL-918: a school fees column (0). CTL-924: a pantry column (0).
                // CTL-932: donation and project funding columns (0). CTL-947: a fiesta budget column (0).
                // CTL-980: a helper wages column (0).
                // CTL-971: a family letters column (0). CTL-998: a regional fair prize column (0).
                // CTL-1008: a fares earned column (no brain drives: 0). CTL-1013: a boundary column (no brain leases: 0).
                // CTL-1017: materials and courses columns (0).
                // CTL-1030: an upkeep column (the fund's, no player carries it: 0).
                "-506,-400,0,-144,-43,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0",
        )
        val TOWN = listOf(
            "scenario,seed,year,season,money_supply,debt,population,size_factor,prosperity,wage_index,faucets,sinks," +
                "transfers,flow_town_buyers,flow_wholesale_sell,flow_salary,flow_loan_out,flow_savings_interest," +
                "flow_wholesale_buy,flow_sales_tax,flow_rent,flow_permits,flow_animals,flow_feed_and_seed," +
                "flow_upgrades,flow_loan_interest,flow_loan_repay,flow_hilot,flow_player_to_player,flow_other," +
                "flow_join_grant,flow_animal_sales,flow_land_tax,flow_repairs,flow_board_purchases,flow_board_fee," +
                "flow_contract_penalty,flow_meals,flow_goal_gift,flow_fares,flow_shop_sales,flow_fund_sales," +
                "flow_smelting,flow_insurance_premium,flow_insurance_payout," +
                "flow_furniture,flow_request_pay,flow_daily_goal,flow_contest_prize,flow_jewelry,flow_pets," +
                "flow_family,flow_school_fee,flow_pantry,flow_festival_stall_rent,flow_donation," +
                "flow_project_funding,flow_honorarium,flow_story_pay,flow_reader_photo,flow_fiesta,flow_skim," +
                "flow_fine,flow_family_gift,flow_helper_wages,flow_fair_prize,flow_vehicles,flow_fuel,flow_lease," +
                "flow_fares_earned,flow_boundary,flow_materials,flow_courses,flow_upkeep",
            // CTL-1017: materials and courses columns (0).
            // CTL-1004: fuel and lease columns (0).
            // CTL-998: a regional fair prize column (0).
            // CTL-980: a helper wages column (0).
            // CTL-971: a family letters column (0).
            // CTL-958: skim and fine columns (0).
            // CTL-951: a reader's photo column (0).
            // CTL-947: a fiesta budget column (0).
            // CTL-941: a story pay column (0).
            // CTL-936: an honorarium column (0).
            // CTL-932: donation and project funding columns (0).
            // CTL-926: a festival stall rent column (0).
            // CTL-924: a pantry column (0).
            // CTL-918: a school fees column (no brain has children: 0).
            // CTL-907: a pets column (0).
            // CTL-899: a jewelry column (0).
            // CTL-867: a contest prize column (0).
            // CTL-880: a Today's goals column (0).
            // CTL-865: a requests column (0).
            // CTL-408: the board's trades net to 0 (transfers), its fee is a sink.
            // CTL-412: the butcher gives its stall up while the first chicks grow, 8 nights' rent less.
            // CTL-501: buy orders put far more through the board, at the middle price, and less through wholesale.
            // CTL-507: the butcher's 2 starting hens: 2 chicks fewer bought, eggs from day 2, so 7 more nights' rent.
            // CTL-509: the butcher's few eggs go wholesale without a stall, 24 nights' rent less.
            // CTL-511: supply contracts from week 2; the board's trades (contracts included) still net to 0.
            // CTL-516: ₱18 less through the board in season 1, its fee ₱1 less.
            // CTL-518: more of the board's trades go through contracts, ₱866 less in all; ₱2,500 more on upgrades.
            // CTL-604: hagglers inside the tier band pay their offer, ₱167 less from town buyers, ₱1 less tax.
            // CTL-606: a meals column (brains don't eat: 0).
            // CTL-607: a goal gift column (brains never claim it: 0).
            // CTL-611: on this seed's first season no contract is signed (₱4,794 less through the board) and
            // ₱4,000 less goes on upgrades; seasons 3-4 of 10 seeds trade more (the PR's table).
            // CTL-701: a fares column (0); the village buys fish from the ₱600 budget and the neighbor vendor resells
            // them, so more goes through the stalls, the wholesale market and the board.
            // CTL-702: a fisher neighbor sells fish on its stall to the town (P75,549 more from town buyers) and
            // takes the stand-in farmer's place; more through the board, more on upgrades.
            // CTL-703: shop sales, fund sales and smelting columns (0).
            // CTL-802: fishKgPercent 110: the fisher lands less, the town's money supply is lower.
            // CTL-821: the doc's festival days and paydays at 130%: more from town buyers (P1,303), and the vendors buy
            // more wholesale to sell it (P4,977), so the money supply is P3,565 lower.
            // CTL-830: shifts +34% (P7,898 more salary) and pens for 4 pigs (P3,000 more on piglets, P892 more
            // feed, P7,075 more from town buyers), so the money supply is P10,355 higher.
            // CTL-832: the farmer's and the fisher's levels come later: P2,544 less sold wholesale, P1,500 less on
            // upgrades, so the money supply is P1,569 lower.
            // CTL-843: crop insurance columns (0 in the Dry season).
            // CTL-850: the weather from the world seed and the day: rain on other days, P400 more from town buyers,
            // P9 less sold wholesale, P8 more tax, so the money supply is P383 higher.
            // CTL-848: fresher goods through contracts and the board (P2,176 more) and no reserve that tonight's
            // delivery covers: P6,055 less bought wholesale, P1,486 more from town buyers, P4,000 more on upgrades,
            // so the money supply is P432 lower.
            // CTL-851: the worker's perk 15 -> 19: P1,113 more salary (faucets and the money supply alike), nothing else.
            // CTL-881: a kg of corn feeds like 2 kg: the butcher feeds corn, P4,390 less feed and P4,360 more bought
            // wholesale (corn), P125 more board fees (corn contracts), P1,500 more on upgrades, so the money supply is
            // P1,428 lower.
            // CTL-936: an honorarium column (0).
            // CTL-882: the season's last tomato contract ends on dry 28 (one night shorter) and the fisher posts no
            // fish a vendor can't fill: P1,190 less between players, P519 more sold wholesale, P203 less from town
            // buyers, P36 less in board fees, so the money supply is P373 higher.
            "solo,1,1,DRY,142976,0,120,1.00,100,1000,274675,149699,0,214219,28031,32425,0,0,-82945,-4278,-7100," +
                "-250,-7720,-3685,-40400,0,0,0,26891,0,0,0,-1346,-800,-26891,-1175,0,0,0,0,0,0,0,0,0,0,0,0,0,0," +
                // CTL-980: a helper wages column (0). CTL-998: a regional fair prize column (0).
                // CTL-1008: a fares earned column (0). CTL-1013: a boundary column (0).
                // CTL-1017: materials and courses columns (0). CTL-1030: an upkeep column (0).
                "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0",
        )
        val GOODS = listOf(
            "scenario,seed,year,season,good,demand,players_listed,players_sold,npc_brought,npc_sold," +
                "avg_price_to_base,npc_share_sold",
            // CTL-701: the neighbor vendor lists fish instead of its one cabbage listing.
            // CTL-821: paydays at 130% and the doc's festival days: the NPC vendors bring and sell 54 kg more.
            "solo,1,1,DRY,cabbage,2520,0,0,2664,2664,1.000,1.000",
        )
        val MILESTONES = listOf("scenario,seed,day,actor,kind,what", "solo,1,1,p1,SKILL_LEVEL,farming 2")
    }
}
