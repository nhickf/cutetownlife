package com.creativegrpcx.cutetownlife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.creativegrpcx.cutetownlife.atlas.Atlas
import com.creativegrpcx.cutetownlife.atlas.Sprite
import com.creativegrpcx.cutetownlife.core.sim.GameState

/** Placeholder shell until the world renderer (core:render) and feature:world land. */
@Composable
fun App() {
    val state = remember { GameState.new(seed = 42) }
    val cash = state.players.first().cash
    val atlas by produceState(Atlas.Placeholder) { value = Atlas.load() }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Cute Town Life", style = MaterialTheme.typography.headlineMedium)
                Text("${state.date.season} ${state.date.dayOfSeason}, year ${state.date.year} · P$cash")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (name in listOf("house/player", "building/barn", "Icon/Coin", "Icon/Calendar")) {
                        Sprite(atlas, name, Modifier.size(48.dp))
                    }
                }
                Text("v${AppVersion.NAME}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
