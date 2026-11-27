package com.creativegrpcx.cutetownlife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.creativegrpcx.cutetownlife.core.sim.GameState

/** Placeholder shell until the world renderer (core:render) and feature:world land. */
@Composable
fun App() {
    val state = remember { GameState.new(seed = 42) }
    val cash = state.players.first().cash
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Cute Town Life", style = MaterialTheme.typography.headlineMedium)
                Text("${state.date.season} ${state.date.dayOfSeason}, year ${state.date.year} · P$cash")
                Text("v${AppVersion.NAME}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
