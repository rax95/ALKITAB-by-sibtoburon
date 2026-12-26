package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.BibleVerseRepository
import com.example.data.DiscussionDocumentType
import com.example.data.DiscussionPost
import com.example.data.DiscussionReply
import com.example.data.ParsedDiscussionDocument
import com.example.data.PedomanDevotional
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiAssistantVM"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class DiscussionAiUiState(
    val discussionId: String? = null,
    val isLoading: Boolean = false,
    val text: String = "",
    val replyCountSnapshot: Int = 0,
    val errorMessage: String? = null
)

data class PedomanAiUiState(
    val dateKey: String? = null,
    val isLoading: Boolean = false,
    val text: String = "",
    val errorMessage: String? = null
)

data class DocumentAiUiState(
    val documentKey: String? = null,
    val isLoading: Boolean = false,
    val text: String = "",
    val errorMessage: String? = null
)

data class BibleVerseAiUiState(
    val verseId: String? = null,
    val referenceLabel: String = "",
    val isLoading: Boolean = false,
    val text: String = "",
    val errorMessage: String? = null
)

class GeminiAssistantViewModel : ViewModel() {

    private val discussionSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are an assistant for the ALKITAB by raxx community app.
                Summarize community discussion threads clearly, neutrally, and concisely without inventing facts or opinions.
                Capture the main question or topic, key points or perspectives shared in replies, and any conclusions or action items.
                Use clean, readable bullet formatting.
                """.trimIndent()
            )
        }
    }

    private val pedomanSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are a warm, respectful devotional summary assistant for the ALKITAB by raxx app.
                Summarize Christian daily devotionals accurately and concisely without inventing Bible verses, facts, or doctrine not present in the provided text.
                Use clean, plain readable formatting with clear headings and concise bullet points.
                """.trimIndent()
            )
        }
    }

    private val documentSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are a helpful document and presentation summary assistant for the ALKITAB by raxx app.
                Summarize uploaded community documents (PDF, DOCX, PPTX slides, TXT) clearly, accurately, and concisely without inventing facts, dates, or Bible verses not present in the source.
                Use clean, plain readable formatting with short section headers and concise bullet points.
                """.trimIndent()
            )
        }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private val primaryDiscussionModel by lazy {
        createModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemInstruction = discussionSystemInstruction
        )
    }

    private val fallbackDiscussionModel by lazy {
        createModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemInstruction = discussionSystemInstruction
        )
    }

    private val primaryPedomanModel by lazy {
        createModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemInstruction = pedomanSystemInstruction
        )
    }

    private val fallbackPedomanModel by lazy {
        createModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemInstruction = pedomanSystemInstruction
        )
    }

    private val bibleStudySystemInstruction: Content by lazy {
        content {
            text(
                """
                You are a faithful, thoughtful Bible study companion.
                When given a Bible verse, provide concise, clear, spiritually grounded insights suitable for personal study and small groups.
                Reply strictly in the language requested by the user (Bahasa Melayu or English).
                Keep responses structured, respectful, and easy to read on a mobile screen.
                """.trimIndent()
            )
        }
    }

    private val primaryBibleStudyModel by lazy {
        createModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemInstruction = bibleStudySystemInstruction
        )
    }

    private val fallbackBibleStudyModel by lazy {
        createModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemInstruction = bibleStudySystemInstruction
        )
    }

    private val primaryDocumentModel by lazy {
        createModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            systemInstruction = documentSystemInstruction
        )
    }

    private val fallbackDocumentModel by lazy {
        createModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            systemInstruction = documentSystemInstruction
        )
    }

    private val _discussionAiState = MutableStateFlow(DiscussionAiUiState())
    val discussionAiState: StateFlow<DiscussionAiUiState> = _discussionAiState.asStateFlow()

    private val _pedomanAiState = MutableStateFlow(PedomanAiUiState())
    val pedomanAiState: StateFlow<PedomanAiUiState> = _pedomanAiState.asStateFlow()

    private val _documentAiState = MutableStateFlow(DocumentAiUiState())
    val documentAiState: StateFlow<DocumentAiUiState> = _documentAiState.asStateFlow()

    private val _bibleVerseAiState = MutableStateFlow(BibleVerseAiUiState())
    val bibleVerseAiState: StateFlow<BibleVerseAiUiState> = _bibleVerseAiState.asStateFlow()

    private var documentAiJob: Job? = null
    private var bibleVerseAiJob: Job? = null

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun formatGeminiErrorMessage(e: Exception, fallbackBm: String, fallbackEn: String): String {
        val raw = e.localizedMessage?.trim().orEmpty()
        val lower = raw.lowercase()
        val isAppCheckError = "app check" in lower || "appcheck" in lower || "attestation" in lower
        if (isAppCheckError) {
            val detail = if (BuildConfig.DEBUG) {
                AppLanguageManager.tr(
                    "Sila muat semula atau buka semula pratonton aplikasi supaya token debug App Check dimasukkan. Jika dijalankan pada peranti di luar AI Studio, daftarkan Debug Secret dari Logcat dalam Firebase Console > App Check.",
                    "Please reload or relaunch the app preview so the App Check debug token is injected. If running on a device outside AI Studio, register the DebugAppCheckProvider secret from Logcat in Firebase Console > App Check."
                )
            } else {
                AppLanguageManager.tr(
                    "Pengesahan Firebase App Check gagal. Sila pastikan reCAPTCHA Enterprise dan Perkhidmatan Google Play dikemas kini.",
                    "Firebase App Check attestation failed. Please ensure reCAPTCHA Enterprise is configured and Google Play services are up to date."
                )
            }
            return if (raw.isNotEmpty()) "$raw\n\n$detail" else detail
        }
        return raw.ifEmpty { AppLanguageManager.tr(fallbackBm, fallbackEn) }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun summarizeDiscussion(
        post: DiscussionPost,
        replies: List<DiscussionReply>
    ) {
        val currentState = _discussionAiState.value
        if (currentState.discussionId == post.id && currentState.isLoading) {
            return
        }

        val appLang = AppLanguageManager.current()
        val targetLanguageLabel = if (appLang == AppLanguage.EN) "English" else "Bahasa Melayu"
        val transcript = buildDiscussionTranscript(post, replies)
        val replyCount = replies.size
        val prompt = if (replies.isEmpty()) {
            """
            Summarize the following Bible study and community discussion post in $targetLanguageLabel.
            Provide:
            - A brief 1-2 sentence overview of the topic.
            - 2-3 key points, questions, or details mentioned (note that there are no replies yet).

            $transcript
            """.trimIndent()
        } else {
            """
            Summarize the following Bible study and community discussion thread (original post plus $replyCount replies) in $targetLanguageLabel.
            Provide:
            1. Topic overview (1-2 sentences)
            2. Key points & perspectives from the replies (concise bullet points, attributing participants where helpful)
            3. Conclusion, consensus, or next steps (if mentioned)

            $transcript
            """.trimIndent()
        }

        viewModelScope.launch {
            _discussionAiState.value = DiscussionAiUiState(
                discussionId = post.id,
                isLoading = true,
                text = "",
                replyCountSnapshot = replyCount,
                errorMessage = null
            )
            try {
                val resultText = runWithFallback(
                    primary = primaryDiscussionModel,
                    fallback = fallbackDiscussionModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _discussionAiState.value = DiscussionAiUiState(
                                discussionId = post.id,
                                isLoading = true,
                                text = buffer.toString(),
                                replyCountSnapshot = replyCount,
                                errorMessage = null
                            )
                        }
                    }
                    buffer.toString()
                }

                if (resultText.isNotBlank()) {
                    _discussionAiState.value = DiscussionAiUiState(
                        discussionId = post.id,
                        isLoading = false,
                        text = resultText,
                        replyCountSnapshot = replyCount,
                        errorMessage = null
                    )
                } else {
                    _discussionAiState.value = DiscussionAiUiState(
                        discussionId = post.id,
                        isLoading = false,
                        text = "",
                        replyCountSnapshot = replyCount,
                        errorMessage = AppLanguageManager.tr(
                            "Gemini mengembalikan jawapan kosong.",
                            "Gemini returned an empty response."
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Discussion AI summary timed out after fallback attempt", e)
                _discussionAiState.value = DiscussionAiUiState(
                    discussionId = post.id,
                    isLoading = false,
                    text = "",
                    replyCountSnapshot = replyCount,
                    errorMessage = AppLanguageManager.tr(
                        "Permintaan AI tamat masa. Sila cuba lagi.",
                        "AI request timed out. Please try again."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Discussion AI summary failed", e)
                _discussionAiState.value = DiscussionAiUiState(
                    discussionId = post.id,
                    isLoading = false,
                    text = "",
                    replyCountSnapshot = replyCount,
                    errorMessage = formatGeminiErrorMessage(
                        e = e,
                        fallbackBm = "Gagal meringkaskan perbincangan dengan Gemini AI.",
                        fallbackEn = "Failed to summarize discussion with Gemini AI."
                    )
                )
            }
        }
    }

    fun clearDiscussionAiState() {
        _discussionAiState.value = DiscussionAiUiState()
    }

    fun summarizePedoman(devotional: PedomanDevotional) {
        val currentState = _pedomanAiState.value
        if (currentState.dateKey == devotional.dateKey && currentState.isLoading) {
            return
        }

        val appLang = AppLanguageManager.current()
        val devotionalText = buildString {
            appendLine("Title: ${devotional.title}")
            appendLine("Date: ${devotional.displayDate}")
            if (devotional.bibleReading.isNotBlank()) {
                appendLine("Bible Reading: ${devotional.bibleReading}")
            }
            if (devotional.bibleVerseQuote.isNotBlank()) {
                appendLine("Key Verse: ${devotional.bibleVerseQuote}")
            }
            if (devotional.bodyParagraphs.isNotEmpty()) {
                appendLine("\n[Main Devotional]")
                devotional.bodyParagraphs.forEach { appendLine(it) }
            }
            if (devotional.prayerOrInsight.isNotBlank()) {
                appendLine("\n[Closing Prayer]")
                appendLine(devotional.prayerOrInsight)
            }
            if (devotional.ilhamParagraphs.isNotEmpty()) {
                appendLine("\n[${devotional.ilhamHeading.ifBlank { "ILHAM" }}]")
                devotional.ilhamParagraphs.forEach { appendLine(it) }
            }
            if (devotional.author.isNotBlank()) {
                appendLine("Author: ${devotional.author}")
            }
        }.trim()

        val prompt = if (appLang == AppLanguage.EN) {
            """
            Summarize the following Pedoman Harian daily devotional clearly and concisely in English:
            1. Core Theme (1-2 sentences capturing the main message)
            2. Key Takeaways (3 concise bullet points including insight from ILHAM if present)
            3. Daily Reflection / Application (1 brief practical takeaway aligned with the closing prayer)

            $devotionalText
            """.trimIndent()
        } else {
            """
            Ringkaskan renungan Pedoman Harian berikut secara jelas, padat dan mudah difahami dalam Bahasa Melayu:
            1. Inti Renungan (1-2 ayat tentang mesej utama)
            2. Poin Utama (3 poin ringkas termasuk pengajaran daripada bahagian ILHAM jika ada)
            3. Aplikasi Harian (1 langkah atau renungan praktikal selaras dengan doa penutup)

            $devotionalText
            """.trimIndent()
        }

        viewModelScope.launch {
            _pedomanAiState.value = PedomanAiUiState(
                dateKey = devotional.dateKey,
                isLoading = true,
                text = "",
                errorMessage = null
            )
            try {
                val resultText = runWithFallback(
                    primary = primaryPedomanModel,
                    fallback = fallbackPedomanModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _pedomanAiState.value = PedomanAiUiState(
                                dateKey = devotional.dateKey,
                                isLoading = true,
                                text = buffer.toString(),
                                errorMessage = null
                            )
                        }
                    }
                    buffer.toString()
                }

                if (resultText.isNotBlank()) {
                    _pedomanAiState.value = PedomanAiUiState(
                        dateKey = devotional.dateKey,
                        isLoading = false,
                        text = resultText,
                        errorMessage = null
                    )
                } else {
                    _pedomanAiState.value = PedomanAiUiState(
                        dateKey = devotional.dateKey,
                        isLoading = false,
                        text = "",
                        errorMessage = AppLanguageManager.tr(
                            "Gemini mengembalikan jawapan kosong.",
                            "Gemini returned an empty response."
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Pedoman AI summary timed out after fallback attempt", e)
                _pedomanAiState.value = PedomanAiUiState(
                    dateKey = devotional.dateKey,
                    isLoading = false,
                    text = "",
                    errorMessage = AppLanguageManager.tr(
                        "Permintaan AI tamat masa. Sila cuba lagi.",
                        "AI request timed out. Please try again."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pedoman AI summary failed", e)
                _pedomanAiState.value = PedomanAiUiState(
                    dateKey = devotional.dateKey,
                    isLoading = false,
                    text = "",
                    errorMessage = formatGeminiErrorMessage(
                        e = e,
                        fallbackBm = "Gagal meringkaskan renungan dengan Gemini AI.",
                        fallbackEn = "Failed to summarize devotional with Gemini AI."
                    )
                )
            }
        }
    }

    fun clearPedomanAiState() {
        _pedomanAiState.value = PedomanAiUiState()
    }

    fun explainBibleVerse(
        verseId: String,
        referenceLabel: String,
        verseText: String,
        translationCode: String
    ) {
        val currentState = _bibleVerseAiState.value
        if (currentState.verseId == verseId && currentState.isLoading) {
            return
        }
        bibleVerseAiJob?.cancel()

        val appLang = AppLanguageManager.current()
        val prompt = if (appLang == AppLanguage.EN) {
            """
            Explain the following Bible verse clearly and concisely in English:
            Reference: $referenceLabel ($translationCode)
            Verse: "$verseText"

            Please structure your response into 4 short sections:
            1. Context & Meaning (2-3 sentences on what this verse means in its chapter)
            2. Key Insight (1-2 practical takeaways)
            3. Cross-References (2-3 closely related Bible verses with brief notes)
            4. Short Prayer (1-2 sentences)
            """.trimIndent()
        } else {
            """
            Terangkan ayat Alkitab berikut dengan jelas, padat dan mudah difahami dalam Bahasa Melayu:
            Rujukan: $referenceLabel ($translationCode)
            Ayat: "$verseText"

            Sila susun jawapan dalam 4 bahagian ringkas:
            1. Konteks & Maksud (2-3 ayat tentang maksud ayat ini dalam fasalnya)
            2. Pengajaran Utama (1-2 poin praktikal)
            3. Rujukan Silang (2-3 ayat Alkitab berkaitan dengan nota ringkas)
            4. Doa Ringkas (1-2 ayat)
            """.trimIndent()
        }

        bibleVerseAiJob = viewModelScope.launch {
            _bibleVerseAiState.value = BibleVerseAiUiState(
                verseId = verseId,
                referenceLabel = referenceLabel,
                isLoading = true,
                text = "",
                errorMessage = null
            )
            try {
                val resultText = runWithFallback(
                    primary = primaryBibleStudyModel,
                    fallback = fallbackBibleStudyModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _bibleVerseAiState.value = BibleVerseAiUiState(
                                verseId = verseId,
                                referenceLabel = referenceLabel,
                                isLoading = true,
                                text = buffer.toString(),
                                errorMessage = null
                            )
                        }
                    }
                    buffer.toString()
                }

                if (resultText.isNotBlank()) {
                    _bibleVerseAiState.value = BibleVerseAiUiState(
                        verseId = verseId,
                        referenceLabel = referenceLabel,
                        isLoading = false,
                        text = resultText,
                        errorMessage = null
                    )
                } else {
                    _bibleVerseAiState.value = BibleVerseAiUiState(
                        verseId = verseId,
                        referenceLabel = referenceLabel,
                        isLoading = false,
                        text = "",
                        errorMessage = AppLanguageManager.tr(
                            "Gemini mengembalikan jawapan kosong.",
                            "Gemini returned an empty response."
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Bible verse AI explanation timed out after fallback attempt", e)
                _bibleVerseAiState.value = BibleVerseAiUiState(
                    verseId = verseId,
                    referenceLabel = referenceLabel,
                    isLoading = false,
                    text = "",
                    errorMessage = AppLanguageManager.tr(
                        "Permintaan AI tamat masa. Sila cuba lagi.",
                        "AI request timed out. Please try again."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Bible verse AI explanation failed", e)
                _bibleVerseAiState.value = BibleVerseAiUiState(
                    verseId = verseId,
                    referenceLabel = referenceLabel,
                    isLoading = false,
                    text = "",
                    errorMessage = formatGeminiErrorMessage(
                        e = e,
                        fallbackBm = "Gagal mendapatkan penjelasan ayat daripada Gemini AI.",
                        fallbackEn = "Failed to generate verse insight with Gemini AI."
                    )
                )
            }
        }
    }

    fun clearBibleVerseAiState() {
        bibleVerseAiJob?.cancel()
        bibleVerseAiJob = null
        _bibleVerseAiState.value = BibleVerseAiUiState()
    }

    fun summarizeDocument(
        documentKey: String,
        doc: ParsedDiscussionDocument,
        sampledPageBitmaps: List<Bitmap> = emptyList()
    ) {
        val currentState = _documentAiState.value
        if (currentState.documentKey == documentKey && currentState.isLoading) {
            return
        }

        val appLang = AppLanguageManager.current()
        val contextText = buildBalancedDocumentContextText(doc)
        if (contextText.isBlank() && sampledPageBitmaps.isEmpty()) {
            documentAiJob?.cancel()
            _documentAiState.value = DocumentAiUiState(
                documentKey = documentKey,
                isLoading = false,
                text = "",
                errorMessage = AppLanguageManager.tr(
                    "Dokumen ini tidak mempunyai teks atau halaman visual yang dapat diringkaskan.",
                    "This document has no readable text or visual pages to summarize."
                )
            )
            return
        }

        val activeTranslation = BibleVerseRepository.selectedTranslation.value
        val detectedRefs = doc.verseLocations
            .map { it.match.referenceForTranslation(activeTranslation) }
            .distinct()
            .take(20)
        val prompt = buildDocumentSummaryPrompt(
            fileName = doc.fileName,
            docType = doc.type,
            pageCount = doc.pageCount,
            contextText = contextText,
            detectedVerseRefs = detectedRefs,
            hasSampledImages = sampledPageBitmaps.isNotEmpty(),
            appLang = appLang
        )

        documentAiJob?.cancel()
        documentAiJob = viewModelScope.launch {
            _documentAiState.value = DocumentAiUiState(
                documentKey = documentKey,
                isLoading = true,
                text = "",
                errorMessage = null
            )
            try {
                val resultText = runWithFallback(
                    primary = primaryDocumentModel,
                    fallback = fallbackDocumentModel
                ) { model ->
                    val buffer = StringBuilder()
                    val stream = if (sampledPageBitmaps.isNotEmpty()) {
                        val multimodalInput = content("user") {
                            sampledPageBitmaps.forEach { bitmap -> image(bitmap) }
                            text(prompt)
                        }
                        model.generateContentStream(multimodalInput)
                    } else {
                        model.generateContentStream(prompt)
                    }
                    stream.collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _documentAiState.value = DocumentAiUiState(
                                documentKey = documentKey,
                                isLoading = true,
                                text = buffer.toString(),
                                errorMessage = null
                            )
                        }
                    }
                    buffer.toString()
                }

                if (resultText.isNotBlank()) {
                    _documentAiState.value = DocumentAiUiState(
                        documentKey = documentKey,
                        isLoading = false,
                        text = resultText,
                        errorMessage = null
                    )
                } else {
                    _documentAiState.value = DocumentAiUiState(
                        documentKey = documentKey,
                        isLoading = false,
                        text = "",
                        errorMessage = AppLanguageManager.tr(
                            "Gemini mengembalikan jawapan kosong.",
                            "Gemini returned an empty response."
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document AI summary timed out after fallback attempt", e)
                _documentAiState.value = DocumentAiUiState(
                    documentKey = documentKey,
                    isLoading = false,
                    text = "",
                    errorMessage = AppLanguageManager.tr(
                        "Permintaan AI tamat masa. Sila cuba lagi.",
                        "AI request timed out. Please try again."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document AI summary failed", e)
                _documentAiState.value = DocumentAiUiState(
                    documentKey = documentKey,
                    isLoading = false,
                    text = "",
                    errorMessage = formatGeminiErrorMessage(
                        e = e,
                        fallbackBm = "Gagal meringkaskan dokumen dengan Gemini AI.",
                        fallbackEn = "Failed to summarize document with Gemini AI."
                    )
                )
            }
        }
    }

    fun clearDocumentAiState() {
        documentAiJob?.cancel()
        documentAiJob = null
        _documentAiState.value = DocumentAiUiState()
    }

    private fun buildDiscussionTranscript(
        post: DiscussionPost,
        replies: List<DiscussionReply>
    ): String {
        val sb = StringBuilder()
        val postAuthor = post.authorName.trim().ifBlank { "ALKITAB by raxx User" }
        sb.appendLine("[Discussion Topic]")
        sb.appendLine("Title: ${post.title.trim()}")
        sb.appendLine("Author: $postAuthor")
        if (post.content.isNotBlank()) {
            sb.appendLine("Content: ${post.content.trim().take(3500)}")
        }
        if (!post.imageBase64.isNullOrBlank()) {
            sb.appendLine("Attachment: [Image attached]")
        }
        if (!post.fileName.isNullOrBlank()) {
            sb.appendLine("Attachment: [Document: ${post.fileName}]")
        }

        if (replies.isNotEmpty()) {
            sb.appendLine("\n[Replies (${replies.size})]")
            val repliesById = replies.associateBy { it.id }
            val childrenByParent = linkedMapOf<String, MutableList<DiscussionReply>>()
            replies.forEach { reply ->
                val parentId = reply.parentReplyId?.takeIf { it.isNotBlank() && it in repliesById } ?: ""
                childrenByParent.getOrPut(parentId) { mutableListOf() }.add(reply)
            }

            val maxTranscriptChars = 18_000
            var truncated = false
            fun appendBranch(parentId: String, depth: Int) {
                if (truncated) return
                val children = childrenByParent[parentId].orEmpty()
                for (reply in children) {
                    if (sb.length >= maxTranscriptChars) {
                        truncated = true
                        return
                    }
                    val indent = "  ".repeat(depth.coerceAtMost(4))
                    val author = reply.authorName.trim().ifBlank { "Pengguna" }
                    val replyTarget = reply.replyToAuthorName?.trim()?.takeIf { it.isNotBlank() }
                        ?.let { " -> @$it" } ?: ""
                    val body = buildString {
                        if (reply.text.isNotBlank()) append(reply.text.trim().take(1200))
                        if (!reply.imageBase64.isNullOrBlank()) {
                            if (isNotEmpty()) append(" ")
                            append("[Image]")
                        }
                        if (!reply.fileName.isNullOrBlank()) {
                            if (isNotEmpty()) append(" ")
                            append("[File: ${reply.fileName}]")
                        }
                    }.ifBlank { "[Empty]" }
                    sb.appendLine("$indent- $author$replyTarget: $body")
                    appendBranch(reply.id, depth + 1)
                }
            }

            appendBranch(parentId = "", depth = 0)
            if (truncated) {
                sb.appendLine("... (additional replies omitted due to length)")
            }
        }

        return sb.toString().trim()
    }
}

internal const val MAX_DOCUMENT_AI_CONTEXT_CHARS = 24_000
internal const val MAX_DOCUMENT_AI_IMAGE_PAGES = 4

internal fun selectSampledPdfPageIndices(
    totalPages: Int,
    maxSamples: Int = MAX_DOCUMENT_AI_IMAGE_PAGES
): List<Int> {
    if (totalPages <= 0 || maxSamples <= 0) return emptyList()
    if (totalPages <= maxSamples) return (0 until totalPages).toList()
    if (maxSamples == 1) return listOf(0)

    val indices = LinkedHashSet<Int>()
    for (slot in 0 until maxSamples) {
        val ratio = slot.toDouble() / (maxSamples - 1).toDouble()
        val idx = (ratio * (totalPages - 1)).toInt().coerceIn(0, totalPages - 1)
        indices.add(idx)
    }
    return indices.toList().sorted()
}

internal fun buildBalancedDocumentContextText(
    doc: ParsedDiscussionDocument,
    maxChars: Int = MAX_DOCUMENT_AI_CONTEXT_CHARS
): String {
    val rawText = when (doc) {
        is ParsedDiscussionDocument.PdfDocument -> {
            doc.pages
                .filter { it.extractedText.isNotBlank() }
                .joinToString("\n\n") { page ->
                    if (doc.pageCount > 1) {
                        "[Page ${page.pageNumber}]\n${page.extractedText.trim()}"
                    } else {
                        page.extractedText.trim()
                    }
                }
        }
        is ParsedDiscussionDocument.TextDocument -> {
            val fromParagraphs = doc.paragraphs
                .filter { it.text.isNotBlank() }
                .joinToString("\n\n") { para ->
                    if (para.isPageDivider) "[${para.text.trim()}]" else para.text.trim()
                }
            fromParagraphs.ifBlank { doc.rawPlainText.trim() }
        }
    }.trim()

    if (rawText.isBlank()) return ""
    if (rawText.length <= maxChars || maxChars < 200) return rawText.take(maxChars)

    val markerMiddle = "\n\n[... bahagian tengah disampel / middle section sampled ...]\n\n"
    val markerEnd = "\n\n[... bahagian akhir / closing section ...]\n\n"
    val budget = (maxChars - markerMiddle.length - markerEnd.length).coerceAtLeast(300)
    val startChars = (budget * 45) / 100
    val midChars = (budget * 25) / 100
    val endChars = (budget - startChars - midChars).coerceAtLeast(0)

    val head = rawText.substring(0, startChars.coerceAtMost(rawText.length)).trimEnd()
    val midCenter = rawText.length / 2
    val midStart = (midCenter - midChars / 2).coerceIn(startChars, rawText.length)
    val midEnd = (midStart + midChars).coerceAtMost((rawText.length - endChars).coerceAtLeast(midStart))
    val mid = if (midEnd > midStart) rawText.substring(midStart, midEnd).trim() else ""
    val tailStart = (rawText.length - endChars).coerceAtLeast(midEnd)
    val tail = rawText.substring(tailStart).trimStart()

    return buildString {
        append(head)
        if (mid.isNotBlank()) {
            append(markerMiddle)
            append(mid)
        }
        if (tail.isNotBlank()) {
            append(markerEnd)
            append(tail)
        }
    }.trim()
}

internal fun buildDocumentSummaryPrompt(
    fileName: String,
    docType: DiscussionDocumentType,
    pageCount: Int,
    contextText: String,
    detectedVerseRefs: List<String>,
    hasSampledImages: Boolean,
    appLang: AppLanguage
): String {
    val formatLabel = docType.name
    val unitLabel = when {
        docType == DiscussionDocumentType.PPTX -> if (appLang == AppLanguage.EN) "slides" else "slaid"
        docType == DiscussionDocumentType.PDF || docType == DiscussionDocumentType.DOCX ->
            if (appLang == AppLanguage.EN) "pages" else "halaman"
        else -> ""
    }
    val metaLine = buildString {
        append("File: $fileName | Format: $formatLabel")
        if (pageCount > 0 && unitLabel.isNotBlank()) {
            append(" | Length: $pageCount $unitLabel")
        }
        if (detectedVerseRefs.isNotEmpty()) {
            append(" | Detected Bible References: ${detectedVerseRefs.joinToString(", ")}")
        }
    }

    return if (appLang == AppLanguage.EN) {
        buildString {
            appendLine("Summarize the following document clearly and concisely in English:")
            appendLine("1. Overview (2-3 sentences explaining the main purpose and topic)")
            appendLine(
                if (docType == DiscussionDocumentType.PPTX) {
                    "2. Key Slide Points (4-6 concise bullet points covering key themes across the presentation)"
                } else {
                    "2. Key Takeaways (4-6 concise bullet points highlighting the main points or sections)"
                }
            )
            appendLine("3. Scripture & Action Items (list relevant Bible references, dates, or action items if mentioned in the document; omit if none)")
            if (hasSampledImages) {
                appendLine("\nNote: This PDF appears to be scanned/image-based, so representative page images are attached. Summarize only what is clearly visible on those pages.")
            }
            appendLine("\n[Document Metadata]")
            appendLine(metaLine)
            if (contextText.isNotBlank()) {
                appendLine("\n[Document Content]")
                appendLine(contextText)
            }
        }.trim()
    } else {
        buildString {
            appendLine("Ringkaskan dokumen berikut secara jelas, padat dan mudah difahami dalam Bahasa Melayu:")
            appendLine("1. Gambaran Keseluruhan (2-3 ayat tentang tujuan dan topik utama dokumen)")
            appendLine(
                if (docType == DiscussionDocumentType.PPTX) {
                    "2. Poin Utama Slaid (4-6 poin ringkas yang merangkumi tema penting sepanjang pembentangan)"
                } else {
                    "2. Isi Penting (4-6 poin ringkas tentang bahagian atau mesej utama dokumen)"
                }
            )
            appendLine("3. Rujukan Alkitab & Tindakan (senaraikan ayat Alkitab, tarikh, atau langkah tindakan jika dinyatakan dalam dokumen; nyatakan jika tiada)")
            if (hasSampledImages) {
                appendLine("\nNota: PDF ini kelihatan seperti dokumen imbasan/imej, jadi beberapa halaman wakil dilampirkan. Ringkaskan hanya maklumat yang jelas kelihatan pada halaman tersebut.")
            }
            appendLine("\n[Maklumat Dokumen]")
            appendLine(metaLine)
            if (contextText.isNotBlank()) {
                appendLine("\n[Kandungan Dokumen]")
                appendLine(contextText)
            }
        }.trim()
    }
}
