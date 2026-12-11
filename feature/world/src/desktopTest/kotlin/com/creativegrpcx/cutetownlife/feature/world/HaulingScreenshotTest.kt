package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.LeaseOffer
import com.creativegrpcx.cutetownlife.core.sim.LeasedOutTricycle
import com.creativegrpcx.cutetownlife.core.sim.License
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders hauling and leasing out (CTL-1016, D-1503) to docs/screenshots/CTL-1016, portrait (412 x 915, sheets 412 x
 * 1400) and landscape (915 x 412), Light, placeholder art only: the jobs board's Deliveries (Fits my vehicle and All),
 * the Load and Deliver buttons with the HUD's cargo chip, and the Vehicles tab with a lease offer, a tricycle leased
 * out, another player's offer and the fleet row.
 */
class HaulingScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1016").apply { mkdirs() }
    private val atlas = Atlas.Placeholder

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    /** A licensed farmer at 10:20 riding a tricycle, with three hauls on the board (one of them taken by them). */
    private fun state(): GameState {
        val s = GameState.newSolo(seed = 1, role = Role.FARMER)
        val human = s.players.first { it.human }.copy(
            clock = Clock.at(10, 20),
            cash = 24_480,
            license = License(sinceDay = 3),
            vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 88)),
            riding = VehicleKind.TRICYCLE,
        )
        val day = s.date.day
        fun haul(id: Int, who: String, item: String, kg: Long, pay: Long, from: String, to: String) = Request(
            id = id,
            kind = RequestKind.HAUL,
            requester = who,
            itemId = item,
            count = kg,
            pay = pay,
            postedOn = day,
            dueDay = day + id - 1,
            place = from,
            to = to,
        )
        val requests = listOf(
            haul(1, "rosa", "rice", 120, 180, "Market", "Eatery"),
            haul(2, "ben", "corn", 260, 390, "Cooperative", "Fishing dock"),
            haul(3, "mel", "tomato", 40, 60, "Plaza", "Eatery"),
        )
        return s.copy(players = s.players.map { if (it.id == human.id) human else it }, requests = requests)
    }

    private fun GameState.me() = players.first { it.human }

    private fun shot(name: String, tall: Boolean = false, content: @Composable () -> Unit) =
        listOf(false, true).forEach { landscape ->
            val (w, h) = if (landscape) 915 to 412 else 412 to (if (tall) 1400 else 915)
            val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides landscape) {
                    CuteTownTheme {
                        val align = if (tall) Alignment.BottomCenter else Alignment.Center
                        Box(Modifier.fillMaxSize(), contentAlignment = align) { content() }
                    }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-${if (landscape) "landscape" else "portrait"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }

    @Test
    fun rendersTheDeliveriesThatFit() {
        val s = state()
        val requests = s.requestsView(s.me(), RequestFilter.Deliveries)
        assertTrue(requests.fitsOnly)
        assertEquals(listOf(1, 3), requests.open.map { it.requestId })
        val board = s.jobsBoard(s.me()).copy(tab = JobsTab.Requests, requests = requests)
        shot("board-deliveries-fit", tall = true) { JobsSheet(board, atlas) {} }
    }

    @Test
    fun rendersEveryDelivery() {
        val s = state()
        val requests = s.requestsView(s.me(), RequestFilter.Deliveries, fits = false)
        val board = s.jobsBoard(s.me()).copy(tab = JobsTab.Requests, requests = requests)
        shot("board-deliveries-all", tall = true) { JobsSheet(board, atlas) {} }
    }

    @Test
    fun rendersTheLoadAndDeliverButtonsWithTheCargoChip() {
        val base = state()
        val me = base.me()
        val taken = base.copy(requests = base.requests.map { if (it.id == 1) it.copy(takenBy = me.id) else it })
        val load = assertNotNull(taken.haulVerb(me, "Market"))
        val onFoot = assertNotNull(taken.haulVerb(me.copy(riding = null), "Market"))
        val loaded = taken.copy(requests = taken.requests.map { if (it.id == 1) it.copy(pickedUp = true) else it })
        val deliver = assertNotNull(loaded.haulVerb(me, "Eatery"))
        assertEquals(Verb.Deliver, deliver.verb)
        val hud = HudUi(
            time = "10:20",
            afterMidnight = false,
            date = "Dry 1 · Mon",
            weather = WeatherIcon.Clear,
            cash = "₱24,480",
            stamina = 80,
            maxStamina = 100,
            riding = true,
            ridingChip = "On the tricycle",
            cargoChip = loaded.cargoChipOf(me),
        )
        assertEquals("Cargo 120 / 150 kg", hud.cargoChip)
        shot("load-deliver-cargo") {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                HudClock(hud)
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ContextButton(load, "", atlas, keyHint = false, onClick = {})
                    ContextButton(onFoot, "", atlas, keyHint = false, onClick = {})
                    ContextButton(deliver, "", atlas, keyHint = false, onClick = {})
                }
            }
        }
    }

    @Test
    fun rendersOtherPlayersOffersBeforeRafs() {
        val base = state()
        val me = base.me().copy(riding = null, vehicles = emptyMap())
        val other = base.players.first { !it.human }
        val s = base.copy(
            players = base.players.map {
                when (it.id) {
                    me.id -> me

                    other.id -> it.copy(
                        name = "Mara",
                        vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 88)),
                    )

                    else -> it
                }
            },
            leaseOffers = listOf(LeaseOffer(other.id, VehicleKind.TRICYCLE, 250)),
        )
        val sheet = s.storeSheet(s.me(), StoreTab.Vehicles).let { sheet ->
            sheet.copy(rows = sheet.rows.filter { it.item is StoreItem.Lease })
        }
        assertEquals("Mara's tricycle", sheet.rows.first().name)
        shot("store-lease-offers", tall = true) { StoreSheetView(sheet, atlas) {} }
    }

    @Test
    fun rendersTheLeaseOutRowAndTheFleet() {
        val base = state()
        val me = base.me().copy(riding = null, fleet = listOf(Vehicle(VehicleKind.TRICYCLE, condition = 95)))
        val s = base.copy(players = base.players.map { if (it.id == me.id) me else it })
        val sheet = s.storeSheet(s.me(), StoreTab.Vehicles, boundary = 350).let { sheet ->
            sheet.copy(rows = sheet.rows.filter { it.item in TRICYCLE_ROWS })
        }
        assertNotNull(sheet.rows.single { it.item is StoreItem.LeaseOut }.stepper)
        shot("store-lease-out", tall = true) { StoreSheetView(sheet, atlas) {} }
    }

    @Test
    fun rendersAnOpenOfferAndATricycleLeasedOut() {
        val base = state()
        val me = base.me().copy(riding = null)
        val other = base.players.first { !it.human }
        val s = base.copy(
            players = base.players.map {
                when (it.id) {
                    me.id -> me.copy(
                        leasedOut = listOf(LeasedOutTricycle(VehicleKind.TRICYCLE, other.id, 300, since = 1)),
                    )

                    other.id -> it.copy(name = "Kai")

                    else -> it
                }
            },
            leaseOffers = listOf(LeaseOffer(me.id, VehicleKind.TRICYCLE, 300)),
        )
        val sheet = s.storeSheet(s.me(), StoreTab.Vehicles).let { sheet ->
            sheet.copy(rows = sheet.rows.filter { it.item in TRICYCLE_ROWS || it.item is StoreItem.LeasedTo })
        }
        shot("store-offered-leased-to", tall = true) { StoreSheetView(sheet, atlas) {} }
    }

    private companion object {
        val TRICYCLE_ROWS = setOf(
            StoreItem.Vehicle(VehicleKind.TRICYCLE),
            StoreItem.LeaseOut(VehicleKind.TRICYCLE),
            StoreItem.WithdrawLease,
        )
    }
}
