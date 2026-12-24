package srv.scrtvwr.ui.dashboard.screens

import android.content.res.Configuration
import android.content.Intent
import android.text.TextPaint
import android.text.TextUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import srv.scrtvwr.media.MediaPaths
import srv.scrtvwr.media.MediaPreviewLoader
import srv.scrtvwr.media.MediaTypes
import srv.scrtvwr.media.PreviewResult
import srv.scrtvwr.preferences.LastMediaSession
import srv.scrtvwr.preferences.DirectoryVideoPlayer
import srv.scrtvwr.preferences.DirectoryGroupTapAction
import srv.scrtvwr.MediaViewerActivity
import srv.scrtvwr.VideoPlayerActivity
import srv.scrtvwr.R
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryEntry
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectorySizeStatus
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryFileOperation
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryFileOperationStatus
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryListing
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryMediaFilter
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryMediaType
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryScrollPosition
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectorySearchOptions
import srv.scrtvwr.ui.dashboard.screens.viewmodels.isSearching
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryUiState
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryViewModel
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryViewMode
import srv.scrtvwr.ui.dashboard.screens.viewmodels.PendingDirectoryFileOperation
import srv.scrtvwr.ui.dashboard.screens.viewmodels.pathSegments
import srv.scrtvwr.ui.dashboard.screens.viewmodels.directoryTimestampGroups
import srv.scrtvwr.ui.components.BaseScaffold
import srv.scrtvwr.ui.components.copyLink
import srv.scrtvwr.ui.components.openWithOtherApp
import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.ui.theme.SCRTVWRTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import srv.scrtvwr.util.time.TimeUtil
import srv.scrtvwr.util.time.mediaTimestampSeconds
import java.text.DateFormat
import kotlin.math.roundToInt

