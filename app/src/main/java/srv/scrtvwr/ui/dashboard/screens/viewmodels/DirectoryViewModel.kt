package srv.scrtvwr.ui.dashboard.screens.viewmodels

import android.app.Application
import android.net.Uri
import android.content.Intent
import android.provider.DocumentsContract
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import srv.scrtvwr.R
import srv.scrtvwr.downloads.HttpDownload
import srv.scrtvwr.downloads.HttpDownloads
import srv.scrtvwr.downloads.DownloadStatus
import srv.scrtvwr.media.MediaPaths
import srv.scrtvwr.media.MediaPreviewLoader
import srv.scrtvwr.media.MediaTypes
import srv.scrtvwr.media.remote.HttpDirectoryClient
import srv.scrtvwr.media.remote.HttpServer
import srv.scrtvwr.media.remote.RemoteEntry
import srv.scrtvwr.media.remote.RemotePaths
import srv.scrtvwr.media.remote.remoteEntryComparator
import srv.scrtvwr.media.remote.serverFor
import srv.scrtvwr.preferences.LastMediaSession
import srv.scrtvwr.preferences.DirectoryVideoPlayer
import srv.scrtvwr.preferences.DirectoryGroupTapAction
import srv.scrtvwr.preferences.DEFAULT_DIRECTORY_GROUP_TOLERANCE_SECONDS
import srv.scrtvwr.preferences.DEFAULT_DIRECTORY_VIEW_MODE
import srv.scrtvwr.preferences.DEFAULT_DIRECTORY_GRID_COLUMNS
import srv.scrtvwr.preferences.DIRECTORY_GRID_COLUMNS_RANGE
import srv.scrtvwr.preferences.ScrtvwrPreferences
import srv.scrtvwr.ui.components.hasLocalNetworkAccess
import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.ui.sort.fileComparator
import srv.scrtvwr.ui.sort.needsFileMetadata
import srv.scrtvwr.ui.sort.onServer
import srv.scrtvwr.ui.sort.sortOrdersFor
import java.io.File
import java.io.IOException

class DirectoryViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val app = application
    private val defaultRootDirectory = Environment.getExternalStorageDirectory()
    private val preferences = ScrtvwrPreferences(application)
    private var appliedDefaultViewMode = preferences.getDefaultDirectoryViewMode()
    private var appliedDefaultGridColumns = preferences.getDefaultDirectoryGridColumns()
    private val initialDirectory = savedStateHandle.get<String>(STATE_DIRECTORY)
        ?.takeIf(::isOpenableDirectory)
        ?: preferences.getLastDirectory()
        ?.takeIf(::isOpenableDirectory)
        ?: defaultRootDirectory.absolutePath
    private val initialRoot = when {
        MediaPaths.isRemote(initialDirectory) -> serverRootFor(initialDirectory)
        File(initialDirectory).isSameOrChildOf(defaultRootDirectory) -> defaultRootDirectory.absolutePath
        else -> initialDirectory
    }
    private val _uiState = MutableStateFlow(
        DirectoryUiState(
            rootPath = initialRoot,
            internalStorageRoot = defaultRootDirectory.absolutePath.takeIf {
                Environment.isExternalStorageEmulated(defaultRootDirectory)
            },
            purgeModeEnabled = savedStateHandle[STATE_PURGE_MODE] ?: false,
            rootLabel = rootLabelFor(initialRoot),
            currentPath = initialDirectory,
            searchQuery = savedStateHandle[STATE_SEARCH] ?: "",
            searchOptions = DirectorySearchOptions(
                includeSubfolders = savedStateHandle[STATE_SUBFOLDERS] ?: true,
                minimumSizeMiB = savedStateHandle[STATE_MIN_SIZE],
                maximumSizeMiB = savedStateHandle[STATE_MAX_SIZE],
                modifiedWithinDays = savedStateHandle[STATE_MODIFIED_DAYS],
            ),
            viewMode = savedStateHandle.get<String>(STATE_VIEW_MODE)
                ?.let { value -> DirectoryViewMode.entries.firstOrNull { it.name == value } }
                ?: appliedDefaultViewMode,
            gridColumns = (savedStateHandle.get<Int>(STATE_GRID_COLUMNS) ?: appliedDefaultGridColumns)
                .coerceIn(DIRECTORY_GRID_COLUMNS_RANGE),
            timelineColumns = (savedStateHandle.get<Int>(STATE_TIMELINE_COLUMNS) ?: appliedDefaultGridColumns)
                .coerceIn(DIRECTORY_GRID_COLUMNS_RANGE),
            mediaFilter = savedStateHandle.get<String>(STATE_MEDIA_FILTER)
                ?.let { value -> DirectoryMediaFilter.entries.firstOrNull { it.name == value } }
                ?: DirectoryMediaFilter.All,
            sortOrder = preferences.getDirectorySortOrder(),
            serverDetailSorting = preferences.getServerDetailSorting(),
            showHiddenFiles = preferences.getShowHiddenFiles(),
            showDirectoryFileActions = preferences.getShowDirectoryFileActions(),
            pendingFileOperation = savedStateHandle.get<ArrayList<String>>(STATE_REMOTE_COPY_PATHS)
                ?.takeIf { it.isNotEmpty() && it.all(RemotePaths::isRemote) }
                ?.let { paths -> PendingDirectoryFileOperation(DirectoryFileOperation.Copy,
                    paths.map { DirectoryFileItem(RemotePaths.name(it), it, it.endsWith('/')) }) },
            loadVideoThumbnails = preferences.getLoadVideoThumbnails(),
            directoryVideoPlayer = preferences.getDirectoryVideoPlayer(),
            directoryGroupTapAction = preferences.getDirectoryGroupTapAction(),
            directoryGroupToleranceSeconds = preferences.getDirectoryGroupToleranceSeconds(),
            canNavigateUp = initialDirectory.isDifferentDirectory(initialRoot),
            recentDirectories = preferences.getRecentDirectories().validDirectories(preferences.getConnectedHttpServers()),
            lastMediaSession = preferences.getLastMediaSession()?.takeIfValid(preferences.getConnectedHttpServers()),
            isLoading = true,
        ),
    )
    val uiState: StateFlow<DirectoryUiState> = _uiState.asStateFlow()
    private var scanJob: Job? = null
    private var scanKey: DirectoryScanKey? = null
    private val directorySizeCache = DirectorySizeCache(File(application.filesDir, "purge-directory-sizes.bin"))
    private val directorySizeMutex = Mutex()
    private val scrollPositions = mutableMapOf<String, DirectoryScrollPosition>()

    init {
        saveLastDirectory(initialDirectory)
        scanDirectory()
        viewModelScope.launch {
            HttpDownloads.downloads.map { list -> list.filter { it.status == DownloadStatus.Completed } }
                .distinctUntilChanged().collect { completed ->
                    if (completed.any { it.destination == _uiState.value.currentPath }) scanDirectory()
                }
        }
    }

    fun updateSearchQuery(query: String) {
        savedStateHandle[STATE_SEARCH] = query
        _uiState.update { it.copy(searchQuery = query) }
        scanDirectory(delayMillis = 200)
    }

    fun setViewMode(mode: DirectoryViewMode) {
        savedStateHandle[STATE_VIEW_MODE] = mode.name
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setGridColumns(columns: Int) {
        val bounded = columns.coerceIn(DIRECTORY_GRID_COLUMNS_RANGE)
        savedStateHandle[STATE_GRID_COLUMNS] = bounded
        _uiState.update { it.copy(gridColumns = bounded) }
    }

    fun setTimelineColumns(columns: Int) {
        val bounded = columns.coerceIn(DIRECTORY_GRID_COLUMNS_RANGE)
        savedStateHandle[STATE_TIMELINE_COLUMNS] = bounded
        _uiState.update { it.copy(timelineColumns = bounded) }
    }

    fun setSearchOptions(options: DirectorySearchOptions) {
        val minimum = options.minimumSizeMiB?.coerceIn(0L, 1_000_000_000L)
        val bounded = options.copy(
            minimumSizeMiB = minimum,
            maximumSizeMiB = options.maximumSizeMiB?.coerceIn(minimum ?: 0L, 1_000_000_000L),
            modifiedWithinDays = options.modifiedWithinDays?.coerceIn(1, 3650),
        )
        savedStateHandle[STATE_SUBFOLDERS] = bounded.includeSubfolders
        savedStateHandle[STATE_MIN_SIZE] = bounded.minimumSizeMiB
        savedStateHandle[STATE_MAX_SIZE] = bounded.maximumSizeMiB
        savedStateHandle[STATE_MODIFIED_DAYS] = bounded.modifiedWithinDays
        _uiState.update { it.copy(searchOptions = bounded) }
        scanDirectory()
    }

    fun setMediaFilter(filter: DirectoryMediaFilter) {
        savedStateHandle[STATE_MEDIA_FILTER] = filter.name
        _uiState.update { it.copy(mediaFilter = filter) }
        scanDirectory()
    }

    fun setSortOrder(order: DirectorySortOrder) {
        preferences.saveDirectorySortOrder(order)
        _uiState.update { it.copy(sortOrder = order) }
        scanDirectory()
    }

    fun setPurgeMode(enabled: Boolean) {
        if (!_uiState.value.purgeModeAvailable) return
        savedStateHandle[STATE_PURGE_MODE] = enabled
        _uiState.update { state ->
            state.copy(
                purgeModeEnabled = enabled,
                isCalculatingDirectorySizes = false,
                directoryListing = state.directoryListing.copy(entries = state.entries.map { it.copy(directorySize = null) }),
            )
        }
        scanDirectory()
    }

    fun reloadPurgeSizes() {
        val state = _uiState.value
        if (!state.isPurgeModeActive || state.isLoading || state.isCalculatingDirectorySizes) return
        scanJob?.cancel()
        scanKey = state.scanKey
        _uiState.update { it.copy(isCalculatingDirectorySizes = true) }
        scanJob = viewModelScope.launch {
            // Reload sizes directly without repeating a potentially recursive directory search.
            publishLocalListing(state, state.directoryListing, recalculatePurgeSizes = true)
        }
    }

    fun openDirectory(entry: DirectoryEntry) {
        if (!entry.isDirectory) return

        openDirectoryPath(entry.path)
    }

    fun openDirectoryPath(path: String) {
        val directory = if (MediaPaths.isRemote(path)) {
            // A server that is offline still opens; its listing explains why nothing loaded. A
            // disconnected one does not, until it is connected again from the storage screen.
            if (preferences.getConnectedHttpServers().serverFor(path) == null) return
            RemotePaths.directoryUrl(path)
        } else {
            File(path).takeIf { it.exists() && it.isDirectory }?.absolutePath ?: return
        }
        val state = _uiState.value
        val root = when {
            directory.isSameOrChildOf(state.rootPath) -> state.rootPath
            MediaPaths.isRemote(directory) -> serverRootFor(directory)
            else -> directory
        }
        savedStateHandle[STATE_DIRECTORY] = directory
        savedStateHandle[STATE_SEARCH] = ""
        _uiState.update {
            it.copy(
                rootPath = root,
                rootLabel = rootLabelFor(root),
                currentPath = directory,
                searchQuery = "",
                selectedPaths = emptySet(),
                canNavigateUp = directory.isDifferentDirectory(root),
                directoryListing = DirectoryListing(entries = emptyList()),
                isLoading = true,
                errorMessage = null,
            )
        }
        saveLastDirectory(directory)
        scanDirectory()
    }

    fun navigateUp() {
        val state = _uiState.value
        val parentDirectory = MediaPaths.parent(state.currentPath) ?: return
        if (parentDirectory.isSameOrChildOf(state.rootPath)) {
            savedStateHandle[STATE_DIRECTORY] = parentDirectory
            savedStateHandle[STATE_SEARCH] = ""
            _uiState.update {
                it.copy(
                    currentPath = parentDirectory,
                    searchQuery = "",
                    selectedPaths = emptySet(),
                    canNavigateUp = parentDirectory.isDifferentDirectory(state.rootPath),
                    directoryListing = DirectoryListing(entries = emptyList()),
                    isLoading = true,
                    errorMessage = null,
                )
            }
            saveLastDirectory(parentDirectory)
            scanDirectory()
        }
    }

    fun saveScrollPosition(directoryPath: String, position: DirectoryScrollPosition) {
        scrollPositions[directoryPath] = position.copy(
            firstVisibleItemIndex = position.firstVisibleItemIndex.coerceAtLeast(0),
            firstVisibleItemScrollOffset = position.firstVisibleItemScrollOffset.coerceAtLeast(0),
        )
    }

    fun scrollPositionFor(directoryPath: String): DirectoryScrollPosition? = scrollPositions[directoryPath]

    fun turnOffVideoThumbnails() {
        preferences.saveLoadVideoThumbnails(false)
        MediaPreviewLoader.dismissVideoFrameLoadWarning()
        _uiState.update { it.copy(loadVideoThumbnails = false) }
    }

    /**
     * Rereads preferences and the current directory. An HTTP server folder already listed is shown
     * from the cache; only [reload], an explicit refresh, asks the server for it again.
     */
    fun refresh(reload: Boolean = false) {
        val defaultViewMode = preferences.getDefaultDirectoryViewMode()
        val defaultGridColumns = preferences.getDefaultDirectoryGridColumns()
        // Apply edited defaults on returning from Settings, while keeping temporary view and
        // pinch choices during ordinary refreshes and trips to the media viewer.
        if (defaultViewMode != appliedDefaultViewMode) {
            appliedDefaultViewMode = defaultViewMode
            setViewMode(defaultViewMode)
        }
        if (defaultGridColumns != appliedDefaultGridColumns) {
            appliedDefaultGridColumns = defaultGridColumns
            setGridColumns(defaultGridColumns)
            setTimelineColumns(defaultGridColumns)
        }
        val servers = preferences.getConnectedHttpServers()
        val currentPath = _uiState.value.currentPath
        if (MediaPaths.isRemote(currentPath) && servers.serverFor(currentPath) == null) {
            // The server was disconnected or removed while this screen was away.
            openDirectoryPath(defaultRootDirectory.absolutePath)
        }
        _uiState.update {
            it.copy(
                showHiddenFiles = preferences.getShowHiddenFiles(),
                showDirectoryFileActions = preferences.getShowDirectoryFileActions(),
                // Turning file actions off ends a selection, which has nothing left to act on.
                selectedPaths = if (preferences.getShowDirectoryFileActions()) it.selectedPaths else emptySet(),
                loadVideoThumbnails = preferences.getLoadVideoThumbnails(),
                serverDetailSorting = preferences.getServerDetailSorting(),
                directoryVideoPlayer = preferences.getDirectoryVideoPlayer(),
                directoryGroupTapAction = preferences.getDirectoryGroupTapAction(),
                directoryGroupToleranceSeconds = preferences.getDirectoryGroupToleranceSeconds(),
                recentDirectories = preferences.getRecentDirectories().validDirectories(servers),
                lastMediaSession = preferences.getLastMediaSession()?.takeIfValid(servers),
            )
        }
        // Creating, showing, and resuming the screen each refresh it. A scan of the same listing that
        // is still running is kept rather than restarted, so a large server folder downloads once.
        if (!reload && scanJob?.isActive == true && scanKey == _uiState.value.scanKey) return
        scanDirectory(reload = reload)
    }

    /**
     * Fills in the size and modification time of [entry], a file on an HTTP server that just came
     * into view. Suspends while the request runs, so cancel it once the entry leaves the screen.
     */
    suspend fun loadEntryDetails(entry: DirectoryEntry) {
        if (entry.isDirectory || !MediaPaths.isRemote(entry.path) || entry.sizeBytes != RemoteEntry.UNKNOWN_SIZE) return
        val remote = HttpDirectoryClient.withMetadata(RemoteEntry(name = entry.name, url = entry.path, isDirectory = false))
        if (remote.sizeBytes == entry.sizeBytes && remote.lastModifiedMillis == entry.lastModifiedMillis) return
        _uiState.update { state ->
            val index = state.entries.indexOfFirst { it.path == entry.path }
            if (index < 0) return@update state
            val entries = state.entries.toMutableList()
            entries[index] = entries[index].copy(
                sizeBytes = remote.sizeBytes,
                lastModifiedMillis = remote.lastModifiedMillis,
            )
            state.copy(directoryListing = state.directoryListing.copy(entries = entries))
        }
    }

    fun prepareCopy(entry: DirectoryEntry) {
        prepareFileOperation(listOf(entry), DirectoryFileOperation.Copy)
    }

    fun prepareMove(entry: DirectoryEntry) {
        prepareFileOperation(listOf(entry), DirectoryFileOperation.Move)
    }

    fun prepareCopySelected() {
        prepareFileOperation(_uiState.value.selectedEntries, DirectoryFileOperation.Copy)
    }

    fun prepareMoveSelected() {
        prepareFileOperation(_uiState.value.selectedEntries, DirectoryFileOperation.Move)
    }

    /** Adds [entry] to the selection, or takes it out. Only folders with file actions can select. */
    fun toggleSelection(entry: DirectoryEntry) {
        _uiState.update { state ->
            if (!state.fileActionsAvailable || state.isFileOperationRunning) return@update state
            state.copy(
                selectedPaths = if (entry.path in state.selectedPaths) {
                    state.selectedPaths - entry.path
                } else {
                    state.selectedPaths + entry.path
                },
            )
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            if (!state.fileActionsAvailable) state else state.copy(selectedPaths = state.entries.mapTo(mutableSetOf()) { it.path })
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun cancelFileOperation() {
        savedStateHandle.remove<ArrayList<String>>(STATE_REMOTE_COPY_PATHS)
        _uiState.update { it.copy(pendingFileOperation = null) }
    }

    fun clearFileOperationStatus() {
        _uiState.update { it.copy(fileOperationStatus = null) }
    }

    fun pastePendingFileOperation() {
        val currentState = _uiState.value
        if (currentState.isFileOperationRunning) return
        if (!currentState.fileActionsAvailable || currentState.isRemote) return
        val operation = currentState.pendingFileOperation ?: return
        if (operation.items.any { RemotePaths.isRemote(it.path) }) {
            enqueueRemoteDownloads(currentState.currentPath, currentState.currentPath)
            return
        }
        val destinationDirectory = File(currentState.currentPath)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFileOperationRunning = true,
                    fileOperationStatus = null,
                )
            }
            val results = withContext(Dispatchers.IO) {
                operation.items.map { item -> item to item.perform(operation.operation, destinationDirectory, app) }
            }
            // Items that failed stay pending, so they can be pasted again once the problem is fixed.
            val failed = results.filter { (_, status) -> status.isError }.map { (item, _) -> item }
            _uiState.update { state ->
                state.copy(
                    pendingFileOperation = if (failed.isEmpty()) null else operation.copy(items = failed),
                    isFileOperationRunning = false,
                    fileOperationStatus = results.map { (_, status) -> status }
                        .summary(app, operation.operation.completeResource()),
                )
            }
            scanDirectory()
        }
    }

    /** Uses a persisted tree grant so removable storage remains writable when the screen closes. */
    fun downloadToDirectory(uri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val document = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
            val label = app.contentResolver.query(document,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: uri.toString()
            enqueueRemoteDownloads(uri.toString(), "$label (${DocumentsContract.getTreeDocumentId(uri)})")
        } catch (error: Exception) {
            _uiState.update { it.copy(fileOperationStatus = DirectoryFileOperationStatus(
                error.message ?: app.getString(R.string.download_destination_failed), true)) }
        }
    }

    private fun enqueueRemoteDownloads(destination: String, label: String) {
        val state = _uiState.value
        val operation = state.pendingFileOperation ?: return
        if (!state.fileActionsAvailable || operation.operation != DirectoryFileOperation.Copy ||
            operation.items.any { !RemotePaths.isRemote(it.path) }) return
        val queued = HttpDownloads.enqueue(app, operation.items.map { item ->
            HttpDownload(source = item.path, name = item.name, isDirectory = item.isDirectory,
                destination = destination, destinationLabel = label)
        })
        savedStateHandle.remove<ArrayList<String>>(STATE_REMOTE_COPY_PATHS)
        _uiState.update { it.copy(pendingFileOperation = null, selectedPaths = emptySet(),
            fileOperationStatus = DirectoryFileOperationStatus(app.getString(
                if (queued) R.string.download_queued else R.string.download_queue_failed), !queued)) }
    }

    fun deleteEntry(entry: DirectoryEntry) {
        deleteEntries(listOf(entry))
    }

    fun deleteSelected() {
        deleteEntries(_uiState.value.selectedEntries)
    }

    private fun deleteEntries(entries: List<DirectoryEntry>) {
        val currentState = _uiState.value
        if (entries.isEmpty() || currentState.isFileOperationRunning || !currentState.fileActionsAvailable ||
            entries.any { MediaPaths.isRemote(it.path) }) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFileOperationRunning = true,
                    fileOperationStatus = null,
                )
            }
            val results = withContext(Dispatchers.IO) {
                entries.map { entry -> entry to File(entry.path).deleteEntry(entry.name, app) }
            }
            val deletedPaths = results
                .filterNot { (_, status) -> status.isError }
                .mapTo(mutableSetOf()) { (entry, _) -> entry.path }
            _uiState.update { state ->
                state.copy(
                    // A deleted item can no longer be pasted.
                    pendingFileOperation = state.pendingFileOperation
                        ?.let { pending -> pending.copy(items = pending.items.filterNot { it.path in deletedPaths }) }
                        ?.takeIf { it.items.isNotEmpty() },
                    selectedPaths = emptySet(),
                    isFileOperationRunning = false,
                    fileOperationStatus = results.map { (_, status) -> status }
                        .summary(app, R.plurals.delete_complete_multiple),
                )
            }
            scanDirectory()
        }
    }

    private fun prepareFileOperation(entries: List<DirectoryEntry>, operation: DirectoryFileOperation) {
        if (entries.isEmpty()) return
        if (operation == DirectoryFileOperation.Move && entries.any { MediaPaths.isRemote(it.path) }) return
        if (_uiState.value.isFileOperationRunning || !_uiState.value.fileActionsAvailable) return
        if (operation == DirectoryFileOperation.Copy && entries.all { MediaPaths.isRemote(it.path) }) {
            savedStateHandle[STATE_REMOTE_COPY_PATHS] = ArrayList(entries.map { it.path })
        } else {
            savedStateHandle.remove<ArrayList<String>>(STATE_REMOTE_COPY_PATHS)
        }
        _uiState.update { state ->
            if (state.isFileOperationRunning || !state.fileActionsAvailable) state else state.copy(
                pendingFileOperation = PendingDirectoryFileOperation(
                    operation = operation,
                    items = entries.map { entry ->
                        DirectoryFileItem(
                            name = entry.name,
                            path = entry.path,
                            isDirectory = entry.isDirectory,
                        )
                    },
                ),
                selectedPaths = emptySet(),
                fileOperationStatus = null,
            )
        }
    }

    private fun saveLastDirectory(directory: String) {
        preferences.saveLastDirectory(directory)
    }

    /** Whether a remembered directory can be reopened: a local folder, or a folder on a connected server. */
    private fun isOpenableDirectory(path: String): Boolean =
        if (MediaPaths.isRemote(path)) {
            preferences.getConnectedHttpServers().serverFor(path) != null
        } else {
            File(path).let { it.exists() && it.isDirectory }
        }

    /** Name of [root] in the path bar: a server's name, a folder's, or null for device storage. */
    private fun rootLabelFor(root: String): String? = when {
        MediaPaths.isRemote(root) -> preferences.getHttpServers().serverFor(root)?.name
        !root.isDifferentDirectory(defaultRootDirectory.absolutePath) -> null
        else -> MediaPaths.name(root)
    }

    /** Base URL of the saved server holding [url], so navigating up stops at the shared folder. */
    private fun serverRootFor(url: String): String =
        preferences.getHttpServers().serverFor(url)?.baseUrl ?: RemotePaths.directoryUrl(url)

    private fun scanDirectory(delayMillis: Long = 0L, reload: Boolean = false) {
        scanJob?.cancel()
        scanKey = _uiState.value.scanKey
        scanJob = viewModelScope.launch {
            if (delayMillis > 0) delay(delayMillis)
            val request = _uiState.value
            _uiState.update {
                it.copy(isLoading = true, isSortPending = false, isCalculatingDirectorySizes = false,
                    searchedDirectories = 0, errorMessage = null)
            }
            if (request.isSearching) {
                val listing = try {
                    withContext(Dispatchers.IO) {
                        searchDirectory(request, reload) { count ->
                            _uiState.update { it.copy(searchedDirectories = count) }
                        }
                    }
                } catch (error: IOException) {
                    if (request.isRemote) remoteListingFailure(error, app) else
                        DirectoryListing(emptyList(), canRead = false, errorMessage = error.message)
                } catch (_: SecurityException) {
                    DirectoryListing(emptyList(), canRead = false)
                }
                publishLocalListing(request, listing)
                return@launch
            }
            if (request.isRemote) {
                scanRemoteDirectory(request, reload)
                return@launch
            }
            val listing = withContext(Dispatchers.IO) {
                File(request.currentPath).fileExplorerEntries(
                    searchQuery = request.searchQuery,
                    sortOrder = request.sortOrder,
                    showHiddenFiles = request.showHiddenFiles,
                    mediaFilter = request.mediaFilter,
                )
            }
            publishLocalListing(request, listing)
        }
    }

    private suspend fun publishLocalListing(
        request: DirectoryUiState,
        listing: DirectoryListing,
        recalculatePurgeSizes: Boolean = false,
    ) {
        if (!request.isPurgeModeActive || !listing.canRead) {
            publishListing(request, listing)
            return
        }
        withContext(Dispatchers.IO) {
            directorySizeMutex.withLock {
                directorySizeCache.load()
                val scanner = try {
                    DirectorySizeScanner(File(requireNotNull(request.internalStorageRoot)), directorySizeCache.totals)
                } catch (_: IOException) { null } catch (_: SecurityException) { null }
                fun snapshot(): DirectoryListing = listing.copy(entries = listing.entries.map { entry ->
                    if (!entry.isDirectory) entry else entry.copy(directorySize =
                        scanner?.cached(File(entry.path)) ?: DirectorySize(status =
                            if (scanner == null) DirectorySizeStatus.Unavailable else DirectorySizeStatus.Pending))
                })
                suspend fun show(calculating: Boolean, sort: Boolean = false) {
                    val snapshot = snapshot()
                    val result = if (sort) snapshot.copy(entries = snapshot.entries.sortedForPurgeMode(request.effectiveSortOrder))
                        else snapshot
                    // Dispatching back also checks cancellation before an obsolete scan can publish.
                    withContext(Dispatchers.Main.immediate) {
                        publishListing(request, result, isCalculatingDirectorySizes = calculating)
                    }
                }
                val missing = listing.entries.filter { it.isDirectory && scanner?.cached(File(it.path)) == null }
                val calculate = scanner != null && (recalculatePurgeSizes || missing.isNotEmpty())
                show(calculating = calculate, sort = !calculate)
                if (!calculate || scanner == null) return@withLock

                var changed = false
                var lastPublished = System.nanoTime()
                val onCalculated: suspend () -> Unit = {
                    changed = true
                    // Recursive scans cache every completed subfolder, including search results.
                    val now = System.nanoTime()
                    if (now - lastPublished >= 100_000_000L) {
                        show(calculating = true)
                        lastPublished = now
                    }
                }
                try {
                    if (recalculatePurgeSizes) {
                        // Keep previous totals visible until each replacement is complete.
                        scanner.measure(File(request.currentPath), recalculate = true, onCalculated = onCalculated)
                    } else {
                        for (folder in missing) {
                            scanner.measure(File(folder.path), onCalculated = onCalculated)
                        }
                    }
                } finally {
                    // Retain completed descendants even when navigation cancels the parent scan.
                    if (changed) withContext(NonCancellable) { directorySizeCache.save() }
                }
                show(calculating = false, sort = true)
            }
        }
    }

    /**
     * Shows the server listing as soon as it downloads. A date or size order needs every file's
     * HEAD request first, so until those finish the entries are shown by name and then re-sorted.
     * With server detail sorting off the order is never one of those, so no such request is made.
     */
    private suspend fun scanRemoteDirectory(request: DirectoryUiState, reload: Boolean) {
        val sortOrder = request.effectiveSortOrder
        val (entries, sortable) = try {
            withContext(Dispatchers.IO) {
                val listed = remoteExplorerEntries(
                    directoryUrl = request.currentPath,
                    searchQuery = request.searchQuery,
                    showHiddenFiles = request.showHiddenFiles,
                    mediaFilter = request.mediaFilter,
                    reload = reload,
                )
                if (reload) forgetRemotePreviews(listed)
                listed to (!sortOrder.needsFileMetadata || listed.all(HttpDirectoryClient::hasMetadata))
            }
        } catch (error: IOException) {
            publishListing(request, remoteListingFailure(error, app))
            return
        }
        if (sortable) {
            publishListing(request, withContext(Dispatchers.Default) { entries.toDirectoryListing(sortOrder) })
            return
        }
        publishListing(
            request = request,
            listing = withContext(Dispatchers.Default) { entries.toDirectoryListing(DirectorySortOrder.NameAscending) },
            isSortPending = true,
        )
        val filled = HttpDirectoryClient.withMetadata(entries)
        publishListing(request, withContext(Dispatchers.Default) { filled.toDirectoryListing(sortOrder) })
    }

    private fun publishListing(
        request: DirectoryUiState,
        listing: DirectoryListing,
        isSortPending: Boolean = false,
        isCalculatingDirectorySizes: Boolean = false,
    ) {
        _uiState.update { current ->
            if (current.scanKey != request.scanKey) current else current.copy(
                directoryListing = listing,
                // A new listing keeps only the selected entries it still holds.
                selectedPaths = current.selectedPaths.intersect(listing.entries.mapTo(mutableSetOf()) { it.path }),
                isLoading = false,
                isSortPending = isSortPending,
                isCalculatingDirectorySizes = isCalculatingDirectorySizes,
                errorMessage = listing.errorMessage,
            )
        }
    }

    private companion object {
        const val STATE_REMOTE_COPY_PATHS = "remote_copy_paths"
        const val STATE_DIRECTORY = "directory_path"
        const val STATE_SEARCH = "directory_search"
        const val STATE_SUBFOLDERS = "search_subfolders"
        const val STATE_MIN_SIZE = "search_min_size"
        const val STATE_MAX_SIZE = "search_max_size"
        const val STATE_MODIFIED_DAYS = "search_modified_days"
        const val STATE_VIEW_MODE = "directory_view_mode"
        const val STATE_GRID_COLUMNS = "directory_grid_columns"
        const val STATE_TIMELINE_COLUMNS = "directory_timeline_columns"
        const val STATE_MEDIA_FILTER = "directory_media_filter"
        const val STATE_PURGE_MODE = "directory_purge_mode"
    }
}

