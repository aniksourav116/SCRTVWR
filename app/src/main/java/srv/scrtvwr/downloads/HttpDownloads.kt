package srv.scrtvwr.downloads

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import srv.scrtvwr.BuildConfig
import srv.scrtvwr.media.remote.HttpDirectoryClient
import java.util.UUID

enum class DownloadStatus {
    Queued, Scanning, Downloading, Completed, Failed, Cancelled, Interrupted;

    val active: Boolean get() = this == Queued || this == Scanning || this == Downloading
}

data class HttpDownload(
    val id: String = UUID.randomUUID().toString(),
    val source: String,
    val name: String,
    val isDirectory: Boolean,
    val destination: String,
    val destinationLabel: String,
    val status: DownloadStatus = DownloadStatus.Queued,
    val createdAt: Long = System.currentTimeMillis(),
    val startedAt: Long = 0,
    val finishedAt: Long = 0,
    val bytesCopied: Long = 0,
    val filesCopied: Int = 0,
    val filesSkipped: Int = 0,
    val filesTotal: Int = 0,
    val currentFile: String = "",
    val currentBytes: Long = 0,
    val currentTotal: Long = -1,
    val bytesPerSecond: Long = 0,
    val error: String = "",
    val outputName: String = "",
    val diagnostics: TransferDiagnostics? = null,
)

/** Process-wide queue with persisted history. Only the foreground service performs transfers. */
object HttpDownloads {
    private val state = MutableStateFlow<List<HttpDownload>>(emptyList())
    val downloads = state.asStateFlow()
    private var context: Context? = null
    private var lastPersisted = 0L
    internal var cancelRunning: ((String) -> Unit)? = null

    @Synchronized
    fun initialize(context: Context) {
        if (this.context != null) return
        this.context = context.applicationContext
        val saved = context.getSharedPreferences("http_downloads", Context.MODE_PRIVATE).getString("history", "[]")
        val history = runCatching { JSONArray(saved) }.getOrDefault(JSONArray())
        state.value = (0 until history.length()).mapNotNull { index ->
            runCatching { decode(history.getJSONObject(index)) }.getOrNull()?.let {
                if (it.status.active) it.copy(
                    status = DownloadStatus.Interrupted, finishedAt = System.currentTimeMillis(),
                    bytesPerSecond = 0,
                ) else it
            }
        }
        persist()
    }

    @Synchronized
    fun enqueue(context: Context, requests: List<HttpDownload>): Boolean {
        initialize(context)
        if (requests.isEmpty()) return false
        state.value = requests.asReversed() + state.value
        persist()
        return try {
            ContextCompat.startForegroundService(context, Intent(context, HttpDownloadService::class.java))
            true
        } catch (error: Exception) {
            val ids = requests.mapTo(HashSet()) { it.id }
            state.value = state.value.map {
                if (it.id in ids) it.copy(status = DownloadStatus.Failed, error = error.message.orEmpty(),
                    finishedAt = System.currentTimeMillis()) else it
            }
            persist()
            false
        }
    }

    fun retry(context: Context, download: HttpDownload) {
        if (download.status.active || download.status == DownloadStatus.Completed) return
        // Revisit the same destination, reusing folders and skipping files already present by name.
        enqueue(context, listOf(HttpDownload(
            source = download.source, name = download.name, isDirectory = download.isDirectory,
            destination = download.destination, destinationLabel = download.destinationLabel,
        )))
    }

    @Synchronized
    fun cancel(id: String) {
        val download = state.value.firstOrNull { it.id == id } ?: return
        if (!download.status.active) return
        update(id) { it.copy(status = DownloadStatus.Cancelled, finishedAt = System.currentTimeMillis(), bytesPerSecond = 0) }
        cancelRunning?.invoke(id)
    }

    @Synchronized
    fun clearFinished() {
        state.value = state.value.filter { it.status.active }
        persist()
    }

    @Synchronized
    internal fun update(id: String, transform: (HttpDownload) -> HttpDownload) {
        // Terminal states are final, including when cancellation races an IO progress update.
        state.value = state.value.map { if (it.id == id && it.status.active) transform(it) else it }
        val now = System.currentTimeMillis()
        if (now - lastPersisted >= 1_000 || state.value.firstOrNull { it.id == id }?.status?.active != true) persist()
    }

    @Synchronized
    internal fun interruptActive(message: String, ids: Set<String>? = null) {
        state.value = state.value.map {
            if (it.status.active && (ids == null || it.id in ids)) it.copy(status = DownloadStatus.Interrupted, error = message,
                finishedAt = System.currentTimeMillis(), bytesPerSecond = 0) else it
        }
        persist()
    }

    /** Cancellation can mark a task final before its IO worker closes streams and takes its last snapshot. */
    @Synchronized
    internal fun finishDiagnostics(id: String, diagnostics: TransferDiagnostics, filesDiscovered: Int, filesSkipped: Int) {
        state.value = state.value.map {
            if (it.id == id) it.copy(
                diagnostics = diagnostics, filesTotal = filesDiscovered, filesSkipped = filesSkipped,
                filesCopied = diagnostics.completedFiles, bytesCopied = diagnostics.bytesWritten,
                currentBytes = if (it.status == DownloadStatus.Completed) 0 else diagnostics.bytesWritten - diagnostics.completedBytes,
            ) else it
        }
        persist()
    }

