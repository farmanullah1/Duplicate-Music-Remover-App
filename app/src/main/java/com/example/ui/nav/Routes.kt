package com.example.ui.nav

sealed class Route(val path: String) {
    data object Onboarding : Route("onboarding")
    data object Home : Route("home")
    data object Clean : Route("clean")
    data object Tools : Route("tools")
    data object Duplicates : Route("duplicates")
    data object Junk : Route("junk")
    data object Storage : Route("storage")
    data object Settings : Route("settings")
    data object RecycleBin : Route("recycle_bin")
    data object Compressor : Route("compressor")
    data object AiMusicStudio : Route("ai_music_studio")
    data object SocialCleaner : Route("social_cleaner")
    data object PhotoAudit : Route("photo_audit")
    data object PrivateVault : Route("private_vault")
    data object ApkInspector : Route("apk_inspector")
    data object QuickFolders : Route("quick_folders")
    data object CleanupHistory : Route("cleanup_history")
    data object SmartRules : Route("smart_rules")
    data object CorruptMedia : Route("corrupt_media")
    data object FolderOrganizer : Route("folder_organizer")
    data object ExifCleaner : Route("exif_cleaner")
    data object ScreenshotHub : Route("screenshot_hub")
    data object MediaAnalyzer : Route("media_analyzer")
    data class Compare(val groupId: Long = -1) : Route("compare/{groupId}") {
        companion object {
            fun go(id: Long) = "compare/$id"
        }
    }
}
