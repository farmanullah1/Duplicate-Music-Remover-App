package com.example.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

data class ActionOutcome(
    val success: Boolean,
    val message: String? = null
)

object SafeFileActions {

    fun openFile(
        context: Context,
        file: File,
        mime: String? = null,
        diagnostics: DiagnosticsLogger? = null,
        uriString: String? = null
    ): ActionOutcome {
        val contentUri = if (!file.exists()) {
            (parseContentUri(uriString) ?: parseContentUri(file.path))
                ?.takeIf { isContentUriReadable(context, it) }
        } else {
            null
        }
        if (!file.exists() && contentUri == null) {
            val msg = "File no longer exists on storage: ${file.name}"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg, file.absolutePath)
            return ActionOutcome(false, msg)
        }
        return try {
            val uri = contentUri ?: FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val resolvedMime = mime?.takeIf { it.isNotBlank() }
                ?: contentUri?.let { context.contentResolver.getType(it) }?.takeIf { it.isNotBlank() }
                ?: guessMime(file.extension)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val chooser = Intent.createChooser(intent, "Open ${file.name}").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            ActionOutcome(true)
        } catch (e: ActivityNotFoundException) {
            val msg = "No installed app can open .${file.extension.ifBlank { "file" }} files"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg, file.name)
            ActionOutcome(false, msg)
        } catch (e: SecurityException) {
            val msg = "Access denied when opening ${file.name}"
            diagnostics?.logError(DiagnosticsSubsystem.INTENT, msg, e)
            ActionOutcome(false, msg)
        } catch (e: Exception) {
            val msg = "Unable to open ${file.name}: ${e.localizedMessage ?: "Unknown error"}"
            diagnostics?.logError(DiagnosticsSubsystem.INTENT, msg, e)
            ActionOutcome(false, msg)
        }
    }

    fun shareFile(
        context: Context,
        file: File,
        mime: String? = null,
        diagnostics: DiagnosticsLogger? = null,
        uriString: String? = null
    ): ActionOutcome {
        val contentUri = if (!file.exists()) {
            (parseContentUri(uriString) ?: parseContentUri(file.path))
                ?.takeIf { isContentUriReadable(context, it) }
        } else {
            null
        }
        if (!file.exists() && contentUri == null) {
            val msg = "File not found to share: ${file.name}"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg, file.absolutePath)
            return ActionOutcome(false, msg)
        }
        return try {
            val uri = contentUri ?: FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val resolvedMime = mime?.takeIf { it.isNotBlank() }
                ?: contentUri?.let { context.contentResolver.getType(it) }?.takeIf { it.isNotBlank() }
                ?: guessMime(file.extension)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = resolvedMime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val chooser = Intent.createChooser(intent, "Share ${file.name}").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            ActionOutcome(true)
        } catch (e: ActivityNotFoundException) {
            val msg = "No app available to share this file"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg, file.name)
            ActionOutcome(false, msg)
        } catch (e: Exception) {
            val msg = "Could not share ${file.name}: ${e.localizedMessage ?: "Error"}"
            diagnostics?.logError(DiagnosticsSubsystem.INTENT, msg, e)
            ActionOutcome(false, msg)
        }
    }

    private fun parseContentUri(raw: String?): android.net.Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("content://", ignoreCase = true)) return null
        return runCatching { android.net.Uri.parse(trimmed) }.getOrNull()
    }

    private fun isContentUriReadable(context: Context, uri: android.net.Uri): Boolean =
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)

    fun shareFiles(
        context: Context,
        files: List<File>,
        diagnostics: DiagnosticsLogger? = null
    ): ActionOutcome {
        val existing = files.filter { it.exists() && it.isFile }
        if (existing.isEmpty()) {
            val msg = "No valid files available to share"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg)
            return ActionOutcome(false, msg)
        }
        if (existing.size == 1) {
            return shareFile(context, existing.first(), null, diagnostics)
        }
        return try {
            val uris = ArrayList(
                existing.map { f ->
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                }
            )
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val chooser = Intent.createChooser(intent, "Share ${existing.size} files").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            ActionOutcome(true)
        } catch (e: ActivityNotFoundException) {
            val msg = "No app available to share multiple files"
            diagnostics?.logWarning(DiagnosticsSubsystem.INTENT, msg)
            ActionOutcome(false, msg)
        } catch (e: Exception) {
            val msg = "Could not share files: ${e.localizedMessage ?: "Error"}"
            diagnostics?.logError(DiagnosticsSubsystem.INTENT, msg, e)
            ActionOutcome(false, msg)
        }
    }

    fun openSystemIntent(
        context: Context,
        primaryIntent: Intent,
        fallbackIntent: Intent? = null,
        diagnostics: DiagnosticsLogger? = null,
        errorMessage: String = "Unable to open system settings screen"
    ): ActionOutcome {
        return try {
            context.startActivity(primaryIntent)
            ActionOutcome(true)
        } catch (e: Exception) {
            if (fallbackIntent != null) {
                try {
                    context.startActivity(fallbackIntent)
                    return ActionOutcome(true)
                } catch (e2: Exception) {
                    diagnostics?.logError(DiagnosticsSubsystem.PERMISSIONS, errorMessage, e2)
                    return ActionOutcome(false, errorMessage)
                }
            }
            diagnostics?.logError(DiagnosticsSubsystem.PERMISSIONS, errorMessage, e)
            ActionOutcome(false, errorMessage)
        }
    }

    private fun guessMime(ext: String): String = when (ext.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        "mp4", "mkv", "mov" -> "video/*"
        "pdf" -> "application/pdf"
        "txt", "log", "csv" -> "text/plain"
        "apk" -> "application/vnd.android.package-archive"
        "zip" -> "application/zip"
        else -> "*/*"
    }
}
