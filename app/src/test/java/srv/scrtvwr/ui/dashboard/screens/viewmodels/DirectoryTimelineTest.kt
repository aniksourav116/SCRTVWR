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
        val groups = directoryTimestampGroups(listOf(first, nextSecond, second), DirectorySortOrder.NewestFirst)

        assertEquals(listOf(1_729_850_001L, 1_729_850_000L), groups.map { it.timestampSeconds })
        assertEquals(listOf(first, second), groups.last().entries)
    }

    @Test
    fun fallbackUsesWholeSecondsAndCanJoinFilenameGroups() {
        val fromName = file("prefix_1729850000_a_b.jpg", 1_000L)
        val fallback = file("photo.jpg", 1_729_850_000_999L)
        val groups = directoryTimestampGroups(listOf(fromName, fallback), DirectorySortOrder.OldestFirst)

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
            val groups = directoryTimestampGroups(entries, sort)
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
            directoryTimestampGroups(entries, DirectorySortOrder.OldestFirst).map { it.timestampSeconds })
        assertEquals(listOf(200L, 100L),
            directoryTimestampGroups(entries, DirectorySortOrder.NameAscending).map { it.timestampSeconds })
        assertTrue(directoryTimestampGroups(emptyList(), DirectorySortOrder.NewestFirst).isEmpty())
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