@Composable
fun Directory(
    modifier: Modifier = Modifier,
    targetDirectoryPath: String? = null,
    onTargetDirectoryConsumed: () -> Unit = {},
    backHandlerEnabled: Boolean = true,
    isVisible: Boolean = true,
    viewModel: DirectoryViewModel = viewModel(),
) {
    LaunchedEffect(isVisible) {
        if (isVisible) viewModel.refresh()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isVisible) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isVisible) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val videoFrameLoadWarning by MediaPreviewLoader.videoFrameLoadWarning.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val downloadDirectoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.downloadToDirectory(uri)
    }
    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        result.data
            ?.getStringExtra(MediaViewerActivity.RESULT_DIRECTORY_PATH)
            ?.let(viewModel::openDirectoryPath)
    }
    fun openMedia(directoryPath: String, mediaPath: String?, isVideo: Boolean) {
        val useVideoPlayer = isVideo && uiState.directoryVideoPlayer == DirectoryVideoPlayer.VideoPlayer
        val activityClass = if (useVideoPlayer) VideoPlayerActivity::class.java else MediaViewerActivity::class.java
        val intent = Intent(context, activityClass).apply {
            if (useVideoPlayer) {
                putExtra(VideoPlayerActivity.EXTRA_DIRECTORY_PATH, directoryPath)
                putExtra(VideoPlayerActivity.EXTRA_VIDEO_PATH, mediaPath)
            } else {
                putExtra(MediaViewerActivity.EXTRA_DIRECTORY_PATH, directoryPath)
                putExtra(MediaViewerActivity.EXTRA_MEDIA_PATH, mediaPath)
            }
        }
        mediaLauncher.launch(intent)
    }

    LaunchedEffect(targetDirectoryPath) {
        val directoryPath = targetDirectoryPath ?: return@LaunchedEffect
        viewModel.openDirectoryPath(directoryPath)
        onTargetDirectoryConsumed()
    }
    BackHandler(enabled = backHandlerEnabled && uiState.canNavigateUp) {
        viewModel.navigateUp()
    }
    // Declared later, so while selecting, Back ends the selection before leaving the folder.
    BackHandler(enabled = backHandlerEnabled && uiState.isSelecting) {
        viewModel.clearSelection()
    }

    DirectoryScreen(
        uiState = uiState,
        onScrollPositionRequested = viewModel::scrollPositionFor,
        onSaveScrollPosition = viewModel::saveScrollPosition,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSearchOptionsChange = viewModel::setSearchOptions,
        onViewModeChange = viewModel::setViewMode,
        onColumnsChange = if (uiState.viewMode == DirectoryViewMode.Timeline) {
            viewModel::setTimelineColumns
        } else {
            viewModel::setGridColumns
        },
        onMediaFilterChange = viewModel::setMediaFilter,
        onSortOrderChange = viewModel::setSortOrder,
        onPurgeModeChange = viewModel::setPurgeMode,
        onReloadPurgeSizes = viewModel::reloadPurgeSizes,
        onOpenDirectory = viewModel::openDirectory,
        onOpenRecentDirectory = viewModel::openDirectoryPath,
        onOpenMedia = { entry ->
            openMedia(MediaPaths.parent(entry.path) ?: uiState.currentPath, entry.path, entry.mediaType == DirectoryMediaType.Video)
        },
        onOpenWithOtherApp = { entry -> context.openWithOtherApp(entry.path, entry.name) },
        onResumeMedia = {
            uiState.lastMediaSession?.let { session ->
                val isVideo = session.mediaPath?.let(MediaTypes::isVideo) == true
                openMedia(session.directoryPath, session.mediaPath, isVideo)
            }
        },
        onNavigateUp = viewModel::navigateUp,
        onRefresh = { viewModel.refresh(reload = true) },
        onCopyEntry = viewModel::prepareCopy,
        onChooseDownloadDirectory = { downloadDirectoryPicker.launch(null) },
        onMoveEntry = viewModel::prepareMove,
        onDeleteEntry = viewModel::deleteEntry,
        onPasteFileOperation = viewModel::pastePendingFileOperation,
        onCancelFileOperation = viewModel::cancelFileOperation,
        onClearFileOperationStatus = viewModel::clearFileOperationStatus,
        onCopyLink = context::copyLink,
        onLoadEntryDetails = viewModel::loadEntryDetails,
        onToggleSelection = viewModel::toggleSelection,
        onSelectAll = viewModel::selectAll,
        onClearSelection = viewModel::clearSelection,
        onCopySelected = viewModel::prepareCopySelected,
        onMoveSelected = viewModel::prepareMoveSelected,
        onDeleteSelected = viewModel::deleteSelected,
        // Reads from the viewer count too, so the warning can appear on returning to the folder.
        showVideoFrameLoadWarning = videoFrameLoadWarning && uiState.loadVideoThumbnails && uiState.isRemote,
        onTurnOffVideoThumbnails = viewModel::turnOffVideoThumbnails,
        onDismissVideoFrameLoadWarning = MediaPreviewLoader::dismissVideoFrameLoadWarning,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    uiState: DirectoryUiState,
    onScrollPositionRequested: (String) -> DirectoryScrollPosition?,
    onSaveScrollPosition: (String, DirectoryScrollPosition) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onViewModeChange: (DirectoryViewMode) -> Unit,
    onMediaFilterChange: (DirectoryMediaFilter) -> Unit,
    onSortOrderChange: (DirectorySortOrder) -> Unit,
    onOpenDirectory: (DirectoryEntry) -> Unit,
    onOpenRecentDirectory: (String) -> Unit,
    onOpenMedia: (DirectoryEntry) -> Unit,
    onOpenWithOtherApp: (DirectoryEntry) -> Unit,
    onResumeMedia: () -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onCopyEntry: (DirectoryEntry) -> Unit,
    onMoveEntry: (DirectoryEntry) -> Unit,
    onDeleteEntry: (DirectoryEntry) -> Unit,
    onPasteFileOperation: () -> Unit,
    onCancelFileOperation: () -> Unit,
    onClearFileOperationStatus: () -> Unit,
    onCopyLink: (String) -> Unit,
    onLoadEntryDetails: suspend (DirectoryEntry) -> Unit = {},
    showVideoFrameLoadWarning: Boolean = false,
    onTurnOffVideoThumbnails: () -> Unit = {},
    onDismissVideoFrameLoadWarning: () -> Unit = {},
    onToggleSelection: (DirectoryEntry) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onCopySelected: () -> Unit = {},
    onChooseDownloadDirectory: () -> Unit = {},
    onMoveSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onSearchOptionsChange: (DirectorySearchOptions) -> Unit = {},
    onColumnsChange: (Int) -> Unit = {},
    onPurgeModeChange: (Boolean) -> Unit = {},
    onReloadPurgeSizes: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(uiState.isSearching) }
    var entryPendingDeletion by remember { mutableStateOf<DirectoryEntry?>(null) }
    var selectionPendingDeletion by remember { mutableStateOf(false) }
    BaseScaffold(
        title = if (uiState.isSelecting) {
            pluralStringResource(R.plurals.selected_count, uiState.selectedPaths.size, uiState.selectedPaths.size)
        } else {
            uiState.currentName
        },
        showBackButton = uiState.isSelecting,
        onBackClick = onClearSelection,
        backIcon = Icons.Default.Close,
        backContentDescription = stringResource(R.string.clear_selection),
        actions = {
            if (uiState.isSelecting) {
                SelectionActions(
                    enabled = !uiState.isFileOperationRunning,
                    isRemote = uiState.isRemote,
                    onSelectAll = onSelectAll,
                    onCopy = onCopySelected,
                    onMove = onMoveSelected,
                    onDelete = { selectionPendingDeletion = true },
                )
            } else {
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.sort_order),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        uiState.sortOrders.forEach { sortOrder ->
                            DropdownMenuItem(
                                text = { Text(stringResource(sortOrder.labelResource())) },
                                onClick = {
                                    onSortOrderChange(sortOrder)
                                    sortMenuExpanded = false
                                },
                                trailingIcon = if (sortOrder == uiState.effectiveSortOrder) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { viewMenuExpanded = true }) {
                        Icon(uiState.viewMode.icon(), contentDescription = stringResource(R.string.directory_view))
                    }
                    DropdownMenu(
                        expanded = viewMenuExpanded,
                        onDismissRequest = { viewMenuExpanded = false },
                    ) {
                        DirectoryViewMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(stringResource(mode.labelResource())) },
                                leadingIcon = { Icon(mode.icon(), contentDescription = null) },
                                trailingIcon = if (mode == uiState.viewMode) {
                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                } else null,
                                onClick = {
                                    onViewModeChange(mode)
                                    viewMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = { searchVisible = true }) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_files_folders))
                }
                Box {
                    IconButton(onClick = { moreMenuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                    DirectoryOptionsMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                        uiState = uiState,
                        onRefresh = onRefresh,
                        onResumeMedia = onResumeMedia,
                        onOpenRecentDirectory = onOpenRecentDirectory,
                        onCopyLink = onCopyLink,
                    )
                }
            }
        },
        floatingActionButton = {
            uiState.lastMediaSession?.takeUnless { uiState.isSelecting }?.let { session ->
                ResumeButton(session = session, onClick = onResumeMedia)
            }
        },
    ) { contentModifier ->
        Column(
            modifier = contentModifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        DirectoryPathBar(
            uiState = uiState,
            onOpenDirectory = onOpenRecentDirectory,
        )

        if (uiState.isPurgeModeActive) {
            Text(
                stringResource(R.string.purge_mode_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (uiState.isCalculatingDirectorySizes) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.purge_mode_calculating), style = MaterialTheme.typography.bodySmall)
            }
        }

        if (searchVisible || uiState.isSearching) {
            DirectorySearchField(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                onDismiss = {
                    onSearchQueryChange("")
                    onSearchOptionsChange(DirectorySearchOptions(uiState.searchOptions.includeSubfolders))
                    searchVisible = false
                },
            )
            if (uiState.isSearching) {
                if (uiState.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    text = if (uiState.isLoading) stringResource(R.string.search_progress, uiState.searchedDirectories)
                        else stringResource(R.string.search_results_count, uiState.entries.size),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (uiState.directoryListing.skippedDirectories > 0) {
                    Text(stringResource(R.string.search_skipped_folders, uiState.directoryListing.skippedDirectories))
                }
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.purgeModeAvailable) {
                FilterChip(
                    selected = uiState.isPurgeModeActive,
                    onClick = { onPurgeModeChange(!uiState.isPurgeModeActive) },
                    label = { Text(stringResource(R.string.purge_mode)) },
                    trailingIcon = if (uiState.isPurgeModeActive) {
                        {
                            IconButton(
                                onClick = onReloadPurgeSizes,
                                enabled = !uiState.isLoading && !uiState.isCalculatingDirectorySizes,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.purge_mode_reload),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else null,
                )
            }
            if (searchVisible || uiState.isSearching) {
                DirectorySearchControls(uiState.searchOptions, onSearchOptionsChange)
            }
            DirectoryMediaFilter.entries.forEach { filter ->
                FilterChip(
                    selected = uiState.mediaFilter == filter,
                    onClick = { onMediaFilterChange(filter) },
                    label = { Text(stringResource(filter.labelResource())) },
                )
            }
        }

        if (uiState.fileActionsAvailable) {
            DirectoryFileOperationPanel(
                pendingOperation = uiState.pendingFileOperation,
                status = uiState.fileOperationStatus,
                isRunning = uiState.isFileOperationRunning,
                onPaste = onPasteFileOperation,
                onCancel = onCancelFileOperation,
                onDismissStatus = onClearFileOperationStatus,
                isRemote = uiState.isRemote,
                onChooseDownloadDirectory = onChooseDownloadDirectory,
            )
        }

        if (showVideoFrameLoadWarning) {
            VideoFrameLoadWarning(
                onTurnOff = onTurnOffVideoThumbnails,
                onDismiss = onDismissVideoFrameLoadWarning,
            )
        }

        if (uiState.isSortPending) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.http_listing_sort_pending),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Only a pull shows the indicator; other loads already show their own progress.
        var isPullRefreshing by remember { mutableStateOf(false) }
        LaunchedEffect(uiState.isLoading) {
            if (!uiState.isLoading) isPullRefreshing = false
        }
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = {
                isPullRefreshing = true
                onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (uiState.isLoading && uiState.entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else when (uiState.viewMode) {
                DirectoryViewMode.List -> DirectoryList(
                    uiState = uiState,
                    onScrollPositionRequested = onScrollPositionRequested,
                    onSaveScrollPosition = onSaveScrollPosition,
                    onOpenDirectory = onOpenDirectory,
                    onOpenMedia = onOpenMedia,
                    onOpenWithOtherApp = onOpenWithOtherApp,
                    onNavigateUp = onNavigateUp,
                    showFileActions = uiState.fileActionsAvailable,
                    onCopyEntry = onCopyEntry,
                    onMoveEntry = onMoveEntry,
                    onRequestDeleteEntry = { entryPendingDeletion = it },
                    onCopyLink = onCopyLink,
                    onLoadEntryDetails = onLoadEntryDetails,
                    onRetry = onRefresh,
                    onClearSearch = {
                        onSearchQueryChange("")
                        onSearchOptionsChange(DirectorySearchOptions(uiState.searchOptions.includeSubfolders))
                    },
                    onToggleSelection = onToggleSelection,
                )

                DirectoryViewMode.Grid,
                DirectoryViewMode.Timeline -> DirectoryGrid(
                    uiState = uiState,
                    onScrollPositionRequested = onScrollPositionRequested,
                    onSaveScrollPosition = onSaveScrollPosition,
                    onOpenDirectory = onOpenDirectory,
                    onOpenMedia = onOpenMedia,
                    onOpenWithOtherApp = onOpenWithOtherApp,
                    onNavigateUp = onNavigateUp,
                    showFileActions = uiState.fileActionsAvailable,
                    onCopyEntry = onCopyEntry,
                    onMoveEntry = onMoveEntry,
                    onRequestDeleteEntry = { entryPendingDeletion = it },
                    onCopyLink = onCopyLink,
                    onLoadEntryDetails = onLoadEntryDetails,
                    onColumnsChange = onColumnsChange,
                    onRetry = onRefresh,
                    onClearSearch = {
                        onSearchQueryChange("")
                        onSearchOptionsChange(DirectorySearchOptions(uiState.searchOptions.includeSubfolders))
                    },
                    onToggleSelection = onToggleSelection,
                )
            }
        }
    }

    if (selectionPendingDeletion) {
        val count = uiState.selectedPaths.size
        AlertDialog(
            onDismissRequest = { selectionPendingDeletion = false },
            title = { Text(stringResource(R.string.delete_items_title)) },
            text = { Text(pluralStringResource(R.plurals.delete_items_message, count, count)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSelected()
                        selectionPendingDeletion = false
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { selectionPendingDeletion = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    entryPendingDeletion?.let { entry ->
        DeleteEntryDialog(
            entry = entry,
            onDismiss = { entryPendingDeletion = null },
            onDelete = {
                onDeleteEntry(entry)
                entryPendingDeletion = null
            },
        )
    }
}
}

@Composable
private fun SelectionActions(
    enabled: Boolean,
    isRemote: Boolean,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    IconButton(onClick = onSelectAll, enabled = enabled) {
        Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.select_all))
    }
    IconButton(onClick = onCopy, enabled = enabled) {
        Icon(if (isRemote) Icons.Default.Download else Icons.Default.ContentCopy,
            contentDescription = stringResource(if (isRemote) R.string.download_copy else R.string.copy))
    }
    if (!isRemote) {
        IconButton(onClick = onMove, enabled = enabled) {
            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = stringResource(R.string.move))
        }
        IconButton(onClick = onDelete, enabled = enabled) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
        }
    }
}

@Composable
private fun ResumeButton(
    session: LastMediaSession,
    onClick: () -> Unit,
) {
    // An archive page resumes the archive, so it is named after the archive.
    val name = MediaPaths.name(session.mediaPath?.substringBefore("::") ?: session.directoryPath)
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
        text = {
            Column(modifier = Modifier.widthIn(max = 200.dp)) {
                Text(stringResource(R.string.resume))
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
        },
    )
}

@Composable
private fun DirectoryPathBar(
    uiState: DirectoryUiState,
    onOpenDirectory: (String) -> Unit,
) {
    val segments = remember(uiState.rootPath, uiState.currentPath) { uiState.pathSegments() }
    val rootLabel = uiState.rootLabel ?: stringResource(R.string.device_storage)
    val scrollState = rememberScrollState()
    // Keeps the current folder in view as the bar fills in or the folder changes.
    LaunchedEffect(segments) {
        snapshotFlow { scrollState.maxValue }.collect { scrollState.scrollTo(it) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, path ->
            val isCurrent = index == segments.lastIndex
            if (index > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = if (index == 0) rootLabel else MediaPaths.name(path),
                style = MaterialTheme.typography.labelLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .then(
                        if (isCurrent) {
                            Modifier
                        } else {
                            Modifier.clickable(role = Role.Button) { onOpenDirectory(path) }
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DirectorySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search_files_folders)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = {
                onQueryChange("")
                onDismiss()
            }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
            }
        },
        singleLine = true,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
    )
}

@Composable
private fun DirectoryOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    uiState: DirectoryUiState,
    onRefresh: () -> Unit,
    onResumeMedia: () -> Unit,
    onOpenRecentDirectory: (String) -> Unit,
    onCopyLink: (String) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.refresh)) },
            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
            onClick = {
                onRefresh()
                onDismissRequest()
            },
        )
        MediaPaths.link(uiState.currentPath)?.let { link ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.copy_link)) },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                onClick = {
                    onCopyLink(link)
                    onDismissRequest()
                },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.resume)) },
            leadingIcon = { Icon(Icons.Default.PlayCircle, contentDescription = null) },
            enabled = uiState.lastMediaSession != null,
            onClick = {
                onResumeMedia()
                onDismissRequest()
            },
        )
        if (uiState.recentDirectories.isNotEmpty()) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.recent)) },
                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                enabled = false,
                onClick = {},
            )
        }
        uiState.recentDirectories.forEach { path ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = MediaPaths.name(path),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = path,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                onClick = {
                    onOpenRecentDirectory(path)
                    onDismissRequest()
                },
            )
        }
    }
}

