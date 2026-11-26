package srv.scrtvwr.ui.dashboard.screens.viewmodels

import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.util.time.mediaTimestampSeconds

internal data class DirectoryTimestampGroup(
    val timestampSeconds: Long?,
    val entries: List<DirectoryEntry>,
)

/**
 * Connect adjacent resolved timestamps whose gap is strictly smaller than [toleranceSeconds].
 * Membership is chronological even when the listing is sorted by name or size. A chain can span
 * more than the tolerance overall; zero retains exact matches. Each group's earliest time is
 * its stable key, and its entries keep their order from the listing.
 */
internal fun directoryTimestampGroups(
    entries: List<DirectoryEntry>,
    sortOrder: DirectorySortOrder,
    toleranceSeconds: Long,
): List<DirectoryTimestampGroup> {
    val timedEntries = entries.asSequence()
        .filterNot { it.isDirectory }
        .map { entry ->
            val timestamp = mediaTimestampSeconds(entry.name, entry.lastModifiedMillis)
                .takeIf { it > 0L && it <= Long.MAX_VALUE / 1_000L }
            entry to timestamp
        }
        .toList()
    val groupStarts = mutableMapOf<Long, Long>()
    val tolerance = toleranceSeconds.coerceAtLeast(0L)
    var previousTimestamp: Long? = null
    var groupStart = 0L
    for (timestamp in timedEntries.mapNotNull { it.second }.distinct().sorted()) {
        if (previousTimestamp == null || timestamp - previousTimestamp >= tolerance) {
            groupStart = timestamp
        }
        groupStarts[timestamp] = groupStart
        previousTimestamp = timestamp
    }
    val groups = timedEntries.groupBy { (_, timestamp) -> timestamp?.let { groupStarts[it] } }
        .map { (timestamp, files) -> DirectoryTimestampGroup(timestamp, files.map { it.first }) }

    // Name and size orders retain the listing's order of first appearance. Date orders compare
    // the resolved timestamp, so a filename date takes precedence over modification time here too.
    return when (sortOrder) {
        DirectorySortOrder.NewestFirst -> groups.sortedWith(
            compareBy<DirectoryTimestampGroup> { it.timestampSeconds == null }
                .thenByDescending { it.timestampSeconds },
        )
        DirectorySortOrder.OldestFirst -> groups.sortedWith(
            compareBy<DirectoryTimestampGroup> { it.timestampSeconds == null }
                .thenBy { it.timestampSeconds },
        )
        else -> groups.sortedBy { it.timestampSeconds == null }
    }
}
