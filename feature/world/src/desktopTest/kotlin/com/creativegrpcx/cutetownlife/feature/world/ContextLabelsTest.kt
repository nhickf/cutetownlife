package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.AtlasSprite
import com.creativegrpcx.cutetownlife.core.ui.NEEDS_SPARE_PART
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED
import com.creativegrpcx.cutetownlife.core.ui.NO_MORE_TRIPS
import com.creativegrpcx.cutetownlife.core.ui.STORM_DAY
import com.creativegrpcx.cutetownlife.core.ui.TRIP_TAKEN
import java.io.File
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * CTL-875 (playtest round 1: "NOT YOURS", "SMELT" barely fit the round button): every label the context button can
 * show fits inside the circle. The labels are the [Verb]s, every `Blocked("…")` reason in feature:world's sources (read
 * from the files, so a new reason is checked too), the fishing level reasons and the held tools' names. Each is
 * measured in the real font ([contextLabelScale] must find a size that fits), and each button is rendered: every pixel
 * the label adds lies inside the button's fill. The whole set goes to docs/screenshots/CTL-875/context-labels.png.
 */
class ContextLabelsTest {
    private val root: File = run {
        System.getProperty("repoRoot")?.let { return@run File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        dir ?: File("").absoluteFile
    }

    /** Every `Blocked("…", …)` label in feature:world's main sources, templates left out (sheet buttons only). */
    private fun blockedLabels(): Set<String> {
        val sources = File(root, "feature/world/src/commonMain/kotlin")
        val pattern = Regex("""Blocked\(\s*"([^"]*)"""")
        return sources.walkTopDown().filter { it.extension == "kt" }
            .flatMap { file -> pattern.findAll(file.readText()).map { it.groupValues[1] } }
            .filter { "$" !in it }
            .toSet()
    }

    /**
     * CTL-1020 (PO review): every `Blocked(CONSTANT, …)` label too, resolved from the `const val`s in feature:world's
     * and core:ui's main sources, so a label kept in a constant is measured like a literal one. An unresolved name
     * fails [theSourcesAreRead].
     */
    private val constantNames: Set<String> by lazy {
        val sources = File(root, "feature/world/src/commonMain/kotlin")
        val pattern = Regex("""Blocked\(\s*([A-Z][A-Z0-9_]*)\b""")
        sources.walkTopDown().filter { it.extension == "kt" }
            .flatMap { file -> pattern.findAll(file.readText()).map { it.groupValues[1] } }
            .toSet()
    }

    private val constants: Map<String, String> by lazy {
        val pattern = Regex("""const val ([A-Z][A-Z0-9_]*)(?:\s*:\s*String)?\s*=\s*"([^"]*)"""")
        listOf("feature/world/src/commonMain/kotlin", "core/ui/src/commonMain/kotlin")
            .flatMap { dir -> File(root, dir).walkTopDown().filter { it.extension == "kt" }.toList() }
            .flatMap { file -> pattern.findAll(file.readText()).map { it.groupValues[1] to it.groupValues[2] } }
            .toMap()
    }

    private fun constantLabels(): Set<String> = constantNames.mapNotNull { constants[it] }.toSet()

    private val reasons: List<String> by lazy {
        // The fishing level reasons (Fishing.kt builds them from the skill and the level).
        // CTL-1015: the jeep stop's trip labels, built from the trip hours.
        (
            blockedLabels() + constantLabels() + NOT_YOURS + listOf("Fishing 2", "Fishing 5", "Fishing 8") +
                listOf("Drive 15:00 trip", "Next trip 15:00", TRIP_TAKEN, STORM_DAY, NO_MORE_TRIPS) +
                // CTL-1020: a repair's level reason, tradesLevelLine(level).
                listOf("Trades 2", "Trades 3", "Trades 4")
            ).toSet().sorted()
    }
    private val verbs = Verb.entries
    private val held = listOf("Hoe", "Can", "Rod")

    @Test
    fun theSourcesAreRead() {
        // A broken pattern would make the test below pass on nothing.
        val found = blockedLabels()
        assertTrue(found.size >= 20, "only ${found.size} reasons found: $found")
        assertTrue("Too tired" in found && "Closed" in found, "$found")
        val unresolved = constantNames.filter { it !in constants }
        assertTrue(unresolved.isEmpty(), "Blocked labels whose constant wasn't found: $unresolved")
        assertTrue(NOT_YOURS in constantLabels() && "Not certified" in constantLabels(), "${constantLabels()}")
    }

    @Test
    fun everyLabelHasASizeThatFits() {
        val labels = verbs.map { it.label } + reasons.filter { it != NOT_YOURS } + held
        val widths = mutableMapOf<String, List<Float>>()
        ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
            CuteTownTheme {
                val unit = CuteTown.scale.px(LocalDensity.current)
                val style = CuteTown.type.label.copy(letterSpacing = 0.sp)
                val measurer = rememberTextMeasurer()
                labels.forEach { label ->
                    widths[label] = contextWords(label).map {
                        measurer.measure(it, style, maxLines = 1, softWrap = false).size.width / unit
                    }
                }
            }
        }.use { it.render() }
        val misfits = labels.filter { label ->
            val w = widths.getValue(label)
            !contextLabelFits(w, 0f, contextLabelScale(w))
        }
        assertTrue(misfits.isEmpty(), "too long for the context button even at 7 px: $misfits")
        // Sleep and Enter carry their icon above the word when the atlas has it, at its own size (CTL-977c: the
        // pack's moon is 16 px tall, its door 20).
        for ((verb, iconHeight) in listOf(Verb.Sleep to 16f, Verb.Enter to 20f)) {
            val w = widths.getValue(verb.label)
            assertTrue(
                contextLabelFits(w, iconHeight, contextLabelScale(w, iconHeight)),
                "${verb.label} with its icon",
            )
        }
        // CTL-1020 (PO review): the verbs that carry a 16 px icon keep it (one word fits under it).
        val iconMisfits = listOf(Verb.Fix, Verb.Repair, Verb.Cook, Verb.Search).map { it.label }.filter { label ->
            !contextIconFits(widths.getValue(label), 16f)
        }
        assertTrue(iconMisfits.isEmpty(), "too long under a 16 px icon: $iconMisfits")
    }

    @Test
    fun everyLabelDrawsInsideTheButton() {
        // Density 1 at the phone's 2 dp an art px: the button is 68 x 68 px, its fill a circle of radius 32 px.
        val size = CONTEXT_BUTTON * 2
        fun render(inReach: InReach?, held: String): Bitmap = ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme {
                ContextButton(inReach, held, Atlas(image = null, sprites = emptyMap()), keyHint = false, onClick = {})
            }
        }.use { Bitmap.makeFromImage(it.render()) }

        // The same button with no words (disabled), and with the shortest verb (enabled: the fill differs).
        val blank = render(InReach(Verb.Use, blocked = Blocked("", "")), "")
        val blankOn = render(InReach(Verb.Use), "")
        val inside = (CONTEXT_BUTTON - 2).toFloat()
        val cases = verbs.map { InReach(it) to blankOn } +
            reasons.map { InReach(Verb.Use, blocked = Blocked(it, "")) to blank }
        val outside = cases.mapNotNull { (reach, empty) ->
            val label = reach.blocked?.label ?: reach.verb.label
            val bitmap = render(reach, "")
            val spill = (0 until size).sumOf { y ->
                (0 until size).count { x ->
                    val dx = x + 0.5f - size / 2f
                    val dy = y + 0.5f - size / 2f
                    sqrt(dx * dx + dy * dy) > inside && bitmap.getColor(x, y) != empty.getColor(x, y)
                }
            }
            label.takeIf { spill > 0 }
        }
        assertTrue(outside.isEmpty(), "labels drawn over the button's edge: $outside")
    }

    @Test
    fun aRepairSpotsReasonsDrawInsideTheButtonWithItsIcon() {
        // CTL-1020 (PO review): "Not certified" under the wrench ran to the circle's edge. Rendered with the icon in
        // the atlas (a placeholder box of its size), every repair reason stays inside the fill: the button drops the
        // icon when the words wouldn't fit under it.
        val size = CONTEXT_BUTTON * 2
        val atlas = Atlas(image = null, sprites = mapOf("Icon/Repair" to AtlasSprite(0, 0, 16, 16)))
        fun render(inReach: InReach): Bitmap = ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme { ContextButton(inReach, "", atlas, keyHint = false, onClick = {}) }
        }.use { Bitmap.makeFromImage(it.render()) }
        val blank = ImageComposeScene(size, size, density = Density(1f)) {
            CuteTownTheme {
                ContextButton(
                    InReach(Verb.Use, blocked = Blocked("", "")),
                    "",
                    Atlas(image = null, sprites = emptyMap()),
                    keyHint = false,
                    onClick = {},
                )
            }
        }.use { Bitmap.makeFromImage(it.render()) }
        val inside = (CONTEXT_BUTTON - 2).toFloat()
        val labels = listOf(NOT_CERTIFIED, "Trades 4", NEEDS_SPARE_PART, "Too tired", "Too late", "Not here")
        val outside = labels.filter { label ->
            val bitmap = render(InReach(Verb.Repair, blocked = Blocked(label, "")))
            (0 until size).sumOf { y ->
                (0 until size).count { x ->
                    val dx = x + 0.5f - size / 2f
                    val dy = y + 0.5f - size / 2f
                    sqrt(dx * dx + dy * dy) > inside && bitmap.getColor(x, y) != blank.getColor(x, y)
                }
            } > 0
        }
        assertTrue(outside.isEmpty(), "repair reasons drawn over the button's edge: $outside")
    }

    @Test
    fun rendersEveryLabel() {
        val out = File(root, "docs/screenshots/CTL-875").apply { mkdirs() }
        val atlas = Atlas(image = null, sprites = emptyMap())
        val perRow = 8
        val rows = verbs.map { InReach(it) }.chunked(perRow) +
            reasons.map { InReach(Verb.Use, blocked = Blocked(it, "")) }.chunked(perRow)
        val height = rows.size * (CONTEXT_BUTTON * 2 + 8) + 8
        val width = perRow * (CONTEXT_BUTTON * 2 + 8) + 8
        val png = ImageComposeScene(width, height, density = Density(1f)) {
            CuteTownTheme {
                Column(
                    Modifier.background(Color(0xFF6FA35A)).padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { reach -> ContextButton(reach, "", atlas, keyHint = false, onClick = {}) }
                        }
                    }
                }
            }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "context-labels.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
        assertTrue(Image.makeFromEncoded(png).width == width)
    }
}
