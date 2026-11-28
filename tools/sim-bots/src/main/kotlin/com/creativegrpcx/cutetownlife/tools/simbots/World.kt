package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One seat in a [World]: its scenario [spec] and the brain that plays player [Bot.playerId]. */
class Actor(val spec: ActorSpec, val bot: Bot) {
    val playerId: String get() = bot.playerId
}

/**
 * Many players on one engine: every actor plays player `p1`, `p2`, … of one [GameState], in scenario order. A day:
 * each actor plans its day and goes to bed, the first actor rotating by one each day so no one always shops first;
 * the night runs once, when the last one is asleep; then whoever passed out wakes. The world plays by [tunables].
 */
class World(val actors: List<ActorSpec>, seed: Int, tunables: Tunables = Balance.DEFAULT) {
    private val table = Table(start(actors, seed, tunables))

    /** The actors in scenario order. */
    val seats: List<Actor> = actors.mapIndexed { i, spec ->
        Actor(spec, brain(spec.role, table, playerId(i), spec.style, styleSeed(seed, i)))
    }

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
        fun start(actors: List<ActorSpec>, seed: Int, tunables: Tunables = Balance.DEFAULT): GameState = GameState(
            players = actors.mapIndexed { i, spec ->
                newGame(spec.role, seed, tunables).players.single()
                    .copy(id = playerId(i), name = "${spec.role.label} ${i + 1}")
            },
            rngState = seed,
            tunables = tunables,
        )

        private fun newGame(role: Role, seed: Int, tunables: Tunables): GameState = when (role) {
            Role.FARMER -> GameState.newFarmer(seed, tunables)
            Role.VENDOR -> GameState.newVendor(seed, tunables)
            Role.BUTCHER -> GameState.newButcher(seed, tunables)
            Role.WORKER -> GameState.newWorker(seed, tunables)
        }

        /** The seed of the [index]-th actor's own style stream in a world on [seed]: one stream per actor and seed. */
        fun styleSeed(seed: Int, index: Int): Int = seed * 1_000 + index + 1

        private fun brain(role: Role, table: Table, playerId: String, style: Style, styleSeed: Int): Bot = when (role) {
            Role.FARMER -> FarmerBot(table, playerId, style, styleSeed)
            Role.VENDOR -> VendorBot(table, playerId, style, styleSeed)
            Role.BUTCHER -> ButcherBot(table, playerId, style, styleSeed)
            Role.WORKER -> WorkerBot(table, playerId, style, styleSeed)
        }
    }
}

/** "Farmer" for [Role.FARMER]. */
val Role.label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** One scenario on one seed, played to the end with [overrides] applied, with its CSV rows in [recorder]. */
class WorldRun(
    val scenario: Scenario,
    val seed: Int,
    val days: Int,
    val overrides: Map<String, JsonElement>,
    val world: World,
    val recorder: Recorder,
    val millis: Long,
)

/**
 * Plays [scenario] for [years] years on each seed 1..[seeds] (the scenario's own unless given), on the default
 * numbers with [overrides] applied (the scenario's own unless given), recording the CSV rows; [daily] adds a row per
 * actor per day. An unknown tunable or a wrong type throws an [IllegalArgumentException].
 */
fun runWorld(
    scenario: Scenario,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    daily: Boolean = false,
    overrides: Map<String, JsonElement> = scenario.overrides,
): List<WorldRun> {
    val tunables = Balance.DEFAULT.withOverrides(overrides)
    return (1..seeds).map { seed ->
        val days = years * GameDate.DAYS_PER_YEAR
        val started = System.nanoTime()
        val recorder = Recorder(scenario.name, seed, daily)
        val world = World(scenario.actors, seed, tunables)
        recorder.begin(world)
        world.play(days, recorder::afterNight)
        WorldRun(scenario, seed, days, overrides, world, recorder, (System.nanoTime() - started) / 1_000_000)
    }
}

/** [overrides] as one line of JSON (`{}` for none): what a run's report and CSVs start with, to reproduce it. */
fun overridesLine(overrides: Map<String, JsonElement>): String = JsonObject(overrides).toString()

/** A world run as text: the overrides, per seed each actor's end state, then every refused action by actor and kind. */
fun worldReport(runs: List<WorldRun>): String = buildString {
    val scenario = runs.first().scenario
    val overrides = runs.first().overrides
    appendLine("Overrides: " + if (overrides.isEmpty()) "none" else overridesLine(overrides))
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
