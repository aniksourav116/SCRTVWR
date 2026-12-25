package srv.scrtvwr.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferDiagnosticsTest {
    @Test
    fun ratesExcludeScanAndAveragesUseOnlyCompletedFiles() {
        val diagnostics = TransferDiagnostics(
            elapsedNanos = 5_000_000_000, scanComplete = true,
            filesAttempted = 3, bytesWritten = 10_000,
            timingsNanos = mapOf(TransferPhase.Scan to 1_000_000_000),
            sizeBuckets = listOf(TransferSizeBucket(2, 8_000, 3_000_000_000)) + List(3) { TransferSizeBucket() },
        )

        assertEquals(2_000.0, requireNotNull(diagnostics.overallBytesPerSecond), 0.001)
        assertEquals(2_500.0, requireNotNull(diagnostics.transferBytesPerSecond), 0.001)
        assertEquals(0.5, requireNotNull(diagnostics.filesPerSecond), 0.001)
        assertEquals(4_000.0, requireNotNull(diagnostics.averageFileBytes), 0.001)
        assertEquals(1_500.0, requireNotNull(diagnostics.averageFileMillis), 0.001)
        assertEquals(8_000L, diagnostics.completedBytes)
    }

    @Test
    fun emptyOrAllSkippedTasksHaveNoFileAverages() {
        val empty = TransferDiagnostics()
        assertNull(empty.overallBytesPerSecond)
        assertNull(empty.transferBytesPerSecond)
        assertNull(empty.filesPerSecond)
        assertNull(empty.averageFileBytes)
        assertNull(empty.averageFileMillis)

        val skipped = empty.copy(elapsedNanos = 1_000_000_000, scanComplete = true)
        assertEquals(0.0, requireNotNull(skipped.filesPerSecond), 0.0)
        assertNull(skipped.averageFileBytes)
        assertNull(skipped.averageFileMillis)
    }

    @Test
    fun bucketsIncludeZeroByteFilesAndRespectSizeBoundaries() {
        val recorder = TransferDiagnosticsRecorder()
        listOf<Long>(0, 65_536, 65_537, 1_048_576, 1_048_577, 16_777_216, 16_777_217).forEach {
            recorder.completedFile(it, 1_000_000)
        }
        val snapshot = recorder.snapshot()

        assertEquals(listOf(2, 2, 2, 1), snapshot.sizeBuckets.map { it.files })
        assertEquals(7, snapshot.completedFiles)
        assertEquals(1.0, requireNotNull(snapshot.averageFileMillis), 0.0)
        assertTrue(snapshot.elapsedNanos >= 0)
        recorder.completedFile(1, 1_000_000)
        assertEquals(7, snapshot.completedFiles) // An already published snapshot cannot change.
    }

    @Test
    fun aFailedMeasuredOperationStillStopsItsPhase() {
        val recorder = TransferDiagnosticsRecorder()
        runCatching { recorder.measure(TransferPhase.Write) { error("Storage failure") } }
        val first = recorder.snapshot()
        val second = recorder.snapshot()

        assertEquals(first.timingsNanos[TransferPhase.Write], second.timingsNanos[TransferPhase.Write])
        assertTrue(first.millis(TransferPhase.Write) >= 0)
    }
}
