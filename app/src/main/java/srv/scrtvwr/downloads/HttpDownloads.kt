package srv.scrtvwr.downloads

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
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
    )
}
