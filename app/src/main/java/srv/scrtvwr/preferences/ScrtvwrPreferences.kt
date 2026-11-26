package srv.scrtvwr.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.json.JSONArray
import org.json.JSONObject
import srv.scrtvwr.media.MediaPaths
import srv.scrtvwr.media.remote.HttpCredentials
import srv.scrtvwr.media.remote.HttpServer
import srv.scrtvwr.media.remote.HttpServerAuth
import srv.scrtvwr.media.remote.HttpServerConnections
import srv.scrtvwr.ui.components.GestureTipsScreen
import srv.scrtvwr.ui.dashboard.screens.viewmodels.DirectoryViewMode
import srv.scrtvwr.ui.media.MediaEdgeDialogStyle
import srv.scrtvwr.ui.media.SlideShowDirection
import srv.scrtvwr.ui.media.VideoCompletionAction
import srv.scrtvwr.ui.sort.DirectorySortOrder
import srv.scrtvwr.ui.sort.onServer
import srv.scrtvwr.ui.theme.ThemeMode

class ScrtvwrPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun getSlideShowStayMillis(): Long =
        preferences.getLong(KEY_SLIDE_SHOW_STAY_MILLIS, DEFAULT_SLIDE_SHOW_STAY_MILLIS)

    fun saveSlideShowStayMillis(stayMillis: Long) {
        preferences.edit()
            .putLong(KEY_SLIDE_SHOW_STAY_MILLIS, stayMillis.coerceAtLeast(1L))
            .apply()
    }

    fun getHoldSlideShowEnabled(): Boolean =
        preferences.getBoolean(KEY_HOLD_SLIDE_SHOW_ENABLED, true)

    fun saveHoldSlideShowEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_HOLD_SLIDE_SHOW_ENABLED, enabled).apply()
    }

    fun getSlideShowSkipsVideos(): Boolean =
        preferences.getBoolean(KEY_SLIDE_SHOW_SKIPS_VIDEOS, false)

    fun saveSlideShowSkipsVideos(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SLIDE_SHOW_SKIPS_VIDEOS, enabled).apply()
    }

    fun getHoldSlideShowSkipsVideos(): Boolean =
        preferences.getBoolean(KEY_HOLD_SLIDE_SHOW_SKIPS_VIDEOS, false)

    fun saveHoldSlideShowSkipsVideos(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_HOLD_SLIDE_SHOW_SKIPS_VIDEOS, enabled).apply()
    }

    fun getSlideShowDirection(): SlideShowDirection =
        preferences.getString(KEY_SLIDE_SHOW_DIRECTION, null)
            ?.let { value -> SlideShowDirection.entries.firstOrNull { it.name == value } }
            ?: SlideShowDirection.Next

    fun saveSlideShowDirection(direction: SlideShowDirection) {
        preferences.edit()
            .putString(KEY_SLIDE_SHOW_DIRECTION, direction.name)
            .apply()
    }

    /** Whether full-screen media fills the screen rather than fitting inside it. */
    fun getFillFrame(): Boolean =
        preferences.getBoolean(KEY_FILL_FRAME, false)

    fun saveFillFrame(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_FILL_FRAME, enabled).apply()
    }

    fun getImagePreloadDistance(): Int =
        preferences.getInt(KEY_IMAGE_PRELOAD_DISTANCE, DEFAULT_IMAGE_PRELOAD_DISTANCE)

    fun saveImagePreloadDistance(distance: Int) {
        preferences.edit()
            .putInt(KEY_IMAGE_PRELOAD_DISTANCE, distance.coerceAtLeast(0))
            .apply()
    }

    fun getVideoPreloadDistance(): Int =
        preferences.getInt(KEY_VIDEO_PRELOAD_DISTANCE, DEFAULT_VIDEO_PRELOAD_DISTANCE)

    fun saveVideoPreloadDistance(distance: Int) {
        preferences.edit()
            .putInt(KEY_VIDEO_PRELOAD_DISTANCE, distance.coerceAtLeast(0))
            .apply()
    }

    fun getVideoCompletionAction(): VideoCompletionAction =
        preferences.getString(KEY_VIDEO_COMPLETION_ACTION, null)
            ?.let { value -> VideoCompletionAction.entries.firstOrNull { it.name == value } }
            ?: VideoCompletionAction.Stop

    fun saveVideoCompletionAction(action: VideoCompletionAction) {
        preferences.edit()
            .putString(KEY_VIDEO_COMPLETION_ACTION, action.name)
            .apply()
    }

    fun getMediaEdgeDialogStyle(): MediaEdgeDialogStyle =
        preferences.getString(KEY_MEDIA_EDGE_DIALOG_STYLE, null)
            ?.let { value -> MediaEdgeDialogStyle.entries.firstOrNull { it.name == value } }
            ?: MediaEdgeDialogStyle.Bottom

    fun saveMediaEdgeDialogStyle(style: MediaEdgeDialogStyle) {
        preferences.edit()
            .putString(KEY_MEDIA_EDGE_DIALOG_STYLE, style.name)
            .apply()
    }

    fun getShowHiddenFiles(): Boolean =
        preferences.getBoolean(KEY_SHOW_HIDDEN_FILES, false)

    fun saveShowHiddenFiles(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_HIDDEN_FILES, enabled).apply()
    }

    fun getShowDirectoryFileActions(): Boolean =
        preferences.getBoolean(KEY_SHOW_DIRECTORY_FILE_ACTIONS, false)

    fun saveShowDirectoryFileActions(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_DIRECTORY_FILE_ACTIONS, enabled).apply()
    }

    /** Whether videos on HTTP servers show their first frame; local videos always do. */
    fun getLoadVideoThumbnails(): Boolean =
        preferences.getBoolean(KEY_LOAD_VIDEO_THUMBNAILS, true)

    fun saveLoadVideoThumbnails(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_LOAD_VIDEO_THUMBNAILS, enabled).apply()
    }

    /**
     * Whether date and size orders apply on HTTP servers. Listings carry neither, so sorting by them
     * asks the server about every file; while this is off, server folders sort by name instead.
     */
    fun getServerDetailSorting(): Boolean =
        preferences.getBoolean(KEY_SERVER_DETAIL_SORTING, false)

    fun saveServerDetailSorting(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SERVER_DETAIL_SORTING, enabled).apply()
    }

    fun getDirectoryVideoPlayer(): DirectoryVideoPlayer =
        preferences.getString(KEY_DIRECTORY_VIDEO_PLAYER, null)
            ?.let { value -> DirectoryVideoPlayer.entries.firstOrNull { it.name == value } }
            ?: DirectoryVideoPlayer.VideoPlayer

    fun saveDirectoryVideoPlayer(player: DirectoryVideoPlayer) {
        preferences.edit().putString(KEY_DIRECTORY_VIDEO_PLAYER, player.name).apply()
    }

    fun getDefaultDirectoryViewMode(): DirectoryViewMode =
        preferences.getString(KEY_DEFAULT_DIRECTORY_VIEW_MODE, null)
            ?.let { value -> DirectoryViewMode.entries.firstOrNull { it.name == value } }
            ?: DEFAULT_DIRECTORY_VIEW_MODE

    fun saveDefaultDirectoryViewMode(mode: DirectoryViewMode) {
        preferences.edit().putString(KEY_DEFAULT_DIRECTORY_VIEW_MODE, mode.name).apply()
    }

    fun getDefaultDirectoryGridColumns(): Int =
        preferences.getInt(KEY_DEFAULT_DIRECTORY_GRID_COLUMNS, DEFAULT_DIRECTORY_GRID_COLUMNS)
            .coerceIn(DIRECTORY_GRID_COLUMNS_RANGE)

    fun saveDefaultDirectoryGridColumns(columns: Int) {
        preferences.edit().putInt(
            KEY_DEFAULT_DIRECTORY_GRID_COLUMNS, columns.coerceIn(DIRECTORY_GRID_COLUMNS_RANGE),
        ).apply()
    }

    fun getDirectoryGroupTapAction(): DirectoryGroupTapAction =
        preferences.getString(KEY_DIRECTORY_GROUP_TAP_ACTION, null)
            ?.let { value -> DirectoryGroupTapAction.entries.firstOrNull { it.name == value } }
            ?: DirectoryGroupTapAction.OpenFirstImage

    fun saveDirectoryGroupTapAction(action: DirectoryGroupTapAction) {
        preferences.edit().putString(KEY_DIRECTORY_GROUP_TAP_ACTION, action.name).apply()
    }

    fun getDirectoryGroupToleranceSeconds(): Long =
        preferences.getLong(KEY_DIRECTORY_GROUP_TOLERANCE_SECONDS, DEFAULT_DIRECTORY_GROUP_TOLERANCE_SECONDS)
            .coerceIn(DIRECTORY_GROUP_TOLERANCE_SECONDS_RANGE)

    fun saveDirectoryGroupToleranceSeconds(seconds: Long) {
        preferences.edit().putLong(
            KEY_DIRECTORY_GROUP_TOLERANCE_SECONDS,
            seconds.coerceIn(DIRECTORY_GROUP_TOLERANCE_SECONDS_RANGE),
        ).apply()
    }

    fun getThemeMode(): ThemeMode =
        preferences.getString(KEY_THEME_MODE, null)
            ?.let { value -> ThemeMode.entries.firstOrNull { it.name == value } }
            ?: ThemeMode.System

    fun saveThemeMode(mode: ThemeMode) {
        preferences.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    /** The theme mode now and after every change, so open screens can follow the settings. */
    fun themeModeChanges(): Flow<ThemeMode> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // A null key means every preference was cleared.
            if (key == KEY_THEME_MODE || key == null) trySend(getThemeMode())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(getThemeMode())
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    /**
     * Puts every option of the settings tab back to its default. History, favorites, servers, and
     * what the viewers remember on their own are kept.
     */
    fun resetSettings() {
        preferences.edit()
            .remove(KEY_THEME_MODE)
            .remove(KEY_SHOW_HIDDEN_FILES)
            .remove(KEY_SHOW_DIRECTORY_FILE_ACTIONS)
            .remove(KEY_LOAD_VIDEO_THUMBNAILS)
            .remove(KEY_SERVER_DETAIL_SORTING)
            .remove(KEY_DIRECTORY_VIDEO_PLAYER)
            .remove(KEY_DIRECTORY_GROUP_TAP_ACTION)
            .remove(KEY_DIRECTORY_GROUP_TOLERANCE_SECONDS)
            .remove(KEY_DEFAULT_DIRECTORY_VIEW_MODE)
            .remove(KEY_DEFAULT_DIRECTORY_GRID_COLUMNS)
            .remove(KEY_MEDIA_EDGE_DIALOG_STYLE)
            .remove(KEY_SLIDE_SHOW_STAY_MILLIS)
            .remove(KEY_SLIDE_SHOW_DIRECTION)
            .remove(KEY_HOLD_SLIDE_SHOW_ENABLED)
            .remove(KEY_IMAGE_PRELOAD_DISTANCE)
            .remove(KEY_VIDEO_PRELOAD_DISTANCE)
            .remove(KEY_THUMBNAIL_CACHE_MIB)
            .remove(KEY_VIEWER_CACHE_MIB)
            .remove(KEY_ARCHIVE_CACHE_MIB)
            .apply()
    }

    fun hasSeenGestureTips(screen: GestureTipsScreen): Boolean =
        preferences.getBoolean(screen.preferenceKey(), false)

    fun saveGestureTipsSeen(screen: GestureTipsScreen) {
        preferences.edit().putBoolean(screen.preferenceKey(), true).apply()
    }

    /** Shows every gesture guide again the next time its screen opens. */
    fun resetGestureTips() {
        val editor = preferences.edit()
        GestureTipsScreen.entries.forEach { editor.remove(it.preferenceKey()) }
        editor.apply()
    }

    private fun GestureTipsScreen.preferenceKey(): String = when (this) {
        GestureTipsScreen.Viewer -> KEY_GESTURE_TIPS_VIEWER_SEEN
        GestureTipsScreen.Player -> KEY_GESTURE_TIPS_PLAYER_SEEN
    }

    fun getCacheLimits(): CacheLimits = CacheLimits(
        thumbnailsMiB = preferences.getLong(KEY_THUMBNAIL_CACHE_MIB, 64L),
        viewerMiB = preferences.getLong(KEY_VIEWER_CACHE_MIB, 512L),
        archivesMiB = preferences.getLong(KEY_ARCHIVE_CACHE_MIB, 1024L),
    ).bounded()

    fun saveCacheLimits(limits: CacheLimits) {
        val bounded = limits.bounded()
        preferences.edit()
            .putLong(KEY_THUMBNAIL_CACHE_MIB, bounded.thumbnailsMiB)
            .putLong(KEY_VIEWER_CACHE_MIB, bounded.viewerMiB)
            .putLong(KEY_ARCHIVE_CACHE_MIB, bounded.archivesMiB)
            .apply()
    }

    fun getBookmarkedMedia(): Set<String> =
        preferences.getStringSet(KEY_BOOKMARKED_MEDIA, emptySet()).orEmpty().toSet()

    fun setMediaBookmarked(path: String, bookmarked: Boolean) {
        val bookmarks = getBookmarkedMedia().toMutableSet()
        if (bookmarked) bookmarks += path else bookmarks -= path
        preferences.edit().putStringSet(KEY_BOOKMARKED_MEDIA, bookmarks).apply()
    }

    fun clearBookmarkedMedia() {
        preferences.edit().remove(KEY_BOOKMARKED_MEDIA).apply()
    }

    fun removeBookmarkedMediaDirectory(directoryPath: String) {
        val bookmarks = getBookmarkedMedia()
            .filterNot { path -> MediaPaths.parent(path.substringBefore("::")) == directoryPath }
            .toSet()
        preferences.edit().putStringSet(KEY_BOOKMARKED_MEDIA, bookmarks).apply()
    }

    fun isMediaBookmarked(path: String?): Boolean =
        path != null && path in getBookmarkedMedia()

    fun getHttpServers(): List<HttpServer> =
        preferences.getString(KEY_HTTP_SERVERS, null)
            ?.let(::decodeHttpServers)
            .orEmpty()

    fun saveHttpServers(servers: List<HttpServer>) {
        preferences.edit()
            .putString(KEY_HTTP_SERVERS, encodeHttpServers(servers))
            .apply()
        HttpServerAuth.update(servers)
    }

    /** Saved servers connected in this process; see [HttpServerConnections]. */
    fun getConnectedHttpServers(): List<HttpServer> = HttpServerConnections.connected(getHttpServers())

    fun setHttpServerConnected(serverId: String, connected: Boolean) {
        HttpServerConnections.setConnected(serverId, connected, getHttpServers())
    }

    fun getRecentDirectories(): List<String> =
        getMediaHistory().map(LastMediaSession::directoryPath)

    fun saveLastDirectory(path: String) {
        preferences.edit()
            .putString(KEY_LAST_DIRECTORY, path)
            .apply()
    }

    fun getLastDirectory(): String? =
        preferences.getString(KEY_LAST_DIRECTORY, null)

    fun getDirectorySortOrder(): DirectorySortOrder =
        preferences.getString(KEY_DIRECTORY_SORT_ORDER, null)
            ?.let { value -> DirectorySortOrder.entries.firstOrNull { it.name == value } }
            ?: DirectorySortOrder.NameAscending

    /** The saved sort order as it applies to a listing, on a server when [isRemote], see [onServer]. */
    fun getDirectorySortOrder(isRemote: Boolean): DirectorySortOrder =
        getDirectorySortOrder().let { order -> if (isRemote) order.onServer(getServerDetailSorting()) else order }

    fun saveDirectorySortOrder(sortOrder: DirectorySortOrder) {
        preferences.edit()
            .putString(KEY_DIRECTORY_SORT_ORDER, sortOrder.name)
            .apply()
    }

    fun getLastMediaSession(): LastMediaSession? {
        val directoryPath = preferences.getString(KEY_LAST_MEDIA_DIRECTORY, null) ?: return null
        val mediaPath = preferences.getString(KEY_LAST_MEDIA_PATH, null)
        return LastMediaSession(directoryPath = directoryPath, mediaPath = mediaPath)
    }

    fun saveLastMediaSession(directoryPath: String, mediaPath: String?) {
        val session = LastMediaSession(directoryPath, mediaPath, viewedAtMillis = System.currentTimeMillis())
        val history = (listOf(session) +
            getMediaHistory().filterNot { it.directoryPath == directoryPath })
            .take(MAX_RECENT_DIRECTORIES)
        preferences.edit()
            .putString(KEY_LAST_MEDIA_DIRECTORY, directoryPath)
            .putString(KEY_LAST_MEDIA_PATH, mediaPath)
            .putString(KEY_MEDIA_HISTORY, encodeMediaHistory(history))
            .apply()
    }

    fun getMediaHistory(): List<LastMediaSession> =
        preferences.getString(KEY_MEDIA_HISTORY, null)
            ?.let(::decodeMediaHistory)
            .orEmpty()

    fun removeMediaHistoryDirectory(directoryPath: String) {
        val history = getMediaHistory().filterNot { it.directoryPath == directoryPath }
        val editor = preferences.edit()
            .putString(KEY_MEDIA_HISTORY, encodeMediaHistory(history))
        if (getLastMediaSession()?.directoryPath == directoryPath) {
            editor
                .remove(KEY_LAST_MEDIA_DIRECTORY)
                .remove(KEY_LAST_MEDIA_PATH)
        }
        editor.apply()
    }

    fun clearMediaHistory() {
        preferences.edit()
            .remove(KEY_MEDIA_HISTORY)
            .remove(KEY_LAST_MEDIA_DIRECTORY)
            .remove(KEY_LAST_MEDIA_PATH)
            .apply()
    }

    /** Everything the history screen can remove, so a removal can be undone. */
    fun getMediaHistorySnapshot(): MediaHistorySnapshot =
        MediaHistorySnapshot(
            mediaHistory = preferences.getString(KEY_MEDIA_HISTORY, null),
            lastMediaDirectory = preferences.getString(KEY_LAST_MEDIA_DIRECTORY, null),
            lastMediaPath = preferences.getString(KEY_LAST_MEDIA_PATH, null),
            bookmarkedMedia = getBookmarkedMedia(),
        )

    fun restoreMediaHistorySnapshot(snapshot: MediaHistorySnapshot) {
        preferences.edit()
            .putString(KEY_MEDIA_HISTORY, snapshot.mediaHistory)
            .putString(KEY_LAST_MEDIA_DIRECTORY, snapshot.lastMediaDirectory)
            .putString(KEY_LAST_MEDIA_PATH, snapshot.lastMediaPath)
            .putStringSet(KEY_BOOKMARKED_MEDIA, snapshot.bookmarkedMedia)
            .apply()
    }

    private fun encodeMediaHistory(values: List<LastMediaSession>): String {
        val json = JSONArray()
        values.forEach { session ->
            json.put(JSONArray().put(session.directoryPath).put(session.mediaPath).put(session.viewedAtMillis))
        }
        return json.toString()
    }

    private fun decodeMediaHistory(value: String): List<LastMediaSession> =
        runCatching {
            val json = JSONArray(value)
            List(json.length()) { index ->
                json.optJSONArray(index)?.let { session ->
                    LastMediaSession(
                        directoryPath = session.optString(0),
                        mediaPath = session.optString(1).takeIf(String::isNotBlank),
                        // Entries saved before view times were kept have none.
                        viewedAtMillis = session.optLong(2, 0L),
                    )
                }
            }.filterNotNull().filter { it.directoryPath.isNotBlank() }
        }.getOrDefault(emptyList())

    private fun encodeHttpServers(servers: List<HttpServer>): String {
        val json = JSONArray()
        servers.forEach { server ->
            json.put(
                JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("url", server.baseUrl)
                    .put("autoReconnect", server.autoReconnect)
                    .apply {
                        server.credentials?.let { credentials ->
                            put("username", credentials.username)
                            // Only the Keystore-encrypted form of the password is written.
                            KeystoreSecrets.encrypt(credentials.password)?.let { put("password", it) }
                        }
                    },
            )
        }
        return json.toString()
    }

    private fun decodeHttpServers(value: String): List<HttpServer> =
        runCatching {
            val json = JSONArray(value)
            List(json.length()) { index ->
                json.optJSONObject(index)?.let { server ->
                    HttpServer(
                        id = server.optString("id"),
                        name = server.optString("name"),
                        baseUrl = server.optString("url"),
                        autoReconnect = server.optBoolean("autoReconnect", false),
                        // A password this device cannot decrypt reads as empty, so the server
                        // answers 401 and its card asks to sign in again.
                        credentials = if (server.has("username")) {
                            HttpCredentials(
                                username = server.optString("username"),
                                password = server.optString("password").takeIf(String::isNotEmpty)
                                    ?.let(KeystoreSecrets::decrypt)
                                    .orEmpty(),
                            )
                        } else {
                            null
                        },
                    )
                }
            }.filterNotNull().filter { it.id.isNotBlank() && it.baseUrl.isNotBlank() }
        }.getOrDefault(emptyList())

    private companion object {
        const val KEY_THUMBNAIL_CACHE_MIB = "thumbnail_cache_mib"
        const val KEY_VIEWER_CACHE_MIB = "viewer_cache_mib"
        const val KEY_ARCHIVE_CACHE_MIB = "archive_cache_mib"
        const val PREFERENCES_NAME = "scrtvwr_preferences"
        const val KEY_SLIDE_SHOW_STAY_MILLIS = "slide_show_stay_millis"
        const val KEY_HOLD_SLIDE_SHOW_ENABLED = "hold_slide_show_enabled"
        const val KEY_SLIDE_SHOW_DIRECTION = "slide_show_direction"
        const val KEY_SLIDE_SHOW_SKIPS_VIDEOS = "slide_show_skips_videos"
        const val KEY_HOLD_SLIDE_SHOW_SKIPS_VIDEOS = "hold_slide_show_skips_videos"
        const val KEY_FILL_FRAME = "fill_frame"
        const val KEY_IMAGE_PRELOAD_DISTANCE = "image_preload_distance"
        const val KEY_VIDEO_PRELOAD_DISTANCE = "video_preload_distance"
        const val KEY_VIDEO_COMPLETION_ACTION = "video_completion_action"
        const val KEY_MEDIA_EDGE_DIALOG_STYLE = "media_edge_dialog_style"
        const val KEY_SHOW_HIDDEN_FILES = "show_hidden_files"
        const val KEY_SHOW_DIRECTORY_FILE_ACTIONS = "show_directory_file_actions"
        const val KEY_LOAD_VIDEO_THUMBNAILS = "load_video_thumbnails"
        const val KEY_SERVER_DETAIL_SORTING = "server_detail_sorting"
        const val KEY_DIRECTORY_VIDEO_PLAYER = "directory_video_player"
        const val KEY_DIRECTORY_GROUP_TAP_ACTION = "directory_group_tap_action"
        const val KEY_DIRECTORY_GROUP_TOLERANCE_SECONDS = "directory_group_tolerance_seconds"
        const val KEY_DEFAULT_DIRECTORY_VIEW_MODE = "default_directory_view_mode"
        const val KEY_DEFAULT_DIRECTORY_GRID_COLUMNS = "default_directory_grid_columns"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_GESTURE_TIPS_VIEWER_SEEN = "gesture_tips_viewer_seen"
        const val KEY_GESTURE_TIPS_PLAYER_SEEN = "gesture_tips_player_seen"
        const val KEY_BOOKMARKED_MEDIA = "bookmarked_media"
        const val KEY_MEDIA_HISTORY = "media_history"
        const val KEY_LAST_DIRECTORY = "last_directory"
        const val KEY_DIRECTORY_SORT_ORDER = "directory_sort_order"
        const val KEY_LAST_MEDIA_DIRECTORY = "last_media_directory"
        const val KEY_LAST_MEDIA_PATH = "last_media_path"
        const val KEY_HTTP_SERVERS = "http_servers"
        const val DEFAULT_SLIDE_SHOW_STAY_MILLIS = 100L
        const val DEFAULT_IMAGE_PRELOAD_DISTANCE = 5
        const val DEFAULT_VIDEO_PRELOAD_DISTANCE = 0
        const val MAX_RECENT_DIRECTORIES = 100
    }
}

data class LastMediaSession(
    val directoryPath: String,
    val mediaPath: String?,
    /** When the media was last viewed, or 0 when that is not known. */
    val viewedAtMillis: Long = 0L,
)

/** Saved history and favorites as stored, see [ScrtvwrPreferences.getMediaHistorySnapshot]. */
data class MediaHistorySnapshot(
    val mediaHistory: String?,
    val lastMediaDirectory: String?,
    val lastMediaPath: String?,
    val bookmarkedMedia: Set<String>,
)