    fun exportDiagnostics(download: HttpDownload): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("exportedAtEpochMs", System.currentTimeMillis())
        put("appVersion", BuildConfig.VERSION_NAME)
        put("androidSdk", android.os.Build.VERSION.SDK_INT)
        put("transferSettings", JSONObject().apply {
            put("parallelTasks", 1); put("parallelFiles", 1)
            put("bufferBytes", HttpDirectoryClient.DOWNLOAD_BUFFER_BYTES)
            put("connectTimeoutMs", HttpDirectoryClient.CONNECT_TIMEOUT_MILLIS)
            put("readTimeoutMs", HttpDirectoryClient.READ_TIMEOUT_MILLIS)
            put("destinationKind", if (download.destination.startsWith("content://")) "documentProvider" else "filesystem")
        })
        put("task", JSONObject().apply {
            put("id", download.id); put("type", "httpDownload")
            put("name", download.name); put("source", download.source)
            put("destination", download.destination); put("destinationLabel", download.destinationLabel)
            put("isDirectory", download.isDirectory); put("outputName", download.outputName)
            put("status", download.status.name); put("error", download.error)
            put("createdAtEpochMs", download.createdAt)
            put("startedAtEpochMs", download.startedAt.takeIf { it > 0 } ?: JSONObject.NULL)
            put("finishedAtEpochMs", download.finishedAt.takeIf { it > 0 } ?: JSONObject.NULL)
            put("filesDiscovered", download.filesTotal)
            put("fileCountFinal", download.diagnostics?.scanComplete ?: JSONObject.NULL)
            put("filesCopied", download.filesCopied); put("filesSkipped", download.filesSkipped)
            put("bytesCopied", download.bytesCopied)
            put("currentFile", download.currentFile); put("currentFileBytes", download.currentBytes)
            put("currentFileTotalBytes", download.currentTotal.takeIf { it >= 0 } ?: JSONObject.NULL)
            put("diagnostics", download.diagnostics?.toJson() ?: JSONObject.NULL)
        })
        put("measurementNotes", JSONArray(listOf(
            "Times are monotonic durations in milliseconds; timestamps are Unix epoch milliseconds.",
            "Elapsed time excludes the queue wait. Transfer time excludes scanning.",
            "Scan includes directory listing and destination folder setup; these timings overlap.",
            "Request-to-response includes connection setup and waiting for response headers, not just network latency.",
            "Network read and destination write measure blocking stream calls, not link or disk capacity.",
            "Stream open/close includes both source and destination streams; file commit measures final rename.",
            "Bytes written includes partial files, even if later removed. Size buckets include only committed files.",
            "File averages and size-bucket durations include per-file setup, request, IO and commit, excluding scanning and skipped files.",
            "Files per second uses completed files over transfer time, which also includes checks for skipped files.",
            "Null metrics mean no measured denominator; null diagnostics means this task predates diagnostics or has not started.",
            "Active tasks are snapshots. Interrupted tasks retain the last saved measurement; time while the app was stopped is excluded.",
        )))
    }.toString(2)

    private fun persist() {
        // Retain every active transfer and the most recent 100 finished transfers.
        var finished = 0
        state.value = state.value.filter { it.status.active || finished++ < 100 }
        val json = JSONArray()
        state.value.forEach { d ->
            json.put(JSONObject().apply {
                put("id", d.id); put("source", d.source); put("name", d.name); put("directory", d.isDirectory)
                put("destination", d.destination); put("label", d.destinationLabel); put("status", d.status.name)
                put("created", d.createdAt); put("started", d.startedAt); put("finished", d.finishedAt)
                put("bytes", d.bytesCopied); put("files", d.filesCopied); put("total", d.filesTotal)
                put("skipped", d.filesSkipped)
                put("current", d.currentFile); put("currentBytes", d.currentBytes); put("currentTotal", d.currentTotal)
                put("error", d.error)
                put("outputName", d.outputName)
                d.diagnostics?.let { put("diagnostics", it.toJson()) }
            })
        }
        context?.getSharedPreferences("http_downloads", Context.MODE_PRIVATE)?.edit()?.putString("history", json.toString())?.apply()
        lastPersisted = System.currentTimeMillis()
    }

    private fun decode(json: JSONObject) = HttpDownload(
        id = json.getString("id"), source = json.getString("source"), name = json.getString("name"),
        isDirectory = json.getBoolean("directory"), destination = json.getString("destination"),
        destinationLabel = json.getString("label"), status = DownloadStatus.valueOf(json.getString("status")),
        createdAt = json.getLong("created"), startedAt = json.optLong("started"), finishedAt = json.optLong("finished"),
        bytesCopied = json.optLong("bytes"), filesCopied = json.optInt("files"), filesTotal = json.optInt("total"),
        filesSkipped = json.optInt("skipped"),
        currentFile = json.optString("current"), currentBytes = json.optLong("currentBytes"),
        currentTotal = json.optLong("currentTotal", -1), error = json.optString("error"),
        outputName = json.optString("outputName"),
        diagnostics = json.optJSONObject("diagnostics")?.let { TransferDiagnostics.fromJson(it) },
    )
}
