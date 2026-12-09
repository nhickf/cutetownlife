package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.ui.albumSeasonHeader
import kotlin.test.Test
import kotlin.test.assertEquals

/** The album's pure rules (CTL-954): its groups, and the page cut. */
class AlbumTest {
    private fun photo(n: Int, day: Int) = Photo("photo-$n", day, Clock.at(9, 0), "village-v1")

    @Test
    fun groupsAreSeasonsNewestFirstAndNewestFirstInside() {
        // Dry year 1 (days 1, 2), Rainy year 1 (day 30), Dry year 2 (day 113): taken in that order.
        val groups = albumGroups(listOf(photo(1, 1), photo(2, 2), photo(3, 30), photo(4, 113), photo(5, 113)))

        assertEquals(
            listOf(albumSeasonHeader(113), albumSeasonHeader(30), albumSeasonHeader(1)),
            groups.map { it.header },
        )
        assertEquals(listOf("Dry · Year 2", "Rainy · Year 1", "Dry · Year 1"), groups.map { it.header })
        assertEquals(
            listOf(listOf("photo-5", "photo-4"), listOf("photo-3"), listOf("photo-2", "photo-1")),
            groups.map {
                it.photos
            },
        )
    }

    @Test
    fun anEmptyAlbumHasNoGroups() {
        assertEquals(emptyList(), albumGroups(emptyList()))
    }

    @Test
    fun threeARowAndAPageCut() {
        val groups = albumGroups((1..7).map { photo(it, 1) } + listOf(photo(8, 30)))

        assertEquals(listOf(listOf("photo-8")), groups.first().photos.chunked(3))
        assertEquals(listOf(3, 3, 1), groups.last().photos.chunked(3).map { it.size })
        // A page of 5 takes the newer group whole and four of the older.
        val page = groups.firstPhotos(5)
        assertEquals(listOf(1, 4), page.map { it.photos.size })
        assertEquals(listOf("photo-7", "photo-6", "photo-5", "photo-4"), page.last().photos)
        assertEquals(emptyList(), groups.firstPhotos(0))
    }
}