data class DirectoryUiState(
    /** Highest directory the browser navigates up to: a local path or an HTTP server's base URL. */
    val rootPath: String = Environment.getExternalStorageDirectory().absolutePath,
    /** How the path bar names [rootPath]; null for device storage. */
    val rootLabel: String? = null,
    val currentPath: String = rootPath,
    /** Primary emulated storage only; removable volumes and servers never get size scans. */
    val internalStorageRoot: String? = null,
    val purgeModeEnabled: Boolean = false,
    val isCalculatingDirectorySizes: Boolean = false,
    val searchQuery: String = "",
    val searchOptions: DirectorySearchOptions = DirectorySearchOptions(),
    val searchedDirectories: Int = 0,
    val directoryListing: DirectoryListing = DirectoryListing(entries = emptyList()),
    val viewMode: DirectoryViewMode = DEFAULT_DIRECTORY_VIEW_MODE,
    val gridColumns: Int = DEFAULT_DIRECTORY_GRID_COLUMNS,
    val timelineColumns: Int = DEFAULT_DIRECTORY_GRID_COLUMNS,
    val mediaFilter: DirectoryMediaFilter = DirectoryMediaFilter.All,
    /** The saved order; [effectiveSortOrder] is the one the listing is in. */
    val sortOrder: DirectorySortOrder = DirectorySortOrder.NameAscending,
    /** Whether date and size orders apply on servers, see [ScrtvwrPreferences.getServerDetailSorting]. */
    val serverDetailSorting: Boolean = false,
    val canNavigateUp: Boolean = false,
    val recentDirectories: List<String> = emptyList(),
    val lastMediaSession: LastMediaSession? = null,
    val showHiddenFiles: Boolean = false,
    val showDirectoryFileActions: Boolean = false,
    /** Whether server videos show their first frame; local videos always do. */
    val loadVideoThumbnails: Boolean = true,
    val directoryVideoPlayer: DirectoryVideoPlayer = DirectoryVideoPlayer.VideoPlayer,
    val directoryGroupTapAction: DirectoryGroupTapAction = DirectoryGroupTapAction.OpenFirstImage,
    val directoryGroupToleranceSeconds: Long = DEFAULT_DIRECTORY_GROUP_TOLERANCE_SECONDS,
    val isLoading: Boolean = false,
    /** Server entries are shown by name while the sizes or dates the sort order needs still load. */
    val isSortPending: Boolean = false,
    val isFileOperationRunning: Boolean = false,
    val pendingFileOperation: PendingDirectoryFileOperation? = null,
    val fileOperationStatus: DirectoryFileOperationStatus? = null,
    val errorMessage: String? = null,
    /** Entries picked for copy, move, or delete; empty when not selecting. */
    val selectedPaths: Set<String> = emptySet(),
) {
    val isSelecting: Boolean
        get() = selectedPaths.isNotEmpty()

    val selectedEntries: List<DirectoryEntry>
        get() = entries.filter { it.path in selectedPaths }

    val entries: List<DirectoryEntry>
        get() = directoryListing.entries

    val canReadCurrentDirectory: Boolean
        get() = directoryListing.canRead

    val currentName: String
        get() = MediaPaths.name(currentPath)

    val isRemote: Boolean
        get() = MediaPaths.isRemote(currentPath)

    val purgeModeAvailable: Boolean
        get() = !isRemote && internalStorageRoot?.let { currentPath.isSameOrChildOf(it) } == true

    val isPurgeModeActive: Boolean
        get() = purgeModeEnabled && purgeModeAvailable

    val effectiveSortOrder: DirectorySortOrder
        get() = if (isRemote) sortOrder.onServer(serverDetailSorting) else sortOrder

    /** The orders the sort menu offers here. */
    val sortOrders: List<DirectorySortOrder>
        get() = sortOrdersFor(isRemote, serverDetailSorting)

    /** Server entries can be copied to local storage; mutation actions remain local only. */
    val fileActionsAvailable: Boolean
        get() = showDirectoryFileActions
}

