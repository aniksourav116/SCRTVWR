package srv.scrtvwr.downloads

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

/** A directory selected in the browser or through Android's storage picker. */
internal class DownloadDestination private constructor(
    private val context: Context,
    private val file: File?,
    private val document: Uri?,
    val name: String = "",
) {
    private val usedNames: MutableSet<String> by lazy { readNames() }

    fun directory(name: String): DownloadDestination {
        val safeName = uniqueName(name)
        if (file != null) {
            val child = File(file, safeName)
            if (!child.mkdir()) throw IOException("Cannot create folder: $safeName")
            return DownloadDestination(context, child, null, safeName)
        }
        val child = DocumentsContract.createDocument(
            context.contentResolver, requireNotNull(document), DocumentsContract.Document.MIME_TYPE_DIR, safeName,
        ) ?: throw IOException("Cannot create folder: $safeName")
        return DownloadDestination(context, null, child, safeName)
    }

    fun pendingFile(name: String): PendingDownloadFile {
        val safeName = uniqueName(name)
        val temporaryName = ".${UUID.randomUUID()}.part"
        if (file != null) {
            val target = File(file, safeName)
            val temporary = File(file, temporaryName)
            return PendingDownloadFile(
                name = safeName,
                open = { temporary.outputStream() },
                commit = {
                    if (target.exists() || !temporary.renameTo(target)) throw IOException("Cannot save $safeName")
                },
                abort = { temporary.delete(); Unit },
            )
        }
        val resolver = context.contentResolver
        val temporary = DocumentsContract.createDocument(
            resolver, requireNotNull(document),
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(safeName.substringAfterLast('.', "").lowercase())
                ?: "application/octet-stream", temporaryName,
        ) ?: throw IOException("Cannot create file: $safeName")
        return PendingDownloadFile(
            name = safeName,
            open = { resolver.openOutputStream(temporary, "w") ?: throw IOException("Cannot write $safeName") },
            commit = {
                if (DocumentsContract.renameDocument(resolver, temporary, safeName) == null) {
                    throw IOException("Cannot save $safeName")
                }
            },
            abort = { DocumentsContract.deleteDocument(resolver, temporary); Unit },
        )
    }

    private fun uniqueName(name: String): String {
        if (name.isBlank() || name == "." || name == ".." || name.any { it == '/' || it == '\\' || it == '\u0000' }) {
            throw IOException("Unsafe file name from server")
        }
        if (usedNames.add(name)) return name
        val stem = name.substringBeforeLast('.', name).takeIf(String::isNotEmpty) ?: name
        val extension = if (stem != name) ".${name.substringAfterLast('.')}" else ""
        var index = 1
        while (!usedNames.add("$stem ($index)$extension")) index++
        return "$stem ($index)$extension"
    }

    private fun readNames(): MutableSet<String> = if (file != null) {
        file.list()?.toMutableSet() ?: throw IOException("Cannot read destination folder")
    } else {
        val names = mutableSetOf<String>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            requireNotNull(document), DocumentsContract.getDocumentId(document),
        )
        val cursor = context.contentResolver.query(
            children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        ) ?: throw IOException("Cannot read destination folder")
        cursor.use { while (it.moveToNext()) names += it.getString(0) }
        names
    }

    companion object {
        fun open(context: Context, path: String): DownloadDestination {
            if (path.startsWith("content://")) {
                val tree = Uri.parse(path)
                return DownloadDestination(context, null, DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree),
                ))
            }
            val directory = File(path).canonicalFile
            if (!directory.isDirectory || !directory.canWrite()) throw IOException("Destination folder is not writable")
            return DownloadDestination(context, directory, null)
        }
    }
}

internal class PendingDownloadFile(
    val name: String,
    val open: () -> OutputStream,
    val commit: () -> Unit,
    val abort: () -> Unit,
)
