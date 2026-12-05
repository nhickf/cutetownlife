package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module

/** Desktop entry point: used for development and, later, as a PC host for multiplayer. */
fun main() {
    val koin = initKoin(module { single { SaveLocation() } }).koin
    val settingsRepository = koin.get<SettingsRepository>()
    application {
        val settings by settingsRepository.settings.collectAsState()
        val window = rememberWindowState(
            placement = if (settings.fullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating,
        )
        // Settings' Fullscreen (D-207): the window's placement follows it; turning it off leaves a maximised
        // window as it was.
        LaunchedEffect(settings.fullscreen) {
            if (settings.fullscreen) {
                window.placement = WindowPlacement.Fullscreen
            } else if (window.placement == WindowPlacement.Fullscreen) {
                window.placement = WindowPlacement.Floating
            }
        }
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
            App(windowHeight = window.size.height, onQuit = ::exitApplication)
        }
    }
}