/** What a scan lists. A refresh while a scan for the same key still runs leaves that scan running. */
private data class DirectoryScanKey(
    val path: String,
    val searchQuery: String,
    val sortOrder: DirectorySortOrder,
    val mediaFilter: DirectoryMediaFilter,
    val showHiddenFiles: Boolean,
    val searchOptions: DirectorySearchOptions,
    val purgeModeActive: Boolean,
)

private val DirectoryUiState.scanKey: DirectoryScanKey
    get() = DirectoryScanKey(currentPath, searchQuery, effectiveSortOrder, mediaFilter, showHiddenFiles, searchOptions, isPurgeModeActive)

/** Each folder from [DirectoryUiState.rootPath] down to [DirectoryUiState.currentPath]. */
fun DirectoryUiState.pathSegments(): List<String> {
    val paths = mutableListOf(currentPath)
    var path = currentPath
    while (path.isDifferentDirectory(rootPath)) {
        path = MediaPaths.parent(path) ?: break
        paths += path
    }
    return paths.asReversed()
}

data class DirectoryListing(
    val entries: List<DirectoryEntry>,
    val canRead: Boolean = true,
    val errorMessage: String? = null,
    val skippedDirectories: Int = 0,
)

data class DirectoryScrollPosition(
    val firstVisibleItemIndex: Int,
    val firstVisibleItemScrollOffset: Int,
)

