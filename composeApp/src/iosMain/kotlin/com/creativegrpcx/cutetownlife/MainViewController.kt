package com.creativegrpcx.cutetownlife

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Hosted by the iOS app's SwiftUI shell (iosApp, added in a later pass). */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
