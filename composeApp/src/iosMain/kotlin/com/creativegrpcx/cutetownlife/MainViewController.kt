package com.creativegrpcx.cutetownlife

import androidx.compose.ui.window.ComposeUIViewController
import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import org.koin.core.KoinApplication
import org.koin.dsl.module
import platform.UIKit.UIViewController

/** Koin, started the first time it is needed: once per process. */
private val koin: KoinApplication by lazy { initKoin(module { single { SaveLocation() } }) }

/** Entry point called from the iosApp Xcode project (ContentView.swift). */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController {
    koin
    return ComposeUIViewController { App() }
}
