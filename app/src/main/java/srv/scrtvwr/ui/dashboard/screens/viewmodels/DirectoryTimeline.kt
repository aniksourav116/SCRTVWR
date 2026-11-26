package srv.scrtvwr.ui.dashboard.screens.viewmodels

import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.util.time.mediaTimestampSeconds

internal data class DirectoryTimestampGroup(
    val timestampSeconds: Long?,
    val entries: List<DirectoryEntry>,
)

/** Exact seconds, rather than calendar days or formatted date labels, define a group. */
internal fun directoryTimestampGroups(
    entries: List<DirectoryEntry>,
    sortOrder: DirectorySortOrder,
): List<DirectoryTimestampGroup> {
    val groups = entries.asSequence()
        .filterNot { it.isDirectory }
        .groupBy { entry ->
            mediaTimestampSeconds(entry.name, entry.lastModifiedMillis)
                .takeIf { it > 0L && it <= Long.MAX_VALUE / 1_000L }
        }
        .map { (timestamp, files) -> DirectoryTimestampGroup(timestamp, files) }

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
