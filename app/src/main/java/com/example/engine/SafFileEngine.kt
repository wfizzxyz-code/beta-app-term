package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.FileNode
import com.example.model.FileSourceType
import com.example.model.MountedFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SafFileEngine(private val context: Context) {

    fun persistTreePermission(uri: Uri): MountedFolder? {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val label = docId.substringAfter(':').ifBlank { docId }
        return MountedFolder(uriString = uri.toString(), displayName = label)
    }

    fun resolveMountedFolderLabel(uriString: String): MountedFolder {
        val uri = Uri.parse(uriString)
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault(uriString)
        val label = docId.substringAfter(':').ifBlank { docId }
        return MountedFolder(uriString = uriString, displayName = label)
    }

    suspend fun listLocalDirectory(dir: File, sourceType: FileSourceType): List<FileNode> = withContext(Dispatchers.IO) {
        val children = dir.listFiles()?.toList().orEmpty()
        children.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { file ->
                FileNode(
                    name = file.name,
                    path = file.absolutePath,
                    uriString = null,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    mimeType = if (file.isDirectory) "inode/directory" else "text/plain",
                    isReadable = file.canRead(),
                    sourceType = sourceType
                )
            }
    }

    suspend fun listSafChildren(treeUriString: String, parentDocumentId: String? = null): List<FileNode> =
        withContext(Dispatchers.IO) {
            val treeUri = Uri.parse(treeUriString)
            val docId = parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val nodes = mutableListOf<FileNode>()
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val childId = cursor.getString(idCol)
                        val name = cursor.getString(nameCol) ?: "unnamed"
                        val mime = cursor.getString(mimeCol) ?: ""
                        val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
                        val mod = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)

                        nodes.add(
                            FileNode(
                                name = name,
                                path = childId,
                                uriString = docUri.toString(),
                                isDirectory = isDir,
                                sizeBytes = size,
                                lastModified = mod,
                                mimeType = mime,
                                isReadable = true,
                                sourceType = FileSourceType.SAF_MOUNT
                            )
                        )
                    }
                }
            }
            nodes.sortedWith(compareBy<FileNode> { !it.isDirectory }.thenBy { it.name.lowercase() })
        }

    suspend fun readFileBytes(node: FileNode, maxBytes: Int = 256 * 1024): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (node.uriString != null) {
                    val uri = Uri.parse(node.uriString)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytesLimited(maxBytes)
                    } ?: error("Cannot open SAF stream")
                } else {
                    val file = File(node.path)
                    file.inputStream().use { it.readBytesLimited(maxBytes) }
                }
            }
        }

    suspend fun writeLocalFile(path: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            File(path).writeText(content)
        }
    }

    suspend fun importSafNodeToWorkspace(node: FileNode, workspaceDir: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(node.uriString ?: error("Not a SAF node"))
                val target = File(workspaceDir, node.name)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open SAF file stream")
                target
            }
        }

    fun formatHexDump(bytes: ByteArray, limit: Int = 2048): String {
        val slice = if (bytes.size > limit) bytes.copyOf(limit) else bytes
        val sb = StringBuilder()
        var offset = 0
        while (offset < slice.size) {
            sb.append(String.format("%06X  ", offset))
            val ascii = StringBuilder()
            for (i in 0 until 16) {
                if (offset + i < slice.size) {
                    val b = slice[offset + i].toInt() and 0xFF
                    sb.append(String.format("%02X ", b))
                    ascii.append(if (b in 32..126) b.toChar() else '.')
                } else {
                    sb.append("   ")
                    ascii.append(' ')
                }
                if (i == 7) sb.append(' ')
            }
            sb.append(" |").append(ascii).append("|\n")
            offset += 16
        }
        if (bytes.size > limit) {
            sb.append("... (truncated at $limit bytes)")
        }
        return sb.toString()
    }

    private fun java.io.InputStream.readBytesLimited(maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val read = read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }
}