data class DirectoryEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mediaType: DirectoryMediaType = DirectoryMediaType.Other,
    val directorySize: DirectorySize? = null,
)

data class PendingDirectoryFileOperation(
    val operation: DirectoryFileOperation,
    val items: List<DirectoryFileItem>,
)

data class DirectoryFileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
)

enum class DirectoryFileOperation {
    Copy,
    Move,
}

data class DirectoryFileOperationStatus(
    val message: String,
    val isError: Boolean,
)

enum class DirectoryViewMode {
    List,
    Grid,
    Timeline,
}

enum class DirectoryMediaFilter {
    All,
    Folders,
    Images,
    Videos,
    Archives,
}

enum class DirectoryMediaType {
    Image,
    Video,
    Archive,
    Other,
}

private suspend fun File.fileExplorerEntries(
    searchQuery: String = "",
    sortOrder: DirectorySortOrder = DirectorySortOrder.NameAscending,
    showHiddenFiles: Boolean = false,
    mediaFilter: DirectoryMediaFilter = DirectoryMediaFilter.All,
): DirectoryListing {
    val normalizedQuery = searchQuery.trim()
    return runCatching {
        val context = currentCoroutineContext()
        val files = listFiles() ?: return@runCatching DirectoryListing(
            entries = emptyList(),
            canRead = false,
        )

        DirectoryListing(
            entries = files.asSequence()
            ?.onEach { context.ensureActive() }
            ?.filter { showHiddenFiles || !it.isHidden }
            ?.filter { file ->
                normalizedQuery.isBlank() || file.name.contains(normalizedQuery, ignoreCase = true)
            }
            ?.filter { file ->
                when (mediaFilter) {
                    DirectoryMediaFilter.All -> true
                    DirectoryMediaFilter.Folders -> file.isDirectory
                    DirectoryMediaFilter.Images -> file.mediaType() == DirectoryMediaType.Image
                    DirectoryMediaFilter.Videos -> file.mediaType() == DirectoryMediaType.Video
                    DirectoryMediaFilter.Archives -> file.mediaType() == DirectoryMediaType.Archive
                }
            }
            ?.sortedWith(sortOrder.fileComparator(directoriesFirst = true))
            ?.map { file ->
                DirectoryEntry(
                    name = file.name.ifBlank { file.absolutePath },
                    path = file.absolutePath,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModifiedMillis = file.lastModified(),
                    mediaType = file.mediaType(),
                )
            }
            ?.toList()
                .orEmpty(),
            canRead = canRead() || files.isNotEmpty(),
        )
    }.getOrElse { error ->
        DirectoryListing(
            entries = emptyList(),
            canRead = false,
            errorMessage = error.message ?: "Unable to read this directory.",
        )
    }
}

