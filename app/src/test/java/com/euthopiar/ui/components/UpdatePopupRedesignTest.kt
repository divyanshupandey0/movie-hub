package com.euthopiar.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.euthopiar.data.update.ApkDownloadState
import com.euthopiar.data.update.ReleaseInfo
import com.euthopiar.ui.theme.LocalReduceMotion
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatePopupRedesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleNewerRelease(versionName: String = "2.0.9"): ReleaseInfo = ReleaseInfo(
        tagName = "v$versionName",
        versionName = versionName,
        versionCode = 122,
        releaseTitle = "MOVIE HUB v$versionName",
        changelog = "## What's New\n- Improved playback stability\n- Bug fixes and optimization",
        publishedAt = "2026-12-04",
        htmlUrl = "https://github.com/divyanshupandey0/movie-hub/releases/tag/v$versionName",
        apkDownloadUrl = "https://github.com/divyanshupandey0/movie-hub/releases/download/v$versionName/MovieHub-v$versionName.apk",
        apkSizeBytes = 50_738_162L
    )

    @Test
    fun testPopupDisplaysOnlyMinimalContentForNewerVersion() {
        val release = sampleNewerRelease("2.0.9")

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Idle,
                    onDismiss = {},
                    onDownloadAndInstall = {},
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.onNodeWithTag("update_dialog_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("New Update").assertIsDisplayed()
        composeTestRule.onNodeWithText("Version 2.0.9").assertIsDisplayed()
        composeTestRule.onNodeWithText("Update Now").assertIsDisplayed()
        composeTestRule.onNodeWithText("Later").assertIsDisplayed()
        composeTestRule.onNodeWithTag("update_dialog_close").assertIsDisplayed()

        // Strictly verify removed clutter is absent
        composeTestRule.onNodeWithText("What's New", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Improved playback stability", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("AYUSH", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("INSTALLED", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Skip version", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("MB", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("2026-12-04", substring = true).assertDoesNotExist()
    }

    @Test
    fun testDynamicVersionFormattingHandlesLeadingVPrefix() {
        assertEquals("Version 2.0.9", formatPopupVersionLabel("2.0.9"))
        assertEquals("Version 2.1.0", formatPopupVersionLabel("v2.1.0"))
        assertEquals("Version 3.0.0", formatPopupVersionLabel("", "V3.0.0"))
    }

    @Test
    fun testUpdateNowTriggersRealDownloadCallback() {
        val release = sampleNewerRelease("2.0.9")
        var downloadedRelease: ReleaseInfo? = null
        var dismissed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Idle,
                    onDismiss = { dismissed = true },
                    onDownloadAndInstall = { downloadedRelease = it },
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.onNodeWithTag("update_dialog_update_now").performClick()
        assertEquals(release, downloadedRelease)
        assertFalse("Update Now must not dismiss popup", dismissed)
    }

    @Test
    fun testLaterClosesPopupWithoutDownloading() {
        val release = sampleNewerRelease("2.0.9")
        var downloaded = false
        var dismissed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Idle,
                    onDismiss = { dismissed = true },
                    onDownloadAndInstall = { downloaded = true },
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.onNodeWithTag("update_dialog_later").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Later must close popup", dismissed)
        assertFalse("Later must not trigger download", downloaded)
    }

    @Test
    fun testCloseIconClosesPopupIdenticallyToLater() {
        val release = sampleNewerRelease("2.0.9")
        var downloaded = false
        var dismissed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Idle,
                    onDismiss = { dismissed = true },
                    onDownloadAndInstall = { downloaded = true },
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.onNodeWithTag("update_dialog_close").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Close icon must close popup", dismissed)
        assertFalse("Close icon must not trigger download", downloaded)
    }

    @Test
    fun testAlreadyUpToDateDoesNotDisplayPopup() {
        val sameVersionRelease = ReleaseInfo(
            tagName = "v2.0.8",
            versionName = "2.0.8",
            versionCode = 121,
            releaseTitle = "MOVIE HUB v2.0.8",
            changelog = "",
            publishedAt = "2026-12-04",
            htmlUrl = "https://github.com/divyanshupandey0/movie-hub/releases/tag/v2.0.8",
            apkDownloadUrl = null
        )
        var dismissed = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = sameVersionRelease,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Idle,
                    onDismiss = { dismissed = true },
                    onDownloadAndInstall = {},
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("update_dialog_card").assertDoesNotExist()
        assertTrue(dismissed)
    }

    @Test
    fun testDownloadingProgressStateDisplayedInUpdateButton() {
        val release = sampleNewerRelease("2.0.9")

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Downloading(
                        progressFraction = 0.45f,
                        downloadedBytes = 22_000_000L,
                        totalBytes = 50_000_000L
                    ),
                    onDismiss = {},
                    onDownloadAndInstall = {},
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }
        composeTestRule.onNodeWithText("Downloading 45%").assertIsDisplayed()
    }

    @Test
    fun testReadyToInstallTriggersInstallCallback() {
        val release = sampleNewerRelease("2.0.9")
        val dummyApk = File("dummy.apk")
        var triggeredFile: File? = null

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.ReadyToInstall(dummyApk, release),
                    onDismiss = {},
                    onDownloadAndInstall = {},
                    onTriggerInstall = { f, _ -> triggeredFile = f },
                    currentVersionCodeOverride = 121
                )
            }
        }
        composeTestRule.onNodeWithText("Install Now").assertIsDisplayed().performClick()
        assertEquals(dummyApk, triggeredFile)
    }

    @Test
    fun testDownloadErrorDisplaysMessageAndRetriesOnUpdateNow() {
        val release = sampleNewerRelease("2.0.9")
        var retried = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                UpdateInfoDialog(
                    release = release,
                    currentVersion = "2.0.8",
                    downloadState = ApkDownloadState.Error("Download failed with HTTP 503"),
                    onDismiss = {},
                    onDownloadAndInstall = { retried = true },
                    onTriggerInstall = { _, _ -> },
                    currentVersionCodeOverride = 121
                )
            }
        }

        composeTestRule.onNodeWithTag("update_dialog_error", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Download failed with HTTP 503").assertIsDisplayed()
        composeTestRule.onNodeWithTag("update_dialog_update_now").performClick()
        assertTrue(retried)
    }

    @Test
    fun testResponsiveDisplayOnCompactScreenSize() {
        val release = sampleNewerRelease("2.0.9")

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                Box(modifier = Modifier.size(width = 320.dp, height = 533.dp)) {
                    UpdateInfoDialog(
                        release = release,
                        currentVersion = "2.0.8",
                        downloadState = ApkDownloadState.Idle,
                        onDismiss = {},
                        onDownloadAndInstall = {},
                        onTriggerInstall = { _, _ -> },
                        currentVersionCodeOverride = 121
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("New Update").assertIsDisplayed()
        composeTestRule.onNodeWithText("Version 2.0.9").assertIsDisplayed()
        composeTestRule.onNodeWithText("Update Now").assertIsDisplayed()
        composeTestRule.onNodeWithText("Later").assertIsDisplayed()
    }
}
