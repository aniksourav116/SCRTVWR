package srv.scrtvwr.ui.dashboard.screens.viewmodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class DirectorySizeCacheTest {
    @Test
    fun savedSizesRoundTripIncludingDescendantsUnicodeAndIncompleteStates() {
        val sizes = mapOf(
            "/storage/photos" to DirectorySize(10_000_000_000L, DirectorySizeStatus.Complete),
            "/storage/photos/旅行" to DirectorySize(50, DirectorySizeStatus.Complete),
            "/storage/partial" to DirectorySize(10, DirectorySizeStatus.Partial),
            "/storage/Android" to DirectorySize(status = DirectorySizeStatus.Skipped),
            "/storage/unreadable" to DirectorySize(status = DirectorySizeStatus.Unavailable),
            "/storage/unfinished" to DirectorySize(),
        )
        val output = ByteArrayOutputStream()
        writeDirectorySizes(output, sizes)
        assertEquals(sizes - "/storage/unfinished", readDirectorySizes(ByteArrayInputStream(output.toByteArray())))
    }

    @Test
    fun truncatedCacheDoesNotReturnPartiallyDecodedTotals() {
        val output = ByteArrayOutputStream()
        writeDirectorySizes(output, mapOf(
            "/storage/one" to DirectorySize(10, DirectorySizeStatus.Complete),
            "/storage/two" to DirectorySize(20, DirectorySizeStatus.Partial),
        ))
        val truncated = output.toByteArray().dropLast(1).toByteArray()
        val result = runCatching { readDirectorySizes(ByteArrayInputStream(truncated)) }
        assertTrue(result.exceptionOrNull() is IOException)
    }
}
