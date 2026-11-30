package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.AtlasSprite
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.yieldUnits
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FarmingTest {
    private suspend fun village() =
        TiledMap.parse("village-v1", TestMaps.read("files/maps/village-v1.tmj").decodeToString())

    @Test
    fun theTileInFrontComesFirstThenTheSidesThenTheCorners() = runTest {
        val map = village()
        // Below plot 1 at (13, 2): facing up it is that one, though plots 0 and 2 are in reach too.
        assertEquals(1, plotInReach(map, Tile(13, 3), Facing.Up, leased = 4)?.plotIndex)
        // Facing away: the side tile (13, 2) is nearer than the corners.
        assertEquals(1, plotInReach(map, Tile(13, 3), Facing.Down, leased = 4)?.plotIndex)
        // Only corners: the lower index.
        assertEquals(0, plotInReach(map, Tile(11, 3), Facing.Down, leased = 4)?.plotIndex)
        // Never the plot underfoot, never one not leased.
        assertEquals(1, plotInReach(map, Tile(12, 2), Facing.Left, leased = 4)?.plotIndex)
        assertNull(plotInReach(map, Tile(17, 3), Facing.Up, leased = 4), "plot 5 isn't leased")
        assertNull(plotInReach(map, Tile(5, 3), Facing.Up, leased = 4))
    }

    @Test
    fun theSeedPickerShowsTheSeasonTheDaysTheYieldAndWhatIsLocked() {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val player = state.players.first { it.human }
        val picker = seedPicker(state, player, 2)
        assertEquals("Plot 3 · Empty", picker.title)
        assertEquals(Catalog.crops.size, picker.rows.size)
        val firstOff = picker.rows.indexOfFirst { !it.bestNow }
        assertTrue(picker.rows.drop(firstOff).none { it.bestNow }, "in season first")

        val tomato = picker.rows.single { it.cropId == "tomato" }
        assertEquals("best now", tomato.season, "tomato's best season is Dry")
        // 4 days x the farmer's 90%, rounded down: 3 days.
        val kg = state.tunables.yieldUnits(Catalog.item("tomato"), state.date.season)
        assertEquals("3 days · $kg kg", tomato.meta)
        assertEquals(pesos(30), tomato.price)
        assertNull(tomato.locked)

        val eggplant = picker.rows.single { it.cropId == "eggplant" }
        assertTrue(eggplant.meta.endsWith(" x2"), "eggplant regrows once")
        assertEquals("off-season", eggplant.season)

        val level = player.level(Skill.FARMING)
        Catalog.crops.filter { it.crop!!.farmingLevel > level }.forEach { crop ->
            assertEquals(
                "Unlocks at Farming ${crop.crop!!.farmingLevel}",
                picker.rows.single {
                    it.cropId == crop.id
                }.locked,
            )
        }
    }

    @Test
    fun anEmptyPlotWithoutMoneyForSeedsSaysNoSeeds() {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val broke = state.players.first { it.human }.copy(cash = 10)
        val verb = plotVerb(state, broke, 0, held = null)
        assertEquals(Verb.Plant, verb.verb)
        assertEquals("No seeds", verb.blocked?.label)
    }

    @Test
    fun aTiredPlayerIsToldTheNumbers() {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val tired = state.players.first { it.human }.copy(stamina = 2)
        val verb = plotVerb(state, tired, 0, held = null)
        assertEquals(Blocked("Too tired", "Planting needs 3 stamina, you have 2."), verb.blocked)
    }

    @Test
    fun floatsMergeOnlyWithTheSameKindAndLabel() {
        assertTrue(FloatText(FloatKind.Item, 1, "Tomato").mergesWith(FloatText(FloatKind.Item, 3, "Tomato")))
        assertTrue(!FloatText(FloatKind.Item, 1, "Tomato").mergesWith(FloatText(FloatKind.Item, 1, "Corn")))
        assertEquals("−3", FloatText(FloatKind.Cost, -3).text)
        assertEquals("-₱30", FloatText(FloatKind.Money, -30).text)
        assertEquals("+18 Tomato", FloatText(FloatKind.Item, 18, "Tomato").text)
    }

    @Test
    fun aCropShowsItsStageByGrowthAndTheRipeFrameOnlyWhenReady() {
        fun sprite(stage: PlotStage, grown: Int) = cropSprite(PlotUi(0, Tile(0, 0), stage, "tomato", grown))
        // Tomato over 3 days: the seeds, then floor(grown% x 5).
        assertEquals("crop/tomato/0", sprite(PlotStage.Dry, 0))
        assertEquals("crop/tomato/1", sprite(PlotStage.Dry, 33))
        assertEquals("crop/tomato/3", sprite(PlotStage.Dry, 66))
        // Fully grown but not yet ripe (before the night turns it): never the ripe frame.
        assertEquals("crop/tomato/4", sprite(PlotStage.Dry, 100))
        assertEquals("crop/tomato/${CROP_STAGES - 1}", sprite(PlotStage.Ready, 100))
        // Watered today: the same stage on wet soil.
        assertEquals("crop/tomato/1-wet", sprite(PlotStage.Watered, 33))
        assertNull(cropSprite(PlotUi(0, Tile(0, 0), PlotStage.Empty)))
    }

    @Test
    fun aPlantedPlotCarriesHowFarItHasGrown() = runTest {
        val map = village()
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val player = state.players.first { it.human }
        val growing = Plot.Growing("tomato", 2, wateredToday = true, daysNeeded = 4, yieldUnits = 25, regrowsLeft = 0)
        val plots = plotsOn(map, player.copy(plots = listOf(growing, Plot.Ready("corn", 20, 183, 0), Plot.Empty)))
            .associateBy { it.index }
        assertEquals(PlotUi(0, Tile(12, 2), PlotStage.Watered, "tomato", 50), plots[0])
        assertEquals(100, plots[1]?.grownPercent)
        assertEquals(0, plots[2]?.grownPercent)
    }

    @Test
    fun aCropFillsItsTileFromTheAtlasElseAPlaceholderBox() = runTest {
        val map = village()
        val plot = PlotUi(0, Tile(12, 2), PlotStage.Dry, "tomato", 50)
        val tile = map.rectOf(plot.tile)
        val atlas = Atlas(image = null, sprites = mapOf("crop/tomato/2" to AtlasSprite(0, 0, 16, 16)))
        assertEquals(tile, cropSprites(map, listOf(plot), atlas).single().rect)
        val box = cropSprites(map, listOf(plot), Atlas.Placeholder).single()
        assertEquals("crop/tomato/2", box.sprite)
        assertTrue(box.rect.w < tile.w, "a small box while growing")
    }

    @Test
    fun leasedPlotsGetTilledSoilOnceTheAtlasHasItElseTheOutlinesStay() = runTest {
        val map = village()
        val plots = listOf(PlotUi(0, Tile(12, 2), PlotStage.Empty), PlotUi(1, Tile(13, 2), PlotStage.Dry, "tomato", 50))
        assertTrue(showsPlotOutlines(Atlas.Placeholder))
        assertEquals(emptyList(), soilDecals(map, plots, Atlas.Placeholder))

        val atlas = Atlas(image = null, sprites = mapOf(TILLED_SOIL to AtlasSprite(0, 0, 16, 16)))
        assertTrue(!showsPlotOutlines(atlas))
        // Under every leased plot, empty or planted, filling its tile.
        val decals = soilDecals(map, plots, atlas)
        assertEquals(listOf(TILLED_SOIL, TILLED_SOIL), decals.map { it.sprite })
        assertEquals(plots.map { map.rectOf(it.tile) }, decals.map { it.rect })
    }
}
