package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.ACTIVE_USERS_DRIVE_FILE_NAME
import com.example.data.ACTIVE_USERS_DRIVE_FOLDER_NAME
import com.example.data.ActiveUsersCheckState
import com.example.data.ActiveUsersDriveSyncState
import com.example.data.ActiveUsersSummary
import com.example.data.UserProfile
import com.example.data.WINDOW_24H_MILLIS
import com.example.data.WINDOW_7D_MILLIS
import com.example.data.buildActiveUsersReportJson
import com.example.data.formatRelativeActiveTime
import com.example.data.summarizeActiveUsers
import com.example.ui.components.ActiveUsersCheckCard
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.screens.ProfileAdminScreen
import com.example.ui.theme.BuletinSibTheme
import com.google.firebase.Timestamp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ActiveUsersCheckTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `summarizeActiveUsers counts only Google accounts with email and buckets windows accurately`() {
        val now = 1_750_000_000_000L
        val profiles = listOf(
            UserProfile(
                id = "u1",
                displayName = "Alice",
                email = "alice@gmail.com",
                lastLoginAt = Timestamp(Date(now - 30L * 60_000L))
            ),
            UserProfile(
                id = "u2",
                displayName = "Bob",
                email = "bob@gmail.com",
                lastLoginAt = Timestamp(Date(now - 3L * WINDOW_24H_MILLIS))
            ),
            UserProfile(
                id = "u3",
                displayName = "Carol",
                email = "carol@gmail.com",
                lastLoginAt = Timestamp(Date(now - 20L * WINDOW_24H_MILLIS))
            ),
            UserProfile(
                id = "u4",
                displayName = "Dan",
                email = "dan@gmail.com",
                lastLoginAt = Timestamp(Date(now - 45L * WINDOW_24H_MILLIS))
            ),
            UserProfile(
                id = "guest_no_email",
                displayName = "Guest User",
                email = "   ",
                lastLoginAt = Timestamp(Date(now - 5L * 60_000L))
            )
        )

        val summary = summarizeActiveUsers(profiles, nowMillis = now)
        assertEquals(4, summary.totalUsers)
        assertEquals(1, summary.active24hCount)
        assertEquals(2, summary.active7dCount)
        assertEquals(3, summary.active30dCount)
        assertEquals("Alice", summary.users.first().displayName)
        assertEquals("Dan", summary.users.last().displayName)

        val json = JSONObject(buildActiveUsersReportJson(summary))
        assertTrue(json.getBoolean("googleSignedInOnly"))
        assertEquals(4, json.getInt("totalGoogleUsers"))
        assertEquals(1, json.getInt("active24hCount"))
        assertEquals(4, json.getJSONArray("users").length())

        val justNow = formatRelativeActiveTime(now - 30_000L, now)
        assertTrue(justNow == "Just now" || justNow == "Baru sahaja")
        val thirtyMin = formatRelativeActiveTime(now - 30L * 60_000L, now)
        assertTrue(thirtyMin == "30m ago" || thirtyMin == "30m lalu")
        val threeDays = formatRelativeActiveTime(now - 3L * WINDOW_24H_MILLIS, now)
        assertTrue(threeDays == "3d ago" || threeDays == "3h lalu")
        assertEquals(WINDOW_7D_MILLIS, 7L * WINDOW_24H_MILLIS)
    }

    @Test
    fun `Account tab shows ActiveUsersCheckCard for admin and hides Member ID card completely`() {
        var checkClicks = 0
        val summary = summarizeActiveUsers(
            listOf(
                UserProfile(
                    id = "admin1",
                    displayName = "Raxx",
                    email = "raxx3004@gmail.com",
                    lastLoginAt = Timestamp(Date())
                )
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalAppLanguage provides AppLanguage.EN) {
                BuletinSibTheme {
                    ProfileAdminScreen(
                        isGuest = false,
                        uid = "admin1",
                        email = "raxx3004@gmail.com",
                        googleDisplayName = "Raxx",
                        userProfile = null,
                        bookmarks = emptyList(),
                        appVersionConfig = null,
                        isBusy = false,
                        isAdmin = true,
                        onSaveProfile = { _, _, _ -> },
                        onUpdateProfilePhoto = { _, _ -> },
                        onProfilePhotoError = {},
                        onOpenBookmark = {},
                        onRemoveBookmark = { _, _ -> },
                        onOpenUpdateNotice = {},
                        onUidCopied = {},
                        onGoogleSignInSuccess = {},
                        onSignOutClick = {},
                        activeUsersCheckState = ActiveUsersCheckState.Success(summary),
                        onCheckActiveUsers = { checkClicks++ }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Admin • Google Account").assertIsDisplayed()
        composeRule.onNodeWithTag("account_member_id_card").assertDoesNotExist()
        composeRule.onNodeWithTag("account_list")
            .performScrollToNode(hasTestTag("active_users_check_button"))
        composeRule.onNodeWithTag("active_users_check_card").assertIsDisplayed()
        composeRule.onNodeWithTag("active_users_check_button").performClick()
        assertEquals(1, checkClicks)
    }

    @Test
    fun `Account tab hides ActiveUsersCheckCard for non-admin signed-in user`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppLanguage provides AppLanguage.EN) {
                BuletinSibTheme {
                    ProfileAdminScreen(
                        isGuest = false,
                        uid = "user1",
                        email = "user@gmail.com",
                        googleDisplayName = "User",
                        userProfile = null,
                        bookmarks = emptyList(),
                        appVersionConfig = null,
                        isBusy = false,
                        isAdmin = false,
                        onSaveProfile = { _, _, _ -> },
                        onUpdateProfilePhoto = { _, _ -> },
                        onProfilePhotoError = {},
                        onOpenBookmark = {},
                        onRemoveBookmark = { _, _ -> },
                        onOpenUpdateNotice = {},
                        onUidCopied = {},
                        onGoogleSignInSuccess = {},
                        onSignOutClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Google Account").assertIsDisplayed()
        composeRule.onNodeWithTag("account_member_id_card").assertDoesNotExist()
        composeRule.onNodeWithTag("active_users_check_card").assertDoesNotExist()
    }

    @Test
    fun `ActiveUsersCheckCard toggles user list and triggers Drive sync and link callbacks`() {
        var syncedSummary: ActiveUsersSummary? = null
        var copiedUrl: String? = null
        var openedUrl: String? = null
        val summary = summarizeActiveUsers(
            listOf(
                UserProfile(
                    id = "u1",
                    displayName = "Alice",
                    email = "alice@gmail.com",
                    lastLoginAt = Timestamp(Date())
                )
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalAppLanguage provides AppLanguage.EN) {
                BuletinSibTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        ActiveUsersCheckCard(
                            checkState = ActiveUsersCheckState.Success(summary),
                            driveSyncState = ActiveUsersDriveSyncState.Success(
                                fileId = "drive-123",
                                fileName = ACTIVE_USERS_DRIVE_FILE_NAME,
                                folderName = ACTIVE_USERS_DRIVE_FOLDER_NAME,
                                webViewLink = "https://drive.google.com/file/d/drive-123/view",
                                totalUsers = 1,
                                active24hCount = 1,
                                syncedAtMillis = System.currentTimeMillis()
                            ),
                            onCheckNow = {},
                            onSaveReportToDrive = { syncedSummary = it },
                            onOpenDriveLink = { openedUrl = it },
                            onCopyDriveLink = { copiedUrl = it }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("active_users_toggle_list_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("active_users_list").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("alice@gmail.com").assertIsDisplayed()

        composeRule.onNodeWithTag("active_users_drive_sync_button").performScrollTo().performClick()
        assertEquals(1, syncedSummary?.totalUsers)

        composeRule.onNodeWithTag("active_users_drive_copy_link").performScrollTo().performClick()
        composeRule.onNodeWithTag("active_users_drive_open_link").performScrollTo().performClick()
        assertEquals("https://drive.google.com/file/d/drive-123/view", copiedUrl)
        assertEquals("https://drive.google.com/file/d/drive-123/view", openedUrl)
    }
}
