package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

enum class FolderAccessStatus(val label: String, val description: String) {
    SCANNED("Scanned", "Accessible and indexed directly"),
    EXCLUDED("Excluded", "Skipped by your folder exclusion settings"),
    PERMISSION_DENIED("Permission Needed", "Requires storage or media permission to read"),
    RESTRICTED_BY_ANDROID(
        "Restricted by Android",
        "Protected by Android 11+ scoped storage (Android/data or Android/obb)"
    ),
    SAF_GRANTED(
        "SAF Folder Granted",
        "Accessible via persisted Storage Access Framework tree permission"
    )
}

data class FolderAccessEntry(
    val path: String,
    val displayName: String,
    val status: FolderAccessStatus,
    val safTreeUri: String? = null
)

data class PersistedSafGrant(
    val uriString: String,
    val displayPath: String,
    val isWritePermitted: Boolean,
    val persistedAtMs: Long
)

object StorageAccess {
    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            false
        }

    fun primaryExternalRoot(ctx: Context? = null): File? {
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { return it }
        if (ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                ctx.getSystemService(StorageManager::class.java)
                    ?.storageVolumes
                    ?.firstOrNull()
                    ?.directory
            }.getOrNull()?.let { return it }
        }
        return runCatching { ctx?.getExternalFilesDir(null) }.getOrNull() ?: ctx?.filesDir
    }

    fun downloadsDirectory(ctx: Context? = null): File? {
        runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }.getOrNull()?.let { return it }
        return primaryExternalRoot(ctx)?.let { File(it, "Download") }
    }

    fun mediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasMediaPermissions(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                isPartialMediaAccess(ctx)
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun isPartialMediaAccess(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 34 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED

    fun allFilesIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${ctx.packageName}")
            )
        } else {
            appDetailsIntent(ctx)
        }

    fun appDetailsIntent(ctx: Context): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${ctx.packageName}")
    )

    fun persistTreeGrant(ctx: Context, treeUri: Uri): Boolean = runCatching {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        ctx.contentResolver.takePersistableUriPermission(treeUri, flags)
        true
    }.getOrElse {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        }.getOrDefault(false)
    }

    fun releaseTreeGrant(ctx: Context, uriString: String): Boolean = runCatching {
        val uri = Uri.parse(uriString)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        ctx.contentResolver.releasePersistableUriPermission(uri, flags)
        true
    }.getOrDefault(false)

    fun persistedSafGrants(ctx: Context): List<PersistedSafGrant> = runCatching {
        ctx.contentResolver.persistedUriPermissions.map { perm ->
            PersistedSafGrant(
                uriString = perm.uri.toString(),
                displayPath = describeTreeUri(perm.uri),
                isWritePermitted = perm.isWritePermission,
                persistedAtMs = perm.persistedTime
            )
        }.sortedByDescending { it.persistedAtMs }
    }.getOrDefault(emptyList())

    fun describeTreeUri(uri: Uri): String {
        val docId = runCatching {
            if (DocumentsContract.isTreeUri(uri)) {
                DocumentsContract.getTreeDocumentId(uri)
            } else {
                uri.lastPathSegment ?: uri.toString()
            }
        }.getOrNull() ?: (uri.lastPathSegment ?: uri.toString())

        return when {
            docId.startsWith("primary:") -> {
                val rel = docId.removePrefix("primary:").trimStart('/')
                if (rel.isEmpty()) "/storage/emulated/0" else "/storage/emulated/0/$rel"
            }
            docId.contains(':') -> {
                val vol = docId.substringBefore(':')
                val rel = docId.substringAfter(':').trimStart('/')
                if (rel.isEmpty()) "/storage/$vol" else "/storage/$vol/$rel"
            }
            else -> docId
        }
    }

    fun matchesPersistedSafPath(folderPath: String, grants: List<PersistedSafGrant>): PersistedSafGrant? {
        val normalized = folderPath.trimEnd('/')
        return grants.firstOrNull { grant ->
            val grantedPath = grant.displayPath.trimEnd('/')
            normalized == grantedPath ||
                normalized.startsWith("$grantedPath/") ||
                grantedPath.startsWith("$normalized/")
        }
    }

    enum class Mode { FULL, MEDIA_ONLY, NONE }

    fun mode(ctx: Context): Mode = when {
        hasAllFilesAccess() || (Build.VERSION.SDK_INT < 30 && hasMediaPermissions(ctx)) -> Mode.FULL
        hasMediaPermissions(ctx) || isPartialMediaAccess(ctx) -> Mode.MEDIA_ONLY
        else -> Mode.NONE
    }
}
