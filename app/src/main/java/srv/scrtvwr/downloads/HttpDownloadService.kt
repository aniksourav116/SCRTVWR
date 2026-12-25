package srv.scrtvwr.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import srv.scrtvwr.DownloadsActivity
import srv.scrtvwr.R
import srv.scrtvwr.media.remote.HttpDirectoryClient
import srv.scrtvwr.media.remote.RemoteEntry
import srv.scrtvwr.media.remote.RemotePaths
import java.util.ArrayDeque

class HttpDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var worker: Job? = null
    private var transfer: Job? = null
    private var currentId: String? = null
    private val ownedIds = mutableSetOf<String>()
    private var latestStartId = 0
    private var lastNotificationAt = 0L

    override fun onCreate() {
        super.onCreate()
        HttpDownloads.initialize(this)
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(
                CHANNEL, getString(R.string.downloads_title), NotificationManager.IMPORTANCE_LOW,
            ))
        }
        HttpDownloads.cancelRunning = { id -> if (id == currentId) transfer?.cancel() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        ownedIds += HttpDownloads.downloads.value.filter { it.status.active }.map { it.id }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        } catch (error: Exception) {
            HttpDownloads.interruptActive(error.message.orEmpty(), ownedIds)
            stopSelfResult(latestStartId)
            return START_NOT_STICKY
        }
        if (worker?.isActive != true) worker = scope.launch {
            while (true) {
                val next = HttpDownloads.downloads.value.lastOrNull { it.status == DownloadStatus.Queued } ?: break
                currentId = next.id
                transfer = scope.launch(Dispatchers.IO) { download(next) }
                transfer?.join()
                currentId = null
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelfResult(latestStartId)
        }
        return START_NOT_STICKY
    }

    private suspend fun download(request: HttpDownload) {
        currentCoroutineContext().ensureActive()
        if (HttpDownloads.downloads.value.firstOrNull { it.id == request.id }?.status != DownloadStatus.Queued) return
        val started = SystemClock.elapsedRealtime()
        val diagnostics = TransferDiagnosticsRecorder()
        var copied = 0L
        var completed = 0
        var skipped = 0
        var discovered = 0
        try {
            diagnostics.start(TransferPhase.Scan)
            HttpDownloads.update(request.id) { it.copy(status = DownloadStatus.Scanning, startedAt = System.currentTimeMillis(),
                diagnostics = diagnostics.snapshot()) }
            val destination = diagnostics.measure(TransferPhase.DestinationSetup) {
                DownloadDestination.open(this, request.destination)
            }
            val files = mutableListOf<PlannedFile>()
            val pending = ArrayDeque<Pair<RemoteEntry, DownloadDestination>>()
            pending.add(RemoteEntry(request.name, request.source, request.isDirectory) to destination)
            val visited = HashSet<String>()
            var lastScanUpdate = 0L
            while (pending.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val (entry, parent) = pending.removeFirst()
                if (!visited.add(entry.url)) continue
                if (entry.isDirectory) {
                    val folder = diagnostics.measure(TransferPhase.DestinationSetup) { parent.directory(entry.name) }
                    if (entry.url == request.source) HttpDownloads.update(request.id) { it.copy(outputName = folder.name) }
                    // Fetch a fresh, unfiltered listing: downloads include hidden files and empty folders.
                    val children = diagnostics.measureSuspending(TransferPhase.DirectoryListing) {
                        HttpDirectoryClient.listForDownload(entry.url)
                    }
                    diagnostics.directoriesListed++
                    children.forEach { pending.add(it to folder) }
                } else {
                    files += PlannedFile(entry, parent)
                    discovered = files.size
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastScanUpdate >= 250) {
                    HttpDownloads.update(request.id) { it.copy(filesTotal = files.size, currentFile = entry.name,
                        diagnostics = diagnostics.snapshot()) }
                    lastScanUpdate = now
                }
            }
            diagnostics.stop(TransferPhase.Scan)
            diagnostics.scanComplete = true
            HttpDownloads.update(request.id) { it.copy(status = DownloadStatus.Downloading, filesTotal = files.size, currentFile = "",
                diagnostics = diagnostics.snapshot()) }
            val sourceDepth = RemotePaths.pathSegments(request.source).size
            for ((entry, parent) in files) {
                currentCoroutineContext().ensureActive()
                val fileStarted = System.nanoTime()
                val target = diagnostics.measure(TransferPhase.DestinationSetup) { parent.pendingFile(entry.name) }
                if (target == null) {
                    skipped++
                    HttpDownloads.update(request.id) {
                        it.copy(filesSkipped = skipped, outputName = if (request.isDirectory) it.outputName else entry.name,
                            diagnostics = diagnostics.snapshot())
                    }
                    continue
                }
                if (!request.isDirectory) HttpDownloads.update(request.id) { it.copy(outputName = target.name) }
                val relativeName = if (request.isDirectory) RemotePaths.pathSegments(entry.url).drop(sourceDepth).joinToString("/") else entry.name
                var lastUpdate = 0L
                var currentBytes = 0L
                diagnostics.filesAttempted++
                HttpDownloads.update(request.id) { it.copy(currentFile = relativeName, currentBytes = 0, currentTotal = -1,
                    diagnostics = diagnostics.snapshot()) }
                try {
                    HttpDirectoryClient.downloadMeasured(entry.url, target.open, diagnostics) { bytes, total ->
                        currentBytes = bytes
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastUpdate >= 250 || bytes == total) {
                            if (HttpDownloads.downloads.value.firstOrNull { it.id == request.id }?.status?.active != true) {
                                throw CancellationException()
                            }
                            HttpDownloads.update(request.id) { state ->
                                if (!state.status.active) state else state.copy(
                                    currentFile = relativeName, currentBytes = bytes, currentTotal = total,
                                    bytesCopied = copied + bytes,
                                    bytesPerSecond = (copied + bytes) * 1_000 / (now - started).coerceAtLeast(1),
                                    diagnostics = diagnostics.snapshot(),
                                )
                            }
                            lastUpdate = now
                            notifyProgress(relativeName)
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    diagnostics.measure(TransferPhase.Commit) { target.commit() }
                } catch (error: Exception) {
                    runCatching { target.abort() }
                    throw error
                }
                copied += currentBytes
                completed++
                diagnostics.completedFile(currentBytes, (System.nanoTime() - fileStarted).coerceAtLeast(0))
                HttpDownloads.update(request.id) { it.copy(filesCopied = completed, filesSkipped = skipped, bytesCopied = copied,
                    currentBytes = 0, currentTotal = -1, currentFile = "", diagnostics = diagnostics.snapshot()) }
                notifyProgress(entry.name)
            }
            HttpDownloads.update(request.id) {
                if (!it.status.active) it else it.copy(status = DownloadStatus.Completed,
                    finishedAt = System.currentTimeMillis(), currentFile = "", bytesPerSecond = 0, filesSkipped = skipped)
            }
        } catch (error: CancellationException) {
            HttpDownloads.update(request.id) {
                if (!it.status.active) it else it.copy(status = DownloadStatus.Interrupted,
                    finishedAt = System.currentTimeMillis(), bytesPerSecond = 0, filesSkipped = skipped)
            }
            throw error
        } catch (error: Exception) {
            HttpDownloads.update(request.id) {
                if (!it.status.active) it else it.copy(status = DownloadStatus.Failed,
                    finishedAt = System.currentTimeMillis(), bytesPerSecond = 0, filesSkipped = skipped,
                    error = error.message ?: getString(R.string.download_failed))
            }
        } finally {
            // Publish after stream cleanup, even when cancellation has already made the task terminal.
            HttpDownloads.finishDiagnostics(request.id, diagnostics.snapshot(), discovered, skipped)
        }
    }

    private fun notification(detail: String = getString(R.string.download_queue_summary)): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, DownloadsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(getString(R.string.downloads_title))
            .setContentText(detail).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(0, 0, true).build()
    }

    private fun notifyProgress(name: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotificationAt < 1_000) return
        lastNotificationAt = now
        // A foreground notification is required even if the user declined notification permission.
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(name)) }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        HttpDownloads.interruptActive(getString(R.string.download_timeout), ownedIds)
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        HttpDownloads.cancelRunning = null
        HttpDownloads.interruptActive(getString(R.string.download_interrupted), ownedIds)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class PlannedFile(val entry: RemoteEntry, val destination: DownloadDestination)

    companion object {
        private const val CHANNEL = "http_downloads"
        private const val NOTIFICATION = 2001
    }
}
