package com.creativegrpcx.cutetownlife.feature.play

import com.creativegrpcx.cutetownlife.core.data.GameVersion
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The play screens' ViewModels: the host setup's takes the slot to pick, the hosting screen's its slot. */
val playModule: Module = module {
    viewModelOf(::PlayTogetherViewModel)
    viewModel { (slot: Int?) -> HostSetupViewModel(slot, get(), get(), get()) }
    viewModel { (slot: Int) -> HostingViewModel(slot, get()) }
    viewModel { JoinViewModel(get(), getOrNull<GameVersion>()?.name ?: "dev") }
}
