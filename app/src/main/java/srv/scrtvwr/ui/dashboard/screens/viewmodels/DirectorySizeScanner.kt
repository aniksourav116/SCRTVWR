package srv.scrtvwr.ui.dashboard.screens.viewmodels

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.ui.sort.entryComparator
import java.io.File
import java.io.IOException

enum class DirectorySizeStatus { Pending, Complete, Partial, Skipped, Unavailable }

data class DirectorySize(
    val bytes: Long = 0L,
    val status: DirectorySizeStatus = DirectorySizeStatus.Pending,
)

/** Shared totals survive listing changes; only an explicit reload replaces measured values. */
internal class DirectorySizeScanner(
    root: File,
    private val totals: MutableMap<String, DirectorySize> = HashMap(),
) {
    private val originalRoot = root.absoluteFile
    private val root = root.canonicalFile

    fun cached(directory: File): DirectorySize? = try {
        totals[key(directory)]
    } catch (_: IOException) { null } catch (_: SecurityException) { null }

    private fun key(directory: File): String =
        if (directory.absoluteFile == originalRoot) root.path else
            directory.absoluteFile.parentFile?.canonicalFile?.resolve(directory.name)?.path ?: directory.canonicalPath

    /** Counts all files, including hidden files, without opening their contents or archives. */
    suspend fun measure(
        directory: File,
        recalculate: Boolean = false,
        onCalculated: suspend () -> Unit = {},
    ): DirectorySize {
        val context = currentCoroutineContext()
        context.ensureActive()
        val identity = try {
            key(directory)
        } catch (_: IOException) {
            return DirectorySize(status = DirectorySizeStatus.Unavailable)
        } catch (_: SecurityException) {
            return DirectorySize(status = DirectorySizeStatus.Unavailable)
        }
        if (!recalculate) totals[identity]?.let { return it }
        suspend fun remember(path: String, size: DirectorySize): DirectorySize {
            totals[path] = size
            onCalculated()
            return size
        }
        val target = try {
            val canonical = directory.canonicalFile
            // Canonicalize the parent separately so aliases of the storage root still work,
            // while a listed folder that is itself a symbolic link is skipped.
            val expected = directory.absoluteFile.parentFile?.canonicalFile?.resolve(directory.name)
            if (directory.absoluteFile != originalRoot && expected != canonical) {
                return remember(identity, DirectorySize(status = DirectorySizeStatus.Skipped))
            }
            canonical
        } catch (_: IOException) {
            return remember(identity, DirectorySize(status = DirectorySizeStatus.Unavailable))
        } catch (_: SecurityException) {
            return remember(identity, DirectorySize(status = DirectorySizeStatus.Unavailable))
        }
        if (!target.isWithin(root) || isSystemManagedDirectory(target, root)) {
            return remember(identity, DirectorySize(status = DirectorySizeStatus.Skipped))
        }

        // Explicit stack keeps deeply nested folders from exhausting the JVM call stack.
        val pending = ArrayDeque<Frame>()
        pending.add(Frame(target))
        while (pending.isNotEmpty()) {
            context.ensureActive()
            val frame = pending.last()
            if (frame.children == null) {
                frame.children = try {
                    frame.directory.listFiles()
                } catch (_: SecurityException) { null }
                if (frame.children == null) {
                    remember(frame.directory.path, DirectorySize(status = DirectorySizeStatus.Unavailable))
                    pending.removeLast()
                    pending.lastOrNull()?.partial = true
                    continue
                }
            }
            val children = frame.children!!
            if (frame.index == children.size) {
                val result = DirectorySize(frame.bytes,
                    if (frame.partial) DirectorySizeStatus.Partial else DirectorySizeStatus.Complete)
                remember(frame.directory.path, result)
                pending.removeLast()
                pending.lastOrNull()?.include(result)
                continue
            }
            val child = children[frame.index++]
            try {
                // Skip symbolic links, including loops and links to another storage volume.
                if (child.canonicalPath != child.absolutePath || !child.isWithin(root) ||
                    isSystemManagedDirectory(child, root)) {
                    frame.partial = true
                    if (child.isDirectory) remember(child.path, DirectorySize(status = DirectorySizeStatus.Skipped))
                } else if (child.isDirectory) {
                    val cached = if (recalculate) null else totals[child.path]
                    if (cached != null) frame.include(cached) else pending.add(Frame(child))
                } else if (child.isFile && child.canRead()) {
                    frame.bytes += child.length()
                } else {
                    frame.partial = true
                }
            } catch (_: IOException) {
                frame.partial = true
            } catch (_: SecurityException) {
                frame.partial = true
            }
        }
        context.ensureActive()
        return totals.getValue(target.path)
    }

    private class Frame(val directory: File) {
        var children: Array<File>? = null
        var index = 0
        var bytes = 0L
        var partial = false

        fun include(size: DirectorySize) {
            bytes += size.bytes
            partial = partial || size.status != DirectorySizeStatus.Complete
        }
    }
}

internal fun isSystemManagedDirectory(directory: File, root: File): Boolean =
    directory.isWithin(File(root, "Android"))

private fun File.isWithin(root: File): Boolean =
    path == root.path || path.startsWith(root.path.trimEnd(File.separatorChar) + File.separator)

/** Unknown directory totals stay after measured folders for either size order. */
internal fun List<DirectoryEntry>.sortedForPurgeMode(order: DirectorySortOrder): List<DirectoryEntry> {
    val comparator = order.entryComparator(
        directoriesFirst = true, isDirectory = DirectoryEntry::isDirectory, name = DirectoryEntry::name,
        lastModified = DirectoryEntry::lastModifiedMillis,
        size = { it.directorySize?.bytes ?: it.sizeBytes }, path = DirectoryEntry::path,
    )
    val bySize = order == DirectorySortOrder.LargestFirst || order == DirectorySortOrder.SmallestFirst
    return sortedWith(Comparator { left, right ->
        if (bySize && left.isDirectory && right.isDirectory) {
            val known = compareValues(left.hasKnownDirectorySize(), right.hasKnownDirectorySize())
            if (known != 0) return@Comparator -known
        }
        comparator.compare(left, right)
    })
}

private fun DirectoryEntry.hasKnownDirectorySize(): Boolean =
    directorySize?.status == DirectorySizeStatus.Complete || directorySize?.status == DirectorySizeStatus.Partial