/**
 * Entries an HTTP server lists for [directoryUrl], filtered like local listings, with the sizes and
 * times fetched earlier filled in. Makes no request per file.
 */
@Throws(IOException::class)
private fun remoteExplorerEntries(
    directoryUrl: String,
    searchQuery: String,
    showHiddenFiles: Boolean,
    mediaFilter: DirectoryMediaFilter,
    reload: Boolean,
): List<RemoteEntry> {
    val normalizedQuery = searchQuery.trim()
    val entries = HttpDirectoryClient.list(directoryUrl, refresh = reload)
        .asSequence()
        .filter { showHiddenFiles || !it.isHidden }
        .filter { entry ->
            normalizedQuery.isBlank() || entry.name.contains(normalizedQuery, ignoreCase = true)
        }
        .filter { entry ->
            when (mediaFilter) {
                DirectoryMediaFilter.All -> true
                DirectoryMediaFilter.Folders -> entry.isDirectory
                DirectoryMediaFilter.Images -> entry.mediaType() == DirectoryMediaType.Image
                DirectoryMediaFilter.Videos -> entry.mediaType() == DirectoryMediaType.Video
                DirectoryMediaFilter.Archives -> entry.mediaType() == DirectoryMediaType.Archive
            }
        }
        .toList()
    return HttpDirectoryClient.withCachedMetadata(entries)
}

