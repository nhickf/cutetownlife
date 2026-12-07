package com.creativegrpcx.cutetownlife

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * CTL-872: phones turn to landscape and back without losing the game. The Android activity has no orientation lock and
 * handles a rotation (and a fold or a resize) itself, so it isn't rebuilt: the composition, the walker's Compose state
 * and the ViewModels all stay (feature:world's RotationTest turns the screen itself). iOS lists both orientations.
 */
class OrientationTest {
    private fun file(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, path).exists()) dir = dir.parentFile
        return File(dir ?: File(""), path)
    }

    private val manifest = file("composeApp/src/androidMain/AndroidManifest.xml").readText()

    @Test
    fun androidIsNotLockedToPortrait() {
        assertFalse("screenOrientation" in manifest, "no orientation lock: portrait and landscape")
    }

    @Test
    fun androidKeepsTheActivityThroughARotation() {
        val changes = Regex("""android:configChanges="([^"]+)"""").find(manifest)?.groupValues?.get(1)?.split('|')
        val handled = changes.orEmpty().toSet()
        for (change in listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize")) {
            assertTrue(change in handled, "the activity handles $change itself (not recreated): $handled")
        }
    }

    @Test
    fun iosListsLandscape() {
        val plist = file("iosApp/iosApp/Info.plist").readText()
        assertTrue("UIInterfaceOrientationLandscapeLeft" in plist && "UIInterfaceOrientationLandscapeRight" in plist)
        assertTrue("UIInterfaceOrientationPortrait" in plist)
    }
}
