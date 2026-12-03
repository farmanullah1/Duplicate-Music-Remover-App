package com.example

import android.app.Application
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import com.example.data.scan.ScanProfile
import com.example.service.SafaiQuickCleanTileService
import com.example.service.ScanService
import com.example.ui.nav.Route
import com.example.widget.CleanedWidgetReceiver
import com.example.widget.QuickActionsWidgetReceiver
import com.example.widget.SafaiWidgetReceiver
import com.example.widget.StorageWidgetReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase7QaAndPolicyTest {

    @Test
    fun allNineteenRoutesAreDistinctAndCompareArgFormatsCorrectly() {
        val allRoutes = listOf(
            Route.Onboarding.path,
            Route.Home.path,
            Route.Clean.path,
            Route.Tools.path,
            Route.Duplicates.path,
            Route.Compare().path,
            Route.Junk.path,
            Route.Storage.path,
            Route.Settings.path,
            Route.RecycleBin.path,
            Route.Compressor.path,
            Route.AiMusicStudio.path,
            Route.SocialCleaner.path,
            Route.PhotoAudit.path,
            Route.PrivateVault.path,
            Route.ApkInspector.path,
            Route.QuickFolders.path,
            Route.CleanupHistory.path,
            Route.SmartRules.path
        )

        assertEquals(19, allRoutes.size)
        assertEquals(19, allRoutes.toSet().size)
        assertEquals("compare/42", Route.Compare.go(42L))
    }

    @Test
    fun playPolicyBrandingVersionAndBackupFlagsMatchContract() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val appName = app.getString(R.string.app_name)
        val studioTitle = app.getString(R.string.tab_studio)

        assertEquals("Safai", appName)
        assertTrue("Play Store app title must be <= 30 chars", appName.length <= 30)
        assertFalse(appName.contains("free", ignoreCase = true))
        assertFalse(appName.contains("best", ignoreCase = true))
        assertFalse(appName.contains("#1"))
        assertEquals("Sound Studio", studioTitle)

        assertEquals("com.aistudio.duplicatemusic.remover", BuildConfig.APPLICATION_ID)
        assertEquals(2, BuildConfig.VERSION_CODE)
        assertEquals("2.0", BuildConfig.VERSION_NAME)

        val appInfo = app.packageManager.getApplicationInfo(app.packageName, 0)
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun manifestRegistersScanServiceWidgetsTileAndShortcutTargets() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager

        val scanServiceInfo = pm.getServiceInfo(
            ComponentName(app, ScanService::class.java),
            PackageManager.GET_META_DATA
        )
        assertFalse(scanServiceInfo.exported)
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            scanServiceInfo.foregroundServiceType
        )

        val tileInfo = pm.getServiceInfo(
            ComponentName(app, SafaiQuickCleanTileService::class.java),
            PackageManager.GET_META_DATA
        )
        assertTrue(tileInfo.exported)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tileInfo.permission)

        listOf(
            StorageWidgetReceiver::class.java,
            SafaiWidgetReceiver::class.java,
            QuickActionsWidgetReceiver::class.java,
            CleanedWidgetReceiver::class.java
        ).forEach { receiverClass ->
            val info = pm.getReceiverInfo(ComponentName(app, receiverClass), 0)
            assertNotNull(info)
            assertTrue(info.exported)
        }
    }

    @Test
    fun appShortcutsXmlMapsValidDeepLinksToMainActivity() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val parser = app.resources.getXml(R.xml.shortcuts)
        val shortcutIds = mutableListOf<String>()
        val routeExtras = mutableListOf<String>()
        val targetPackages = mutableListOf<String>()
        val targetClasses = mutableListOf<String>()

        var eventType = parser.eventType
        while (eventType != XmlResourceParser.END_DOCUMENT) {
            if (eventType == XmlResourceParser.START_TAG) {
                when (parser.name) {
                    "shortcut" -> {
                        parser.getAttributeValue("http://schemas.android.com/apk/res/android", "shortcutId")
                            ?.let { shortcutIds.add(it) }
                    }
                    "intent" -> {
                        parser.getAttributeValue("http://schemas.android.com/apk/res/android", "targetPackage")
                            ?.let { targetPackages.add(it) }
                        parser.getAttributeValue("http://schemas.android.com/apk/res/android", "targetClass")
                            ?.let { targetClasses.add(it) }
                    }
                    "extra" -> {
                        val name = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
                        val value = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "value")
                        if (name == MainActivity.EXTRA_ROUTE && value != null) {
                            routeExtras.add(value)
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        parser.close()

        assertEquals(listOf("smart_clean", "scan", "quick_folders", "private_vault"), shortcutIds)
        assertEquals(listOf("smart_clean", "scan", "quick_folders", "private_vault"), routeExtras)
        assertTrue(targetPackages.all { it == BuildConfig.APPLICATION_ID })
        assertTrue(targetClasses.all { it == MainActivity::class.java.name })
    }

    @Test
    fun scanProfilesHaveCompleteMetadata() {
        assertEquals(5, ScanProfile.entries.size)
        ScanProfile.entries.forEach { profile ->
            assertTrue(profile.label.isNotBlank())
            assertTrue(profile.scopeBadge.isNotBlank())
            assertTrue(profile.description.isNotBlank())
        }
    }
}
