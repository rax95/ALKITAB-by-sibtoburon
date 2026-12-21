package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.APK_BACKUP_ALLOWED_EMAIL
import com.example.data.ApkDriveBackupState
import com.example.data.DRIVE_FILE_SCOPE
import com.example.data.buildDriveBackupFileName
import com.example.data.formatApkByteSize
import com.example.data.hasRequiredDriveScope
import com.example.data.isApkBackupAuthorizedAccount
import com.example.data.isApkBackupAvailableForSession
import com.example.data.isTrustedGoogleDriveUploadUrl
import com.example.data.parseDriveHttpError
import com.example.ui.components.AdminApkDriveBackupCard
import com.example.ui.screens.ProfileAdminScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkDriveBackupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `isApkBackupAuthorizedAccount allows only designated email`() {
        assertTrue(isApkBackupAuthorizedAccount("other-uid", APK_BACKUP_ALLOWED_EMAIL))
        assertTrue(isApkBackupAuthorizedAccount(null, "  Raxx3004@GMAIL.com "))

        assertFalse(isApkBackupAuthorizedAccount("another-admin-uid", "admin@example.com"))
        assertFalse(isApkBackupAuthorizedAccount(null, null))
        assertFalse(isApkBackupAuthorizedAccount("", ""))
        assertFalse(isApkBackupAuthorizedAccount("VafbBwDBmNSOQfRZevYXDSY9p3j2", "other@gmail.com"))
    }

    @Test
    fun `isApkBackupAvailableForSession allows Guest Mode or designated account only`() {
        assertTrue(isApkBackupAvailableForSession(isGuest = true, uid = null, email = null))
        assertTrue(isApkBackupAvailableForSession(isGuest = false, uid = "any", email = APK_BACKUP_ALLOWED_EMAIL))
        assertFalse(isApkBackupAvailableForSession(isGuest = false, uid = "other_uid", email = "user@example.com"))
    }

    @Test
    fun `isTrustedGoogleDriveUploadUrl validates HTTPS googleapis host strictly`() {
        assertTrue(
            isTrustedGoogleDriveUploadUrl(
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&upload_id=abc123"
            )
        )
        assertFalse(
            isTrustedGoogleDriveUploadUrl(
                "http://www.googleapis.com/upload/drive/v3/files?uploadType=resumable"
            )
        )
        assertFalse(isTrustedGoogleDriveUploadUrl("https://evil.example.com/upload"))
        assertFalse(isTrustedGoogleDriveUploadUrl("https://www.googleapis.com.evil.com/upload"))
        assertFalse(isTrustedGoogleDriveUploadUrl("not a url"))
        assertFalse(isTrustedGoogleDriveUploadUrl(""))
    }

    @Test
    fun `buildDriveBackupFileName and formatApkByteSize produce clean readable values`() {
        val name = buildDriveBackupFileName(
            versionName = "1.4.2-beta",
            versionCode = 24,
            timestampMillis = 1_700_000_000_000L
        )
        assertTrue(name.startsWith("ALKITAB-by-raxx-v1.4.2-beta-b24-"))
        assertTrue(name.endsWith(".apk"))

        assertEquals("0 B", formatApkByteSize(0L))
        assertEquals("512 B", formatApkByteSize(512L))
        assertEquals("5 KB", formatApkByteSize(5L * 1024L))
        assertEquals("12.5 MB", formatApkByteSize((12.5 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun `parseDriveHttpError surfaces disabled Drive API instead of generic access denied`() {
        val body = """
            {
              "error": {
                "code": 403,
                "message": "Google Drive API has not been used in project 1088496038536 before or it is disabled.",
                "errors": [{"reason": "accessNotConfigured"}],
                "details": [{"reason": "SERVICE_DISABLED"}]
              }
            }
        """.trimIndent()
        val info = parseDriveHttpError(403, body)
        assertEquals(403, info.code)
        assertEquals("SERVICE_DISABLED", info.reason)
        assertFalse(info.shouldClearToken)
        assertTrue(info.userMessage.contains("gen-lang-client-0590271092"))
        assertTrue(info.userMessage.contains("Google Drive API"))
    }

    @Test
    fun `parseDriveHttpError flags token clear for insufficientPermissions and 401`() {
        val scopeBody = """
            {
              "error": {
                "code": 403,
                "message": "Request had insufficient authentication scopes.",
                "errors": [{"reason": "insufficientPermissions"}]
              }
            }
        """.trimIndent()
        val scopeInfo = parseDriveHttpError(403, scopeBody)
        assertTrue(scopeInfo.shouldClearToken)
        assertTrue(scopeInfo.userMessage.contains("insufficientPermissions"))

        val authInfo = parseDriveHttpError(401, """{"error":{"message":"Invalid Credentials","errors":[{"reason":"authError"}]}}""")
        assertTrue(authInfo.shouldClearToken)
        assertTrue(authInfo.userMessage.contains("401"))
    }

    @Test
    fun `parseDriveHttpError handles storageQuotaExceeded and generic 403`() {
        val quotaInfo = parseDriveHttpError(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""")
        assertFalse(quotaInfo.shouldClearToken)
        assertTrue(quotaInfo.userMessage.contains(APK_BACKUP_ALLOWED_EMAIL))

        val other403 = parseDriveHttpError(403, """{"error":{"message":"Custom policy block","errors":[{"reason":"domainPolicy"}]}}""")
        assertFalse(other403.shouldClearToken)
        assertTrue(other403.userMessage.contains("domainPolicy"))
        assertTrue(other403.userMessage.contains("Custom policy block"))
    }

    @Test
    fun `hasRequiredDriveScope verifies drive file scope when scopes are returned`() {
        assertTrue(hasRequiredDriveScope(emptyList()))
        assertTrue(hasRequiredDriveScope(listOf("openid", DRIVE_FILE_SCOPE)))
        assertFalse(hasRequiredDriveScope(listOf("openid", "email")))
    }

    @Test
    fun `Account tab hides APK Drive backup card for other signed-in users`() {
        renderSignedInAccountScreen(
            uid = "other_user_uid_123",
            email = "otheruser@sibtoburon.org"
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_apk_drive_backup_card").assertDoesNotExist()
        composeRule.onNodeWithTag("account_backup_apk_drive_button").assertDoesNotExist()
    }

    @Test
    fun `Account tab shows APK Drive backup card for raxx3004 email and triggers callback`() {
        var clicked = 0
        renderSignedInAccountScreen(
            uid = "different_device_uid",
            email = "raxx3004@gmail.com",
            onBackupApkToDrive = { clicked++ }
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_list")
            .performScrollToNode(hasTestTag("account_backup_apk_drive_button"))
        composeRule.onNodeWithTag("account_apk_drive_backup_card").assertIsDisplayed()
        composeRule.onNodeWithTag("account_backup_apk_drive_button").assertIsDisplayed().performClick()
        assertEquals(1, clicked)
    }

    @Test
    fun `AdminApkDriveBackupCard displays upload progress state`() {
        composeRule.setContent {
            MaterialTheme {
                AdminApkDriveBackupCard(
                    backupState = ApkDriveBackupState.Uploading(
                        fileName = "ALKITAB-by-raxx-v1.0-b1.apk",
                        bytesUploaded = 5_242_880L,
                        totalBytes = 10_485_760L
                    ),
                    onBackupClick = {},
                    onOpenDriveLink = {},
                    onCopyDriveLink = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_apk_drive_backup_progress").assertIsDisplayed()
    }

    @Test
    fun `AdminApkDriveBackupCard displays success banner and triggers link actions`() {
        var copiedUrl: String? = null
        var openedUrl: String? = null

        composeRule.setContent {
            MaterialTheme {
                AdminApkDriveBackupCard(
                    backupState = ApkDriveBackupState.Success(
                        fileId = "drive-file-1",
                        fileName = "ALKITAB-by-raxx-v1.0-b1.apk",
                        sizeBytes = 10_485_760L,
                        webViewLink = "https://drive.google.com/file/d/drive-file-1/view",
                        folderName = "ALKITAB by raxx APK Backups",
                        completedAtMillis = 1_700_000_000_000L
                    ),
                    onBackupClick = {},
                    onOpenDriveLink = { openedUrl = it },
                    onCopyDriveLink = { copiedUrl = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_apk_drive_backup_success").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_apk_drive_copy_link").performClick()
        composeRule.onNodeWithTag("admin_apk_drive_open_link").performClick()
        assertEquals("https://drive.google.com/file/d/drive-file-1/view", copiedUrl)
        assertEquals("https://drive.google.com/file/d/drive-file-1/view", openedUrl)
    }

    @Test
    fun `AdminApkDriveBackupCard displays error banner`() {
        composeRule.setContent {
            MaterialTheme {
                AdminApkDriveBackupCard(
                    backupState = ApkDriveBackupState.Error("Drive upload failed"),
                    onBackupClick = {},
                    onOpenDriveLink = {},
                    onCopyDriveLink = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_apk_drive_backup_error").assertIsDisplayed()
    }

    @Test
    fun `Guest Mode shows APK Drive backup button and triggers callback without sign-in`() {
        var clicked = 0
        composeRule.setContent {
            MaterialTheme {
                ProfileAdminScreen(
                    isGuest = true,
                    uid = null,
                    email = null,
                    googleDisplayName = null,
                    userProfile = null,
                    bookmarks = emptyList(),
                    appVersionConfig = null,
                    isBusy = false,
                    onSaveProfile = { _, _, _ -> },
                    onUpdateProfilePhoto = { _, _ -> },
                    onProfilePhotoError = {},
                    onOpenBookmark = {},
                    onRemoveBookmark = { _, _ -> },
                    onOpenUpdateNotice = {},
                    onUidCopied = {},
                    onGoogleSignInSuccess = {},
                    onSignOutClick = {},
                    apkBackupState = ApkDriveBackupState.Idle,
                    onBackupApkToDrive = { clicked++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guest_account_list")
            .performScrollToNode(hasTestTag("guest_backup_apk_drive_button"))
        composeRule.onNodeWithTag("guest_apk_drive_backup_card").assertIsDisplayed()
        composeRule.onNodeWithTag("guest_backup_apk_drive_button").assertIsDisplayed().performClick()
        assertEquals(1, clicked)
    }

    private fun renderSignedInAccountScreen(
        uid: String,
        email: String,
        onBackupApkToDrive: () -> Unit = {}
    ) {
        composeRule.setContent {
            MaterialTheme {
                ProfileAdminScreen(
                    isGuest = false,
                    uid = uid,
                    email = email,
                    googleDisplayName = "Test User",
                    userProfile = null,
                    bookmarks = emptyList(),
                    appVersionConfig = null,
                    isBusy = false,
                    onSaveProfile = { _, _, _ -> },
                    onUpdateProfilePhoto = { _, _ -> },
                    onProfilePhotoError = {},
                    onOpenBookmark = {},
                    onRemoveBookmark = { _, _ -> },
                    onOpenUpdateNotice = {},
                    onUidCopied = {},
                    onGoogleSignInSuccess = {},
                    onSignOutClick = {},
                    apkBackupState = ApkDriveBackupState.Idle,
                    onBackupApkToDrive = onBackupApkToDrive
                )
            }
        }
    }
}
