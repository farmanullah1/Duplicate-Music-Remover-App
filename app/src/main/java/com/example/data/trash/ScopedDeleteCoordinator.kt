package com.example.data.trash

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Abstraction for asking the user to approve a scoped-storage media deletion
 * via Android's system consent dialog without passing an Activity into ViewModels.
 */
fun interface ScopedDeletePrompter {
    suspend fun requestDeleteConsent(intentSender: IntentSender, uris: List<Uri>): Boolean
}

data class ScopedDeleteRequest(
    val id: Long,
    val intentSender: IntentSender,
    val uris: List<Uri>,
    internal val completion: CompletableDeferred<Boolean>
)

/**
 * Coordinates serialized system delete confirmation prompts between background cleanup
 * pipelines and a single StartIntentSenderForResult launcher hosted at the root Activity.
 *
 * When no Activity host is attached (e.g. a headless WorkManager job), prompts immediately
 * resolve to `false` so callers never deadlock and can roll back staged Recycle Bin copies.
 */
class ScopedDeleteCoordinator(
    private val promptTimeoutMs: Long = DEFAULT_TIMEOUT_MS
) : ScopedDeletePrompter {

    private val mutex = Mutex()
    private val nextId = AtomicLong(1L)
    private val hostAttached = AtomicBoolean(false)

    private val _pendingRequest = MutableStateFlow<ScopedDeleteRequest?>(null)
    val pendingRequest: StateFlow<ScopedDeleteRequest?> = _pendingRequest.asStateFlow()

    fun setHostAttached(attached: Boolean) {
        hostAttached.set(attached)
    }

    override suspend fun requestDeleteConsent(intentSender: IntentSender, uris: List<Uri>): Boolean {
        if (!hostAttached.get() || uris.isEmpty()) return false
        return mutex.withLock {
            if (!hostAttached.get()) return@withLock false
            val request = ScopedDeleteRequest(
                id = nextId.getAndIncrement(),
                intentSender = intentSender,
                uris = uris,
                completion = CompletableDeferred()
            )
            _pendingRequest.value = request
            try {
                withTimeoutOrNull(promptTimeoutMs) {
                    request.completion.await()
                } ?: false
            } finally {
                if (_pendingRequest.value?.id == request.id) {
                    _pendingRequest.value = null
                }
            }
        }
    }

    fun complete(requestId: Long, granted: Boolean) {
        val current = _pendingRequest.value
        if (current != null && current.id == requestId) {
            current.completion.complete(granted)
            _pendingRequest.value = null
        }
    }

    fun cancelPending() {
        val current = _pendingRequest.value
        if (current != null) {
            current.completion.complete(false)
            _pendingRequest.value = null
        }
    }

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 120_000L

        fun buildDeleteIntentSender(
            context: Context,
            uris: List<Uri>,
            recoverableSender: IntentSender? = null
        ): IntentSender? {
            if (recoverableSender != null) return recoverableSender
            val contentUris = uris.filter { uri ->
                uri.scheme == "content" && !com.example.core.SafTreeWalker.isSafDocumentUri(context, uri)
            }
            if (contentUris.isEmpty()) return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return runCatching {
                    MediaStore.createDeleteRequest(context.contentResolver, contentUris).intentSender
                }.onFailure { err ->
                    android.util.Log.w("ScopedDeleteCoordinator", "MediaStore.createDeleteRequest failed", err)
                }.getOrNull()
            }
            return null
        }
    }
}
