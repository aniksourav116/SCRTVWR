package srv.scrtvwr.ui.dashboard.screens.viewmodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.util.time.mediaTimestampSeconds

class DirectoryTimelineTest {
    @Test
    fun filenameRuleMatchesViewerIncludingPrefixesWithUnderscores() {
        assertEquals(1_729_850_000L, mediaTimestampSeconds("some_prefix_1729850000_x_y.jpg", 9_000L))
        assertEquals(9L, mediaTimestampSeconds("1729850000_x_y.jpg", 9_999L))
        assertEquals(9L, mediaTimestampSeconds("prefix_not-a-time_x_y.jpg", 9_999L))
        assertEquals(9L, mediaTimestampSeconds("prefix_999999999999999999999_x_y.jpg", 9_999L))
        assertEquals(0L, mediaTimestampSeconds("prefix_0_x_y.jpg", 9_999L))
    }

    @Test
    fun identicalFilenameTimesGroupDespiteDifferentModificationTimes() {
        val first = file("prefix_1729850000_a_b.jpg", 1_000L)
        val second = file("other_1729850000_c_d.jpg", 2_000L)
        val nextSecond = file("prefix_1729850001_a_b.jpg", 1_000L)
        val groups = directoryTimestampGroups(listOf(first, nextSecond, second), DirectorySortOrder.NewestFirst, 0L)

        assertEquals(listOf(1_729_850_001L, 1_729_850_000L), groups.map { it.timestampSeconds })
        assertEquals(listOf(first, second), groups.last().entries)
    }

    @Test
    fun fallbackUsesWholeSecondsAndCanJoinFilenameGroups() {
        val fromName = file("prefix_1729850000_a_b.jpg", 1_000L)
        val fallback = file("photo.jpg", 1_729_850_000_999L)
        val groups = directoryTimestampGroups(listOf(fromName, fallback), DirectorySortOrder.OldestFirst, 0L)

        assertEquals(1, groups.size)
        assertEquals(listOf(fromName, fallback), groups.single().entries)
    }

    @Test
    fun unknownTimesStayTogetherAtEndAndFoldersAreExcluded() {
        val unknown = file("photo.jpg", 0L)
        val invalid = file("prefix_-1_a_b.jpg", 10_000L)
        val overflow = file("prefix_9223372036854775807_a_b.jpg", 10_000L)
        val known = file("known.jpg", 10_000L)
        val folder = file("folder", 10_000L).copy(isDirectory = true)
        val entries = listOf(unknown, folder, invalid, known, overflow)

        for (sort in DirectorySortOrder.entries) {
            val groups = directoryTimestampGroups(entries, sort, 30L)
            assertEquals(listOf(unknown, invalid, overflow), groups.last().entries)
            assertEquals(null, groups.last().timestampSeconds)
            assertTrue(groups.flatMap { it.entries }.none { it.isDirectory })
        }
    }

    @Test
    fun oldestFirstUsesResolvedTimesAndNameOrderKeepsFirstAppearance() {
        val newer = file("a_200_x_y.jpg", 1_000L)
        val older = file("b_100_x_y.jpg", 2_000L)
        val entries = listOf(newer, older)

        assertEquals(listOf(100L, 200L),
            directoryTimestampGroups(entries, DirectorySortOrder.OldestFirst, 0L).map { it.timestampSeconds })
        assertEquals(listOf(200L, 100L),
            directoryTimestampGroups(entries, DirectorySortOrder.NameAscending, 0L).map { it.timestampSeconds })
        assertTrue(directoryTimestampGroups(emptyList(), DirectorySortOrder.NewestFirst, 30L).isEmpty())
    }

    @Test
    fun neighboringGapsFormAChainRegardlessOfListingOrder() {
        val early = file("prefix_100_a_b.jpg", 9_000L)
        val middle = file("prefix_129_a_b.jpg", 1_000L)
        val late = file("prefix_158_a_b.jpg", 2_000L)
        val entries = listOf(late, early, middle)

        for (order in DirectorySortOrder.entries) {
            val groups = directoryTimestampGroups(entries, order, 30L)
            assertEquals(1, groups.size)
            assertEquals(100L, groups.single().timestampSeconds)
            assertEquals(entries, groups.single().entries)
        }
    }

    @Test
    fun gapEqualToToleranceBreaksTheChain() {
        val early = file("prefix_100_a_b.jpg", 0L)
        val middle = file("prefix_129_a_b.jpg", 0L)
        val boundary = file("prefix_159_a_b.jpg", 0L)
        val entries = listOf(boundary, middle, early)
        val newest = directoryTimestampGroups(entries, DirectorySortOrder.NewestFirst, 30L)

        assertEquals(listOf(159L, 100L), newest.map { it.timestampSeconds })
        assertEquals(listOf(boundary), newest.first().entries)
        assertEquals(listOf(middle, early), newest.last().entries)
        assertEquals(listOf(100L, 159L),
            directoryTimestampGroups(entries, DirectorySortOrder.OldestFirst, 30L).map { it.timestampSeconds })
        assertEquals(1, directoryTimestampGroups(entries, DirectorySortOrder.NewestFirst, 31L).size)
    }

    @Test
    fun modificationTimeFallbackCanBridgeFilenameTimes() {
        val early = file("prefix_100_a_b.jpg", 999_000L)
        val bridge = file("photo.jpg", 129_999L)
        val late = file("prefix_158_a_b.jpg", 1_000L)
        val entries = listOf(early, late, bridge)

        assertEquals(entries,
            directoryTimestampGroups(entries, DirectorySortOrder.NameAscending, 30L).single().entries)
        assertEquals(2, directoryTimestampGroups(listOf(early, late), DirectorySortOrder.NameAscending, 30L).size)
    }

    @Test
    fun releaseToleranceCanJoinImagesOutsideDebugTolerance() {
        val early = file("prefix_100_a_b.jpg", 0L)
        val later = file("prefix_219_a_b.jpg", 0L)
        val entries = listOf(early, later)

        assertEquals(2, directoryTimestampGroups(entries, DirectorySortOrder.NewestFirst, 30L).size)
        assertEquals(1, directoryTimestampGroups(entries, DirectorySortOrder.NewestFirst, 120L).size)
        assertEquals(2, directoryTimestampGroups(entries, DirectorySortOrder.NewestFirst, 119L).size)
    }

    private fun file(name: String, modifiedMillis: Long) = DirectoryEntry(
        name = name,
        path = "/media/$name",
        isDirectory = false,
        sizeBytes = 1L,
        lastModifiedMillis = modifiedMillis,
        mediaType = DirectoryMediaType.Image,
    )
}
