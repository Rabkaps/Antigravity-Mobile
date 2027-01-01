package com.hambalapps.agymobile

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.service.quicksettings.TileService
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hambalapps.agymobile.data.engine.AgentForegroundService
import com.hambalapps.agymobile.data.engine.ArtemisAccessibilityService
import com.hambalapps.agymobile.data.engine.ArtemisQuickSettingsTileService
import com.hambalapps.agymobile.data.engine.OverlayControlBus
import com.hambalapps.agymobile.data.engine.OverlayThemeColors
import com.hambalapps.agymobile.ui.chat.ActiveSheet
import com.hambalapps.agymobile.ui.chat.ChatScreen
import com.hambalapps.agymobile.ui.chat.ChatViewModel
import com.hambalapps.agymobile.ui.chat.PendingAttachmentUi
import com.hambalapps.agymobile.ui.chat.PendingSharePayload
import com.hambalapps.agymobile.ui.theme.AgyExpressiveTheme
import com.hambalapps.agymobile.ui.theme.AppThemeMode
import com.hambalapps.agymobile.ui.theme.getLastKnownCoarseLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val pendingNotificationSessionId = mutableStateOf<String?>(null)
    private val pendingQuickAction = mutableStateOf<String?>(null)
    private val pendingShareIntent = mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingIntent(intent)
    }

    private fun captureIncomingIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(AgentForegroundService.EXTRA_SESSION_ID)?.let { sid ->
            pendingNotificationSessionId.value = sid
        }
        when (intent.action) {
            ACTION_LAUNCH_PHONE_CONTROL,
            ACTION_NEW_CHAT,
            ACTION_VOICE_PROMPT,
            ACTION_OPEN_TERMINAL,
            ACTION_OPEN_OVERLAY_CONTROLS,
            TileService.ACTION_QS_TILE_PREFERENCES -> {
                pendingQuickAction.value = intent.action
            }
            Intent.ACTION_SEND,
            Intent.ACTION_SEND_MULTIPLE -> {
                pendingShareIntent.value = Intent(intent)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureIncomingIntent(intent)

        setContent {
            val chatViewModel: ChatViewModel = viewModel()
            val state by chatViewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = AppThemeMode.fromKey(state.preferences?.themeMode)
            val coroutineScope = rememberCoroutineScope()
            var solarLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
            var askedLocationOnce by remember { mutableStateOf(false) }
            var solarEpochMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var pendingFolderCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }

            val imagePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetMultipleContents()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    coroutineScope.launch {
                        val items = buildAttachmentsFromUris(
                            uris = uris,
                            forceImage = true,
                            stagingRoot = File(chatViewModel.engineManager.homeDir, ".agy-attachments")
                        )
                        chatViewModel.addAttachments(items)
                    }
                }
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    coroutineScope.launch {
                        val items = buildAttachmentsFromUris(
                            uris = uris,
                            forceImage = false,
                            stagingRoot = File(chatViewModel.engineManager.homeDir, ".agy-attachments")
                        )
                        chatViewModel.addAttachments(items)
                    }
                }
            }

            val folderPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                val callback = pendingFolderCallback
                pendingFolderCallback = null
                if (uri != null && callback != null) {
                    val resolved = resolveTreeUriToPath(uri)
                    if (resolved != null) {
                        callback(resolved)
                    } else {
                        Toast.makeText(
                            this,
                            "Could not resolve filesystem path for selected folder",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            val locationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    solarLocation = getLastKnownCoarseLocation(this)
                }
            }

            val speechLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                chatViewModel.setVoiceListening(false)
                if (result.resultCode == Activity.RESULT_OK) {
                    val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val spoken = matches?.firstOrNull()?.trim()
                    if (!spoken.isNullOrEmpty()) {
                        chatViewModel.appendVoiceResult(spoken)
                    }
                }
            }

            val storagePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { _ -> }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }

            val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) {
                    Toast.makeText(
                        this,
                        "Microphone permission is needed for Floating HUD voice commands",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val safeUriHandler = remember {
                object : UriHandler {
                    override fun openUri(uri: String) {
                        val trimmed = uri.trim()
                        if (trimmed.isEmpty()) return
                        val normalized = if (trimmed.startsWith("www.", ignoreCase = true)) {
                            "https://$trimmed"
                        } else {
                            trimmed
                        }
                        val opened = runCatching {
                            val parsed = Uri.parse(normalized)
                            val scheme = parsed.scheme?.lowercase().orEmpty()
                            val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                                if (scheme == "http" || scheme == "https") {
                                    addCategory(Intent.CATEGORY_BROWSABLE)
                                }
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            startActivity(intent)
                            true
                        }.getOrDefault(false)
                        if (!opened) {
                            Toast.makeText(this@MainActivity, "Unable to open link", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            fun requestAllFilesAccessIfNeeded() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (!Environment.isExternalStorageManager()) {
                        val appIntent = Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        try {
                            startActivity(appIntent)
                        } catch (_: Exception) {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                        }
                    }
                } else {
                    val hasWrite = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasRead = ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasWrite || !hasRead) {
                        storagePermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                            )
                        )
                    }
                }
            }

            fun launchVoiceDictation() {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak prompt for agy…")
                }
                try {
                    chatViewModel.setVoiceListening(true)
                    speechLauncher.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    chatViewModel.setVoiceListening(false)
                    Toast.makeText(
                        this,
                        "No speech recognition service available on device",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            LaunchedEffect(Unit) {
                if (!hasPromptedAllFilesAccess) {
                    hasPromptedAllFilesAccess = true
                    requestAllFilesAccessIfNeeded()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPromptedNotifications) {
                    val hasNotif = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasNotif) {
                        hasPromptedNotifications = true
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            DisposableEffect(lifecycle, chatViewModel) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> chatViewModel.setAppInForeground(true)
                        Lifecycle.Event.ON_STOP -> chatViewModel.setAppInForeground(false)
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }

            val tappedSessionId = pendingNotificationSessionId.value
            LaunchedEffect(tappedSessionId, chatViewModel) {
                if (!tappedSessionId.isNullOrBlank()) {
                    chatViewModel.handleNotificationTap(tappedSessionId)
                    pendingNotificationSessionId.value = null
                }
            }

            val incomingQuickAction = pendingQuickAction.value
            LaunchedEffect(incomingQuickAction, chatViewModel) {
                if (!incomingQuickAction.isNullOrBlank()) {
                    pendingQuickAction.value = null
                    intent?.action = Intent.ACTION_MAIN
                    when (incomingQuickAction) {
                        ACTION_LAUNCH_PHONE_CONTROL -> {
                            if (ArtemisAccessibilityService.isConnected.value) {
                                OverlayControlBus.showHud(caption = "Ready", expanded = false)
                                ArtemisQuickSettingsTileService.requestTileSync(this@MainActivity)
                                moveTaskToBack(true)
                            } else {
                                chatViewModel.openSheet(ActiveSheet.OVERLAY_HUD)
                            }
                        }
                        ACTION_NEW_CHAT -> chatViewModel.startFreshChat()
                        ACTION_VOICE_PROMPT -> launchVoiceDictation()
                        ACTION_OPEN_TERMINAL -> chatViewModel.openTerminalSheet()
                        ACTION_OPEN_OVERLAY_CONTROLS,
                        TileService.ACTION_QS_TILE_PREFERENCES -> {
                            chatViewModel.openSheet(ActiveSheet.OVERLAY_HUD)
                        }
                    }
                }
            }

            val incomingShare = pendingShareIntent.value
            LaunchedEffect(incomingShare, chatViewModel) {
                if (incomingShare != null) {
                    val capturedShare = incomingShare
                    pendingShareIntent.value = null
                    intent?.action = Intent.ACTION_MAIN
                    coroutineScope.launch {
                        val sharedText = capturedShare.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                            ?.takeIf { it.isNotBlank() }
                            ?: extractShareTextFromClipData(capturedShare)
                        val sharedSubject = capturedShare.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                        val streamUris = extractShareUris(capturedShare)
                        val stagedAttachments = if (streamUris.isNotEmpty()) {
                            buildAttachmentsFromUris(
                                uris = streamUris,
                                forceImage = capturedShare.type?.startsWith("image/") == true,
                                stagingRoot = File(chatViewModel.engineManager.homeDir, ".agy-attachments")
                            )
                        } else {
                            emptyList()
                        }
                        if (streamUris.isNotEmpty() && stagedAttachments.isEmpty() && sharedText.isBlank()) {
                            Toast.makeText(
                                this@MainActivity,
                                "Could not read shared file(s)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        val payload = PendingSharePayload(
                            text = sharedText,
                            subject = sharedSubject,
                            attachments = stagedAttachments
                        )
                        if (payload.hasContent) {
                            chatViewModel.receiveSharedContent(payload)
                        }
                    }
                }
            }

            LaunchedEffect(chatViewModel) {
                chatViewModel.uiEffects.collect { effect ->
                    when (effect) {
                        ChatViewModel.UiEffect.LaunchVoiceInput -> launchVoiceDictation()
                        ChatViewModel.UiEffect.RequestMicPermission -> {
                            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        else -> Unit
                    }
                }
            }

            LaunchedEffect(themeMode) {
                if (themeMode == AppThemeMode.SOLAR) {
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCoarse) {
                        solarLocation = getLastKnownCoarseLocation(this@MainActivity)
                    } else if (!askedLocationOnce) {
                        askedLocationOnce = true
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            solarEpochMillis = System.currentTimeMillis()
                            if (ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                solarLocation = getLastKnownCoarseLocation(this@MainActivity) ?: solarLocation
                            }
                            delay(60_000L)
                        }
                    }
                }
            }

            AgyExpressiveTheme(
                darkTheme = isSystemInDarkTheme(),
                dynamicColor = state.preferences?.dynamicColor ?: true,
                amoledDark = state.preferences?.amoledDark ?: false,
                themeMode = themeMode,
                solarLocation = solarLocation,
                solarEpochMillis = solarEpochMillis
            ) {
                val activeScheme = MaterialTheme.colorScheme
                LaunchedEffect(activeScheme) {
                    OverlayControlBus.updateTheme(
                        OverlayThemeColors(
                            surfaceArgb = activeScheme.surfaceContainer.toArgb(),
                            surfaceHighArgb = activeScheme.surfaceContainerHigh.toArgb(),
                            onSurfaceArgb = activeScheme.onSurface.toArgb(),
                            onSurfaceVariantArgb = activeScheme.onSurfaceVariant.toArgb(),
                            primaryArgb = activeScheme.primary.toArgb(),
                            onPrimaryArgb = activeScheme.onPrimary.toArgb(),
                            tertiaryArgb = activeScheme.tertiary.toArgb(),
                            outlineVariantArgb = activeScheme.outlineVariant.toArgb(),
                            errorArgb = activeScheme.error.toArgb()
                        )
                    )
                }
                CompositionLocalProvider(LocalUriHandler provides safeUriHandler) {
                    ChatScreen(
                        state = state,
                        viewModel = chatViewModel,
                        onRequestVoice = { launchVoiceDictation() },
                        onAttachImages = { imagePickerLauncher.launch("image/*") },
                        onAttachFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                        onPickSystemFolder = { onPicked ->
                            pendingFolderCallback = onPicked
                            folderPickerLauncher.launch(null)
                        }
                    )
                }
            }
        }
    }

    private suspend fun buildAttachmentsFromUris(
        uris: List<Uri>,
        forceImage: Boolean,
        stagingRoot: File
    ): List<PendingAttachmentUi> = withContext(Dispatchers.IO) {
        stagingRoot.mkdirs()
        uris.mapNotNull { uri ->
            runCatching {
                val displayName = queryDisplayName(uri) ?: "attachment_${System.currentTimeMillis()}"
                val detectedMime = contentResolver.getType(uri) ?: guessMimeType(displayName)
                val isImage = forceImage || detectedMime.startsWith("image/")

                val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val stagedFile = File(stagingRoot, "${java.util.UUID.randomUUID()}_$safeName")
                val maxCopyBytes = 20L * 1024L * 1024L
                var copied = 0L
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(stagedFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > maxCopyBytes) {
                                stagedFile.delete()
                                return@mapNotNull null
                            }
                            output.write(buf, 0, n)
                        }
                    }
                } ?: return@mapNotNull null

                val sizeBytes = stagedFile.length()
                if (isImage) {
                    val encoded = encodeImageFileForAcp(stagedFile, detectedMime)
                    PendingAttachmentUi(
                        displayName = displayName,
                        mimeType = encoded?.second ?: detectedMime,
                        isImage = true,
                        localPath = stagedFile.absolutePath,
                        base64Data = encoded?.first,
                        sizeBytes = sizeBytes
                    )
                } else {
                    val textContent = if (isTextLike(detectedMime, displayName) && sizeBytes <= 256 * 1024) {
                        runCatching { stagedFile.readText(Charsets.UTF_8) }.getOrNull()
                    } else null
                    PendingAttachmentUi(
                        displayName = displayName,
                        mimeType = detectedMime,
                        isImage = false,
                        localPath = stagedFile.absolutePath,
                        textContent = textContent,
                        sizeBytes = sizeBytes
                    )
                }
            }.getOrNull()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val queried = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun guessMimeType(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "md" -> "text/markdown"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "kt", "kts", "java", "py", "ts", "tsx", "js", "jsx", "sh", "txt", "log", "yml", "yaml", "toml", "gradle" -> "text/plain"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
    }

    private fun isTextLike(mime: String, name: String): Boolean {
        if (mime.startsWith("text/")) return true
        if (mime in setOf("application/json", "application/xml", "application/javascript", "application/x-sh")) {
            return true
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf(
            "txt", "md", "json", "xml", "yaml", "yml", "toml", "ini", "conf", "cfg",
            "kt", "kts", "java", "py", "ts", "tsx", "js", "jsx", "sh", "bash", "zsh",
            "c", "cpp", "h", "hpp", "rs", "go", "rb", "php", "html", "css", "sql", "gradle", "properties", "log"
        )
    }

    private fun encodeImageFileForAcp(file: File, originalMime: String): Pair<String, String>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        val maxDim = 1600
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val rawBmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        val bmp = if (rawBmp.width > maxDim || rawBmp.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(rawBmp.width, rawBmp.height).toFloat()
            val w = (rawBmp.width * scale).toInt().coerceAtLeast(1)
            val h = (rawBmp.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBmp, w, h, true).also {
                if (it !== rawBmp) rawBmp.recycle()
            }
        } else {
            rawBmp
        }
        return try {
            val usePng = originalMime.equals("image/png", ignoreCase = true)
            val outMime = if (usePng) "image/png" else "image/jpeg"
            val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val bytes = ByteArrayOutputStream().use { baos ->
                bmp.compress(format, 85, baos)
                baos.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP) to outMime
        } finally {
            bmp.recycle()
        }
    }

    private fun resolveTreeUriToPath(uri: Uri): String? {
        if (uri.authority != "com.android.externalstorage.documents") return null
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
        if (docId.startsWith("raw:")) {
            val candidate = docId.removePrefix("raw:")
            return candidate.takeIf { File(it).isDirectory }
        }
        val split = docId.split(":", limit = 2)
        val type = split.getOrNull(0).orEmpty()
        val rel = split.getOrNull(1).orEmpty()
        val candidate = when {
            type.equals("primary", ignoreCase = true) -> {
                val base = Environment.getExternalStorageDirectory().absolutePath
                if (rel.isBlank()) base else "$base/$rel"
            }
            type.equals("home", ignoreCase = true) -> {
                val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath
                if (rel.isBlank()) docs else "$docs/$rel"
            }
            type.isNotBlank() -> {
                if (rel.isBlank()) "/storage/$type" else "/storage/$type/$rel"
            }
            else -> null
        }
        return candidate?.takeIf { File(it).isDirectory }
    }

    private fun extractShareTextFromClipData(intent: Intent): String {
        val clip = intent.clipData ?: return ""
        val parts = mutableListOf<String>()
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i) ?: continue
            if (item.uri == null && !item.text.isNullOrBlank()) {
                parts.add(item.coerceToText(this).toString())
            }
        }
        return parts.joinToString("\n")
    }

    private fun extractShareUris(intent: Intent): List<Uri> {
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { uris.add(it) }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { uris.addAll(it) }
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        intent.data?.let { dataUri ->
            val scheme = dataUri.scheme?.lowercase()
            if (scheme == "content" || scheme == "file") {
                uris.add(dataUri)
            }
        }
        return uris.distinct()
    }

    companion object {
        const val ACTION_LAUNCH_PHONE_CONTROL = "com.hambalapps.agymobile.action.LAUNCH_PHONE_CONTROL"
        const val ACTION_NEW_CHAT = "com.hambalapps.agymobile.action.NEW_CHAT"
        const val ACTION_VOICE_PROMPT = "com.hambalapps.agymobile.action.VOICE_PROMPT"
        const val ACTION_OPEN_TERMINAL = "com.hambalapps.agymobile.action.OPEN_TERMINAL"
        const val ACTION_OPEN_OVERLAY_CONTROLS = "com.hambalapps.agymobile.action.OPEN_OVERLAY_CONTROLS"

        @Volatile
        private var hasPromptedAllFilesAccess = false

        @Volatile
        private var hasPromptedNotifications = false
    }
}
