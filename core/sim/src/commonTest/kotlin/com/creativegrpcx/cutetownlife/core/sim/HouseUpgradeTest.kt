package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-828 (D-804): house upgrade 2, ₱80,000 and +10 more max stamina, only after upgrade 1. */
class HouseUpgradeTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private val shopping = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 200_000, clock = Clock.at(8, 0)) }

    @Test
    fun theDefaultsAreD804sStartingValues() {
        assertEquals(HouseTunables(upgrade2Price = 80_000, upgrade2Stamina = 10), t.house)
        assertEquals(80_000L, t.price(Upgrade.HOUSE_UPGRADE_2))
    }

    @Test
    fun upgradeTwoIsRefusedWithoutUpgradeOne() {
        val outcome = reduce(shopping, Action.BuyUpgrade(Upgrade.HOUSE_UPGRADE_2))
        assertEquals(Rejection.NeedsHouseUpgrade1, outcome.rejection)
        assertFalse(outcome.state.player.houseUpgrade2)
        assertEquals(200_000L, outcome.state.player.cash)
    }

    @Test
    fun bothUpgradesMakeMaxStaminaOneHundredTwenty() {
        val one = shopping.act(Action.BuyUpgrade(Upgrade.HOUSE_UPGRADE_1))
        val two = one.act(Action.BuyUpgrade(Upgrade.HOUSE_UPGRADE_2))
        assertTrue(two.player.houseUpgrade2)
        assertTrue(two.player.owns(Upgrade.HOUSE_UPGRADE_2))
        assertEquals(2, two.player.houseLevel)
        assertEquals(1, one.player.houseLevel)
        assertEquals(0, shopping.player.houseLevel)
        assertEquals(200_000L - 25_000 - 80_000, two.player.cash)
        assertEquals(-105_000L, two.player.flowsToday[MoneyFlow.UPGRADES])
        assertEquals(120, two.player.maxStamina(t))
        assertEquals(120, two.act(Action.Sleep).player.stamina) // a full night's sleep fills the bigger bar
        assertEquals(
            Rejection.AlreadyOwned(Upgrade.HOUSE_UPGRADE_2),
            reduce(two, Action.BuyUpgrade(Upgrade.HOUSE_UPGRADE_2)).rejection,
        )
    }

    @Test
    fun landTaxCountsUpgradeTwo() {
        val one = shopping.withPlayer { it.copy(houseUpgrade1 = true) }
        val two = one.withPlayer { it.copy(houseUpgrade2 = true) }
        assertEquals(one.propertyValue(one.player) + 80_000, two.propertyValue(two.player))
        assertEquals(800L, two.landTax(two.player) - one.landTax(one.player)) // 1% of ₱80,000
    }

    @Test
    fun upgradeTwoAndItsNumbersSurviveASave() {
        val custom = shopping.withPlayer { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
            .let { it.copy(tunables = it.tunables.copy(house = HouseTunables(upgrade2Price = 90_000))) }
        assertEquals(DecodeResult.Ok(custom, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(custom)))
    }

    @Test
    fun aVersion17SaveGetsTheDefaultsAndNoUpgradeTwo() {
        val played = reduce(GameState.newFarmer(seed = 3), Action.Sleep).state
        val envelope = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = envelope.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject - "house"
        val players = (state.getValue("players") as JsonArray).map {
            JsonObject(it.jsonObject - "houseUpgrade2")
        }
        val older = JsonObject(
            state + ("tunables" to JsonObject(tunables)) + ("players" to JsonArray(players)),
        )
        val text = JsonObject(mapOf("version" to JsonPrimitive(17), "state" to older)).toString()

        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(17, result.fromVersion)
        assertEquals(played, result.state)
        assertEquals(HouseTunables(), result.state.tunables.house)
        assertEquals(31, SaveCodec.CURRENT_VERSION)
    }
}
