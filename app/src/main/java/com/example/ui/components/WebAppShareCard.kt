package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.WebAppConfig
import com.example.ui.i18n.AppLanguageManager
import com.example.ui.i18n.tr

private const val BUNDLED_WEB_APP_ASSET_URL = "file:///android_asset/web/index.html"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebAppShareCard(
    webAppConfig: WebAppConfig?,
    isAdmin: Boolean,
    onCopySuccess: (String) -> Unit,
    onSaveWebAppUrl: (String, (Result<Unit>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Unavailable")))
    },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val effectiveUrl = remember(webAppConfig) {
        webAppConfig?.effectiveUrl() ?: WebAppConfig.DEFAULT_WEB_APP_URL
    }
    val isLiveConfigured = webAppConfig?.isConfiguredLive == true

    var showInstallGuide by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var showEditUrlDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("web_app_share_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = tr("Versi Web", "Web version"),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("Versi Web (PWA)", "Web App (PWA)"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isLiveConfigured) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = if (isLiveConfigured) {
                                    tr("Aktif", "Live")
                                } else {
                                    tr("Sedia dihoskan", "Ready to host")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isLiveConfigured) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = tr(
                            "Boleh dibuka di iOS, Android & komputer serta dipasang ke skrin utama.",
                            "Open on iOS, Android & desktop browsers and install to your Home Screen."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isAdmin) {
                    IconButton(
                        onClick = { showEditUrlDialog = true },
                        modifier = Modifier.testTag("edit_web_app_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = tr("Sunting pautan web", "Edit web app URL"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Copyable URL box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        Text(
                            text = effectiveUrl,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .testTag("web_app_url_text")
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(effectiveUrl))
                            onCopySuccess(
                                AppLanguageManager.tr(
                                    "Pautan versi web disalin ke papan klip.",
                                    "Web app link copied to clipboard."
                                )
                            )
                        },
                        modifier = Modifier.testTag("copy_web_app_link_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = tr("Salin pautan", "Copy link"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (!isLiveConfigured) {
                Text(
                    text = tr(
                        "Fail web sedia dihoskan di folder /docs/. Hoskan ke Firebase Hosting atau GitHub Pages, kemudian Admin boleh mengemas kini pautan langsung di sini.",
                        "Ready-to-host web files are in /docs/. Deploy to Firebase Hosting or GitHub Pages, then an Admin can save the live URL here."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action Buttons (all >= 48.dp touch target height)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(effectiveUrl))
                        onCopySuccess(
                            AppLanguageManager.tr(
                                "Pautan versi web disalin ke papan klip.",
                                "Web app link copied to clipboard."
                            )
                        )
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_web_app_link_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Salin Pautan", "Copy Link"), fontWeight = FontWeight.Bold)
                }

                FilledTonalButton(
                    onClick = { showPreviewDialog = true },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preview_web_app_button")
                ) {
                    Icon(Icons.Rounded.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Pratonton Web", "Preview Web"), fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "ALKITAB by raxx (Web)")
                            putExtra(
                                Intent.EXTRA_TEXT,
                                AppLanguageManager.tr(
                                    "Buka dan pasang ALKITAB by raxx versi web di iOS, Android atau komputer:\n$effectiveUrl",
                                    "Open and install ALKITAB by raxx on iOS, Android, or desktop:\n$effectiveUrl"
                                )
                            )
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    sendIntent,
                                    AppLanguageManager.tr("Kongsi pautan web", "Share web link")
                                )
                            )
                        }
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_web_app_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Kongsi", "Share"))
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUrl))
                            context.startActivity(openIntent)
                        }
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_web_app_browser_button")
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Pelayar", "Browser"))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Collapsible iOS / Browser Install Guide
            TextButton(
                onClick = { showInstallGuide = !showInstallGuide },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_ios_install_guide_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tr(
                        "Cara pasang di iPhone / iPad & pelayar",
                        "How to install on iPhone / iPad & browsers"
                    ),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (showInstallGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = showInstallGuide) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("iPhone / iPad (Safari):", "iPhone / iPad (Safari):"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = tr(
                                "1. Salin & buka pautan dalam Safari.\n2. Tekan ikon Kongsi (Share).\n3. Pilih \"Tambah ke Skrin Utama\" (Add to Home Screen).\n4. Tekan Tambah (Add).",
                                "1. Copy & open the link in Safari.\n2. Tap the Share icon.\n3. Choose \"Add to Home Screen\".\n4. Tap Add."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("Android / Desktop (Chrome, Edge):", "Android / Desktop (Chrome, Edge):"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = tr(
                                "Tekan butang \"Pasang Aplikasi\" di dalam halaman web atau menu pelayar → Install app.",
                                "Tap \"Install App\" inside the web page or open the browser menu → Install app."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showPreviewDialog) {
        WebAppPreviewDialog(
            urlToLoad = BUNDLED_WEB_APP_ASSET_URL,
            liveUrl = if (isLiveConfigured) effectiveUrl else null,
            onDismiss = { showPreviewDialog = false }
        )
    }

    if (showEditUrlDialog) {
        EditWebAppUrlDialog(
            initialUrl = webAppConfig?.webAppUrl.orEmpty(),
            onDismiss = { showEditUrlDialog = false },
            onSave = { newUrl, onDone ->
                onSaveWebAppUrl(newUrl) { result ->
                    result.onSuccess {
                        showEditUrlDialog = false
                        onCopySuccess(
                            AppLanguageManager.tr(
                                "Pautan langsung versi web berjaya disimpan.",
                                "Live web app URL saved."
                            )
                        )
                    }
                    onDone(result)
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebAppPreviewDialog(
    urlToLoad: String,
    liveUrl: String?,
    onDismiss: () -> Unit
) {
    var desktopMode by remember { mutableStateOf(false) }
    var useLiveUrl by remember { mutableStateOf(false) }
    val activeUrl = if (useLiveUrl && !liveUrl.isNullOrBlank()) liveUrl else urlToLoad

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Toolbar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_web_preview_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = tr("Tutup pratonton", "Close preview")
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Pratonton Versi Web", "Web App Preview"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (useLiveUrl && !liveUrl.isNullOrBlank()) {
                                    tr("Pautan langsung", "Live URL")
                                } else {
                                    tr("Salinan tempatan dalam aplikasi", "Bundled offline preview")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!liveUrl.isNullOrBlank()) {
                            TextButton(
                                onClick = { useLiveUrl = !useLiveUrl },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (useLiveUrl) tr("Tempatan", "Local") else tr("Langsung", "Live"))
                            }
                        }
                        IconButton(
                            onClick = { desktopMode = !desktopMode },
                            modifier = Modifier.testTag("toggle_preview_viewport_button")
                        ) {
                            Icon(
                                imageVector = if (desktopMode) Icons.Rounded.PhoneIphone else Icons.Rounded.DesktopWindows,
                                contentDescription = tr("Tukar saiz paparan", "Toggle viewport size"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    val webModifier = if (desktopMode) {
                        Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    } else {
                        Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxSize()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                    }

                    AndroidView(
                        modifier = webModifier,
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url ?: return false
                                        val scheme = target.scheme.orEmpty().lowercase()
                                        if (scheme == "file" || target.toString().startsWith(liveUrl ?: "___")) {
                                            return false
                                        }
                                        if (scheme == "http" || scheme == "https") {
                                            runCatching {
                                                ctx.startActivity(Intent(Intent.ACTION_VIEW, target))
                                            }
                                            return true
                                        }
                                        return false
                                    }
                                }
                                loadUrl(activeUrl)
                            }
                        },
                        update = { view ->
                            if (view.url != activeUrl) {
                                view.loadUrl(activeUrl)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditWebAppUrlDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onSave: (String, (Result<Unit>) -> Unit) -> Unit
) {
    var inputUrl by remember { mutableStateOf(initialUrl) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = tr("Sunting Pautan Versi Web", "Edit Web App URL"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr(
                        "Masukkan pautan HTTPS tempat folder /docs/ telah dihoskan (contoh: Firebase Hosting atau GitHub Pages).",
                        "Enter the HTTPS URL where /docs/ is hosted (e.g., Firebase Hosting or GitHub Pages)."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = {
                        inputUrl = it
                        errorMessage = null
                    },
                    label = { Text(tr("URL HTTPS Langsung", "Live HTTPS URL")) },
                    placeholder = { Text("https://gen-lang-client-0590271092.web.app") },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_web_app_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val trimmed = inputUrl.trim()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true)) {
                        errorMessage = AppLanguageManager.tr(
                            "Pautan mesti bermula dengan https://",
                            "URL must start with https://"
                        )
                        return@Button
                    }
                    isSaving = true
                    onSave(trimmed) { result ->
                        isSaving = false
                        result.onFailure { err ->
                            errorMessage = err.localizedMessage ?: AppLanguageManager.tr(
                                "Gagal menyimpan pautan.",
                                "Failed to save URL."
                            )
                        }
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_web_app_url_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(tr("Simpan", "Save"))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(tr("Batal", "Cancel"))
            }
        }
    )
}
