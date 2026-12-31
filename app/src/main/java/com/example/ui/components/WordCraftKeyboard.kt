package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.awaitCancellation
import kotlin.math.roundToInt

private val WcOrange = Color(0xFFEA580C)
private val WcOrangePressed = Color(0xFFFB923C)
private val WcOrangeBorder = Color(0xFFFDBA74)
private val WcGlassBase = Color(0xFF121620)
private val WcKeyBase = Color(0xFF2D3444)
private val WcFnKeyBase = Color(0xFF465066)
private val WcEnterKeyBase = Color(0xFF94A3B8)
private val WcChipBase = Color(0xFF334155)
private val WcVoiceRed = Color(0xFFDC2626)

/**
 * Drop-in OutlinedTextField that suppresses the default Android soft keyboard
 * and routes input through the floating WordCraft Keyboard.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WordCraftOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldId: String = remember { "wc_field_${System.identityHashCode(onValueChange)}" },
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    preferredLayer: WcLayer? = null,
    autoFocusKeyboard: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onEnter: (() -> Unit)? = null
) {
    val kb = LocalWordCraftKeyboard.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    var tfv by remember(fieldId) {
        mutableStateOf(TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length)))
    }

    LaunchedEffect(value) {
        if (tfv.text != value) {
            val safeCursor = tfv.selection.end.coerceIn(0, value.length)
            tfv = TextFieldValue(value, androidx.compose.ui.text.TextRange(safeCursor))
        }
    }

    val handleTfvChange: (TextFieldValue) -> Unit = { next ->
        val textChanged = next.text != tfv.text
        tfv = next
        if (textChanged) {
            onValueChange(next.text)
        }
        kb.updateCallbacks(fieldId, next, { committed ->
            tfv = committed
            if (committed.text != value) {
                onValueChange(committed.text)
            }
        }, onEnter)
    }

    LaunchedEffect(autoFocusKeyboard) {
        if (autoFocusKeyboard) {
            softwareKeyboard?.hide()
            kb.attachField(
                fieldId = fieldId,
                value = tfv,
                singleLine = singleLine,
                preferredLayer = preferredLayer,
                onValueChange = { committed ->
                    tfv = committed
                    onValueChange(committed.text)
                },
                onEnter = onEnter
            )
        }
    }

    DisposableEffect(fieldId) {
        onDispose {
            kb.detachIfActive(fieldId)
        }
    }

    // Intercept platform IME so the Android system keyboard never opens while keeping caret & selection
    InterceptPlatformTextInput(
        interceptor = { _, _ ->
            softwareKeyboard?.hide()
            awaitCancellation()
        }
    ) {
        OutlinedTextField(
            value = tfv,
            onValueChange = handleTfvChange,
            label = label,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = modifier.onFocusChanged { focus ->
                if (focus.isFocused) {
                    softwareKeyboard?.hide()
                    kb.attachField(
                        fieldId = fieldId,
                        value = tfv,
                        singleLine = singleLine,
                        preferredLayer = preferredLayer,
                        onValueChange = { committed ->
                            tfv = committed
                            onValueChange(committed.text)
                        },
                        onEnter = onEnter
                    )
                }
            }
        )
    }
}

/**
 * Full-screen dialog wrapper that keeps the dialog card above the floating WordCraft keyboard
 * so the keyboard spans the full viewport width, stays draggable, and never gets clipped.
 */
@Composable
fun WordCraftModalDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidthDp: Int = 460,
    content: @Composable () -> Unit
) {
    val kb = LocalWordCraftKeyboard.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Dialog(
        onDismissRequest = {
            kb.hide()
            onDismissRequest()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x8A000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        kb.hide()
                        onDismissRequest()
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = if (kb.isOpen) (if (isLandscape) 12.dp else 310.dp) else 16.dp
                    ),
                contentAlignment = if (kb.isOpen && !isLandscape) Alignment.TopCenter else Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    modifier = modifier
                        .fillMaxWidth()
                        .widthIn(max = maxWidthDp.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    content()
                }
            }

            WordCraftKeyboardOverlay(
                controller = kb,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
fun WordCraftDialogLayout(
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            title()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            text()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dismissButton != null) {
                dismissButton()
                Spacer(Modifier.width(8.dp))
            }
            confirmButton()
        }
    }
}

