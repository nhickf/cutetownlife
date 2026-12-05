package com.creativegrpcx.cutetownlife.feature.settings

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The settings screen's ViewModel. */
val settingsModule: Module = module {
    viewModelOf(::SettingsViewModel)
}
