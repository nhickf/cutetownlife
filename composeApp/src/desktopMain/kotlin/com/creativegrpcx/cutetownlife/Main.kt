package com.creativegrpcx.cutetownlife

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

/** Desktop entry point: used for development and, later, as a PC host for multiplayer. */
fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Cute Town Life") {
        App()
    }
}
