package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat

enum class HealthGuardLevel { READY, ADVISORY, BLOCKED }

data class HealthGuardReport(
    val level: HealthGuardLevel,
    val storageMode: StorageAccess.Mode,
    val isPartialMedia: Boolean,
    val availableBytes: Long,
    val isLowHeadroom: Boolean,
    val notificationsGranted: Boolean,
    val headline: String,
    val detail: String
)

object PermissionHealthGuard {

    const val MIN_SAFE_HEADROOM_BYTES = 50L * 1024L * 1024L

    fun inspect(context: Context): HealthGuardReport {
        val mode = StorageAccess.mode(context)
        val partial = StorageAccess.isPartialMediaAccess(context)
        val avail = runCatching {
            StatFs(Environment.getExternalStorageDirectory().path).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return evaluate(
            storageMode = mode,
            isPartialMedia = partial,
            availableBytes = avail,
            notificationsGranted = notifOk
        )
    }

    fun evaluate(
        storageMode: StorageAccess.Mode,
        isPartialMedia: Boolean,
        availableBytes: Long,
        notificationsGranted: Boolean
    ): HealthGuardReport {
        val lowHeadroom = availableBytes < MIN_SAFE_HEADROOM_BYTES
        return when {
            storageMode == StorageAccess.Mode.NONE -> HealthGuardReport(
                level = HealthGuardLevel.BLOCKED,
                storageMode = storageMode,
                isPartialMedia = isPartialMedia,
                availableBytes = availableBytes,
                isLowHeadroom = lowHeadroom,
                notificationsGranted = notificationsGranted,
                headline = "Storage Access Required",
                detail = "Safai has no permission to read storage yet. Grant All Files Access or Media Access before scanning."
            )
            lowHeadroom -> HealthGuardReport(
                level = HealthGuardLevel.ADVISORY,
                storageMode = storageMode,
                isPartialMedia = isPartialMedia,
                availableBytes = availableBytes,
                isLowHeadroom = true,
                notificationsGranted = notificationsGranted,
                headline = "Critically Low Storage Headroom",
                detail = "Only ${Formatters.formatBytes(availableBytes)} free. Temporary vault encryption or media compression needs breathing room."
            )
            isPartialMedia -> HealthGuardReport(
                level = HealthGuardLevel.ADVISORY,
                storageMode = storageMode,
                isPartialMedia = true,
                availableBytes = availableBytes,
                isLowHeadroom = false,
                notificationsGranted = notificationsGranted,
                headline = "Partial Photo Access Only",
                detail = "You selected specific photos. Allow full media or All Files Access so scans don't miss hidden duplicates."
            )
            storageMode == StorageAccess.Mode.MEDIA_ONLY -> HealthGuardReport(
                level = HealthGuardLevel.ADVISORY,
                storageMode = storageMode,
                isPartialMedia = false,
                availableBytes = availableBytes,
                isLowHeadroom = false,
                notificationsGranted = notificationsGranted,
                headline = "Media-Only Access Active",
                detail = "Photos, audio, and video can be scanned. Grant All Files Access for junk, APK, and document cleaning."
            )
            else -> HealthGuardReport(
                level = HealthGuardLevel.READY,
                storageMode = storageMode,
                isPartialMedia = false,
                availableBytes = availableBytes,
                isLowHeadroom = false,
                notificationsGranted = notificationsGranted,
                headline = "All Checks Passed",
                detail = if (notificationsGranted) {
                    "Full storage access and background scan notifications are ready."
                } else {
                    "Full storage access is ready. Enable notifications to monitor long scans."
                }
            )
        }
    }
}
