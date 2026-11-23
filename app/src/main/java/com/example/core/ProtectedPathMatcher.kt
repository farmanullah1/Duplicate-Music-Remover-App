package com.example.core

object ProtectedPathMatcher {
    fun isProtected(path: String, protectedFolders: Set<String>): Boolean {
        if (protectedFolders.isEmpty()) return false
        val normalized = path.replace('\\', '/').lowercase()
        return protectedFolders.any { raw ->
            val clean = raw.trim().replace('\\', '/').trim('/').lowercase()
            clean.isNotEmpty() && (
                normalized.contains("/$clean/") ||
                    normalized.endsWith("/$clean") ||
                    normalized.startsWith(clean)
                )
        }
    }
}
