package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLDecoder

data class LinkedFolderInfo(
    val treeUri: Uri,
    val label: String
)

data class ScannedVideoItem(
    val uri: Uri,
    val displayName: String,
    val folderLabel: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

object FolderVideoScanner {

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "mov", "webm", "3gp", "avi", "m4v", "ts", "flv", "wmv", "mpeg", "mpg"
    )

    fun getLinkedFolders(context: Context): List<LinkedFolderInfo> {
        return context.contentResolver.persistedUriPermissions
            .filter { perm -> perm.isReadPermission && DocumentsContract.isTreeUri(perm.uri) }
            .map { perm ->
                LinkedFolderInfo(
                    treeUri = perm.uri,
                    label = formatTreeLabel(perm.uri)
                )
            }
            .distinctBy { it.treeUri.toString() }
    }

    fun formatTreeLabel(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val decoded = URLDecoder.decode(docId, "UTF-8")
            when {
                decoded.startsWith("primary:") -> {
                    val rel = decoded.removePrefix("primary:").trim('/')
                    if (rel.isBlank()) "Internal Storage" else rel
                }
                decoded.contains(":") -> {
                    val storage = decoded.substringBefore(":")
                    val rel = decoded.substringAfter(":").trim('/')
                    if (rel.isBlank()) "SD Card ($storage)" else "SD Card/$rel"
                }
                else -> decoded.ifBlank { "লিংক করা ফোল্ডার" }
            }
        }.getOrElse { treeUri.lastPathSegment ?: "ফোল্ডার" }
    }

    suspend fun scanAllLinkedFolders(context: Context): List<ScannedVideoItem> =
        withContext(Dispatchers.IO) {
            val linked = getLinkedFolders(context)
            val results = mutableListOf<ScannedVideoItem>()
            val seenUris = HashSet<String>()

            for (folder in linked) {
                if (results.size >= 250) break
                val rootDocId = runCatching {
                    DocumentsContract.getTreeDocumentId(folder.treeUri)
                }.getOrNull() ?: continue

                val queue = ArrayDeque<Pair<String, Int>>()
                queue.add(rootDocId to 0)

                while (queue.isNotEmpty() && results.size < 250) {
                    val (currentDocId, depth) = queue.removeFirst()
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                        folder.treeUri,
                        currentDocId
                    )

                    val projection = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    )

                    runCatching {
                        context.contentResolver.query(childrenUri, projection, null, null, null)
                            ?.use { cursor ->
                                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                                while (cursor.moveToNext() && results.size < 250) {
                                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                                    val modified = if (modIdx >= 0) cursor.getLong(modIdx) else 0L

                                    if (docId.isNullOrBlank()) continue

                                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                        if (depth < 5 && !name.startsWith(".")) {
                                            queue.add(docId to (depth + 1))
                                        }
                                    } else if (isVideoFile(name, mime)) {
                                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(
                                            folder.treeUri,
                                            docId
                                        )
                                        if (seenUris.add(fileUri.toString())) {
                                            results.add(
                                                ScannedVideoItem(
                                                    uri = fileUri,
                                                    displayName = name.ifBlank { "Video" },
                                                    folderLabel = folder.label,
                                                    sizeBytes = size,
                                                    lastModifiedMs = modified
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                    }
                }
            }

            results.sortedByDescending { it.lastModifiedMs }
        }

    private fun isVideoFile(name: String, mimeType: String): Boolean {
        if (mimeType.startsWith("video/", ignoreCase = true)) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in VIDEO_EXTENSIONS
    }

    suspend fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            var pfd: android.os.ParcelFileDescriptor? = null
            try {
                try {
                    retriever.setDataSource(context, uri)
                } catch (_: Exception) {
                    pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    if (pfd != null) {
                        retriever.setDataSource(pfd.fileDescriptor)
                    } else {
                        return@withContext null
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        1_000_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        320,
                        180
                    ) ?: retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        320,
                        180
                    )
                } else {
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
                runCatching { pfd?.close() }
            }
        }
}
