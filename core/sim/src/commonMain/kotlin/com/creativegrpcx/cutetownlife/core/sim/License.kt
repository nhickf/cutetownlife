package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/**
 * One question of the driver's license test (CTL-1003, D-1502): its [id], how many [answers] it offers and the
 * [correct] answer's index. The words are core:ui's (`licenseQuestion(id)`); the engine needs only the ids and the
 * correct index, as [HeartEvent.better].
 */
@Serializable
data class QuizQuestion(val id: String, val answers: Int = 3, val correct: Int)

/** The driver's license test's ten questions (CTL-1003): fixed data, five of them asked a day ([licenseQuestions]). */
object LicenseQuiz {
    val QUESTIONS: List<QuizQuestion> = listOf(
        QuizQuestion("helmet", correct = 1),
        QuizQuestion("right-side", correct = 0),
        QuizQuestion("school-zone", correct = 2),
        QuizQuestion("crossing", correct = 1),
        QuizQuestion("jeep-stop", correct = 0),
        QuizQuestion("night-lights", correct = 2),
        QuizQuestion("rain", correct = 1),
        QuizQuestion("passengers", correct = 0),
        QuizQuestion("overtaking", correct = 2),
        QuizQuestion("typhoon", correct = 1),
    )
}

/** A driver's license (CTL-1003, [Player.license]), held since [sinceDay] ([GameDate.day]). Never taken away yet. */
@Serializable
data class License(val sinceDay: Int)

/** What a license test did (CTL-1003, [Outcome.licenseTest]): the [score] out of the questions asked, [passed]. */
@Serializable
data class LicenseTestResult(val score: Int, val passed: Boolean)

/**
 * The [VehicleTunables.licenseQuestions] questions [playerId] is asked on [day] (CTL-1003): a pick of
 * [LicenseQuiz.QUESTIONS] from its own stream (world seed, day, player), so the same all day and nothing else's rolls
 * move them.
 */
fun licenseQuestions(worldSeed: Int, day: Int, playerId: String, count: Int): List<QuizQuestion> {
    val random = SeededRandom(mix(mix(mix(worldSeed, LICENSE_STREAM), day), licenseSalt(playerId)))
    val pool = LicenseQuiz.QUESTIONS.toMutableList()
    return List(count.coerceIn(0, pool.size)) { pool.removeAt(random.nextInt(0, pool.size)) }
}

/** The questions [playerId] is asked today ([licenseQuestions]). */
fun GameState.licenseQuestions(playerId: String): List<QuizQuestion> =
    licenseQuestions(worldSeed, date.day, playerId, tunables.government.town.vehicles.licenseQuestions)

/** The license test's fee today: [VehicleTunables.licensePesos] after inflation. */
fun GameState.licensePrice(): Long = inflated(tunables.government.town.vehicles.licensePesos)

/**
 * Why [playerId] can't take the license test now, or null when they can (answers, time left in the day aside;
 * CTL-1003): [Rejection.NotHere] at the quarry, [Rejection.HallClosed] outside the Village Hall's hours,
 * [Rejection.AlreadyLicensed], [Rejection.TestedToday] after a try today, [Rejection.NotEnoughCash] for the fee.
 */
fun GameState.licenseRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val g = tunables.government
    val price = licensePrice()
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        player.license != null -> Rejection.AlreadyLicensed
        player.licenseTestedOn == date.day -> Rejection.TestedToday
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

/**
 * [Action.TakeLicenseTest] (CTL-1003): [answers] to today's [licenseQuestions] in order ([Rejection.InvalidAnswers]
 * unless one in range for each). The fee ([MoneyFlow.PERMITS], into the fund at night) is paid either way, the test
 * takes [VehicleTunables.licenseMinutes] and no stamina; [VehicleTunables.licensePassScore] right answers or more give
 * [Player.license], else the player may try again tomorrow.
 */
internal fun GameState.takeLicenseTest(actor: String, answers: List<Int>): Outcome {
    licenseRefusal(actor)?.let { return reject(it) }
    val questions = licenseQuestions(actor)
    if (answers.size != questions.size || answers.zip(questions).any { (a, q) -> a !in 0 until q.answers }) {
        return reject(Rejection.InvalidAnswers(questions.size))
    }
    val v = tunables.government.town.vehicles
    val score = answers.zip(questions).count { (a, q) -> a == q.correct }
    val passed = score >= v.licensePassScore
    val price = licensePrice()
    val today = date.day
    val outcome = spend(Cost(v.licenseMinutes, 0), actor) {
        it.copy(
            cash = it.cash - price,
            licenseTestedOn = today,
            license = if (passed) License(sinceDay = today) else null,
        ).flow(MoneyFlow.PERMITS, -price)
    }
    return if (outcome.accepted) outcome.copy(licenseTest = LicenseTestResult(score, passed)) else outcome
}

private fun licenseSalt(id: String): Int = id.fold(LICENSE_SALT) { h, c -> h * 31 + c.code }

private const val LICENSE_SALT = 0x11CE_4003

/** Salt for the license test's own stream (CTL-1003). */
private const val LICENSE_STREAM = 0x0D21_0E55
