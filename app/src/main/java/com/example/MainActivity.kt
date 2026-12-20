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
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            viewModel.openUri(uri)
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
                    context.startActivity(Intent.createChooser(event.intent, "Compartir archivo"))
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
                        recentExports = state.recentExports,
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
                        onShareRecent = { item ->
                            viewModel.shareExportedItem(item)
                        }
                    )

                    AppScreen.EDITOR -> EditorScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = viewModel::navigateHome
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
                        Text(text = "Abriendo imagen…", color = TextPrimary)
                    }
                }
            }
        }
    }
}
