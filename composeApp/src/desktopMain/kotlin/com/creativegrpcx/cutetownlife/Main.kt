package com.creativegrpcx.cutetownlife

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module

/** Desktop entry point: used for development and, later, as a PC host for multiplayer. */
fun main() {
    val koin = initKoin(module { single { SaveLocation() } }).koin
    application {
        val window = rememberWindowState()
        Window(
            onCloseRequest = {
                // Closing the window saves the running game first.
                runBlocking { koin.get<GameRepository>().save() }
                exitApplication()
            },
            state = window,
            title = "Cute Town Life",
        ) {
            // The pause menu's Quit to desktop has saved and closed the game already.
            App(scale = PixelScale.desktop(window.size.height), onQuit = ::exitApplication)
        }
    }
}
