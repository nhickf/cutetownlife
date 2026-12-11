package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.licensePrice
import com.creativegrpcx.cutetownlife.core.sim.licenseQuestions
import com.creativegrpcx.cutetownlife.core.sim.licenseRefusal
import com.creativegrpcx.cutetownlife.core.ui.LICENSE_TEST_TITLE
import com.creativegrpcx.cutetownlife.core.ui.licenseIntro
import com.creativegrpcx.cutetownlife.core.ui.licenseQuestion
import com.creativegrpcx.cutetownlife.core.ui.questionCounter
import com.creativegrpcx.cutetownlife.core.ui.takeTestButton

/*
 * The driver's license test on screen (CTL-1007, D-1502): the License test button at the chief desk, the intro card,
 * one question a screen, and the result card. The rules and the ten questions are core:sim's (License.kt, CTL-1003),
 * the words core:ui's (VehicleTexts.kt).
 */

/** Which card of the test is up. */
enum class LicenseStage { Intro, Questions, Result }

/** What the license card remembers (not saved): its [stage] and, at [LicenseStage.Result], the [result] line. */
data class LicenseView(val stage: LicenseStage = LicenseStage.Intro, val result: String? = null)

/** One question screen: the [counter] ("Question 2 of 5"), the [question] and its [answers] (three, in the engine's order). */
data class LicenseQuestionUi(val counter: String, val question: String, val answers: List<String>)

/**
 * The license card: the [title], at [LicenseStage.Intro] the [intro] and [takeButton] (Disabled with [blocked], the
 * engine's refusal in words), at [LicenseStage.Questions] one screen a question ([questions]), at
 * [LicenseStage.Result] the [result] line.
 */
data class LicenseTestUi(
    val stage: LicenseStage,
    val title: String,
    val intro: String,
    val takeButton: String,
    val blocked: String?,
    val questions: List<LicenseQuestionUi>,
    val result: String?,
)

/** [player]'s license card for [view], from today's questions (the same all day) and the engine's refusal. */
internal fun GameState.licenseTestUi(player: Player, view: LicenseView): LicenseTestUi {
    val v = tunables.government.town.vehicles
    val asked = licenseQuestions(player.id)
    val price = licensePrice()
    return LicenseTestUi(
        stage = view.stage,
        title = LICENSE_TEST_TITLE,
        intro = licenseIntro(price, v.licenseQuestions, v.licensePassScore),
        takeButton = takeTestButton(price),
        blocked = licenseRefusal(player.id)?.message(),
        questions = asked.mapIndexedNotNull { i, q ->
            licenseQuestion(q.id)?.let {
                LicenseQuestionUi(questionCounter(i + 1, asked.size), it.question, it.answers)
            }
        },
        result = view.result,
    )
}

/**
 * The answers picked so far in the test (Compose state, never the StateFlow): the [index] of the question shown, the
 * [answers] given. [answer] records one and moves on; after the last, [done] and the view sends them all.
 */
class LicenseQuizRun(val total: Int) {
    private val picked = mutableStateListOf<Int>()
    var index by mutableIntStateOf(0)
        private set

    val done: Boolean get() = index >= total

    val answers: List<Int> get() = picked.toList()

    /** Picks answer [i] of the question shown; nothing after the last. */
    fun answer(i: Int) {
        if (done) return
        picked.add(i)
        index++
    }
}
