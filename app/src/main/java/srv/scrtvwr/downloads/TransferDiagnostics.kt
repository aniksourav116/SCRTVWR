package srv.scrtvwr.downloads

import org.json.JSONArray
import org.json.JSONObject

enum class TransferPhase(val key: String) {
    Scan("scan"), DirectoryListing("directoryListing"), DestinationSetup("destinationSetup"),
    Response("requestToResponse"), Read("networkRead"), Write("destinationWrite"),
    Open("streamOpen"), Close("streamClose"), Commit("fileCommit"),
}

data class TransferSizeBucket(
    val files: Int = 0,
    val bytes: Long = 0,
    val elapsedNanos: Long = 0,
)

/** Bounded aggregates, rather than a growing per-file or per-buffer log. */
data class TransferDiagnostics(
    val elapsedNanos: Long = 0,
    val scanComplete: Boolean = false,
    val directoriesListed: Int = 0,
    val filesAttempted: Int = 0,
    val bytesWritten: Long = 0,
    val timingsNanos: Map<TransferPhase, Long> = emptyMap(),
    val sizeBuckets: List<TransferSizeBucket> = List(4) { TransferSizeBucket() },
) {
    fun millis(phase: TransferPhase): Double = (timingsNanos[phase] ?: 0L) / 1_000_000.0
    val elapsedMillis: Double get() = elapsedNanos / 1_000_000.0
    val transferMillis: Double get() = (elapsedMillis - millis(TransferPhase.Scan)).coerceAtLeast(0.0)
    val completedFiles: Int get() = sizeBuckets.sumOf { it.files }
    val completedBytes: Long get() = sizeBuckets.sumOf { it.bytes }
    val completedFileMillis: Double get() = sizeBuckets.sumOf { it.elapsedNanos } / 1_000_000.0
    val averageFileBytes: Double? get() = average(completedBytes.toDouble(), completedFiles)
    val averageFileMillis: Double? get() = average(completedFileMillis, completedFiles)
    val filesPerSecond: Double? get() = rate(completedFiles.toDouble(), transferMillis)
    val overallBytesPerSecond: Double? get() = rate(bytesWritten.toDouble(), elapsedMillis)
    val transferBytesPerSecond: Double? get() = rate(bytesWritten.toDouble(), transferMillis)

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("elapsedMs", elapsedMillis)
        put("scanComplete", scanComplete)
        put("directoriesListed", directoriesListed)
        put("filesAttempted", filesAttempted)
        put("bytesWritten", bytesWritten)
        put("timingsMs", JSONObject().apply {
            TransferPhase.entries.forEach { put(it.key, millis(it)) }
        })
        put("metrics", JSONObject().apply {
            put("transferElapsedMs", transferMillis)
            put("completedFiles", completedFiles)
            put("completedBytes", completedBytes)
            put("completedFileElapsedMs", completedFileMillis)
            put("averageCompletedFileBytes", averageFileBytes ?: JSONObject.NULL)
            put("averageCompletedFileMs", averageFileMillis ?: JSONObject.NULL)
            put("completedFilesPerSecond", filesPerSecond ?: JSONObject.NULL)
            put("overallBytesPerSecond", overallBytesPerSecond ?: JSONObject.NULL)
            put("transferBytesPerSecond", transferBytesPerSecond ?: JSONObject.NULL)
        })
        put("sizeBuckets", JSONArray().apply {
            sizeBuckets.forEachIndexed { index, bucket ->
                put(JSONObject().apply {
                    put("minBytesInclusive", if (index == 0) 0L else BUCKET_LIMITS[index - 1] + 1)
                    put("maxBytesInclusive", BUCKET_LIMITS.getOrNull(index) ?: JSONObject.NULL)
                    put("files", bucket.files)
                    put("bytes", bucket.bytes)
                    put("elapsedMs", bucket.elapsedNanos / 1_000_000.0)
                    put("averageFileMs", average(bucket.elapsedNanos / 1_000_000.0, bucket.files) ?: JSONObject.NULL)
                    put("bytesPerSecond", rate(bucket.bytes.toDouble(), bucket.elapsedNanos / 1_000_000.0) ?: JSONObject.NULL)
                })
            }
        })
    }

    companion object {
        internal val BUCKET_LIMITS = listOf(64L * 1024, 1024L * 1024, 16L * 1024 * 1024)

        private fun average(total: Double, count: Int): Double? = if (count > 0) total / count else null
        private fun rate(total: Double, millis: Double): Double? = if (millis > 0) total * 1_000 / millis else null
        private fun nanos(json: JSONObject, key: String) = (json.optDouble(key, 0.0) * 1_000_000).toLong().coerceAtLeast(0)

        fun fromJson(json: JSONObject): TransferDiagnostics {
            val timings = json.optJSONObject("timingsMs") ?: JSONObject()
            val buckets = json.optJSONArray("sizeBuckets") ?: JSONArray()
            return TransferDiagnostics(
                elapsedNanos = nanos(json, "elapsedMs"), scanComplete = json.optBoolean("scanComplete"),
                directoriesListed = json.optInt("directoriesListed"), filesAttempted = json.optInt("filesAttempted"),
                bytesWritten = json.optLong("bytesWritten"),
                timingsNanos = TransferPhase.entries.associateWith { nanos(timings, it.key) },
                sizeBuckets = List(4) { index ->
                    val bucket = buckets.optJSONObject(index) ?: JSONObject()
                    TransferSizeBucket(bucket.optInt("files"), bucket.optLong("bytes"), nanos(bucket, "elapsedMs"))
                },
            )
        }
    }
}

