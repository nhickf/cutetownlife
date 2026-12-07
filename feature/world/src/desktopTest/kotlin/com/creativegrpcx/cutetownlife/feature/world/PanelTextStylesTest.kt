package com.creativegrpcx.cutetownlife.feature.world

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * CTL-874: the playtest found the Junkshop's rules, the job details, the shopkeepers' lines and the stamina and XP
 * lines in tiny all-caps text. Text in every feature's panels, sheets, cards and talk boxes now comes from the type
 * scale's tokens: `text` (PixelText's default), `paragraph` (PixelParagraph), `title` or `display`. So no feature
 * screen may
 * - draw panel text in `body` or `label` (11 art px; label is upper case): those are for buttons, chips and tabs
 *   (core:designsystem) and the HUD (Hud.kt, WorldScreen.kt's overlay, CTL-875 has the context button), plus the
 *   keycaps of the Controls lists;
 * - set a text size of its own (a `fontSize` or a `.sp` number), which would bypass the minimum token.
 */
class PanelTextStylesTest {
    private val root: File = run {
        System.getProperty("repoRoot")?.let { return@run File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        dir ?: File("").absoluteFile
    }

    /** Every Kotlin file of the feature modules' shared code. */
    private val sources: List<File> = File(root, "feature")
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" && "/src/commonMain/" in it.invariantSeparatorsPath }
        .sortedBy { it.path }
        .toList()

    private fun File.lines(pattern: Regex): List<String> = readLines()
        .mapIndexedNotNull { i, line -> if (pattern.containsMatchIn(line)) "$name:${i + 1}: ${line.trim()}" else null }

    @Test
    fun theFeaturesAreScanned() {
        assertTrue(sources.size > 40, "found ${sources.size} feature sources under $root")
        assertTrue(sources.any { it.name == "OreViews.kt" } && sources.any { it.name == "JobsViews.kt" })
    }

    @Test
    fun panelTextNeverUsesTheSmallStyles() {
        val small = Regex("""CuteTown\.type\.(body|label)\b""")
        val offenders = sources
            .filterNot { it.name in HUD_FILES }
            .flatMap { it.lines(small) }
            .filterNot { KEYCAP.containsMatchIn(it) }
        assertEquals(emptyList(), offenders, "panel text uses CuteTown.type.text / paragraph / title")
    }

    @Test
    fun noScreenSetsItsOwnTextSize() {
        val ownSize = Regex("""fontSize\s*=|\b\d+(\.\d+)?f?\.sp\b""")
        val offenders = sources.flatMap { it.lines(ownSize) }.filterNot { it.contains("letterSpacing = 0.sp") }
        assertEquals(emptyList(), offenders, "text sizes come from the type scale's tokens")
    }

    private companion object {
        /** The HUD over the world: small by design, not a panel. */
        val HUD_FILES = setOf("Hud.kt", "WorldScreen.kt")

        /** A key on a Controls list's keycap ("WASD", "Esc"): a label, like a button's. */
        val KEYCAP = Regex("""PixelText\(row\.key, style = CuteTown\.type\.label\)""")
    }
}