@Composable
private fun DirectoryToolbarButton(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .semantics { contentDescription = label }
            .then(
                if (enabled) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        shape = MaterialTheme.shapes.small,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        contentColor = contentColor,
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                icon()
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DirectoryFileOperationPanel(
    pendingOperation: PendingDirectoryFileOperation?,
    status: DirectoryFileOperationStatus?,
    isRunning: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
    onDismissStatus: () -> Unit,
    isRemote: Boolean,
    onChooseDownloadDirectory: () -> Unit,
) {
    if (pendingOperation == null && status == null) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        pendingOperation?.let { operation ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val single = operation.items.singleOrNull()
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (single != null) {
                                stringResource(operation.operation.pendingLabelResource(), single.name)
                            } else {
                                pluralStringResource(
                                    operation.operation.pendingPluralResource(),
                                    operation.items.size,
                                    operation.items.size,
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            // Several items come from one folder, so it stands for them all.
                            text = single?.path ?: MediaPaths.parent(operation.items.first().path).orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = onCancel,
                        enabled = !isRunning,
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = if (isRemote) onChooseDownloadDirectory else onPaste,
                        enabled = !isRunning && (!isRemote || operation.items.all { MediaPaths.isRemote(it.path) }),
                    ) {
                        Text(stringResource(if (isRemote) R.string.download_choose_folder else R.string.paste_here))
                    }
                }
            }
            if (operation.items.all { MediaPaths.isRemote(it.path) }) {
                Text(stringResource(R.string.download_copy_hint), style = MaterialTheme.typography.bodySmall)
                if (!isRemote) TextButton(onClick = onChooseDownloadDirectory, enabled = !isRunning) {
                    Text(stringResource(R.string.download_choose_folder))
                }
            }
        }

        status?.let { operationStatus ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = if (operationStatus.isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = if (operationStatus.isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = operationStatus.message,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = onDismissStatus) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoFrameLoadWarning(
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.video_frame_load_warning),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onTurnOff) {
                Text(stringResource(R.string.turn_off))
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
            }
        }
    }
}