/** Owned by the sequential IO worker; snapshots contain only immutable values. */
internal class TransferDiagnosticsRecorder {
    private val started = System.nanoTime()
    private val timings = LongArray(TransferPhase.entries.size)
    private val running = LongArray(TransferPhase.entries.size) { Long.MIN_VALUE }
    private val buckets = MutableList(4) { TransferSizeBucket() }
    var scanComplete = false
    var directoriesListed = 0
    var filesAttempted = 0
    var bytesWritten = 0L

    fun start(phase: TransferPhase) { running[phase.ordinal] = System.nanoTime() }
    fun stop(phase: TransferPhase) {
        val begin = running[phase.ordinal]
        if (begin == Long.MIN_VALUE) return
        running[phase.ordinal] = Long.MIN_VALUE
        timings[phase.ordinal] += (System.nanoTime() - begin).coerceAtLeast(0)
    }

    inline fun <T> measure(phase: TransferPhase, block: () -> T): T {
        start(phase)
        return try { block() } finally { stop(phase) }
    }

    suspend fun <T> measureSuspending(phase: TransferPhase, block: suspend () -> T): T {
        start(phase)
        return try { block() } finally { stop(phase) }
    }

    fun completedFile(bytes: Long, elapsedNanos: Long) {
        val index = TransferDiagnostics.BUCKET_LIMITS.indexOfFirst { bytes <= it }.takeIf { it >= 0 } ?: 3
        val old = buckets[index]
        buckets[index] = TransferSizeBucket(old.files + 1, old.bytes + bytes, old.elapsedNanos + elapsedNanos)
    }

    fun snapshot(): TransferDiagnostics {
        val now = System.nanoTime()
        val measured = TransferPhase.entries.associateWith { phase ->
            val begin = running[phase.ordinal]
            timings[phase.ordinal] + if (begin == Long.MIN_VALUE) 0 else (now - begin).coerceAtLeast(0)
        }
        return TransferDiagnostics(
            elapsedNanos = (now - started).coerceAtLeast(0), scanComplete = scanComplete,
            directoriesListed = directoriesListed, filesAttempted = filesAttempted, bytesWritten = bytesWritten,
            timingsNanos = measured, sizeBuckets = buckets.toList(),
        )
    }
}
