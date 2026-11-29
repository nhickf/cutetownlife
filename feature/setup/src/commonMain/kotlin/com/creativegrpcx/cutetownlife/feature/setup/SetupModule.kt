package com.creativegrpcx.cutetownlife.feature.setup

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The setup screens' ViewModels. */
val setupModule: Module = module {
    viewModelOf(::TitleViewModel)
    viewModelOf(::SavesViewModel)
}
