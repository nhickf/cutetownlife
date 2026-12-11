package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.ui.LICENSE_CLOSE
import com.creativegrpcx.cutetownlife.core.ui.LICENSE_TEST_BUTTON
import com.creativegrpcx.cutetownlife.core.ui.PRO_TEST_BUTTON

/** Test tags of the license test's parts. */
const val LICENSE_BUTTON_TAG = "license-button"
const val LICENSE_CARD_TAG = "license-card"
const val LICENSE_TAKE_TAG = "license-take"
const val LICENSE_BLOCKED_TAG = "license-blocked"
const val LICENSE_COUNTER_TAG = "license-counter"
const val LICENSE_QUESTION_TAG = "license-question"
const val LICENSE_RESULT_TAG = "license-result"
const val LICENSE_CLOSE_TAG = "license-close"

/** The tag of a question's answer button: `license-answer-0`. */
fun licenseAnswerTag(i: Int) = "license-answer-$i"

private const val LICENSE_WIDTH = 200

/** The **License test** button above the chief desk's others; **Professional test** once licensed (CTL-1015). */
@Composable
internal fun LicenseButton(
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
    professional: Boolean = false,
) {
    PixelButton(
        if (professional) PRO_TEST_BUTTON else LICENSE_TEST_BUTTON,
        { onAction(WorldAction.OpenLicenseTest) },
        modifier.testTag(LICENSE_BUTTON_TAG),
    )
}

/**
 * The license card (CTL-1007): the intro, a question a screen, then the result. The answers stay in [LicenseQuizRun]
 * (Compose state) until the last, then [WorldAction.SubmitLicenseTest] sends them all.
 */
@Composable
internal fun LicenseTestPanel(ui: LicenseTestUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(LICENSE_WIDTH)).fillMaxWidth().testTag(LICENSE_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(ui.title, style = CuteTown.type.title)
            when (ui.stage) {
                LicenseStage.Intro -> {
                    PixelParagraph(ui.intro, color = colors.textSecondary)
                    ui.blocked?.let {
                        PixelText(it, Modifier.testTag(LICENSE_BLOCKED_TAG), color = colors.statusDanger)
                    }
                    Row(
                        Modifier.padding(top = scale.dp(Spacing.Space1)),
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    ) {
                        PixelButton(
                            LICENSE_CLOSE,
                            { onAction(WorldAction.CloseLicenseTest) },
                            Modifier.weight(1f).testTag(LICENSE_CLOSE_TAG),
                        )
                        PixelButton(
                            ui.takeButton,
                            { onAction(WorldAction.StartLicenseTest) },
                            Modifier.weight(2f).testTag(LICENSE_TAKE_TAG),
                            enabled = ui.blocked == null,
                        )
                    }
                }

                LicenseStage.Questions -> {
                    val run = remember(ui.questions) { LicenseQuizRun(ui.questions.size) }
                    LaunchedEffect(run.done) {
                        if (run.done) onAction(WorldAction.SubmitLicenseTest(run.answers))
                    }
                    ui.questions.getOrNull(run.index)?.let { q ->
                        PixelText(q.counter, Modifier.testTag(LICENSE_COUNTER_TAG), color = colors.textSecondary)
                        PixelParagraph(q.question, Modifier.testTag(LICENSE_QUESTION_TAG))
                        Column(
                            Modifier.padding(top = scale.dp(Spacing.Space1)),
                            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) {
                            q.answers.forEachIndexed { i, answer ->
                                PixelButton(
                                    answer,
                                    { run.answer(i) },
                                    Modifier.fillMaxWidth().testTag(licenseAnswerTag(i)),
                                )
                            }
                        }
                    }
                }

                LicenseStage.Result -> {
                    PixelParagraph(ui.result.orEmpty(), Modifier.testTag(LICENSE_RESULT_TAG))
                    PixelButton(
                        LICENSE_CLOSE,
                        { onAction(WorldAction.CloseLicenseTest) },
                        Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(LICENSE_CLOSE_TAG),
                    )
                }
            }
        }
    }
}
