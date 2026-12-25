package srv.scrtvwr.ui.dashboard.screens

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import srv.scrtvwr.R
import srv.scrtvwr.downloads.DownloadStatus
import srv.scrtvwr.downloads.HttpDownload
import srv.scrtvwr.downloads.HttpDownloads
import srv.scrtvwr.downloads.TransferDiagnostics
import srv.scrtvwr.downloads.TransferPhase
import java.io.IOException
import java.text.DateFormat
import java.util.Date

@Composable
fun Downloads(modifier: Modifier = Modifier) {
    val downloads by HttpDownloads.downloads.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = pendingExport
        pendingExport = null
        if (uri != null && json != null) scope.launch {
            exporting = true
            try {
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Cannot open the diagnostics document")
                    output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
                Toast.makeText(context, R.string.download_export_saved, Toast.LENGTH_SHORT).show()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Toast.makeText(context, context.getString(R.string.download_export_failed, error.message.orEmpty()), Toast.LENGTH_LONG).show()
            } finally {
                exporting = false
            }
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.download_summary,
                downloads.count { it.status.active }, downloads.count { it.status == DownloadStatus.Completed },
                downloads.count { it.status == DownloadStatus.Failed || it.status == DownloadStatus.Interrupted }))
            Text(stringResource(R.string.download_history_hint), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = HttpDownloads::clearFinished, enabled = downloads.any { !it.status.active }) {
                Text(stringResource(R.string.download_clear_history))
            }
        }
        if (downloads.isEmpty()) item { Text(stringResource(R.string.download_empty)) }
        items(downloads, key = HttpDownload::id) { download ->
            DownloadCard(download,
                onCancel = { HttpDownloads.cancel(download.id) },
                onRetry = { HttpDownloads.retry(context, download) },
                exportEnabled = pendingExport == null && !exporting,
                onExport = {
                    // Freeze the selected task at the time of the tap, before opening the picker.
                    pendingExport = HttpDownloads.exportDiagnostics(download)
                    try {
                        exportPicker.launch("download-${download.id}-diagnostics.json")
                    } catch (error: Exception) {
                        pendingExport = null
                        Toast.makeText(context, context.getString(R.string.download_export_failed, error.message.orEmpty()), Toast.LENGTH_LONG).show()
                    }
                })
        }
    }
}

@Composable
private fun DownloadCard(
    download: HttpDownload,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    exportEnabled: Boolean,
    onExport: () -> Unit,
) {
    val context = LocalContext.current
    fun bytes(value: Long) = Formatter.formatFileSize(context, value.coerceAtLeast(0))
    fun date(value: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(value))
    var expanded by rememberSaveable(download.id) { mutableStateOf(download.status.active) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(download.name, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(download.status.label()), color = if (download.status == DownloadStatus.Failed)
                MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.download_file_counts, download.filesCopied, download.filesSkipped,
                    download.filesTotal, bytes(download.bytesCopied)),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (download.status == DownloadStatus.Scanning || download.status == DownloadStatus.Queued) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else if (download.status == DownloadStatus.Downloading && download.filesTotal > 0) {
                val fraction = if (download.currentTotal > 0) {
                    (download.currentBytes.toDouble() / download.currentTotal).coerceIn(0.0, 1.0)
                } else 0.0
                LinearProgressIndicator(
                    progress = { ((download.filesCopied + download.filesSkipped + fraction) / download.filesTotal).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (download.status == DownloadStatus.Downloading) {
                val total = if (download.currentTotal >= 0) bytes(download.currentTotal) else stringResource(R.string.download_unknown_size)
                Text(
                    text = if (download.currentFile.isNotEmpty()) stringResource(R.string.download_file_progress,
                        bytes(download.currentBytes), total, bytes(download.bytesPerSecond)) else "",
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (download.error.isNotBlank()) Text(download.error, color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.download_hide_details else R.string.download_details))
                }
                if (download.status.active) TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                else if (download.status != DownloadStatus.Completed) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            if (expanded) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.download_source, download.source))
                        Text(stringResource(R.string.download_destination, download.destinationLabel))
                        if (download.outputName.isNotBlank()) Text(stringResource(R.string.download_saved_as, download.outputName))
                        Text(stringResource(R.string.download_created, date(download.createdAt)))
                        if (download.startedAt > 0) {
                            Text(stringResource(R.string.download_started, date(download.startedAt)))
                            val end = download.finishedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
                            Text(stringResource(R.string.download_elapsed, ((end - download.startedAt) / 1_000).coerceAtLeast(0)))
                        }
                        if (download.finishedAt > 0) Text(stringResource(R.string.download_finished, date(download.finishedAt)))
                        Text(stringResource(R.string.download_diagnostics), style = MaterialTheme.typography.titleSmall)
                        val diagnostics = download.diagnostics
                        if (diagnostics != null) DiagnosticDetails(diagnostics)
                        else Text(stringResource(R.string.download_diagnostics_unavailable), style = MaterialTheme.typography.bodySmall)
                        if (download.status != DownloadStatus.Completed && !download.status.active) {
                            Text(stringResource(R.string.download_retry_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                TextButton(onClick = onExport, enabled = exportEnabled) {
                    Text(stringResource(R.string.download_export_json))
                }
            }
            if (download.status.active) {
                // Reserve one line between files so changing names cannot resize the queue cards.
                Text(
                    text = download.currentFile,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DiagnosticDetails(diagnostics: TransferDiagnostics) {
    val context = LocalContext.current
    fun bytes(value: Double?) = value?.let { Formatter.formatFileSize(context, it.toLong()) }
        ?: context.getString(R.string.download_unknown_size)
    Text(stringResource(R.string.download_diagnostic_rates,
        bytes(diagnostics.overallBytesPerSecond), bytes(diagnostics.transferBytesPerSecond)))
    if (diagnostics.completedFiles > 0) {
        Text(stringResource(R.string.download_diagnostic_files,
            diagnostics.filesPerSecond ?: 0.0, bytes(diagnostics.averageFileBytes), diagnostics.averageFileMillis ?: 0.0))
    }
    Text(stringResource(R.string.download_diagnostic_scan,
        diagnostics.millis(TransferPhase.Scan), diagnostics.directoriesListed, diagnostics.filesAttempted))
    Text(stringResource(R.string.download_diagnostic_io,
        diagnostics.millis(TransferPhase.Response), diagnostics.millis(TransferPhase.Read), diagnostics.millis(TransferPhase.Write)))
    Text(stringResource(R.string.download_diagnostic_storage,
        diagnostics.millis(TransferPhase.DestinationSetup),
        diagnostics.millis(TransferPhase.Open) + diagnostics.millis(TransferPhase.Close), diagnostics.millis(TransferPhase.Commit)))
    Text(stringResource(R.string.download_diagnostic_hint), style = MaterialTheme.typography.bodySmall)
}

private fun DownloadStatus.label(): Int = when (this) {
    DownloadStatus.Queued -> R.string.download_status_queued
    DownloadStatus.Scanning -> R.string.download_status_scanning
    DownloadStatus.Downloading -> R.string.download_status_downloading
    DownloadStatus.Completed -> R.string.download_status_completed
    DownloadStatus.Failed -> R.string.download_status_failed
    DownloadStatus.Cancelled -> R.string.download_status_cancelled
    DownloadStatus.Interrupted -> R.string.download_status_interrupted
}
