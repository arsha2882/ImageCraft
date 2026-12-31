package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.CanvasCompositor
import com.example.engine.DeviceFontManager
import com.example.model.LayerType
import com.example.ui.EditorScreen
import com.example.ui.HomeScreen
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.ExportDialog
import com.example.ui.components.LocalWordCraftKeyboard
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.TextEditDialog
import com.example.ui.components.WordCraftKeyboardController
import com.example.ui.components.WordCraftKeyboardOverlay
import com.example.ui.theme.PeaStudioTheme
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.ColorTarget
import com.example.viewmodel.EditorViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CanvasCompositor.initFonts(this)
        DeviceFontManager.init(this)
        enableEdgeToEdge()
        setContent {
            PeaStudioTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val context = LocalContext.current
                val wordCraftKeyboard = remember { WordCraftKeyboardController() }

                DisposableEffect(wordCraftKeyboard) {
                    onDispose {
                        wordCraftKeyboard.stopVoiceTyping()
                    }
                }

                CompositionLocalProvider(LocalWordCraftKeyboard provides wordCraftKeyboard) {

                // Zero-permission Android Photo Picker launchers (Play Policy compliant)
                val openPhotoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                    onResult = { uri -> uri?.let { viewModel.openPhotoAsProject(it) } }
                )
                val importLayerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                    onResult = { uri -> uri?.let { viewModel.importPhotoAsLayer(it) } }
                )

                LaunchedEffect(state.snackbarMessage) {
                    val msg = state.snackbarMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.consumeSnackbar()
                }

                LaunchedEffect(state.shareIntentEvent) {
                    val intent = state.shareIntentEvent ?: return@LaunchedEffect
                    context.startActivity(intent)
                    viewModel.consumeShareIntent()
                }

                if (state.activeScreen == ActiveScreen.EDITOR) {
                    BackHandler {
                        if (state.showLayersSheet) {
                            viewModel.setShowLayersSheet(false)
                        } else {
                            viewModel.navigateHome()
                        }
                    }
                }

                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.navigationBarsPadding()
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (state.activeScreen) {
                            ActiveScreen.HOME -> {
                                HomeScreen(
                                    recentProjects = recentProjects,
                                    onNewProject = { viewModel.setShowNewProjectDialog(true) },
                                    onOpenPhoto = {
                                        openPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onOpenTemplate = { viewModel.openTemplate(it) },
                                    onOpenProject = { viewModel.openSavedProject(it) },
                                    onDeleteProject = { viewModel.deleteSavedProject(it) }
                                )
                            }

                            ActiveScreen.EDITOR -> {
                                EditorScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onPickPhotoLayer = {
                                        importLayerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                            }
                        }

                        // Dialogs
                        if (state.showNewProjectDialog) {
                            NewProjectDialog(
                                onDismiss = { viewModel.setShowNewProjectDialog(false) },
                                onCreate = { title, w, h, bg ->
                                    viewModel.createNewProject(title, w, h, bg)
                                }
                            )
                        }

                        val colorTarget = state.showColorPickerFor
                        if (colorTarget != null) {
                            val active = state.document?.activeLayer
                            val initColor = when (colorTarget) {
                                ColorTarget.FOREGROUND -> state.toolConfig.foregroundColor
                                ColorTarget.TEXT_LAYER -> active?.textColor ?: state.toolConfig.foregroundColor
                                ColorTarget.SHAPE_FILL -> active?.shapeFillColor ?: state.toolConfig.foregroundColor
                                ColorTarget.SHAPE_STROKE -> active?.shapeStrokeColor ?: state.toolConfig.foregroundColor
                                ColorTarget.FX_SHADOW -> active?.effects?.shadowColor ?: 0xFF000000.toInt()
                                ColorTarget.FX_BORDER -> active?.effects?.borderColor ?: 0xFFFFFFFF.toInt()
                            }
                            ColorPickerDialog(
                                initialColor = initColor,
                                recentColors = state.toolConfig.recentColors,
                                onDismiss = { viewModel.openColorPicker(null) },
                                onApply = { chosen -> viewModel.applyPickedColor(colorTarget, chosen) }
                            )
                        }

                        val editingTextId = state.editingTextLayerId
                        val textLayer = state.document?.layers?.firstOrNull {
                            it.id == editingTextId && it.type == LayerType.TEXT
                        }
                        if (textLayer != null) {
                            TextEditDialog(
                                layer = textLayer,
                                onDismiss = { viewModel.setEditingTextLayer(null) },
                                onApply = { txt, sz, col, bold, italic, align, shadow, font, customPath, customLabel ->
                                    viewModel.updateTextLayer(
                                        textLayer.id, txt, sz, col, bold, italic, align, shadow, font, customPath, customLabel
                                    )
                                }
                            )
                        }

                        val doc = state.document
                        if (state.showExportDialog && doc != null) {
                            ExportDialog(
                                document = doc,
                                onDismiss = { viewModel.setShowExportDialog(false) },
                                onSaveToGallery = { fmt, sc, q -> viewModel.exportToGallery(fmt, sc, q) },
                                onShare = { fmt, sc, q -> viewModel.shareExport(fmt, sc, q) }
                            )
                        }

                        WordCraftKeyboardOverlay(
                            controller = wordCraftKeyboard,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
                }
            }
        }
    }
}
