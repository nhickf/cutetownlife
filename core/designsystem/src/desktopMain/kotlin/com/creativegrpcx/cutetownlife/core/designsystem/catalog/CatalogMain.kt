package com.creativegrpcx.cutetownlife.core.designsystem.catalog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode

/** The design-system catalog window (`./gradlew :core:designsystem:run`): Light and Dusk side by side. */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Cute Town Life · design system",
        state = rememberWindowState(width = 1600.dp, height = 1000.dp),
    ) {
        BoxWithConstraints {
            val scale = PixelScale.desktop(maxHeight)
            Row(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                Catalog(ThemeMode.Light, scale)
                Catalog(ThemeMode.Dusk, scale)
            }
        }
    }
}
