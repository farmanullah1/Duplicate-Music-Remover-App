package com.example.data.vault

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * User-created encrypted folder/album inside Private Vault.
 * Persisted inside the AES-256-GCM encrypted workspace file so Room remains at v9.
 */
data class VaultFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: Long = 0xFF0D9488L,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Encrypted secure note stored inside Private Vault.
 */
data class VaultNote(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val folderId: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class VaultWorkspaceData(
    val folders: List<VaultFolder> = emptyList(),
    val itemFolderMap: Map<Long, String> = emptyMap(),
    val notes: List<VaultNote> = emptyList()
) {
    companion object {
        const val MAX_FOLDERS = 32
        const val MAX_NOTES = 200

        fun encode(data: VaultWorkspaceData): String = JSONObject().apply {
            put(
                "folders",
                JSONArray().apply {
                    data.folders.distinctBy { it.id }.take(MAX_FOLDERS).forEach { folder ->
                        put(
                            JSONObject().apply {
                                put("id", folder.id)
                                put("name", folder.name.trim().take(40))
                                put("colorHex", folder.colorHex)
                                put("createdAtMs", folder.createdAtMs)
                            }
                        )
                    }
                }
            )
            put(
                "itemFolderMap",
                JSONObject().apply {
                    data.itemFolderMap.forEach { (itemId, folderId) ->
                        put(itemId.toString(), folderId)
                    }
                }
            )
            put(
                "notes",
                JSONArray().apply {
                    data.notes.distinctBy { it.id }.take(MAX_NOTES).forEach { note ->
                        put(
                            JSONObject().apply {
                                put("id", note.id)
                                put("title", note.title.trim().take(80))
                                put("body", note.body.take(20_000))
                                if (!note.folderId.isNullOrBlank()) put("folderId", note.folderId)
                                put("updatedAtMs", note.updatedAtMs)
                            }
                        )
                    }
                }
            )
        }.toString()

        fun decode(raw: String?): VaultWorkspaceData {
            if (raw.isNullOrBlank()) return VaultWorkspaceData()
            return runCatching {
                val root = JSONObject(raw)
                val folders = buildList {
                    val arr = root.optJSONArray("folders") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val name = o.optString("name").trim().take(40)
                        if (id.isBlank() || name.isBlank()) continue
                        add(
                            VaultFolder(
                                id = id,
                                name = name,
                                colorHex = o.optLong("colorHex", 0xFF0D9488L),
                                createdAtMs = o.optLong("createdAtMs", 0L)
                            )
                        )
                    }
                }.distinctBy { it.id }.take(MAX_FOLDERS)

                val validFolderIds = folders.map { it.id }.toHashSet()
                val map = buildMap<Long, String> {
                    val obj = root.optJSONObject("itemFolderMap") ?: JSONObject()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val itemId = key.toLongOrNull() ?: continue
                        val folderId = obj.optString(key).trim()
                        if (folderId in validFolderIds) {
                            put(itemId, folderId)
                        }
                    }
                }

                val notes = buildList {
                    val arr = root.optJSONArray("notes") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        val title = o.optString("title").trim().take(80)
                        val body = o.optString("body").take(20_000)
                        if (id.isBlank() || (title.isBlank() && body.isBlank())) continue
                        val folderId = o.optString("folderId").trim().takeIf { it in validFolderIds }
                        add(
                            VaultNote(
                                id = id,
                                title = title.ifBlank { "Untitled Note" },
                                body = body,
                                folderId = folderId,
                                updatedAtMs = o.optLong("updatedAtMs", 0L)
                            )
                        )
                    }
                }.distinctBy { it.id }.take(MAX_NOTES)

                VaultWorkspaceData(folders = folders, itemFolderMap = map, notes = notes)
            }.getOrDefault(VaultWorkspaceData())
        }
    }
}

/**
 * Encrypts and persists Private Vault folders, item-to-folder assignments, and secure notes
 * atomically via [VaultCryptoManager] so no plaintext metadata is ever stored on disk.
 */
class VaultWorkspaceStore(
    private val workspaceFile: File,
    private val cryptoManager: VaultCryptoManager
) {
    fun load(): VaultWorkspaceData {
        if (!workspaceFile.exists() || !workspaceFile.isFile) return VaultWorkspaceData()
        return runCatching {
            val out = ByteArrayOutputStream()
            workspaceFile.inputStream().use { input ->
                cryptoManager.decryptStream(input, out)
            }
            VaultWorkspaceData.decode(out.toString(Charsets.UTF_8.name()))
        }.getOrDefault(VaultWorkspaceData())
    }

    fun save(data: VaultWorkspaceData): Boolean {
        return runCatching {
            workspaceFile.parentFile?.mkdirs()
            val encodedBytes = VaultWorkspaceData.encode(data).toByteArray(Charsets.UTF_8)
            val tmp = File(workspaceFile.parentFile, "${workspaceFile.name}.tmp")
            ByteArrayInputStream(encodedBytes).use { input ->
                tmp.outputStream().use { out ->
                    cryptoManager.encryptStream(input, out)
                }
            }
            if (!tmp.renameTo(workspaceFile)) {
                tmp.copyTo(workspaceFile, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }
}
