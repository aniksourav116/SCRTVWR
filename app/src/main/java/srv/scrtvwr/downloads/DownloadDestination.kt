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
    private val documents: MutableMap<String, ChildDocument> by lazy { readDocuments() }

    fun directory(name: String): DownloadDestination {
        val safeName = checkedName(name)
        if (file != null) {
            val child = File(file, safeName)
            // Reusing an existing folder must not follow a link outside the chosen destination.
            if (child.canonicalFile.parentFile != file.canonicalFile) throw IOException("Unsafe destination folder: $safeName")
            if (!child.isDirectory && !child.mkdir() && !child.isDirectory) {
                throw IOException("Cannot create or open folder: $safeName")
            }
            return DownloadDestination(context, child, null, safeName)
        }
        documents[safeName]?.let { existing ->
            if (!existing.isDirectory) throw IOException("A file already uses this folder name: $safeName")
            return DownloadDestination(context, null, existing.uri, safeName)
        }
        val child = DocumentsContract.createDocument(
            context.contentResolver, requireNotNull(document), DocumentsContract.Document.MIME_TYPE_DIR, safeName,
        ) ?: throw IOException("Cannot create folder: $safeName")
        documents[safeName] = ChildDocument(child, isDirectory = true)
        return DownloadDestination(context, null, child, safeName)
    }

    /** Null means a matching destination name already exists; do not request the remote file. */
    fun pendingFile(name: String): PendingDownloadFile? {
        val safeName = checkedName(name)
        val temporaryName = ".${UUID.randomUUID()}.part"
        if (file != null) {
            val target = File(file, safeName)
            if (target.exists() || target.canonicalFile != target.absoluteFile) return null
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
        if (safeName in documents) return null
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
                val saved = DocumentsContract.renameDocument(resolver, temporary, safeName)
                    ?: throw IOException("Cannot save $safeName")
                documents[safeName] = ChildDocument(saved, isDirectory = false)
            },
            abort = { DocumentsContract.deleteDocument(resolver, temporary); Unit },
        )
    }

    private fun checkedName(name: String): String {
        if (name.isBlank() || name == "." || name == ".." || name.any { it == '/' || it == '\\' || it == '\u0000' }) {
            throw IOException("Unsafe file name from server")
        }
        return name
    }

    private fun readDocuments(): MutableMap<String, ChildDocument> {
        val entries = mutableMapOf<String, ChildDocument>()
        val parent = requireNotNull(document)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            parent, DocumentsContract.getDocumentId(parent),
        )
        val cursor = context.contentResolver.query(
            children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        ) ?: throw IOException("Cannot read destination folder")
        cursor.use {
            while (it.moveToNext()) {
                entries[it.getString(0)] = ChildDocument(
                    DocumentsContract.buildDocumentUriUsingTree(parent, it.getString(1)),
                    it.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                )
            }
        }
        return entries
    }

    private data class ChildDocument(val uri: Uri, val isDirectory: Boolean)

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
