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

    /**
     * The professional license test's twelve questions (CTL-1010), ids `pro-1..pro-12`: fixed data, eight of them asked a
     * day ([proLicenseQuestions]). The words come with the screen (CTL-1015).
     */
    val PRO_QUESTIONS: List<QuizQuestion> = listOf(0, 2, 1, 0, 1, 2, 2, 0, 1, 0, 2, 1)
        .mapIndexed { i, correct -> QuizQuestion("pro-${i + 1}", correct = correct) }
}

/**
 * A driver's license (CTL-1003, [Player.license]), held since [sinceDay] ([GameDate.day]). Never taken away yet.
 * [professional]: the professional license passed too (CTL-1010), which the jeepney needs.
 */
@Serializable
data class License(val sinceDay: Int, val professional: Boolean = false)

/** What a license test did (CTL-1003, [Outcome.licenseTest]): the [score] out of the questions asked, [passed]. */
@Serializable
data class LicenseTestResult(val score: Int, val passed: Boolean)

/**
 * The [VehicleTunables.licenseQuestions] questions [playerId] is asked on [day] (CTL-1003): a pick of
 * [LicenseQuiz.QUESTIONS] from its own stream (world seed, day, player), so the same all day and nothing else's rolls
 * move them.
 */
fun licenseQuestions(worldSeed: Int, day: Int, playerId: String, count: Int): List<QuizQuestion> =
    pickQuestions(LicenseQuiz.QUESTIONS, mix(mix(mix(worldSeed, LICENSE_STREAM), day), licenseSalt(playerId)), count)

/**
 * The [VehicleTunables.proLicenseQuestions] questions [playerId] is asked on [day] in the professional test (CTL-1010):
 * a pick of [LicenseQuiz.PRO_QUESTIONS] from its own stream (world seed, day, player), as [licenseQuestions].
 */
fun proLicenseQuestions(worldSeed: Int, day: Int, playerId: String, count: Int): List<QuizQuestion> = pickQuestions(
    LicenseQuiz.PRO_QUESTIONS,
    mix(mix(mix(worldSeed, PRO_LICENSE_STREAM), day), licenseSalt(playerId)),
    count,
)

private fun pickQuestions(questions: List<QuizQuestion>, seed: Int, count: Int): List<QuizQuestion> {
    val random = SeededRandom(seed)
    val pool = questions.toMutableList()
    return List(count.coerceIn(0, pool.size)) { pool.removeAt(random.nextInt(0, pool.size)) }
}

/** The questions [playerId] is asked today ([licenseQuestions]). */
fun GameState.licenseQuestions(playerId: String): List<QuizQuestion> =
    licenseQuestions(worldSeed, date.day, playerId, tunables.government.town.vehicles.licenseQuestions)

/** The professional questions [playerId] is asked today ([proLicenseQuestions], CTL-1010). */
fun GameState.proLicenseQuestions(playerId: String): List<QuizQuestion> =
    proLicenseQuestions(worldSeed, date.day, playerId, tunables.government.town.vehicles.proLicenseQuestions)

/** The license test's fee today: [VehicleTunables.licensePesos] after inflation. */
fun GameState.licensePrice(): Long = inflated(tunables.government.town.vehicles.licensePesos)

/** The professional license test's fee today (CTL-1010): [VehicleTunables.proLicensePesos] after inflation. */
fun GameState.proLicensePrice(): Long = inflated(tunables.government.town.vehicles.proLicensePesos)

/**
 * Why [playerId] can't take the professional license test now, or null when they can (CTL-1010): [Rejection.NotHere]
 * at the quarry, [Rejection.HallClosed], [Rejection.NeedsLicense] without the driver's license first (named for the
 * jeepney, the vehicle it is for), [Rejection.NotTown] below Town, [Rejection.AlreadyLicensed] once professional,
 * [Rejection.TestedToday] after either test today (one try a day, shared), [Rejection.NotEnoughCash] for the fee.
 */
fun GameState.proLicenseRefusal(playerId: String): Rejection? {
    val player = player(playerId)
    val g = tunables.government
    val price = proLicensePrice()
    return when {
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        player.license == null -> Rejection.NeedsLicense(VehicleKind.JEEPNEY)
        townLevel < TownLevel.TOWN -> Rejection.NotTown
        player.license.professional -> Rejection.AlreadyLicensed
        player.licenseTestedOn == date.day -> Rejection.TestedToday
        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)
        else -> null
    }
}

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
internal fun GameState.takeLicenseTest(actor: String, answers: List<Int>, professional: Boolean = false): Outcome {
    if (professional) return takeProLicenseTest(actor, answers)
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

/**
 * [Action.TakeLicenseTest] with `professional` (CTL-1010): [answers] to today's [proLicenseQuestions] in order. The fee
 * ([proLicensePrice], [MoneyFlow.PERMITS]) is paid either way, [VehicleTunables.proLicenseMinutes] and no stamina;
 * [VehicleTunables.proLicensePassScore] right answers or more make the license [License.professional]. The day's one try
 * is shared with the driver's test ([Player.licenseTestedOn]).
 */
private fun GameState.takeProLicenseTest(actor: String, answers: List<Int>): Outcome {
    proLicenseRefusal(actor)?.let { return reject(it) }
    val questions = proLicenseQuestions(actor)
    if (answers.size != questions.size || answers.zip(questions).any { (a, q) -> a !in 0 until q.answers }) {
        return reject(Rejection.InvalidAnswers(questions.size))
    }
    val v = tunables.government.town.vehicles
    val score = answers.zip(questions).count { (a, q) -> a == q.correct }
    val passed = score >= v.proLicensePassScore
    val price = proLicensePrice()
    val today = date.day
    val outcome = spend(Cost(v.proLicenseMinutes, 0), actor) {
        it.copy(
            cash = it.cash - price,
            licenseTestedOn = today,
            license = if (passed) it.license?.copy(professional = true) else it.license,
        ).flow(MoneyFlow.PERMITS, -price)
    }
    return if (outcome.accepted) outcome.copy(licenseTest = LicenseTestResult(score, passed)) else outcome
}

private fun licenseSalt(id: String): Int = id.fold(LICENSE_SALT) { h, c -> h * 31 + c.code }

private const val LICENSE_SALT = 0x11CE_4003

/** Salt for the license test's own stream (CTL-1003). */
private const val LICENSE_STREAM = 0x0D21_0E55

/** Salt for the professional test's own stream (CTL-1010). */
private const val PRO_LICENSE_STREAM = 0x0D21_1010
