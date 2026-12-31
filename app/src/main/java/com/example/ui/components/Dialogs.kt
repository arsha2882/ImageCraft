package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignLeft
import androidx.compose.material.icons.outlined.FormatAlignRight
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CanvasCompositor
import com.example.engine.DeviceFontManager
import com.example.engine.FontChoice
import com.example.model.DefaultCanvasPresets
import com.example.model.DocumentState
import com.example.model.EditorFont
import com.example.model.ExportFormat
import com.example.model.ExportScale
import com.example.model.LayerItem
import com.example.model.TextAlignMode
import com.example.ui.theme.StudioAmber

@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, width: Int, height: Int, backgroundColor: Int) -> Unit
) {
    var title by remember { mutableStateOf("Untitled Canvas") }
    var selectedPresetId by remember { mutableStateOf(DefaultCanvasPresets.first().id) }
    var widthText by remember { mutableStateOf("1080") }
    var heightText by remember { mutableStateOf("1080") }
    var bgChoice by remember { mutableIntStateOf(0) } // 0=Transparent, 1=White, 2=Dark, 3=Emerald

    val bgOptions = listOf(
        "Clear" to AndroidColor.TRANSPARENT,
        "White" to AndroidColor.WHITE,
        "Obsidian" to AndroidColor.rgb(18, 19, 22),
        "Emerald" to AndroidColor.rgb(20, 184, 138)
    )

    WordCraftModalDialog(
        onDismissRequest = onDismiss
    ) {
        WordCraftDialogLayout(
            title = {
                Text(stringResource(R.string.action_new_project), style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WordCraftOutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        fieldId = "new_project_title",
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Canvas Presets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefaultCanvasPresets.forEach { preset ->
                            StudioToolChip(
                                label = preset.name,
                                selected = selectedPresetId == preset.id,
                                onClick = {
                                    selectedPresetId = preset.id
                                    widthText = preset.width.toString()
                                    heightText = preset.height.toString()
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WordCraftOutlinedTextField(
                            value = widthText,
                            onValueChange = {
                                widthText = it.filter(Char::isDigit).take(4)
                                selectedPresetId = "custom"
                            },
                            fieldId = "new_project_width",
                            label = { Text("Width (px)") },
                            singleLine = true,
                            preferredLayer = WcLayer.SYM,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        WordCraftOutlinedTextField(
                            value = heightText,
                            onValueChange = {
                                heightText = it.filter(Char::isDigit).take(4)
                                selectedPresetId = "custom"
                            },
                            fieldId = "new_project_height",
                            label = { Text("Height (px)") },
                            singleLine = true,
                            preferredLayer = WcLayer.SYM,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                Text("Background", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bgOptions.forEachIndexed { idx, pair ->
                        StudioToolChip(
                            label = pair.first,
                            selected = bgChoice == idx,
                            onClick = { bgChoice = idx },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = widthText.toIntOrNull()?.coerceIn(128, 2400) ?: 1080
                        val h = heightText.toIntOrNull()?.coerceIn(128, 2400) ?: 1080
                        onCreate(title, w, h, bgOptions[bgChoice].second)
                    },
                    modifier = Modifier.testTag("dialog_create_project_btn")
                ) {
                    Text(stringResource(R.string.action_create))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun ColorPickerDialog(
    initialColor: Int,
    recentColors: List<Int>,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var alpha by remember { mutableFloatStateOf(AndroidColor.alpha(initialColor) / 255f) }
    var hexInput by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and initialColor)) }

    val currentColor = AndroidColor.HSVToColor((alpha * 255f).toInt().coerceIn(0, 255), floatArrayOf(hue, sat, value))

    fun syncHexFromHsv() {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
        hexInput = String.format("#%06X", 0xFFFFFF and rgb)
    }

    WordCraftModalDialog(
        onDismissRequest = onDismiss
    ) {
        WordCraftDialogLayout(
            title = { Text("Color Picker", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // SV Gradient Pad
                val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                sat = (pos.x / size.width).coerceIn(0f, 1f)
                                value = (1f - pos.y / size.height).coerceIn(0f, 1f)
                                syncHexFromHsv()
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                syncHexFromHsv()
                            }
                        }
                ) {
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val px = sat * size.width
                    val py = (1f - value) * size.height
                    drawCircle(Color.White, radius = 12f, center = Offset(px, py), style = Stroke(3.5f))
                    drawCircle(Color.Black, radius = 9f, center = Offset(px, py), style = Stroke(1.5f))
                }

                // Hue Rainbow Slider
                val rainbow = remember {
                    listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.horizontalGradient(rainbow))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(13.dp))
                ) {
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            syncHexFromHsv()
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        )
                    )
                }

                // Preview & Hex Field
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                    ) {
                        CheckerboardBackground(modifier = Modifier.matchParentSize(), cellSize = 6.dp)
                        Box(modifier = Modifier.matchParentSize().background(Color(currentColor)))
                    }
                    WordCraftOutlinedTextField(
                        value = hexInput,
                        onValueChange = { input ->
                            hexInput = input.take(7)
                            if (input.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                                val parsed = AndroidColor.parseColor(input)
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, hsv)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            }
                        },
                        fieldId = "color_picker_hex",
                        label = { Text("Hex") },
                        singleLine = true,
                        preferredLayer = WcLayer.SYM,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Alpha slider
                StudioSliderRow(
                    label = "Opacity",
                    valueText = "${(alpha * 100).toInt()}%",
                    value = alpha,
                    valueRange = 0.05f..1f,
                    onValueChange = { alpha = it }
                )

                // Recent Swatches
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentColors.forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(swatch, hsv)
                                    hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                    alpha = AndroidColor.alpha(swatch) / 255f
                                    syncHexFromHsv()
                                }
                        )
                    }
                }
            }
        },
            confirmButton = {
                Button(onClick = { onApply(currentColor) }) {
                    Text(stringResource(R.string.action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun TextEditDialog(
    layer: LayerItem,
    onDismiss: () -> Unit,
    onApply: (
        text: String,
        size: Float,
        color: Int,
        bold: Boolean,
        italic: Boolean,
        align: TextAlignMode,
        shadow: Boolean,
        font: EditorFont,
        customFontPath: String?,
        customFontLabel: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kb = LocalWordCraftKeyboard.current
    val favoriteIds by DeviceFontManager.favoriteIds.collectAsStateWithLifecycle()
    val importedFonts by DeviceFontManager.importedFonts.collectAsStateWithLifecycle()

    var text by remember(layer.id) { mutableStateOf(layer.text) }
    var size by remember(layer.id) { mutableFloatStateOf(layer.textSize) }
    var bold by remember(layer.id) { mutableStateOf(layer.textBold) }
    var italic by remember(layer.id) { mutableStateOf(layer.textItalic) }
    var align by remember(layer.id) { mutableStateOf(layer.textAlign) }
    var shadow by remember(layer.id) { mutableStateOf(layer.textShadow) }
    var color by remember(layer.id) { mutableIntStateOf(layer.textColor) }
    var selectedFont by remember(layer.id) { mutableStateOf(layer.textFont) }
    var customFontPath by remember(layer.id) { mutableStateOf(layer.customFontPath) }
    var customFontLabel by remember(layer.id) { mutableStateOf(layer.customFontLabel) }
    var showAllFontsPicker by remember { mutableStateOf(false) }
    var importFeedback by remember { mutableStateOf<String?>(null) }

    val deviceFontCount = remember { DeviceFontManager.getDeviceFonts().size }
    val totalFontCount = EditorFont.entries.size + importedFonts.size + deviceFontCount
    val currentFontId = DeviceFontManager.buildFontId(selectedFont, customFontPath)
    val isCurrentFav = favoriteIds.contains(currentFontId)

    val previewFontFamily = remember(selectedFont, customFontPath) {
        FontFamily(CanvasCompositor.getPreviewTypeface(selectedFont, customFontPath))
    }

    val quickFontStrip = remember(favoriteIds, importedFonts) {
        val all = DeviceFontManager.getAllFonts()
        val favs = all.filter { favoriteIds.contains(it.id) }
        val nonFavStudio = DeviceFontManager.getStudioFonts().filterNot { favoriteIds.contains(it.id) }
        val nonFavImported = importedFonts.filterNot { favoriteIds.contains(it.id) }
        favs + nonFavImported + nonFavStudio
    }

    val fontImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                DeviceFontManager.importFontsFromUris(context, uris)
            }
            if (result.imported.isNotEmpty()) {
                val first = result.imported.first()
                customFontPath = first.deviceFontPath
                customFontLabel = first.label
                importFeedback = if (result.imported.size == 1) {
                    "Imported \"${first.label}\""
                } else {
                    "Imported ${result.imported.size} fonts"
                }
            } else {
                importFeedback = result.errorMessage ?: "No supported font files imported (.ttf, .otf, .ttc)"
            }
        }
    }

    val quickColors = listOf(
        AndroidColor.WHITE,
        AndroidColor.rgb(18, 19, 22),
        AndroidColor.rgb(20, 184, 138),
        AndroidColor.rgb(94, 234, 212),
        AndroidColor.rgb(245, 166, 35),
        AndroidColor.rgb(239, 100, 97),
        AndroidColor.rgb(56, 189, 248)
    )

    WordCraftModalDialog(
        onDismissRequest = onDismiss
    ) {
        WordCraftDialogLayout(
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Edit Text Layer", style = MaterialTheme.typography.headlineSmall)
                    IconButton(
                        onClick = { kb.toggle() },
                        modifier = Modifier.testTag("text_dialog_toggle_wck_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Keyboard,
                            contentDescription = "Toggle WordCraft keyboard",
                            tint = if (kb.isOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WordCraftOutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        fieldId = "text_layer_content_${layer.id}",
                        label = { Text("Text Content") },
                        minLines = 2,
                        maxLines = 4,
                        autoFocusKeyboard = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                // Live Font Preview Box with Favorite toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = text.ifBlank { "Sample Text" },
                                fontFamily = previewFontFamily,
                                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                                fontSize = 22.sp,
                                color = Color(color),
                                maxLines = 2
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = customFontLabel?.takeIf { it.isNotBlank() } ?: selectedFont.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { DeviceFontManager.toggleFavorite(currentFontId) },
                            modifier = Modifier.testTag("text_dialog_fav_font_btn")
                        ) {
                            Icon(
                                imageVector = if (isCurrentFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (isCurrentFav) "Remove font from favorites" else "Add font to favorites",
                                tint = if (isCurrentFav) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Font Family",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioToolChip(
                        label = "All Fonts ($totalFontCount)",
                        selected = false,
                        onClick = { showAllFontsPicker = true },
                        icon = Icons.Outlined.FontDownload,
                        modifier = Modifier.testTag("open_all_fonts_btn")
                    )
                    StudioToolChip(
                        label = "Import",
                        selected = false,
                        onClick = { fontImportLauncher.launch(arrayOf("*/*")) },
                        icon = Icons.Outlined.Add,
                        modifier = Modifier.testTag("text_dialog_import_font_btn")
                    )
                }
                if (importFeedback != null) {
                    Text(
                        text = importFeedback!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickFontStrip.forEach { font ->
                        val isSelected = if (font.bundledFont != null) {
                            customFontPath == null && font.bundledFont == selectedFont
                        } else {
                            font.deviceFontPath == customFontPath
                        }
                        val isFav = favoriteIds.contains(font.id)
                        val fontFamily = remember(font.id) {
                            val tf = if (font.bundledFont != null) {
                                CanvasCompositor.getPreviewTypeface(font.bundledFont, null)
                            } else {
                                DeviceFontManager.loadTypeface(font.deviceFontPath)
                            }
                            if (tf != null) FontFamily(tf) else FontFamily.Default
                        }
                        val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                        val fg = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                        val borderCol = if (isSelected) MaterialTheme.colorScheme.primary
                        else if (isFav) StudioAmber.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (font.bundledFont != null) {
                                        selectedFont = font.bundledFont
                                        customFontPath = null
                                        customFontLabel = null
                                    } else {
                                        customFontPath = font.deviceFontPath
                                        customFontLabel = font.label
                                    }
                                    kb.setLanguageForFont(font.label)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("font_option_${font.label.lowercase().replace(' ', '_')}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Aa",
                                        fontFamily = fontFamily,
                                        fontSize = 18.sp,
                                        color = fg
                                    )
                                    if (isFav) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = "Favorite font",
                                            tint = StudioAmber,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = font.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                StudioSliderRow(
                    label = "Font Size",
                    valueText = "${size.toInt()} px",
                    value = size,
                    valueRange = 20f..220f,
                    onValueChange = { size = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioToolChip("B", bold, { bold = !bold }, icon = Icons.Outlined.FormatBold)
                    StudioToolChip("I", italic, { italic = !italic }, icon = Icons.Outlined.FormatItalic)
                    StudioToolChip("Shadow", shadow, { shadow = !shadow })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioToolChip("Left", align == TextAlignMode.LEFT, { align = TextAlignMode.LEFT }, icon = Icons.Outlined.FormatAlignLeft)
                    StudioToolChip("Center", align == TextAlignMode.CENTER, { align = TextAlignMode.CENTER }, icon = Icons.Outlined.FormatAlignCenter)
                    StudioToolChip("Right", align == TextAlignMode.RIGHT, { align = TextAlignMode.RIGHT }, icon = Icons.Outlined.FormatAlignRight)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickColors.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (c == color) 3.dp else 1.dp,
                                    color = if (c == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
            confirmButton = {
                Button(
                    onClick = {
                        onApply(
                            text.ifBlank { "Text" },
                            size,
                            color,
                            bold,
                            italic,
                            align,
                            shadow,
                            selectedFont,
                            customFontPath,
                            customFontLabel
                        )
                    }
                ) {
                    Text(stringResource(R.string.action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAllFontsPicker) {
        FontPickerDialog(
            selectedBundledFont = selectedFont,
            selectedDeviceFontPath = customFontPath,
            previewText = text.ifBlank { "ImageCraft Studio" },
            onDismiss = { showAllFontsPicker = false },
            onSelectFont = { choice ->
                if (choice.bundledFont != null) {
                    selectedFont = choice.bundledFont
                    customFontPath = null
                    customFontLabel = null
                } else {
                    customFontPath = choice.deviceFontPath
                    customFontLabel = choice.label
                }
                kb.setLanguageForFont(choice.label)
                showAllFontsPicker = false
            }
        )
    }
}

private enum class FontFilterTab { ALL, FAVORITES, IMPORTED, STUDIO, DEVICE }

@Composable
fun FontPickerDialog(
    selectedBundledFont: EditorFont,
    selectedDeviceFontPath: String?,
    previewText: String = "ImageCraft Aa",
    onDismiss: () -> Unit,
    onSelectFont: (FontChoice) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favoriteIds by DeviceFontManager.favoriteIds.collectAsStateWithLifecycle()
    val importedFonts by DeviceFontManager.importedFonts.collectAsStateWithLifecycle()
    val deviceFonts = remember { DeviceFontManager.getDeviceFonts() }
    val studioFonts = remember { DeviceFontManager.getStudioFonts() }

    val allFonts = remember(studioFonts, importedFonts, deviceFonts) {
        studioFonts + importedFonts + deviceFonts
    }
    val favoriteCount = remember(allFonts, favoriteIds) {
        allFonts.count { favoriteIds.contains(it.id) }
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(FontFilterTab.ALL) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                DeviceFontManager.importFontsFromUris(context, uris)
            }
            if (result.imported.isNotEmpty()) {
                statusMessage = buildString {
                    append(
                        if (result.imported.size == 1) "Imported \"${result.imported.first().label}\""
                        else "Imported ${result.imported.size} fonts"
                    )
                    if (result.skippedCount > 0) append(" • ${result.skippedCount} skipped")
                }
                activeTab = FontFilterTab.IMPORTED
            } else {
                statusMessage = result.errorMessage ?: "Select valid .ttf, .otf, or .ttc font files"
            }
        }
    }

    val filteredFonts = remember(allFonts, searchQuery, activeTab, favoriteIds) {
        val q = searchQuery.trim().lowercase()
        val byTab = when (activeTab) {
            FontFilterTab.ALL -> allFonts
            FontFilterTab.FAVORITES -> allFonts.filter { favoriteIds.contains(it.id) }
            FontFilterTab.IMPORTED -> allFonts.filter { it.isImportedFont }
            FontFilterTab.STUDIO -> allFonts.filter { !it.isDeviceFont && !it.isImportedFont }
            FontFilterTab.DEVICE -> allFonts.filter { it.isDeviceFont }
        }
        val byQuery = if (q.isEmpty()) byTab else byTab.filter { fc ->
            fc.label.lowercase().contains(q) || fc.category.lowercase().contains(q)
        }
        // Surface favorites at the top in All view for faster access
        if (activeTab == FontFilterTab.ALL && q.isEmpty()) {
            val favs = byQuery.filter { favoriteIds.contains(it.id) }
            val rest = byQuery.filterNot { favoriteIds.contains(it.id) }
            favs + rest
        } else {
            byQuery
        }
    }

    WordCraftModalDialog(
        onDismissRequest = onDismiss
    ) {
        WordCraftDialogLayout(
            title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FontDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Fonts", style = MaterialTheme.typography.headlineSmall)
                }
                FilledTonalButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("font_picker_import_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Import", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (statusMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Supports .ttf, .otf & .ttc font files from your device",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                WordCraftOutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    fieldId = "font_picker_search",
                    placeholder = { Text("Search ${allFonts.size} fonts…") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("font_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioToolChip(
                        label = "All (${allFonts.size})",
                        selected = activeTab == FontFilterTab.ALL,
                        onClick = { activeTab = FontFilterTab.ALL }
                    )
                    StudioToolChip(
                        label = "Favorites ($favoriteCount)",
                        selected = activeTab == FontFilterTab.FAVORITES,
                        onClick = { activeTab = FontFilterTab.FAVORITES },
                        icon = Icons.Filled.Star,
                        modifier = Modifier.testTag("font_tab_favorites")
                    )
                    StudioToolChip(
                        label = "Imported (${importedFonts.size})",
                        selected = activeTab == FontFilterTab.IMPORTED,
                        onClick = { activeTab = FontFilterTab.IMPORTED },
                        modifier = Modifier.testTag("font_tab_imported")
                    )
                    StudioToolChip(
                        label = "Studio (${studioFonts.size})",
                        selected = activeTab == FontFilterTab.STUDIO,
                        onClick = { activeTab = FontFilterTab.STUDIO }
                    )
                    StudioToolChip(
                        label = "Device (${deviceFonts.size})",
                        selected = activeTab == FontFilterTab.DEVICE,
                        onClick = { activeTab = FontFilterTab.DEVICE }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (filteredFonts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val emptyMsg = when {
                                activeTab == FontFilterTab.FAVORITES && searchQuery.isBlank() ->
                                    "Tap the star on any font to save it as a favorite"
                                activeTab == FontFilterTab.IMPORTED && searchQuery.isBlank() ->
                                    "No imported fonts yet.\nTap Import to pick .ttf, .otf, or .ttc files."
                                else -> "No matching fonts found"
                            }
                            Text(
                                text = emptyMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredFonts, key = { it.id }) { font ->
                            val isSelected = if (font.bundledFont != null) {
                                selectedDeviceFontPath == null && font.bundledFont == selectedBundledFont
                            } else {
                                font.deviceFontPath == selectedDeviceFontPath
                            }
                            val isFav = favoriteIds.contains(font.id)
                            val fontFamily = remember(font.id) {
                                val tf = if (font.bundledFont != null) {
                                    CanvasCompositor.getPreviewTypeface(font.bundledFont, null)
                                } else {
                                    DeviceFontManager.loadTypeface(font.deviceFontPath)
                                }
                                if (tf != null) FontFamily(tf) else FontFamily.Default
                            }
                            val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                border = if (isSelected) {
                                    androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectFont(font) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = font.label,
                                                fontFamily = fontFamily,
                                                fontSize = 16.sp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = when {
                                                    font.isImportedFont -> MaterialTheme.colorScheme.tertiaryContainer
                                                    font.isDeviceFont -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                }
                                            ) {
                                                Text(
                                                    text = when {
                                                        font.isImportedFont -> "Imported"
                                                        font.isDeviceFont -> font.category
                                                        else -> "Studio"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        font.isImportedFont -> MaterialTheme.colorScheme.onTertiaryContainer
                                                        font.isDeviceFont -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        else -> MaterialTheme.colorScheme.primary
                                                    },
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = previewText.take(22),
                                            fontFamily = fontFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }

                                    if (font.isImportedFont) {
                                        IconButton(
                                            onClick = {
                                                DeviceFontManager.deleteImportedFont(context, font)
                                                statusMessage = "Removed \"${font.label}\""
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete imported font",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { DeviceFontManager.toggleFavorite(font.id) },
                                        modifier = Modifier.testTag("fav_btn_${font.id.hashCode()}")
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                            contentDescription = if (isFav) "Remove from favorites" else "Add to favorites",
                                            tint = if (isFav) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(end = 8.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cd_close))
                }
            }
        )
    }
}

@Composable
fun ExportDialog(
    document: DocumentState,
    onDismiss: () -> Unit,
    onSaveToGallery: (ExportFormat, ExportScale, Int) -> Unit,
    onShare: (ExportFormat, ExportScale, Int) -> Unit
) {
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    var scale by remember { mutableStateOf(ExportScale.ONE) }
    var quality by remember { mutableFloatStateOf(92f) }

    val outW = (document.width * scale.factor).toInt().coerceIn(16, 4096)
    val outH = (document.height * scale.factor).toInt().coerceIn(16, 4096)

    val previewBmp = remember(document.id, document.layers.size, format) {
        val bg = if (format == ExportFormat.JPEG) AndroidColor.WHITE else AndroidColor.TRANSPARENT
        val previewScale = (360f / maxOf(document.width, document.height).coerceAtLeast(1)).coerceAtMost(1f)
        CanvasCompositor.flattenDocument(document, previewScale, bg).asImageBitmap()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Image", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    CheckerboardBackground(modifier = Modifier.matchParentSize(), cellSize = 8.dp)
                    Image(
                        bitmap = previewBmp,
                        contentDescription = "Export preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(8.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xCC101216),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${outW} × ${outH} px",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { f ->
                        StudioToolChip(
                            label = f.label,
                            selected = format == f,
                            onClick = { format = f },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("Resolution Scale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportScale.entries.forEach { s ->
                        StudioToolChip(
                            label = s.label,
                            selected = scale == s,
                            onClick = { scale = s },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (format != ExportFormat.PNG) {
                    StudioSliderRow(
                        label = "Quality",
                        valueText = "${quality.toInt()}%",
                        value = quality,
                        valueRange = 40f..100f,
                        onValueChange = { quality = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSaveToGallery(format, scale, quality.toInt()) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_gallery_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
                    FilledTonalButton(
                        onClick = { onShare(format, scale, quality.toInt()) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_share_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
