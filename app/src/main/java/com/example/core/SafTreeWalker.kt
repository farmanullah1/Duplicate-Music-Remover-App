package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

data class SafDocumentNode(
    val documentUri: Uri,
    val treeUri: Uri,
    val documentId: String,
    val parentDocumentId: String,
    val displayName: String,
    val logicalPath: String,
    val parentLogicalPath: String,
    val relativeParent: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val isDirectory: Boolean,
    val canDelete: Boolean,
    val depth: Int,
    val treeDisplayPath: String
)

data class SafChildEntry(
    val documentId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val flags: Int
)

data class SafWalkResult(
    val files: List<SafDocumentNode>,
    val directories: List<SafDocumentNode>,
    val emptyDirectories: List<SafDocumentNode>,
    val truncated: Boolean = false
)

/**
 * Bounded, cycle-safe traversal and mutation helpers for Storage Access Framework (SAF)
 * document trees using Android's built-in [DocumentsContract] APIs (no external DocumentFile dep).
 */
object SafTreeWalker {
    private const val TAG = "SafTreeWalker"
    const val DEFAULT_MAX_DEPTH = 8
    const val DEFAULT_MAX_ENTRIES = 5_000

    private val CHILD_PROJECTION = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_FLAGS
    )

    fun normalizePathKey(path: String): String =
        path.replace('\\', '/').trimEnd('/').lowercase()

    fun isRestrictedPath(logicalPath: String): Boolean {
        val norm = normalizePathKey(logicalPath)
        if (norm.isEmpty()) return false
        return norm == "android/data" ||
            norm == "android/obb" ||
            norm == "android/sandbox" ||
            norm.startsWith("android/data/") ||
            norm.startsWith("android/obb/") ||
            norm.startsWith("android/sandbox/") ||
            norm.endsWith("/android/data") ||
            norm.contains("/android/data/") ||
            norm.endsWith("/android/obb") ||
            norm.contains("/android/obb/") ||
            norm.endsWith("/android/sandbox") ||
            norm.contains("/android/sandbox/")
    }

    fun isMediaStoreUri(uri: Uri): Boolean =
        uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY

    /**
     * Identifies SAF document/tree URIs while strictly excluding [MediaStore] URIs.
     * Falls back to structural checks so headless/unit-test environments without registered
     * [android.provider.DocumentsProvider] stubs never misroute SAF URIs to MediaStore delete prompts.
     */
    fun isSafDocumentUri(context: Context?, uri: Uri): Boolean {
        if (uri.scheme != "content" || isMediaStoreUri(uri)) return false
        if (context != null) {
            val providerMatch = runCatching {
                DocumentsContract.isDocumentUri(context, uri) || DocumentsContract.isTreeUri(uri)
            }.getOrDefault(false)
            if (providerMatch) return true
        }
        val authority = uri.authority.orEmpty()
        if (authority.endsWith(".documents")) return true
        val segments = runCatching { uri.pathSegments }.getOrDefault(emptyList())
        return (segments.size >= 2 && (segments[0] == "tree" || segments[0] == "document"))
    }

    fun deleteSafDocument(context: Context, uri: Uri): Boolean {
        if (!isSafDocumentUri(context, uri)) return false
        return try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (e: Exception) {
            Log.w(TAG, "DocumentsContract.deleteDocument failed for $uri", e)
            false
        }
    }

    /**
     * Returns sanitized relative folder segments beneath [grantDisplayPath] for a file at
     * [originalLogicalPath], or `null` if the file is not strictly inside the granted directory
     * or contains traversal segments.
     */
    fun computeRelativeParentSegments(
        grantDisplayPath: String,
        originalLogicalPath: String
    ): List<String>? {
        val normGrant = grantDisplayPath.replace('\\', '/').trimEnd('/')
        val normOrig = originalLogicalPath.replace('\\', '/').trimEnd('/')
        if (normGrant.isEmpty() || !normOrig.startsWith("$normGrant/")) return null
        val remainder = normOrig.removePrefix("$normGrant/")
        val rawSegments = remainder.split('/').filter { it.isNotEmpty() }
        if (rawSegments.isEmpty()) return null
        val parentSegments = rawSegments.dropLast(1)
        if (parentSegments.any { it == "." || it == ".." || it.contains('\u0000') }) return null
        return parentSegments
    }

    fun findDeepestWritableGrant(
        originalLogicalPath: String,
        grants: List<PersistedSafGrant>
    ): PersistedSafGrant? {
        val normOrig = originalLogicalPath.replace('\\', '/').trimEnd('/')
        return grants
            .filter { it.isWritePermitted }
            .filter { grant ->
                val normGrant = grant.displayPath.replace('\\', '/').trimEnd('/')
                normGrant.isNotEmpty() && normOrig.startsWith("$normGrant/")
            }
            .maxByOrNull { it.displayPath.replace('\\', '/').trimEnd('/').length }
    }

    fun createFileInGrant(
        context: Context,
        grant: PersistedSafGrant,
        originalLogicalPath: String,
        displayName: String,
        mimeType: String?
    ): Uri? {
        if (!grant.isWritePermitted) return null
        val parentSegments = computeRelativeParentSegments(grant.displayPath, originalLogicalPath) ?: return null
        val treeUri = runCatching { Uri.parse(grant.uriString) }.getOrNull() ?: return null
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        if (rootDocId.isBlank()) return null

        var currentDirId = rootDocId
        for (segment in parentSegments) {
            val safeSeg = VaultRepository.sanitizeDisplayName(segment, fallback = "")
            if (safeSeg.isBlank()) return null
            currentDirId = findOrCreateChildDirectory(context, treeUri, currentDirId, safeSeg) ?: return null
        }

        val safeFileName = VaultRepository.sanitizeDisplayName(displayName, fallback = "restored_file")
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDirId)
        return try {
            DocumentsContract.createDocument(context.contentResolver, parentDocUri, resolvedMime, safeFileName)
        } catch (e: Exception) {
            Log.w(TAG, "createDocument failed in SAF tree ${grant.displayPath}", e)
            null
        }
    }

    private fun findOrCreateChildDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        dirName: String
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        try {
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR &&
                        name != null &&
                        name.equals(dirName, ignoreCase = true)
                    ) {
                        val existingId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        if (!existingId.isNullOrBlank()) return existingId
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Querying SAF child directory $dirName failed", e)
            return null
        }

        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        return try {
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                dirName
            )
            created?.let { DocumentsContract.getDocumentId(it) }
        } catch (e: Exception) {
            Log.w(TAG, "Creating SAF child directory $dirName failed", e)
            null
        }
    }

    suspend fun walkGrant(
        context: Context,
        grant: PersistedSafGrant,
        maxDepth: Int = DEFAULT_MAX_DEPTH,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        skipHidden: Boolean = false,
        excludedFolders: Set<String> = emptySet(),
        protectedFolders: Set<String> = emptySet(),
        onDirectory: ((String) -> Unit)? = null
    ): SafWalkResult {
        val treeUri = runCatching { Uri.parse(grant.uriString) }.getOrNull()
            ?: return SafWalkResult(emptyList(), emptyList(), emptyList())
        val isTree = runCatching { DocumentsContract.isTreeUri(treeUri) }.getOrDefault(false)
        if (!isTree) return SafWalkResult(emptyList(), emptyList(), emptyList())
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return SafWalkResult(emptyList(), emptyList(), emptyList())

        val rootPath = grant.displayPath.replace('\\', '/').trimEnd('/')
        if (rootPath.isEmpty() || isRestrictedPath(rootPath)) {
            return SafWalkResult(emptyList(), emptyList(), emptyList())
        }

        return walkWithProvider(
            treeUri = treeUri,
            rootDocId = rootDocId,
            rootDisplayPath = rootPath,
            isWritePermitted = grant.isWritePermitted,
            maxDepth = maxDepth,
            maxEntries = maxEntries,
            skipHidden = skipHidden,
            excludedFolders = excludedFolders,
            protectedFolders = protectedFolders,
            onDirectory = onDirectory
        ) { parentDocId ->
            queryChildren(context, treeUri, parentDocId)
        }
    }

    internal suspend fun walkWithProvider(
        treeUri: Uri,
        rootDocId: String,
        rootDisplayPath: String,
        isWritePermitted: Boolean,
        maxDepth: Int = DEFAULT_MAX_DEPTH,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        skipHidden: Boolean = false,
        excludedFolders: Set<String> = emptySet(),
        protectedFolders: Set<String> = emptySet(),
        onDirectory: ((String) -> Unit)? = null,
        listChildren: (parentDocId: String) -> List<SafChildEntry>?
    ): SafWalkResult {
        val cleanRoot = rootDisplayPath.replace('\\', '/').trimEnd('/')
        if (cleanRoot.isEmpty() || isRestrictedPath(cleanRoot)) {
            return SafWalkResult(emptyList(), emptyList(), emptyList())
        }

        data class DirFrame(
            val docId: String,
            val logicalPath: String,
            val relativePath: String,
            val depth: Int
        )

        val files = mutableListOf<SafDocumentNode>()
        val directories = mutableListOf<SafDocumentNode>()
        val visitedDocIds = HashSet<String>()
        val inspectedDirIds = HashSet<String>()
        val directChildFilesCount = HashMap<String, Int>()
        val directChildDirIds = HashMap<String, MutableList<String>>()
        val skippedAnyChildInDir = HashSet<String>()
        var truncated = false
        var visitedEntries = 0

        val stack = ArrayDeque<DirFrame>()
        if (visitedDocIds.add(rootDocId)) {
            stack.addLast(DirFrame(rootDocId, cleanRoot, "", 0))
        }

        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val frame = stack.removeLast()
            if (isRestrictedPath(frame.logicalPath) ||
                ProtectedPathMatcher.isProtected(frame.logicalPath, excludedFolders) ||
                ProtectedPathMatcher.isProtected(frame.logicalPath, protectedFolders)
            ) {
                continue
            }
            if (frame.depth > maxDepth) {
                truncated = true
                continue
            }

            onDirectory?.invoke(frame.logicalPath)
            val children = listChildren(frame.docId)
            if (children == null) {
                skippedAnyChildInDir.add(frame.docId)
                continue
            }
            inspectedDirIds.add(frame.docId)

            for (child in children) {
                coroutineContext.ensureActive()
                if (visitedEntries >= maxEntries) {
                    truncated = true
                    skippedAnyChildInDir.add(frame.docId)
                    break
                }
                if (child.documentId.isBlank() || child.displayName.isBlank()) continue
                if (child.displayName == "." || child.displayName == ".." || child.displayName.contains('\u0000')) {
                    continue
                }
                val isDir = child.mimeType == DocumentsContract.Document.MIME_TYPE_DIR
                val isHidden = child.displayName.startsWith(".")
                val isThumbnailDir = isDir && (
                    child.displayName.equals(".thumbnails", ignoreCase = true) ||
                        child.displayName.equals(".thumbs", ignoreCase = true) ||
                        child.displayName.equals(".Statuses", ignoreCase = true)
                    )
                if (skipHidden && isHidden && !isThumbnailDir) {
                    skippedAnyChildInDir.add(frame.docId)
                    continue
                }

                val safeName = child.displayName.replace('/', '_')
                val childLogicalPath = "${frame.logicalPath}/$safeName"
                if (isRestrictedPath(childLogicalPath) ||
                    ProtectedPathMatcher.isProtected(childLogicalPath, excludedFolders) ||
                    ProtectedPathMatcher.isProtected(childLogicalPath, protectedFolders)
                ) {
                    skippedAnyChildInDir.add(frame.docId)
                    continue
                }

                if (!visitedDocIds.add(child.documentId)) {
                    continue
                }
                visitedEntries++

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId)
                val canDelete = isWritePermitted &&
                    (child.flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                val node = SafDocumentNode(
                    documentUri = docUri,
                    treeUri = treeUri,
                    documentId = child.documentId,
                    parentDocumentId = frame.docId,
                    displayName = safeName,
                    logicalPath = childLogicalPath,
                    parentLogicalPath = frame.logicalPath,
                    relativeParent = frame.relativePath,
                    sizeBytes = child.sizeBytes.coerceAtLeast(0L),
                    lastModifiedMs = child.lastModifiedMs.coerceAtLeast(0L),
                    mimeType = child.mimeType,
                    isDirectory = isDir,
                    canDelete = canDelete,
                    depth = frame.depth + 1,
                    treeDisplayPath = cleanRoot
                )

                if (isDir) {
                    directories.add(node)
                    directChildDirIds.getOrPut(frame.docId) { mutableListOf() }.add(child.documentId)
                    val nextRel = if (frame.relativePath.isEmpty()) safeName else "${frame.relativePath}/$safeName"
                    if (frame.depth + 1 <= maxDepth) {
                        stack.addLast(DirFrame(child.documentId, childLogicalPath, nextRel, frame.depth + 1))
                    } else {
                        truncated = true
                        skippedAnyChildInDir.add(child.documentId)
                    }
                } else {
                    files.add(node)
                    directChildFilesCount[frame.docId] = (directChildFilesCount[frame.docId] ?: 0) + 1
                }
            }
            if (truncated && visitedEntries >= maxEntries) break
        }

        // Bottom-up empty directory detection strictly for fully inspected, non-truncated subdirectories.
        val emptyDirIds = HashSet<String>()
        if (!truncated) {
            for (dir in directories.asReversed()) {
                val id = dir.documentId
                if (id !in inspectedDirIds || id in skippedAnyChildInDir) continue
                val fileCount = directChildFilesCount[id] ?: 0
                val subDirs = directChildDirIds[id].orEmpty()
                if (fileCount == 0 && subDirs.all { it in emptyDirIds }) {
                    emptyDirIds.add(id)
                }
            }
        }
        val emptyDirs = directories.filter { it.documentId in emptyDirIds }

        return SafWalkResult(
            files = files,
            directories = directories,
            emptyDirectories = emptyDirs,
            truncated = truncated
        )
    }

    private fun queryChildren(
        context: Context,
        treeUri: Uri,
        parentDocId: String
    ): List<SafChildEntry>? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        return try {
            val out = mutableListOf<SafChildEntry>()
            context.contentResolver.query(childrenUri, CHILD_PROJECTION, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val flags = if (flagsIdx >= 0 && !cursor.isNull(flagsIdx)) cursor.getInt(flagsIdx) else 0
                    out.add(SafChildEntry(docId, name, mime, size, mod, flags))
                }
            } ?: return null
            out
        } catch (se: SecurityException) {
            Log.w(TAG, "Permission lost querying SAF tree $treeUri", se)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying SAF children for $parentDocId", e)
            null
        }
    }
}