@Composable
private fun DeleteEntryDialog(
    entry: DirectoryEntry,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (entry.isDirectory) R.string.delete_folder_title else R.string.delete_file_title,
                ),
            )
        },
        text = {
            Text(stringResource(R.string.delete_item_message, entry.name))
        },
        confirmButton = {
            Button(onClick = onDelete) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun DirectoryEntryActionMenu(
    entry: DirectoryEntry,
    showFileActions: Boolean,
    onCopyEntry: (DirectoryEntry) -> Unit,
    onMoveEntry: (DirectoryEntry) -> Unit,
    onRequestDeleteEntry: (DirectoryEntry) -> Unit,
    onCopyLink: (String) -> Unit,
) {
    val link = MediaPaths.link(entry.path)
    var expanded by remember { mutableStateOf(false) }

    Box {
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            link?.let {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.copy_link)) },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                    onClick = {
                        onCopyLink(it)
                        expanded = false
                    },
                )
            }
            if (showFileActions) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (MediaPaths.isRemote(entry.path)) R.string.download_copy else R.string.copy)) },
                    leadingIcon = { Icon(if (MediaPaths.isRemote(entry.path)) Icons.Default.Download else Icons.Default.ContentCopy, contentDescription = null) },
                    onClick = {
                        onCopyEntry(entry)
                        expanded = false
                    },
                )
                if (!MediaPaths.isRemote(entry.path)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.move)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                        onClick = {
                            onMoveEntry(entry)
                            expanded = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            onRequestDeleteEntry(entry)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryList(
    uiState: DirectoryUiState,
    onScrollPositionRequested: (String) -> DirectoryScrollPosition?,
    onSaveScrollPosition: (String, DirectoryScrollPosition) -> Unit,
    onOpenDirectory: (DirectoryEntry) -> Unit,
    onOpenMedia: (DirectoryEntry) -> Unit,
    onOpenWithOtherApp: (DirectoryEntry) -> Unit,
    onNavigateUp: () -> Unit,
    showFileActions: Boolean,
    onCopyEntry: (DirectoryEntry) -> Unit,
    onMoveEntry: (DirectoryEntry) -> Unit,
    onRequestDeleteEntry: (DirectoryEntry) -> Unit,
    onCopyLink: (String) -> Unit,
    onLoadEntryDetails: suspend (DirectoryEntry) -> Unit,
    onRetry: () -> Unit,
    onClearSearch: () -> Unit,
    onToggleSelection: (DirectoryEntry) -> Unit,
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val directoryPath = uiState.currentPath
    val itemCount = uiState.entries.size + if (uiState.canNavigateUp) 1 else if (uiState.entries.isEmpty()) 1 else 0

    LaunchedEffect(directoryPath) {
        val position = onScrollPositionRequested(directoryPath) ?: return@LaunchedEffect
        listState.scrollToItem(
            index = position.firstVisibleItemIndex.coerceIn(0, itemCount - 1),
            scrollOffset = position.firstVisibleItemScrollOffset,
        )
    }
    DisposableEffect(directoryPath) {
        onDispose {
            onSaveScrollPosition(
                directoryPath,
                DirectoryScrollPosition(
                    firstVisibleItemIndex = listState.firstVisibleItemIndex,
                    firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                ),
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = uiState.listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.canNavigateUp) {
                item(key = "parent") {
                    DirectoryListRow(
                        title = "..",
                        subtitle = stringResource(R.string.go_up),
                        thumbnail = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                        style = navigationEntryVisualStyle(),
                        onClick = onNavigateUp,
                    )
                }
            }

            if (uiState.entries.isEmpty()) {
                item(key = "empty") {
                    EmptyDirectoryMessage(uiState, onRetry = onRetry, onClearSearch = onClearSearch)
                }
            }

            items(uiState.entries, key = DirectoryEntry::path) { entry ->
                if (uiState.isRemote && !entry.isDirectory) {
                    // Server listings carry no sizes, so each row asks for its own while it is on screen.
                    LaunchedEffect(entry.path) { onLoadEntryDetails(entry) }
                }
                val style = entry.entryVisualStyle()
                DirectoryListRow(
                    title = entry.name,
                    subtitle = if (uiState.isSearching && uiState.searchOptions.includeSubfolders)
                        "${MediaPaths.parent(entry.path).orEmpty()} · ${entry.supportingText()}"
                        else entry.supportingText(),
                    thumbnail = { EntryThumbnail(entry, size = 48, style = style, loadVideoFrame = uiState.loadVideoThumbnails) },
                    style = style,
                    onClick = {
                        when {
                            uiState.isSelecting -> onToggleSelection(entry)
                            entry.isDirectory -> onOpenDirectory(entry)
                            entry.mediaType != DirectoryMediaType.Other -> onOpenMedia(entry)
                            else -> onOpenWithOtherApp(entry)
                        }
                    },
                    onLongClick = if (showFileActions) {
                        { onToggleSelection(entry) }
                    } else {
                        null
                    },
                    selected = entry.path in uiState.selectedPaths,
                    actions = if (!uiState.isSelecting && (showFileActions || MediaPaths.link(entry.path) != null)) {
                        {
                            DirectoryEntryActionMenu(
                                entry = entry,
                                showFileActions = showFileActions,
                                onCopyEntry = onCopyEntry,
                                onMoveEntry = onMoveEntry,
                                onRequestDeleteEntry = onRequestDeleteEntry,
                                onCopyLink = onCopyLink,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }

        DirectoryFastScroller(
            totalItems = listState.layoutInfo.totalItemsCount,
            visibleItems = listState.layoutInfo.visibleItemsInfo.size,
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            isScrolling = listState.isScrollInProgress,
            onScrollToItem = { index ->
                coroutineScope.launch { listState.scrollToItem(index) }
            },
            labelForItem = uiState::fastScrollLabel,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun DirectoryListRow(
    title: String,
    subtitle: String,
    thumbnail: @Composable () -> Unit,
    style: EntryVisualStyle,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else style.containerColor)
            .entryClickable(onClick, onLongClick, selected)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(56.dp),
            contentAlignment = Alignment.Center,
        ) {
            thumbnail()
            if (selected) SelectedMark()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions?.let {
            Spacer(modifier = Modifier.width(8.dp))
            it()
        }
    }
}

@Composable
private fun DirectoryGrid(
    uiState: DirectoryUiState,
    onScrollPositionRequested: (String) -> DirectoryScrollPosition?,
    onSaveScrollPosition: (String, DirectoryScrollPosition) -> Unit,
    onOpenDirectory: (DirectoryEntry) -> Unit,
    onOpenMedia: (DirectoryEntry) -> Unit,
    onOpenWithOtherApp: (DirectoryEntry) -> Unit,
    onNavigateUp: () -> Unit,
    showFileActions: Boolean,
    onCopyEntry: (DirectoryEntry) -> Unit,
    onMoveEntry: (DirectoryEntry) -> Unit,
    onRequestDeleteEntry: (DirectoryEntry) -> Unit,
    onCopyLink: (String) -> Unit,
    onLoadEntryDetails: suspend (DirectoryEntry) -> Unit,
    onColumnsChange: (Int) -> Unit,
    onRetry: () -> Unit,
    onClearSearch: () -> Unit,
    onToggleSelection: (DirectoryEntry) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val directoryPath = uiState.currentPath
    val isTimeline = uiState.viewMode == DirectoryViewMode.Timeline
    val columns = (if (isTimeline) uiState.timelineColumns else uiState.gridColumns).coerceIn(1, 5)
    val currentColumns by rememberUpdatedState(columns)
    val updateColumns by rememberUpdatedState(onColumnsChange)
    var expandedTimestamps by rememberSaveable(directoryPath, uiState.directoryGroupToleranceSeconds) {
        mutableStateOf(longArrayOf())
    }
    val timestampGroups = remember(
        uiState.entries, uiState.effectiveSortOrder, isTimeline, uiState.directoryGroupToleranceSeconds,
    ) {
        if (isTimeline) directoryTimestampGroups(
            uiState.entries, uiState.effectiveSortOrder, uiState.directoryGroupToleranceSeconds,
        ) else emptyList()
    }
    val gridItems = remember(
        uiState.entries, isTimeline, timestampGroups, expandedTimestamps, uiState.isSelecting,
    ) {
        buildList<DirectoryGridItem> {
            if (isTimeline) {
                val folders = uiState.entries.filter { it.isDirectory }
                if (folders.isNotEmpty()) {
                    add(DirectoryGridItem.Header(null, folders.size, folders = true))
                    folders.forEach { add(DirectoryGridItem.File(it)) }
                }
                timestampGroups.forEach { group ->
                    val timestamp = group.timestampSeconds
                    // An unknown time cannot establish that files belong to the same group.
                    // Keep those files visible so remote modification times can still load.
                    if (timestamp == null || timestamp in expandedTimestamps || uiState.isSelecting) {
                        add(DirectoryGridItem.Header(timestamp, group.entries.size, canCollapse = timestamp != null))
                        group.entries.forEach { add(DirectoryGridItem.File(it)) }
                        if (timestamp != null) add(DirectoryGridItem.GroupEnd(timestamp))
                    } else {
                        add(DirectoryGridItem.Group(timestamp, group.entries))
                    }
                }
            } else {
                uiState.entries.forEach { add(DirectoryGridItem.File(it)) }
            }
        }
    }
    val itemCount = gridItems.size + (if (uiState.canNavigateUp) 1 else 0) +
        (if (uiState.entries.isEmpty()) 1 else 0)
    // Group headers make timeline indices different from list and regular grid indices.
    val scrollKey = if (isTimeline) "timeline:$directoryPath" else directoryPath

    LaunchedEffect(scrollKey) {
        val position = onScrollPositionRequested(scrollKey) ?: DirectoryScrollPosition(0, 0)
        gridState.scrollToItem(
            index = position.firstVisibleItemIndex.coerceIn(0, itemCount - 1),
            scrollOffset = position.firstVisibleItemScrollOffset,
        )
    }
    DisposableEffect(scrollKey) {
        onDispose {
            onSaveScrollPosition(
                scrollKey,
                DirectoryScrollPosition(
                    firstVisibleItemIndex = gridState.firstVisibleItemIndex,
                    firstVisibleItemScrollOffset = gridState.firstVisibleItemScrollOffset,
                ),
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(if (isTimeline) R.string.timeline_zoom_hint else R.string.grid_zoom_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { updateColumns(columns + 1) }, enabled = columns < 5) {
                Icon(Icons.Default.ZoomOut, stringResource(R.string.timeline_zoom_out))
            }
            Text(
                if (columns == 1) stringResource(R.string.timeline_one_column)
                else stringResource(R.string.timeline_columns, columns),
                style = MaterialTheme.typography.labelMedium,
            )
            IconButton(onClick = { updateColumns(columns - 1) }, enabled = columns > 1) {
                Icon(Icons.Default.ZoomIn, stringResource(R.string.timeline_zoom_in))
            }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val thumbnailSize = (maxWidth.value / columns).roundToInt().coerceAtLeast(64)
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize()
                    .pointerInput(isTimeline) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var zoom = 1f
                            var gestureColumns = currentColumns
                            var pinching = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.count { it.pressed } >= 2) {
                                    pinching = true
                                    zoom *= event.calculateZoom()
                                    while (zoom >= 1.2f && gestureColumns > 1) {
                                        gestureColumns--
                                        updateColumns(gestureColumns)
                                        zoom /= 1.2f
                                    }
                                    while (zoom <= 1f / 1.2f && gestureColumns < 5) {
                                        gestureColumns++
                                        updateColumns(gestureColumns)
                                        zoom *= 1.2f
                                    }
                                    if ((gestureColumns == 1 && zoom > 1f) || (gestureColumns == 5 && zoom < 1f)) {
                                        zoom = 1f
                                    }
                                }
                                // Let single-finger scrolling and pull-to-refresh work normally. After
                                // a pinch, consume the remaining finger too so it cannot open a file.
                                if (pinching) event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentPadding = PaddingValues(top = 4.dp, bottom = uiState.listBottomPadding),
                horizontalArrangement = Arrangement.spacedBy(if (isTimeline) 2.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(if (isTimeline) 2.dp else 14.dp),
            ) {
                if (uiState.canNavigateUp) {
                    item(key = "parent", span = { GridItemSpan(if (isTimeline) maxLineSpan else 1) }) {
                        if (isTimeline) {
                            TextButton(onClick = onNavigateUp) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null)
                                Text(stringResource(R.string.go_up), Modifier.padding(start = 8.dp))
                            }
                        } else {
                            val style = navigationEntryVisualStyle()
                            DirectoryGridCard(
                                title = "..",
                                subtitle = stringResource(R.string.go_up),
                                thumbnail = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(style.thumbnailColor),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowUpward,
                                            contentDescription = null,
                                            tint = style.accentColor,
                                        )
                                    }
                                },
                                onClick = onNavigateUp,
                            )
                        }
                    }
                }

                if (uiState.entries.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyDirectoryMessage(uiState, onRetry = onRetry, onClearSearch = onClearSearch)
                    }
                }

                items(
                    gridItems,
                    key = { it.key },
                    span = {
                        GridItemSpan(if (it is DirectoryGridItem.Header || it is DirectoryGridItem.GroupEnd) maxLineSpan else 1)
                    },
                    contentType = {
                        when (it) {
                            is DirectoryGridItem.Header -> "header"
                            is DirectoryGridItem.Group -> "group"
                            is DirectoryGridItem.GroupEnd -> "group-end"
                            is DirectoryGridItem.File -> "file"
                        }
                    },
                ) { gridItem ->
                    if (gridItem is DirectoryGridItem.GroupEnd) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        return@items
                    }
                    if (gridItem is DirectoryGridItem.Header) {
                        DirectoryTimestampHeader(
                            gridItem,
                            onCollapse = if (gridItem.canCollapse && !uiState.isSelecting) {
                                {
                                    expandedTimestamps = expandedTimestamps
                                        .filterNot { it == gridItem.timestampSeconds }.toLongArray()
                                }
                            } else null,
                        )
                        return@items
                    }
                    if (gridItem is DirectoryGridItem.Group) {
                        val firstEntry = gridItem.entries.first()
                        DirectoryTimestampGroupCard(
                            group = gridItem,
                            thumbnailSize = thumbnailSize,
                            loadVideoThumbnails = uiState.loadVideoThumbnails,
                            onExpand = { expandedTimestamps = expandedTimestamps + gridItem.timestampSeconds },
                            onClick = {
                                if (uiState.directoryGroupTapAction == DirectoryGroupTapAction.ExpandGroup) {
                                    expandedTimestamps = expandedTimestamps + gridItem.timestampSeconds
                                } else if (firstEntry.mediaType != DirectoryMediaType.Other) {
                                    onOpenMedia(firstEntry)
                                } else {
                                    onOpenWithOtherApp(firstEntry)
                                }
                            },
                            onLongClick = if (showFileActions) {
                                { onToggleSelection(firstEntry) }
                            } else null,
                        )
                        return@items
                    }
                    val entry = (gridItem as DirectoryGridItem.File).entry
                    if (isTimeline && uiState.isRemote && !entry.isDirectory &&
                        mediaTimestampSeconds(entry.name, entry.lastModifiedMillis) <= 0L
                    ) {
                        LaunchedEffect(entry.path) { onLoadEntryDetails(entry) }
                    }
                    val style = entry.entryVisualStyle()
                    DirectoryGridCard(
                        title = entry.name,
                        subtitle = if (uiState.isPurgeModeActive && uiState.isSearching && uiState.searchOptions.includeSubfolders)
                            "${MediaPaths.parent(entry.path).orEmpty()} · ${entry.supportingText()}"
                            else if (uiState.isPurgeModeActive) entry.supportingText()
                            else if (uiState.isSearching && uiState.searchOptions.includeSubfolders)
                                MediaPaths.parent(entry.path).orEmpty() else entry.typeText(),
                        thumbnail = {
                            EntryThumbnail(
                                entry = entry,
                                size = thumbnailSize,
                                style = style,
                                loadVideoFrame = uiState.loadVideoThumbnails,
                                showFolderBadge = entry.isDirectory,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                        },
                        onClick = {
                            when {
                                uiState.isSelecting -> onToggleSelection(entry)
                                entry.isDirectory -> onOpenDirectory(entry)
                                entry.mediaType != DirectoryMediaType.Other -> onOpenMedia(entry)
                                else -> onOpenWithOtherApp(entry)
                            }
                        },
                        onLongClick = if (showFileActions) {
                            { onToggleSelection(entry) }
                        } else {
                            null
                        },
                        selected = entry.path in uiState.selectedPaths,
                        actions = if (!uiState.isSelecting && (showFileActions || MediaPaths.link(entry.path) != null)) {
                            {
                                DirectoryEntryActionMenu(
                                    entry = entry,
                                    showFileActions = showFileActions,
                                    onCopyEntry = onCopyEntry,
                                    onMoveEntry = onMoveEntry,
                                    onRequestDeleteEntry = onRequestDeleteEntry,
                                    onCopyLink = onCopyLink,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }

            DirectoryFastScroller(
                totalItems = gridState.layoutInfo.totalItemsCount,
                visibleItems = gridState.layoutInfo.visibleItemsInfo.size,
                firstVisibleItemIndex = gridState.firstVisibleItemIndex,
                isScrolling = gridState.isScrollInProgress,
                onScrollToItem = { index ->
                    coroutineScope.launch { gridState.scrollToItem(index) }
                },
                labelForItem = { index ->
                    if (isTimeline) {
                        when (val item = gridItems.getOrNull(index - if (uiState.canNavigateUp) 1 else 0)) {
                            is DirectoryGridItem.Header -> item.timestampSeconds?.let(::formatTimelineTimestamp)
                            is DirectoryGridItem.Group -> formatTimelineTimestamp(item.timestampSeconds)
                            is DirectoryGridItem.GroupEnd -> formatTimelineTimestamp(item.timestampSeconds)
                            is DirectoryGridItem.File -> mediaTimestampSeconds(item.entry.name, item.entry.lastModifiedMillis)
                                .takeIf { !item.entry.isDirectory && it > 0L && it <= Long.MAX_VALUE / 1_000L }
                                ?.let(::formatTimelineTimestamp)
                            null -> null
                        }
                    } else uiState.fastScrollLabel(index)
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

private sealed interface DirectoryGridItem {
    val key: String

    data class File(val entry: DirectoryEntry) : DirectoryGridItem {
        override val key: String = "file:${entry.path}"
    }

    data class Group(val timestampSeconds: Long, val entries: List<DirectoryEntry>) : DirectoryGridItem {
        override val key: String = "time:$timestampSeconds"
    }

    data class GroupEnd(val timestampSeconds: Long) : DirectoryGridItem {
        override val key: String = "time-end:$timestampSeconds"
    }

    data class Header(
        val timestampSeconds: Long?,
        val count: Int,
        val folders: Boolean = false,
        val canCollapse: Boolean = false,
    ) : DirectoryGridItem {
        override val key: String = if (folders) "folders" else "time:$timestampSeconds"
    }
}

private fun formatTimelineTimestamp(seconds: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(java.util.Date(seconds * 1_000L))

@Composable
private fun DirectoryTimestampGroupCard(
    group: DirectoryGridItem.Group,
    thumbnailSize: Int,
    loadVideoThumbnails: Boolean,
    onExpand: () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val firstEntry = group.entries.first()
    val style = firstEntry.entryVisualStyle()
    val count = pluralStringResource(R.plurals.timeline_group_count, group.entries.size, group.entries.size)
    val expandLabel = stringResource(R.string.timeline_expand_group)
    DirectoryGridCard(
        title = firstEntry.name,
        subtitle = "${formatTimelineTimestamp(group.timestampSeconds)} · $count",
        onClick = onClick,
        onLongClick = onLongClick,
        thumbnail = {
            Box {
                EntryThumbnail(
                    entry = firstEntry,
                    size = thumbnailSize,
                    style = style,
                    loadVideoFrame = loadVideoThumbnails,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(MaterialTheme.shapes.small)
                        .semantics { contentDescription = "$expandLabel · $count" }
                        .clickable(role = Role.Button, onClickLabel = expandLabel, onClick = onExpand),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Collections, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(group.entries.size.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
    )
}

@Composable
private fun DirectoryTimestampHeader(header: DirectoryGridItem.Header, onCollapse: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = when {
                header.folders -> stringResource(R.string.folders)
                header.timestampSeconds != null -> formatTimelineTimestamp(header.timestampSeconds)
                else -> stringResource(R.string.timeline_unknown_time)
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (header.folders) header.count.toString()
                else pluralStringResource(R.plurals.timeline_group_count, header.count, header.count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onCollapse != null) {
            TextButton(onClick = onCollapse) {
                Text(stringResource(R.string.timeline_collapse_group))
            }
        }
    }
}

@Composable
private fun DirectoryFastScroller(
    totalItems: Int,
    visibleItems: Int,
    firstVisibleItemIndex: Int,
    isScrolling: Boolean,
    onScrollToItem: (Int) -> Unit,
    labelForItem: (Int) -> String?,
    modifier: Modifier = Modifier,
) {
    val maxIndex = (totalItems - visibleItems).coerceAtLeast(0)
    if (totalItems <= 0 || maxIndex == 0) return

    var isDragging by remember { mutableStateOf(false) }
    var isShown by remember { mutableStateOf(false) }
    // Shown while the list moves, then fades so it covers nothing while reading.
    LaunchedEffect(isScrolling, isDragging) {
        if (isScrolling || isDragging) {
            isShown = true
        } else {
            delay(FAST_SCROLLER_HIDE_DELAY_MILLIS)
            isShown = false
        }
    }
    val alpha by animateFloatAsState(targetValue = if (isShown) 1f else 0f, label = "fastScrollerAlpha")
    var trackHeightPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val handleHeight = 52.dp
    val handleHeightPx = with(density) { handleHeight.toPx() }
    val progress = firstVisibleItemIndex.coerceIn(0, maxIndex) / maxIndex.toFloat()
    val handleOffset = ((trackHeightPx - handleHeightPx).coerceAtLeast(0f) * progress).roundToInt()

    fun scrollToOffset(y: Float) {
        val travel = (trackHeightPx - handleHeightPx).coerceAtLeast(1f)
        val targetProgress = ((y - handleHeightPx / 2f) / travel).coerceIn(0f, 1f)
        onScrollToItem((targetProgress * maxIndex).roundToInt())
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(28.dp)
            .padding(vertical = 8.dp)
            .onSizeChanged { trackHeightPx = it.height }
            .graphicsLayer { this.alpha = alpha }
            // A hidden scroller lets touches reach the entries beneath it.
            .then(
                if (isShown) {
                    Modifier.pointerInput(totalItems, visibleItems, trackHeightPx) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                scrollToOffset(offset.y)
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onDrag = { change, _ -> scrollToOffset(change.position.y) },
                        )
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        )
        Surface(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .fillMaxWidth()
                .height(handleHeight)
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, handleOffset) },
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {}
        if (isDragging) {
            labelForItem(firstVisibleItemIndex)?.let { label ->
                // Beside the handle, outside the narrow track.
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(-(28.dp + 8.dp).roundToPx(), handleOffset) }
                        .wrapContentSize(Alignment.TopEnd, unbounded = true),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 2.dp,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

/**
 * What the fast scroller bubble shows for list item [index]: the part of the entry its sort order
 * goes by, or null when the entry has none (the parent row, an unmeasured size, an unknown date).
 */
private fun DirectoryUiState.fastScrollLabel(index: Int): String? {
    val entry = entries.getOrNull(index - if (canNavigateUp) 1 else 0) ?: return null
    return when (effectiveSortOrder) {
        DirectorySortOrder.NameAscending,
        DirectorySortOrder.NameDescending -> entry.name.firstOrNull()?.uppercaseChar()?.toString()
        DirectorySortOrder.NewestFirst,
        DirectorySortOrder.OldestFirst -> entry.lastModifiedMillis.takeIf { it > 0L }?.let(TimeUtil::formatDisplayDate)
        DirectorySortOrder.LargestFirst,
        DirectorySortOrder.SmallestFirst -> if (entry.isDirectory) {
            entry.directorySize?.takeIf {
                it.status == DirectorySizeStatus.Complete || it.status == DirectorySizeStatus.Partial
            }?.let { if (it.status == DirectorySizeStatus.Partial) "≥ ${formatBytes(it.bytes)}" else formatBytes(it.bytes) }
        } else entry.sizeBytes.takeIf { it >= 0L }?.let(::formatBytes)
    }
}

private const val FAST_SCROLLER_HIDE_DELAY_MILLIS = 1_500L

@Composable
private fun DirectoryGridCard(
    title: String,
    subtitle: String,
    thumbnail: @Composable () -> Unit,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .entryClickable(onClick, onLongClick, selected)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            thumbnail()
            if (selected) SelectedMark()
            actions?.let {
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    it.invoke()
                }
            }
        }
        MiddleEllipsizedText(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )
        Text(
            text = subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EntryThumbnail(
    entry: DirectoryEntry,
    size: Int,
    style: EntryVisualStyle,
    loadVideoFrame: Boolean,
    showFolderBadge: Boolean = false,
    modifier: Modifier = Modifier.size(size.dp),
) {
    // A server file's time arrives after its row appears; keying on it would restart the download.
    val isRemote = MediaPaths.isRemote(entry.path)
    val modified = if (isRemote) 0L else entry.lastModifiedMillis
    // Turning the setting off cancels the server reads of tiles already on screen.
    val readsVideoFrame = entry.mediaType == DirectoryMediaType.Video && (loadVideoFrame || !isRemote)
    // An explicit refresh forgets server previews; the new revision loads the ones on screen again.
    val forgottenPreviews by MediaPreviewLoader.forgottenPreviews.collectAsStateWithLifecycle()
    val previewRevision = if (isRemote) forgottenPreviews else 0
    val preview by produceState<PreviewResult?>(
        null,
        entry.path,
        modified,
        Triple(entry.isDirectory, readsVideoFrame, size),
        previewRevision,
    ) {
        value = when {
            entry.isDirectory -> MediaPreviewLoader.loadDirectoryThumbnail(entry.path, modified, size * 2)
            entry.mediaType == DirectoryMediaType.Image -> MediaPreviewLoader.loadImage(entry.path, modified, size * 2)
            readsVideoFrame -> MediaPreviewLoader.loadVideoFrame(entry.path, modified, size * 2)
            entry.mediaType == DirectoryMediaType.Archive && MediaTypes.isComicBook(entry.path) ->
                MediaPreviewLoader.loadComicBookCover(entry.path, modified, size * 2)
            else -> PreviewResult()
        }
    }

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(style.thumbnailColor),
        contentAlignment = Alignment.Center,
    ) {
        val previewResult = preview
        if (previewResult == null) {
            CircularProgressIndicator(
                modifier = Modifier.size((size / 4).coerceAtLeast(20).dp),
                strokeWidth = 2.dp,
            )
        } else if (previewResult.bitmap != null) {
            Image(
                bitmap = previewResult.bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (entry.mediaType == DirectoryMediaType.Video) {
                Icon(
                    Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            if (showFolderBadge) {
                FolderPreviewBadge(style)
            }
        } else {
            Icon(
                imageVector = if (entry.isDirectory) {
                    Icons.Default.Folder
                } else if (entry.mediaType == DirectoryMediaType.Video) {
                    // Server videos have no frame preview when the setting is off or the server ignores Range requests.
                    Icons.Default.PlayCircle
                } else if (entry.mediaType == DirectoryMediaType.Archive) {
                    // Server comic books have no cover until the viewer has downloaded them.
                    Icons.Default.Archive
                } else {
                    Icons.AutoMirrored.Filled.InsertDriveFile
                },
                contentDescription = null,
                tint = style.accentColor,
            )
        }
    }
}

/** Opens on tap; a long press, when [onLongClick] is set, selects. */
@Composable
private fun Modifier.entryClickable(
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    isSelected: Boolean,
): Modifier {
    if (onClick == null) return this
    val selectLabel = stringResource(R.string.select)
    return semantics { selected = isSelected }
        .combinedClickable(
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = if (onLongClick != null) selectLabel else null,
        )
}

@Composable
private fun BoxScope.SelectedMark() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    )
    Icon(
        Icons.Default.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(4.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape),
    )
}

@Composable
private fun BoxScope.FolderPreviewBadge(style: EntryVisualStyle) {
    Surface(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(6.dp)
            .size(28.dp),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = style.accentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MiddleEllipsizedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val displayText = remember(text, maxWidthPx, fontSizePx) {
            if (maxWidthPx > 0f) {
                TextUtils.ellipsize(
                    text,
                    TextPaint().apply { textSize = fontSizePx },
                    maxWidthPx,
                    TextUtils.TruncateAt.MIDDLE,
                ).toString()
            } else {
                text
            }
        }

        Text(
            text = displayText,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

private data class EntryVisualStyle(
    val containerColor: Color,
    val thumbnailColor: Color,
    val accentColor: Color,
)

@Composable
private fun DirectoryEntry.entryVisualStyle(): EntryVisualStyle {
    val colors = MaterialTheme.colorScheme
    return when {
        isDirectory -> EntryVisualStyle(
            containerColor = colors.primaryContainer.copy(alpha = 0.24f),
            thumbnailColor = colors.primaryContainer.copy(alpha = 0.62f),
            accentColor = colors.primary,
        )

        mediaType == DirectoryMediaType.Image || mediaType == DirectoryMediaType.Video -> EntryVisualStyle(
            containerColor = Color.Transparent,
            thumbnailColor = Color.Transparent,
            accentColor = colors.tertiary,
        )

        mediaType == DirectoryMediaType.Archive -> EntryVisualStyle(
            containerColor = Color.Transparent,
            thumbnailColor = Color.Transparent,
            accentColor = colors.secondary,
        )

        else -> defaultEntryVisualStyle()
    }
}

@Composable
private fun navigationEntryVisualStyle(): EntryVisualStyle {
    val colors = MaterialTheme.colorScheme
    return EntryVisualStyle(
        containerColor = colors.surfaceVariant.copy(alpha = 0.32f),
        thumbnailColor = colors.surfaceVariant,
        accentColor = colors.onSurfaceVariant,
    )
}

@Composable
private fun defaultEntryVisualStyle(): EntryVisualStyle {
    val colors = MaterialTheme.colorScheme
    return EntryVisualStyle(
        containerColor = colors.surface,
        thumbnailColor = colors.surfaceVariant,
        accentColor = colors.onSurfaceVariant,
    )
}

@Composable
private fun EmptyDirectoryMessage(
    uiState: DirectoryUiState,
    onRetry: () -> Unit,
    onClearSearch: () -> Unit,
) {
    val isError = uiState.errorMessage != null || !uiState.canReadCurrentDirectory
    val isSearch = !isError && uiState.isSearching
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = when {
                isError -> Icons.Default.ErrorOutline
                isSearch -> Icons.Default.SearchOff
                else -> Icons.Default.FolderOpen
            },
            contentDescription = null,
            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = when {
                uiState.errorMessage != null -> uiState.errorMessage
                !uiState.canReadCurrentDirectory -> stringResource(R.string.directory_unreadable)
                isSearch && uiState.searchQuery.isBlank() -> stringResource(R.string.search_no_filter_results)
                isSearch -> stringResource(R.string.no_search_results, uiState.searchQuery)
                else -> stringResource(R.string.directory_empty)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        when {
            isError -> OutlinedButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text(stringResource(R.string.retry), Modifier.padding(start = 8.dp))
            }
            isSearch -> OutlinedButton(onClick = onClearSearch) {
                Icon(Icons.Default.Close, contentDescription = null)
                Text(stringResource(R.string.clear_search), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun DirectoryEntry.supportingText(): String =
    when {
        isDirectory && directorySize != null -> when (directorySize.status) {
            DirectorySizeStatus.Pending -> stringResource(R.string.purge_size_pending)
            DirectorySizeStatus.Complete -> formatBytes(directorySize.bytes)
            DirectorySizeStatus.Partial -> stringResource(R.string.purge_size_partial, formatBytes(directorySize.bytes))
            DirectorySizeStatus.Skipped -> stringResource(R.string.purge_size_skipped)
            DirectorySizeStatus.Unavailable -> stringResource(R.string.purge_size_unavailable)
        }
        isDirectory -> stringResource(R.string.folder)
        // HTTP listings report no sizes; a row shows its type until its own size has loaded.
        sizeBytes < 0 -> typeText()
        mediaType == DirectoryMediaType.Image -> stringResource(R.string.image_with_size, formatBytes(sizeBytes))
        mediaType == DirectoryMediaType.Video -> stringResource(R.string.video_with_size, formatBytes(sizeBytes))
        mediaType == DirectoryMediaType.Archive -> stringResource(R.string.archive_with_size, formatBytes(sizeBytes))
        else -> formatBytes(sizeBytes)
    }

@Composable
private fun DirectoryEntry.typeText(): String =
    when {
        isDirectory -> stringResource(R.string.folder)
        mediaType == DirectoryMediaType.Image -> stringResource(R.string.image)
        mediaType == DirectoryMediaType.Video -> stringResource(R.string.video)
        mediaType == DirectoryMediaType.Archive -> stringResource(R.string.archive)
        else -> stringResource(R.string.file)
    }

/** Room under the last entry, so the Resume button never covers it. */
private val DirectoryUiState.listBottomPadding: Dp
    get() = if (lastMediaSession != null) 88.dp else 16.dp

private fun DirectoryFileOperation.pendingLabelResource(): Int = when (this) {
    DirectoryFileOperation.Copy -> R.string.copy_pending
    DirectoryFileOperation.Move -> R.string.move_pending
}

private fun DirectoryFileOperation.pendingPluralResource(): Int = when (this) {
    DirectoryFileOperation.Copy -> R.plurals.copy_pending_multiple
    DirectoryFileOperation.Move -> R.plurals.move_pending_multiple
}

private fun DirectorySortOrder.labelResource(): Int = when (this) {
    DirectorySortOrder.NameAscending -> R.string.sort_name_ascending
    DirectorySortOrder.NameDescending -> R.string.sort_name_descending
    DirectorySortOrder.NewestFirst -> R.string.sort_newest
    DirectorySortOrder.OldestFirst -> R.string.sort_oldest
    DirectorySortOrder.LargestFirst -> R.string.sort_largest
    DirectorySortOrder.SmallestFirst -> R.string.sort_smallest
}

private fun DirectoryViewMode.icon() = when (this) {
    DirectoryViewMode.List -> Icons.AutoMirrored.Filled.ViewList
    DirectoryViewMode.Grid -> Icons.Default.GridView
    DirectoryViewMode.Timeline -> Icons.Default.Collections
}

private fun DirectoryViewMode.labelResource(): Int = when (this) {
    DirectoryViewMode.List -> R.string.list_view
    DirectoryViewMode.Grid -> R.string.grid_view
    DirectoryViewMode.Timeline -> R.string.timeline_view
}

private fun DirectoryMediaFilter.labelResource(): Int = when (this) {
    DirectoryMediaFilter.All -> R.string.all
    DirectoryMediaFilter.Folders -> R.string.folders
    DirectoryMediaFilter.Images -> R.string.images
    DirectoryMediaFilter.Videos -> R.string.videos
    DirectoryMediaFilter.Archives -> R.string.archives
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1_000L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1_000.0
    var unitIndex = 0

    while (value >= 1_000 && unitIndex < units.lastIndex) {
        value /= 1_000
        unitIndex++
    }

    return "%.1f %s".format(value, units[unitIndex])
}


@Preview(showBackground = true)
@Composable
fun DirectoryScreenPreview() {
    SCRTVWRTheme {
        DirectoryScreen(
            uiState = DirectoryUiState(
                rootPath = "/storage/emulated/0",
                currentPath = "/storage/emulated/0/Movies",
                directoryListing = DirectoryListing(
                    entries = listOf(
                        DirectoryEntry(
                            name = "Recordings of when we went fishing or something",
                            path = "/storage/emulated/0/Movies/Recordings of when we went fishing or something",
                            isDirectory = true,
                            sizeBytes = 0L,
                            lastModifiedMillis = 0L,
                        ),
                        DirectoryEntry(
                            name = "clip.mp4",
                            path = "/storage/emulated/0/Movies/clip.mp4",
                            isDirectory = false,
                            sizeBytes = 24_000_000L,
                            lastModifiedMillis = 0L,
                        ),
                        DirectoryEntry(
                            name = "megamind_78681236172_81736172371276.mp3",
                            path = "/storage/emulated/0/Movies/megamind_78681236172_81736172371276.mp3",
                            isDirectory = false,
                            sizeBytes = 24_000_000L,
                            lastModifiedMillis = 0L,
                        ),
                    ),
                ),
                canNavigateUp = true,
                viewMode = DirectoryViewMode.Grid,
            ),
            onScrollPositionRequested = { null },
            onSaveScrollPosition = { _, _ -> },
            onSearchQueryChange = {},
            onViewModeChange = {},
            onMediaFilterChange = {},
            onSortOrderChange = {},
            onOpenDirectory = {},
            onOpenRecentDirectory = {},
            onOpenMedia = {},
            onOpenWithOtherApp = {},
            onResumeMedia = {},
            onNavigateUp = {},
            onRefresh = {},
            onCopyEntry = {},
            onMoveEntry = {},
            onDeleteEntry = {},
            onPasteFileOperation = {},
            onCancelFileOperation = {},
            onClearFileOperationStatus = {},
            onCopyLink = {},
        )
    }
}
