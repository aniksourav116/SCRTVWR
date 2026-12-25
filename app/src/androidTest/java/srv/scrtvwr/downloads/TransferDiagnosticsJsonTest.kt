package srv.scrtvwr.downloads

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferDiagnosticsJsonTest {
    @Test
    fun diagnosticsSurviveJsonRoundTripWithPartialWritesAndSizeGroups() {
        val original = TransferDiagnostics(
            elapsedNanos = 2_000_500_000, scanComplete = true, directoriesListed = 3,
            filesAttempted = 2, bytesWritten = 100_000,
            timingsNanos = mapOf(TransferPhase.Scan to 500_000_000, TransferPhase.Read to 123_456_000),
            sizeBuckets = listOf(TransferSizeBucket(1, 65_536, 1_000_000_000)) + List(3) { TransferSizeBucket() },
        )
        val restored = TransferDiagnostics.fromJson(JSONObject(original.toJson().toString()))

        assertEquals(original.elapsedMillis, restored.elapsedMillis, 0.000001)
        assertEquals(original.millis(TransferPhase.Read), restored.millis(TransferPhase.Read), 0.000001)
        assertEquals(original.sizeBuckets, restored.sizeBuckets)
        assertEquals(100_000L, restored.bytesWritten)
        assertEquals(65_536L, restored.completedBytes)
        assertEquals(3, restored.directoriesListed)
        assertEquals(2, restored.filesAttempted)
        assertTrue(restored.scanComplete)
        val buckets = restored.toJson().getJSONArray("sizeBuckets")
        assertEquals(65_536L, buckets.getJSONObject(0).getLong("maxBytesInclusive"))
        assertEquals(65_537L, buckets.getJSONObject(1).getLong("minBytesInclusive"))
        assertTrue(buckets.getJSONObject(3).isNull("maxBytesInclusive"))
    }

    @Test
    fun exportIsVersionedAndMarksUnknownMeasurementsAsNull() {
        val task = HttpDownload(
            source = "http://example.test/folder/", name = "folder", isDirectory = true,
            destination = "content://storage/tree/test", destinationLabel = "USB storage",
            status = DownloadStatus.Cancelled, filesTotal = 8, filesSkipped = 3,
            diagnostics = TransferDiagnostics(),
        )
        val exported = JSONObject(HttpDownloads.exportDiagnostics(task))
        val savedTask = exported.getJSONObject("task")
        val diagnostics = savedTask.getJSONObject("diagnostics")

        assertEquals(1, exported.getInt("schemaVersion"))
        assertEquals("documentProvider", exported.getJSONObject("transferSettings").getString("destinationKind"))
        assertEquals("Cancelled", savedTask.getString("status"))
        assertEquals(8, savedTask.getInt("filesDiscovered"))
        assertEquals(3, savedTask.getInt("filesSkipped"))
        assertFalse(savedTask.getBoolean("fileCountFinal"))
        assertTrue(savedTask.isNull("currentFileTotalBytes"))
        assertTrue(diagnostics.getJSONObject("metrics").isNull("averageCompletedFileMs"))
        assertTrue(diagnostics.getJSONObject("metrics").isNull("overallBytesPerSecond"))
        assertTrue(JSONObject(HttpDownloads.exportDiagnostics(task.copy(diagnostics = null)))
            .getJSONObject("task").isNull("diagnostics"))
    }
}