/**
 * After an explicit refresh, [entries] get new thumbnails and their folders' tiles list them again,
 * since the server may have replaced files under the same names. Reads the disk cache.
 */
private fun forgetRemotePreviews(entries: List<RemoteEntry>) {
    HttpDirectoryClient.forgetListings(entries.filter(RemoteEntry::isDirectory).map(RemoteEntry::url))
    MediaPreviewLoader.forget(entries.map(RemoteEntry::url))
}

private fun List<RemoteEntry>.toDirectoryListing(sortOrder: DirectorySortOrder): DirectoryListing =
    DirectoryListing(
        entries = sortedWith(sortOrder.remoteEntryComparator(directoriesFirst = true))
            .map { entry ->
                DirectoryEntry(
                    name = entry.name,
                    path = entry.url,
                    isDirectory = entry.isDirectory,
                    sizeBytes = if (entry.isDirectory) 0L else entry.sizeBytes,
                    lastModifiedMillis = entry.lastModifiedMillis,
                    mediaType = entry.mediaType(),
                )
            },
    )

private fun remoteListingFailure(error: IOException, app: Application): DirectoryListing =
    DirectoryListing(
        entries = emptyList(),
        canRead = false,
        errorMessage = if (app.hasLocalNetworkAccess()) {
            app.getString(R.string.http_listing_failed, error.userMessage(app))
        } else {
            app.getString(R.string.http_listing_local_network_blocked)
        },
    )

private fun String.isSameOrChildOf(root: String): Boolean = when {
    MediaPaths.isRemote(this) && MediaPaths.isRemote(root) -> RemotePaths.isSameOrChildOf(this, root)
    MediaPaths.isRemote(this) || MediaPaths.isRemote(root) -> false
    else -> File(this).isSameOrChildOf(File(root))
}

private fun String.isDifferentDirectory(other: String): Boolean = when {
    MediaPaths.isRemote(this) && MediaPaths.isRemote(other) -> !RemotePaths.isSameDirectory(this, other)
    MediaPaths.isRemote(this) || MediaPaths.isRemote(other) -> true
    else -> File(this).isDifferentDirectory(File(other))
}

private fun File.isSameOrChildOf(root: File): Boolean {
    val rootPath = root.canonicalPathOrAbsolute()
    val filePath = canonicalPathOrAbsolute()
    return filePath == rootPath || filePath.startsWith("$rootPath${File.separator}")
}

private fun DirectoryFileItem.perform(
    operation: DirectoryFileOperation,
    destinationDirectory: File,
    app: Application,
): DirectoryFileOperationStatus {
    val source = File(path)
    if (!source.exists()) {
        return operation.failure(app, name, app.getString(R.string.file_operation_source_missing))
    }
    if (!destinationDirectory.exists() || !destinationDirectory.isDirectory) {
        return operation.failure(app, name, app.getString(R.string.file_operation_destination_unavailable))
    }

    return when (operation) {
        DirectoryFileOperation.Copy -> source.copyInto(destinationDirectory, name, app)
        DirectoryFileOperation.Move -> source.moveInto(destinationDirectory, name, app)
    }
}

