package srv.scrtvwr.ui.dashboard.screens.viewmodels

import android.util.AtomicFile
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Accessed under the view model's size-cache mutex, always on the IO dispatcher. */
internal class DirectorySizeCache(file: File) {
    private val storage = AtomicFile(file)
    val totals: MutableMap<String, DirectorySize> = HashMap()
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        try {
            storage.openRead().use { totals.putAll(readDirectorySizes(it)) }
        } catch (_: IOException) {
            // Missing or damaged cache: calculate missing values when Purge Mode is used.
        }
    }

    fun save() {
        var stream: FileOutputStream? = null
        try {
            stream = storage.startWrite()
            writeDirectorySizes(stream, totals)
            storage.finishWrite(stream)
        } catch (_: IOException) {
            storage.failWrite(stream)
        }
    }
}

private const val SIZE_CACHE_VERSION = 1

internal fun readDirectorySizes(input: InputStream): Map<String, DirectorySize> {
    val data = DataInputStream(input)
    if (data.readInt() != SIZE_CACHE_VERSION) throw IOException("Unknown directory size cache version")
    val count = data.readInt()
    if (count < 0) throw IOException("Invalid directory size count")
    val result = HashMap<String, DirectorySize>()
    repeat(count) {
        val path = data.readUTF()
        val bytes = data.readLong()
        val status = DirectorySizeStatus.entries.getOrNull(data.readInt())
        if (bytes < 0 || status == null || status == DirectorySizeStatus.Pending) {
            throw IOException("Invalid cached directory size")
        }
        result[path] = DirectorySize(bytes, status)
    }
    return result
}

internal fun writeDirectorySizes(output: OutputStream, sizes: Map<String, DirectorySize>) {
    val completed = sizes.filterValues { it.status != DirectorySizeStatus.Pending }
    val data = DataOutputStream(output)
    data.writeInt(SIZE_CACHE_VERSION)
    data.writeInt(completed.size)
    for ((path, size) in completed) {
        data.writeUTF(path)
        data.writeLong(size.bytes)
        data.writeInt(size.status.ordinal)
    }
    data.flush()
}
