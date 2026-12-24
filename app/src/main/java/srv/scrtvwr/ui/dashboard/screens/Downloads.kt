package srv.scrtvwr.ui.dashboard.screens

import android.text.format.Formatter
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import srv.scrtvwr.R
import srv.scrtvwr.downloads.DownloadStatus
import srv.scrtvwr.downloads.HttpDownload
import srv.scrtvwr.downloads.HttpDownloads
import java.text.DateFormat
import java.util.Date

@Composable
fun Downloads(modifier: Modifier = Modifier) {
    val downloads by HttpDownloads.downloads.collectAsStateWithLifecycle()
    val context = LocalContext.current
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
                onRetry = { HttpDownloads.retry(context, download) })
        }
    }
}

@Composable
private fun DownloadCard(download: HttpDownload, onCancel: () -> Unit, onRetry: () -> Unit) {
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
                        if (download.status != DownloadStatus.Completed && !download.status.active) {
                            Text(stringResource(R.string.download_retry_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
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

private fun DownloadStatus.label(): Int = when (this) {
    DownloadStatus.Queued -> R.string.download_status_queued
    DownloadStatus.Scanning -> R.string.download_status_scanning
    DownloadStatus.Downloading -> R.string.download_status_downloading
    DownloadStatus.Completed -> R.string.download_status_completed
    DownloadStatus.Failed -> R.string.download_status_failed
    DownloadStatus.Cancelled -> R.string.download_status_cancelled
    DownloadStatus.Interrupted -> R.string.download_status_interrupted
}