private fun File.copyInto(
    destinationDirectory: File,
    displayName: String,
    app: Application,
): DirectoryFileOperationStatus = runCatching {
    val destination = destinationDirectory.uniqueCopyDestinationFor(this)
    if (isDirectory && destination.isSameOrChildOf(this)) {
        error(app.getString(R.string.file_operation_destination_inside_source))
    }

    if (isDirectory) {
        if (!copyRecursively(destination, overwrite = false)) {
            error(app.getString(R.string.file_operation_copy_failed_generic))
        }
    } else {
        copyTo(destination, overwrite = false)
    }
}.fold(
    onSuccess = {
        DirectoryFileOperationStatus(
            message = app.getString(R.string.copy_complete, displayName),
            isError = false,
        )
    },
    onFailure = { error ->
        DirectoryFileOperation.Copy.failure(app, displayName, error.userMessage(app))
    },
)

private fun File.moveInto(
    destinationDirectory: File,
    displayName: String,
    app: Application,
): DirectoryFileOperationStatus = runCatching {
    if (isDirectory && destinationDirectory.isSameOrChildOf(this)) {
        error(app.getString(R.string.file_operation_destination_inside_source))
    }

    val destination = File(destinationDirectory, name)
    if (destination.exists()) {
        error(app.getString(R.string.file_operation_destination_exists))
    }

    if (!renameTo(destination)) {
        if (isDirectory) {
            if (!copyRecursively(destination, overwrite = false)) {
                error(app.getString(R.string.file_operation_copy_failed_generic))
            }
            if (!deleteRecursively() && exists()) {
                error(app.getString(R.string.file_operation_original_delete_failed))
            }
        } else {
            copyTo(destination, overwrite = false)
            if (!delete() && exists()) {
                error(app.getString(R.string.file_operation_original_delete_failed))
            }
        }
    }
}.fold(
    onSuccess = {
        DirectoryFileOperationStatus(
            message = app.getString(R.string.move_complete, displayName),
            isError = false,
        )
    },
    onFailure = { error ->
        DirectoryFileOperation.Move.failure(app, displayName, error.userMessage(app))
    },
)

private fun File.deleteEntry(
    displayName: String,
    app: Application,
): DirectoryFileOperationStatus = runCatching {
    if (!exists()) {
        error(app.getString(R.string.file_operation_source_missing))
    }

    val deleted = if (isDirectory) deleteRecursively() else delete()
    if (!deleted && exists()) {
        error(app.getString(R.string.file_operation_delete_failed_generic))
    }
}.fold(
    onSuccess = {
        DirectoryFileOperationStatus(
            message = app.getString(R.string.delete_complete, displayName),
            isError = false,
        )
    },
    onFailure = { error ->
        DirectoryFileOperationStatus(
            message = app.getString(R.string.delete_failed, displayName, error.userMessage(app)),
            isError = true,
        )
    },
)

private fun DirectoryFileOperation.completeResource(): Int = when (this) {
    DirectoryFileOperation.Copy -> R.plurals.copy_complete_multiple
    DirectoryFileOperation.Move -> R.plurals.move_complete_multiple
}

/**
 * One status for a batch: a single item keeps its own; several are counted, with the first failure
 * explained when any failed.
 */
private fun List<DirectoryFileOperationStatus>.summary(
    app: Application,
    completeResource: Int,
): DirectoryFileOperationStatus {
    singleOrNull()?.let { return it }
    val failures = filter { it.isError }
    if (failures.isEmpty()) {
        return DirectoryFileOperationStatus(
            message = app.resources.getQuantityString(completeResource, size, size),
            isError = false,
        )
    }
    return DirectoryFileOperationStatus(
        message = app.getString(R.string.file_operation_partial, size - failures.size, size, failures.first().message),
        isError = true,
    )
}

private fun DirectoryFileOperation.failure(
    app: Application,
    displayName: String,
    reason: String,
): DirectoryFileOperationStatus =
    DirectoryFileOperationStatus(
        message = app.getString(
            when (this) {
                DirectoryFileOperation.Copy -> R.string.copy_failed
                DirectoryFileOperation.Move -> R.string.move_failed
            },
            displayName,
            reason,
        ),
        isError = true,
    )

private fun File.uniqueCopyDestinationFor(source: File): File {
    val initial = File(this, source.name)
    if (!initial.exists()) return initial

    val hasExtension = source.isFile && source.extension.isNotBlank() && source.nameWithoutExtension.isNotBlank()
    val baseName = if (hasExtension) source.nameWithoutExtension else source.name
    val extension = if (hasExtension) ".${source.extension}" else ""
    var index = 1
    while (true) {
        val suffix = if (index == 1) " copy" else " copy $index"
        val candidate = File(this, "$baseName$suffix$extension")
        if (!candidate.exists()) return candidate
        index++
    }
}

private fun Throwable.userMessage(app: Application): String =
    localizedMessage?.takeIf(String::isNotBlank)
        ?: message?.takeIf(String::isNotBlank)
        ?: app.getString(R.string.unknown)

private fun List<String>.validDirectories(servers: List<HttpServer>): List<String> =
    filter { path ->
        if (MediaPaths.isRemote(path)) servers.serverFor(path) != null else File(path).exists() && File(path).isDirectory
    }

private fun LastMediaSession.takeIfValid(servers: List<HttpServer>): LastMediaSession? =
    takeIf {
        // Checking a server would mean a request on every resume, so trust sessions on saved servers.
        if (MediaPaths.isRemote(directoryPath)) return@takeIf servers.serverFor(directoryPath) != null
        File(directoryPath).exists() &&
            File(directoryPath).isDirectory &&
            (mediaPath == null || if (mediaPath.contains("::")) {
                File(mediaPath.substringBefore("::")).exists()
            } else {
                File(mediaPath).exists()
            })
    }

private fun File.isDifferentDirectory(other: File): Boolean =
    canonicalPathOrAbsolute() != other.canonicalPathOrAbsolute()

private fun File.canonicalPathOrAbsolute(): String =
    runCatching { canonicalPath }.getOrElse { absolutePath }

private fun File.mediaType(): DirectoryMediaType {
    if (isDirectory) return DirectoryMediaType.Other

    return mediaTypeOf(name)
}

private fun RemoteEntry.mediaType(): DirectoryMediaType {
    if (isDirectory) return DirectoryMediaType.Other

    return mediaTypeOf(name)
}

private fun mediaTypeOf(name: String): DirectoryMediaType = when {
    MediaTypes.isImage(name) -> DirectoryMediaType.Image
    MediaTypes.isVideo(name) -> DirectoryMediaType.Video
    MediaTypes.isArchive(name) -> DirectoryMediaType.Archive
    else -> DirectoryMediaType.Other
}
