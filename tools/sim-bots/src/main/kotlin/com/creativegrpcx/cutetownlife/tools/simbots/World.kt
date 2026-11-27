package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role

/** One seat in a [World]: its scenario [spec] and the brain that plays player [Bot.playerId]. */
class Actor(val spec: ActorSpec, val bot: Bot) {
    val playerId: String get() = bot.playerId
}

/**
 * Many players on one engine: every actor plays player `p1`, `p2`, … of one [GameState], in scenario order. A day:
 * each actor plans its day and goes to bed, the first actor rotating by one each day so no one always shops first;
 * the night runs once, when the last one is asleep; then whoever passed out wakes.
 */
class World(val actors: List<ActorSpec>, seed: Int) {
    private val table = Table(start(actors, seed))

    /** The actors in scenario order. */
    val seats: List<Actor> = actors.mapIndexed { i, spec -> Actor(spec, brain(spec.role, table, playerId(i))) }

    val state: GameState get() = table.state

    /** Nights run so far, and the action that started each (always the last actor of that day going to bed). */
    val nightTriggers get() = table.nightTriggers.toList()

    private var daysPlayed = 0

    /** The actors in the order they play on the [day]-th day (0 is day 1). */
    fun order(day: Int): List<Actor> = seats.indices.map { seats[(it + day) % seats.size] }

    /** Plays [days] days; [afterNight] sees the world each morning, after the night and the wake-ups. */
    fun play(days: Int, afterNight: (World) -> Unit = {}) = repeat(days) {
        val order = order(daysPlayed)
        val nightsBefore = table.nights
        order.forEach { it.bot.playDay() }
        check(table.nights == nightsBefore + 1) { "day ${daysPlayed + 1} ran ${table.nights - nightsBefore} nights" }
        order.forEach { it.bot.wake() }
        daysPlayed++
        afterNight(this)
    }

    companion object {
        fun playerId(index: Int): String = "p${index + 1}"

        /** The world on day 1: each actor's player is that role's new-game player, renumbered. */
        fun start(actors: List<ActorSpec>, seed: Int): GameState = GameState(
            players = actors.mapIndexed { i, spec ->
                newGame(spec.role, seed).players.single().copy(id = playerId(i), name = "${spec.role.label} ${i + 1}")
            },
            rngState = seed,
        )

        private fun newGame(role: Role, seed: Int): GameState = when (role) {
            Role.FARMER -> GameState.newFarmer(seed)
            Role.VENDOR -> GameState.newVendor(seed)
            Role.BUTCHER -> GameState.newButcher(seed)
            Role.WORKER -> GameState.newWorker(seed)
        }

        private fun brain(role: Role, table: Table, playerId: String): Bot = when (role) {
            Role.FARMER -> FarmerBot(table, playerId)
            Role.VENDOR -> VendorBot(table, playerId)
            Role.BUTCHER -> ButcherBot(table, playerId)
            Role.WORKER -> WorkerBot(table, playerId)
        }
    }
}

/** "Farmer" for [Role.FARMER]. */
val Role.label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** One scenario on one seed, played to the end, with its CSV rows in [recorder]. */
class WorldRun(
    val scenario: Scenario,
    val seed: Int,
    val days: Int,
    val world: World,
    val recorder: Recorder,
    val millis: Long,
)

/**
 * Plays [scenario] for [years] years on each seed 1..[seeds] (the scenario's own unless given), recording the CSV
 * rows; [daily] adds a row per actor per day.
 */
fun runWorld(
    scenario: Scenario,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    daily: Boolean = false,
): List<WorldRun> = (1..seeds).map { seed ->
    val days = years * GameDate.DAYS_PER_YEAR
    val started = System.nanoTime()
    val recorder = Recorder(scenario.name, seed, daily)
    val world = World(scenario.actors, seed).apply { play(days, recorder::afterNight) }
    WorldRun(scenario, seed, days, world, recorder, (System.nanoTime() - started) / 1_000_000)
}

/** A world run as text: per seed, each actor's end state, then every refused action by actor and kind. */
fun worldReport(runs: List<WorldRun>): String = buildString {
    val scenario = runs.first().scenario
    appendLine("World: ${scenario.name}, ${runs.first().days} days x ${runs.size} seeds")
    if (scenario.notes.isNotBlank()) appendLine(scenario.notes)
    runs.forEach { run ->
        appendLine()
        appendLine(
            "Seed ${run.seed}: day ${run.world.state.date.day}, ${run.world.nightTriggers.size} nights, ${run.millis} ms",
        )
        val rows = run.world.seats.map { actor ->
            val player = run.world.state.players.first { it.id == actor.playerId }
            listOf(
                actor.playerId,
                actor.spec.kind.name,
                actor.spec.role.label,
                actor.spec.style.name,
                peso(player.cash),
                peso(player.savings),
                actor.bot.log.size.toString(),
                actor.bot.rejections.size.toString(),
            )
        }
        table(listOf("Actor", "Kind", "Role", "Style", "Cash", "Savings", "Actions", "Refused"), rows)
        run.world.seats.filter { it.bot.rejections.isNotEmpty() }.forEach { actor ->
            val byKind = actor.bot.rejections.groupingBy { (action, rejection) ->
                "${action::class.simpleName} -> ${rejection::class.simpleName}"
            }.eachCount()
            appendLine("  ${actor.playerId} refused: " + byKind.entries.joinToString { "${it.key} x${it.value}" })
        }
    }
    appendLine()
    appendLine("Total ${runs.sumOf { it.millis }} ms")
}
