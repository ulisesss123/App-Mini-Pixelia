package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.EditorScreen
import com.example.ui.HomeScreen
import com.example.ui.MultiPdfScreen
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PixeliaTheme
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.AppScreen
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.UiEvent

class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianBg.toArgb())
        )
        handleIncomingIntent(intent)

        setContent {
            PixeliaTheme {
                PixeliaApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> {
                val uri = intent.data ?: extractSingleUriFromClipData(intent)
                if (uri != null) {
                    viewModel.openUri(uri)
                }
            }
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val uri = streamUri ?: extractSingleUriFromClipData(intent)
                if (uri != null) {
                    viewModel.openUri(uri)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamUris: List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
                val uris = if (streamUris.isNotEmpty()) streamUris else extractMultipleUrisFromClipData(intent)
                if (uris.size == 1) {
                    viewModel.openUri(uris.first())
                } else if (uris.size > 1) {
                    viewModel.openMultiPdfScreen(uris)
                }
            }
        }
    }

    private fun extractSingleUriFromClipData(intent: Intent): Uri? {
        val clip = intent.clipData ?: return null
        return if (clip.itemCount > 0) clip.getItemAt(0).uri else null
    }

    private fun extractMultipleUrisFromClipData(intent: Intent): List<Uri> {
        val clip = intent.clipData ?: return emptyList()
        return buildList {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let(::add)
            }
        }
    }
}

@Composable
fun PixeliaApp(viewModel: EditorViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.openUri(uri)
    }

    // Zero-permission Storage Access Framework Document Picker (supports TIFF, BMP, ICO, HEIC, AVIF, etc.)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
            }
            viewModel.openUri(uri)
        }
    }

    // SAF Create Document ("Guardar como…")
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(state.exportConfig.format.mimeType)
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri)
    }

    // SAF Create SVG Document ("Guardar SVG como…")
    val createSvgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/svg+xml")
    ) { uri ->
        if (uri != null) viewModel.exportSvgToUri(uri)
    }

    // SAF Create PDF Document ("Guardar PDF como…")
    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri)
    }

    // Zero-permission multi-image Photo Picker (for Multi-Page PDF)
    val pickMultiplePhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addMultiPdfUris(uris)
    }

    // Zero-permission SAF multi-document picker (for Multi-Page PDF including TIFF/BMP/DNG/etc.)
    val openMultipleDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Throwable) {
                }
            }
            viewModel.addMultiPdfUris(uris)
        }
    }

    // SAF Create Multi-Page PDF Document
    val createMultiPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportMultiPdfToUri(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(
                        message = event.text,
                        withDismissAction = true
                    )
                }
                is UiEvent.LaunchShare -> {
                    context.startActivity(
                        Intent.createChooser(event.intent, context.getString(R.string.action_share_file))
                    )
                }
                is UiEvent.LaunchSaveAs -> {
                    createDocumentLauncher.launch(event.suggestedName)
                }
                is UiEvent.LaunchSaveSvgAs -> {
                    createSvgLauncher.launch(event.suggestedName)
                }
                is UiEvent.LaunchSavePdfAs -> {
                    createPdfLauncher.launch(event.suggestedName)
                }
                is UiEvent.LaunchSaveMultiPdfAs -> {
                    createMultiPdfLauncher.launch(event.suggestedName)
                }
            }
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ElevatedCard,
                    contentColor = TextPrimary,
                    actionColor = StudioCyan,
                    dismissActionContentColor = StudioRose
                )
            }
        }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.screen,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen_switch"
            ) { screen ->
                when (screen) {
                    AppScreen.HOME -> HomeScreen(
                        onPickPhoto = { targetTool ->
                            viewModel.setPendingTool(targetTool)
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onBrowseFiles = { targetTool ->
                            viewModel.setPendingTool(targetTool)
                            openDocumentLauncher.launch(arrayOf("image/*"))
                        },
                        onOpenSample = { tool ->
                            viewModel.openStudioSample(tool)
                        },
                        onOpenMultiPdf = {
                            viewModel.openMultiPdfScreen()
                        }
                    )

                    AppScreen.EDITOR -> EditorScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = viewModel::navigateHome
                    )

                    AppScreen.MULTI_PDF -> MultiPdfScreen(
                        state = state,
                        onBack = viewModel::navigateHome,
                        onAddFromGallery = {
                            pickMultiplePhotosLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onAddFromFiles = {
                            openMultipleDocumentsLauncher.launch(arrayOf("image/*"))
                        },
                        onMovePage = viewModel::moveMultiPdfPage,
                        onRemovePage = viewModel::removeMultiPdfPage,
                        onClearAll = viewModel::clearMultiPdfPages,
                        onOpenPageInEditor = { item ->
                            viewModel.openUri(item.uri)
                        },
                        onPageSizeChange = viewModel::updateMultiPdfPageSize,
                        onQualityChange = viewModel::updateMultiPdfQuality,
                        onFlattenColorChange = viewModel::updateMultiPdfFlattenColor,
                        onFileNameChange = viewModel::updateMultiPdfFileName,
                        onSavePdf = viewModel::exportMultiPdfToDownloads,
                        onSavePdfAs = viewModel::requestSaveMultiPdfAs,
                        onSharePdf = viewModel::shareMultiPdf
                    )
                }
            }

            if (state.isLoadingImage) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA0E1015)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator(color = StudioCyan)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = context.getString(R.string.action_opening_image), color = TextPrimary)
                    }
                }
            }
        }
    }
}