/**
 * Floating transparent WordCraft Virtual Keyboard matching the standalone HTML design:
 * EN / Tamil / Hindi / Telugu + shifted matras + Symbols + Emojis + Suggestions + Opacity + Drag + Voice Typing.
 */
@Composable
fun WordCraftKeyboardOverlay(
    controller: WordCraftKeyboardController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var voiceFeedback by remember { mutableStateOf<String?>(null) }

    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }

    LaunchedEffect(isLandscape) {
        controller.resetPositionForOrientation(isLandscape)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceFeedback = null
            controller.toggleVoiceTyping(context) { msg -> voiceFeedback = msg }
        } else {
            voiceFeedback = "Microphone permission denied"
        }
    }

    val launchVoiceTyping: () -> Unit = {
        if (controller.isVoiceListening) {
            controller.stopVoiceTyping()
            voiceFeedback = null
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                voiceFeedback = null
                controller.toggleVoiceTyping(context) { msg -> voiceFeedback = msg }
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    AnimatedVisibility(
        visible = controller.isOpen,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        val rows = remember(controller.lang, controller.layer, controller.shifted) {
            WordCraftKeyboardData.activeRows(controller.lang, controller.layer, controller.shifted)
        }
        val keyHeight = if (isLandscape) 44.dp else 52.dp
        val maxUpPx = -(screenHeightPx * 0.58f)
        val maxDownPx = with(density) { 12.dp.toPx() }
        val maxXPx = (screenWidthPx * 0.25f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = if (isLandscape) 2.dp else 6.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            controller.offsetX.roundToInt(),
                            controller.offsetY.roundToInt()
                        )
                    }
                    .then(
                        if (isLandscape) Modifier.widthIn(max = 560.dp).fillMaxWidth(0.96f)
                        else Modifier.fillMaxWidth()
                    )
                    .shadow(16.dp, RoundedCornerShape(if (isLandscape) 14.dp else 12.dp))
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = if (isLandscape) 14.dp else 0.dp, bottomEnd = if (isLandscape) 14.dp else 0.dp))
                    .background(WcGlassBase.copy(alpha = controller.alpha))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = if (isLandscape) 14.dp else 0.dp, bottomEnd = if (isLandscape) 14.dp else 0.dp)
                    )
                    .padding(horizontal = 3.dp, vertical = 4.dp)
                    .testTag("wordcraft_keyboard"),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Drag handle pill centered above grip row
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isLandscape) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                controller.moveBy(
                                    dx = dragAmount.x,
                                    dy = dragAmount.y,
                                    allowHorizontal = isLandscape,
                                    maxYUp = maxUpPx,
                                    maxYDown = maxDownPx,
                                    maxX = maxXPx
                                )
                            }
                        }
                        .padding(top = 4.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.45f))
                    )
                }

                // Top Grip Bar (Draggable + Opacity Slider + Lang + Mic + Close)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(isLandscape) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                controller.moveBy(
                                    dx = dragAmount.x,
                                    dy = dragAmount.y,
                                    allowHorizontal = isLandscape,
                                    maxYUp = maxUpPx,
                                    maxYDown = maxDownPx,
                                    maxX = maxXPx
                                )
                            }
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Alpha",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Slider(
                            value = controller.alpha,
                            onValueChange = { controller.updateAlpha(it) },
                            valueRange = 0.15f..0.95f,
                            modifier = Modifier
                                .widthIn(min = 54.dp, max = 96.dp)
                                .weight(1f, fill = false)
                                .height(28.dp)
                                .testTag("wck_opacity_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = WcOrangePressed,
                                activeTrackColor = WcOrangePressed,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            )
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        // Language pill
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { controller.cycleLanguage() }
                                .testTag("wck_lang_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f)),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = controller.lang.label,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Voice typing mic pill
                        val isDictListening = controller.isVoiceListening
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { launchVoiceTyping() }
                                .testTag("wck_mic_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDictListening) WcVoiceRed else Color.White.copy(alpha = 0.22f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDictListening) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.38f)
                                ),
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = stringResource(R.string.cd_voice_typing),
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        // Close button
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { controller.hide() }
                                .testTag("wck_close_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Hide keyboard",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Voice Typing Live Bar
                val showVoiceBar = controller.isVoiceListening || voiceFeedback != null
                if (showVoiceBar) {
                    val pulseAlpha = if (controller.isVoiceListening) {
                        val inf = rememberInfiniteTransition(label = "wck_pulse")
                        val a by inf.animateFloat(
                            initialValue = 1f,
                            targetValue = 0.25f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(650),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "wck_pulse_alpha"
                        )
                        a
                    } else 1f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xEB0F172A))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(
                                    if (controller.isVoiceListening) Color(0xFFEF4444)
                                    else Color.White.copy(alpha = 0.35f)
                                )
                        )
                        Text(
                            text = voiceFeedback ?: controller.voiceStatus,
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (controller.isVoiceListening) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WcVoiceRed,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        controller.stopVoiceTyping()
                                        voiceFeedback = null
                                    }
                                    .testTag("wck_voice_stop_btn")
                            ) {
                                Text(
                                    text = "Stop",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        } else if (voiceFeedback != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { voiceFeedback = null }
                            ) {
                                Text(
                                    text = "OK",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Word Suggestions Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    controller.suggestions.forEach { word ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .widthIn(min = 64.dp, max = 160.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pressed) WcOrange.copy(alpha = 0.85f)
                                    else WcChipBase.copy(alpha = 0.68f)
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { controller.applySuggestion(word) }
                                )
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = word,
                                color = Color(0xFFF8FAFC),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Key Rows
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            row.forEach { rawKey ->
                                val isShift = rawKey == "SHIFT"
                                val isBksp = rawKey == "BKSP"
                                val is123 = rawKey == "123"
                                val isAbc = rawKey == "ABC"
                                val isEmoji = rawKey == "EMOJI"
                                val isSpace = rawKey == "SPACE"
                                val isEnter = rawKey == "ENTER"
                                val isFn = isShift || isBksp || is123 || isAbc || isEmoji

                                val keyWeight = when {
                                    isSpace -> 4.5f
                                    isEnter -> 1.85f
                                    isFn -> 1.45f
                                    else -> 1f
                                }

                                val displayLabel = when {
                                    isShift -> if (controller.lang == WcLang.EN) "⇧" else "More"
                                    isBksp -> "⌫"
                                    is123 -> "123"
                                    isAbc -> if (controller.lang == WcLang.EN) "ABC" else controller.lang.label
                                    isEmoji -> "😊"
                                    isSpace -> controller.lang.label
                                    isEnter -> "↵"
                                    controller.layer == WcLayer.ABC && controller.lang == WcLang.EN && !controller.shifted ->
                                        rawKey.lowercase()
                                    else -> rawKey
                                }

                                val fontSize = when {
                                    isSpace -> 16.sp
                                    isShift && controller.lang != WcLang.EN -> 13.sp
                                    isAbc && controller.lang != WcLang.EN -> 13.sp
                                    isFn -> 19.sp
                                    isEnter -> 20.sp
                                    controller.lang != WcLang.EN && controller.layer == WcLayer.ABC -> 20.sp
                                    else -> 24.sp
                                }

                                val interaction = remember { MutableInteractionSource() }
                                val pressed by interaction.collectIsPressedAsState()
                                val keyBg = when {
                                    pressed -> WcOrangePressed.copy(alpha = 0.78f)
                                    isShift && controller.shifted -> WcOrange.copy(alpha = 0.85f)
                                    isEnter -> WcEnterKeyBase.copy(alpha = 0.52f)
                                    isFn -> WcFnKeyBase.copy(alpha = 0.66f)
                                    else -> WcKeyBase.copy(alpha = 0.58f)
                                }
                                val borderColor = if (isShift && controller.shifted) {
                                    WcOrangeBorder
                                } else {
                                    Color.White.copy(alpha = 0.18f)
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(keyWeight)
                                        .height(keyHeight)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(keyBg)
                                        .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { controller.onKeyTap(displayLabelKey(rawKey, displayLabel)) }
                                        )
                                        .testTag("wck_key_${rawKey.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayLabel,
                                        color = if (isSpace) Color.White.copy(alpha = 0.9f) else Color.White,
                                        fontSize = fontSize,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun displayLabelKey(rawKey: String, displayLabel: String): String {
    return when (rawKey) {
        "SHIFT", "BKSP", "123", "ABC", "EMOJI", "SPACE", "ENTER" -> rawKey
        else -> displayLabel
    }
}
