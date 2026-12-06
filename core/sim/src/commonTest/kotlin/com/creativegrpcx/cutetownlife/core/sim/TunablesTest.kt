package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TunablesTest {
    private fun set(vararg pairs: Pair<String, Any>): Tunables = Balance.DEFAULT.withOverrides(
        pairs.associate { (name, value) ->
            name to if (value is String) Json.parseToJsonElement(value) else JsonPrimitive(value as Number)
        },
    )

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    @Test
    fun everyTunableHasAStableNameAndTheDefaultsAreTheDocs() {
        assertEquals(Tunables.NAMES.size, Tunables.NAMES.toSet().size)
        assertTrue("npcFloorPercent" in Tunables.NAMES && "errandCost" in Tunables.NAMES)
        assertEquals(Balance.DEFAULT, Balance.DEFAULT.withOverrides(emptyMap()))
        assertEquals(emptyMap(), Balance.DEFAULT.changes())
        assertEquals(25, Balance.DEFAULT.npcFloorPercent)
        assertEquals(GameState.new(seed = 1).tunables, Balance.DEFAULT)
    }

    @Test
    fun rolesEvenLiftsTheWorkerAndTheButcher() {
        // CTL-830: shift and foreman rates +34% (280 → 375, 400 → 535), the pen 2 → 4 pigs; the coop and the
        // butcher's feed discount stay.
        assertEquals(375, Balance.DEFAULT.shiftRate)
        assertEquals(535, Balance.DEFAULT.foremanRate)
        assertEquals(4, Balance.DEFAULT.livestock.penCapacity)
        assertEquals(8, Balance.DEFAULT.livestock.coopCapacity)
        assertEquals(15, Balance.DEFAULT.livestock.butcherFeedDiscountPercent)
        assertEquals(4, GameState.newButcher(seed = 1).players.single().penCapacity)
        // The butcher's Livestock XP re-solved for the bigger pen (Focused XP, 110–130 a day).
        assertEquals(5, Balance.DEFAULT.xpPerAction[XpAction.FEED])
        assertEquals(40, Balance.DEFAULT.xpPerAction[XpAction.BUTCHER])
        assertEquals(6, Balance.DEFAULT.xpPerAction[XpAction.COLLECT])
    }

    @Test
    fun focusedXpPutsTheFarmerAndTheFisherBackInBand() {
        // CTL-832 (Focused XP, 110–130 a day): PLANT, WATER and HARVEST 15 → 8 together (farmer 223 → 118 a day),
        // CATCH 13 → 10 (fisher 148 → 115); CAST stays 1.
        val xp = Balance.DEFAULT.xpPerAction
        listOf(XpAction.PLANT, XpAction.WATER, XpAction.HARVEST).forEach { assertEquals(8, xp[it], it.name) }
        assertEquals(10, xp[XpAction.CATCH])
        assertEquals(1, xp[XpAction.CAST])
    }

    @Test
    fun overridesChangeOnlyTheNamedNumbers() {
        val tunables = set("stallRent" to 250, "villageDemand" to """{"rice":10}""")
        assertEquals(250, tunables.stallRent)
        assertEquals(mapOf(ItemIds.RICE to 10L), tunables.villageDemand)
        assertEquals(setOf("stallRent", "villageDemand"), tunables.changes().keys)
        assertEquals(Balance.DEFAULT.copy(stallRent = 250, villageDemand = mapOf(ItemIds.RICE to 10L)), tunables)
    }

    @Test
    fun aDottedNameSetsOneFieldOfANestedGroup() {
        // CTL-609: the livestock numbers are nested; a what-if still reaches each one and keeps the rest.
        val tunables = set("livestock.chickPrice" to 150, "livestock.porkYield" to 30, "cropYieldKg.rice" to 200)
        val livestock = Balance.DEFAULT.livestock.copy(chickPrice = 150, porkYield = 30)
        val crops = Balance.DEFAULT.cropYieldKg + (ItemIds.RICE to 200L)
        assertEquals(Balance.DEFAULT.copy(livestock = livestock, cropYieldKg = crops), tunables)
        // A dotted name on top of its whole group changes only that field.
        val both = set("livestock" to """{"coopCapacity":10}""", "livestock.chickPrice" to 150)
        assertEquals(LivestockTunables(coopCapacity = 10, chickPrice = 150), both.livestock)
        // The engine charges it.
        val butcher = GameState.newButcher(seed = 1, tunables)
        val cash = butcher.players.single().cash
        assertEquals(cash - 150, butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN)).players.single().cash)

        assertFailsWith<IllegalArgumentException> { set("livestock.chickPric" to 150) }
        assertFailsWith<IllegalArgumentException> { set("stallRent.rice" to 1) }
        assertFailsWith<IllegalArgumentException> { set("livestok.chickPrice" to 1) }
    }

    @Test
    fun anUnknownNameOrAWrongTypeNamesTheValidOnes() {
        val unknown = assertFailsWith<IllegalArgumentException> { set("npcFillPercent" to 85) }.message.orEmpty()
        assertTrue("npcFillPercent" in unknown, unknown)
        Tunables.NAMES.forEach { assertTrue(it in unknown, "$it missing from: $unknown") }

        val wrong = assertFailsWith<IllegalArgumentException> { set("stallRent" to """"cheap"""") }.message.orEmpty()
        assertTrue("stallRent" in wrong && "Long" in wrong, wrong)
        val notAMap = assertFailsWith<IllegalArgumentException> { set("villageDemand" to 5) }.message.orEmpty()
        assertTrue("villageDemand" in notAMap, notAMap)
        assertFailsWith<IllegalArgumentException> { set("salesTaxPercent" to 2.5) }
    }

    @Test
    fun theEngineReadsTheWorldsNumbers() {
        val tunables = set(
            "stallRent" to 333,
            "errandCost" to """{"minutes":25,"stamina":4}""",
            "vendorStartingCash" to 1_000,
            "villageDemand" to """{"tomato":50}""",
            "loanDays" to 10,
        )
        val start = GameState.newVendor(seed = 1, tunables)
        assertEquals(1_000, start.players.single().cash)
        assertEquals(mapOf(ItemIds.TOMATO to 60L), start.wholesaleStock) // normal stock: 1.2 days of 50

        val visited = start.copy(players = start.players.map { it.copy(clock = Clock.at(8, 0)) })
            .act(Action.TakeLoan(1_000))
        val player = visited.players.single()
        assertEquals(Clock.at(8, 25), player.clock)
        assertEquals(Balance.MAX_STAMINA - 4, player.stamina)
        assertEquals(Loan(1_000, tunables.loanDailyPayment(1_000), 10, days = 10), player.loan)
        assertEquals(105, tunables.loanDailyPayment(1_000))

        val night = visited.act(Action.Sleep)
        assertEquals(333, night.lastNight!!.players.single().rent)
        assertEquals(listOf(ItemIds.TOMATO), night.lastNight!!.goods.map { it.itemId })
        assertEquals(1_000 - 100, night.players.single().loanLeft) // 1 of 10 payments made
        assertIs<Rejection.NotTraded>(reduce(night, Action.BuyWholesale(ItemIds.RICE, 1)).rejection)
    }

    @Test
    fun aSaveKeepsItsOverridesAndAnOldSaveLoadsTheDefaults() {
        val tunables = set("npcFloorPercent" to 30, "rainChancePercent" to """{"DRY":0}""")
        val state = GameState.newFarmer(seed = 4, tunables).act(Action.Sleep)
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(state))).state
        assertEquals(tunables, loaded.tunables)
        assertEquals(state, loaded)

        // A save from before CTL-303 has no tunables, and its loans no term: they load with the defaults.
        val loan = Loan(5_000, Balance.DEFAULT.loanDailyPayment(5_000), paymentsLeft = 20)
        val withLoan = GameState.new(seed = 1).let { it.copy(players = it.players.map { p -> p.copy(loan = loan) }) }
        val save = Json.parseToJsonElement(SaveCodec.encode(withLoan)).jsonObject
        val inner = save.getValue("state").jsonObject
        val players = Json.parseToJsonElement(
            inner.getValue("players").toString().replace(""","days":28""", ""),
        )
        val old = JsonObject(save + ("state" to JsonObject(inner - "tunables" + ("players" to players)))).toString()
        assertTrue("tunables" !in old && "\"days\"" !in old, old)
        val oldLoaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state
        assertEquals(Balance.DEFAULT, oldLoaded.tunables)
        assertEquals(withLoan, oldLoaded)
        assertEquals(5_000 - 5_000 * 8 / 28, oldLoaded.players.single().loanLeft)
    }
}
