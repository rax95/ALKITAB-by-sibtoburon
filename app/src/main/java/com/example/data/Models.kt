package com.example.data

import androidx.annotation.Keep
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FellowshipGroup(val code: String, val label: String, val labelEn: String) {
    UMUM("UMUM", "Jemaat Umum", "General Congregation"),
    PEMUDA("PEMUDA", "Belia & Remaja (PMM)", "Youth & Teens"),
    KAUM_IBU("KAUM_IBU", "Persekutuan Wanita (PW)", "Women's Fellowship"),
    KAUM_BAPAK("KAUM_BAPAK", "Persekutuan Kaum Bapa (PKB)", "Men's Fellowship"),
    SEKOLAH_MINGGU("SEKOLAH_MINGGU", "Sekolah Minggu", "Sunday School"),
    PELAYAN("PELAYAN", "Pelayan & Majlis", "Ministers & Elders");

    fun localizedLabel(lang: AppLanguage = AppLanguageManager.current()): String =
        if (lang == AppLanguage.EN) labelEn else label

    companion object {
        fun fromCode(raw: String?): FellowshipGroup =
            entries.firstOrNull { it.code == raw } ?: UMUM
    }
}

@Keep
@IgnoreExtraProperties
data class AdminMember(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val roleTitle: String = "",
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val email: String = "",
    val fellowshipGroup: String = FellowshipGroup.UMUM.code,
    val photoBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastLoginAt: Timestamp? = null
) {
    fun resolvedGroup(): FellowshipGroup = FellowshipGroup.fromCode(fellowshipGroup)
}

@Keep
@IgnoreExtraProperties
data class UserBookmark(
    @DocumentId val id: String = "",
    val itemId: String = "",
    val itemType: String = "DISCUSSION",
    val title: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppVersionConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val releaseNotes: String = "",
    val updateUrl: String = "",
    val forceUpdate: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isUpdateAvailable(currentVersionCode: Int): Boolean =
        latestVersionCode > currentVersionCode
}

@Keep
@IgnoreExtraProperties
data class WebAppConfig(
    @DocumentId val id: String = "",
    val webAppUrl: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isConfiguredLive: Boolean
        get() = webAppUrl.trim().startsWith("https://", ignoreCase = true)

    fun effectiveUrl(): String =
        webAppUrl.trim().takeIf { isConfiguredLive } ?: DEFAULT_WEB_APP_URL

    companion object {
        const val DEFAULT_WEB_APP_URL = "https://gen-lang-client-0590271092.web.app"
    }
}

@Keep
@IgnoreExtraProperties
data class DiscussionPost(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val imageBase64: String? = null,
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long? = null,
    val fileBase64: String? = null,
    val fileChunkCount: Int = 0,
    val likesCount: Long = 0L,
    val edited: Boolean = false,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DiscussionReply(
    @DocumentId val id: String = "",
    val discussionId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val text: String = "",
    val imageBase64: String? = null,
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long? = null,
    val fileBase64: String? = null,
    val fileChunkCount: Int = 0,
    val parentReplyId: String? = null,
    val replyToAuthorName: String? = null,
    val likesCount: Long = 0L,
    val edited: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
