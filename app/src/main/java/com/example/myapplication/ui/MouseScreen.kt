package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.myapplication.R
import com.example.myapplication.model.ConnectionState
import com.example.myapplication.viewmodel.ControlViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MouseScreen(viewModel: ControlViewModel, onNavigateBack: () -> Unit) {
    val connectionState by viewModel.connectionState.collectAsState()
    val missingTools by viewModel.missingInputTools.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val retryLabel = stringResource(R.string.retry)
    val controlsEnabled = connectionState !is ConnectionState.Connecting &&
        connectionState !is ConnectionState.NotConfigured
    val toolsReady = missingTools?.isEmpty() != false
    val inputEnabled = controlsEnabled && toolsReady

    var showKeyboard by rememberSaveable { mutableStateOf(false) }
    var keyboardText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.refreshInputTools()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collectLatest { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.retry != null) retryLabel else null,
                withDismissAction = true,
                duration = if (event.isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.retry?.invoke()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mouse_and_keyboard)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshInputTools() },
                        enabled = controlsEnabled
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.refresh_status)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (connectionState is ConnectionState.NotConfigured) {
                Text(
                    text = stringResource(R.string.configure_ssh_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!missingTools.isNullOrEmpty()) {
                MissingToolsCard(missingTools.orEmpty())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MouseActionButton(
                    label = stringResource(R.string.right_click),
                    icon = Icons.Default.Mouse,
                    onClick = { viewModel.clickMouse("right") },
                    enabled = inputEnabled,
                    modifier = Modifier.weight(1f)
                )
                MouseActionButton(
                    label = stringResource(R.string.left_click),
                    icon = Icons.Default.AdsClick,
                    onClick = { viewModel.clickMouse("left") },
                    enabled = inputEnabled,
                    modifier = Modifier.weight(1f)
                )
                MouseActionButton(
                    label = stringResource(R.string.keyboard),
                    icon = Icons.Default.Keyboard,
                    onClick = {
                        showKeyboard = !showKeyboard
                        keyboardText = ""
                    },
                    enabled = inputEnabled,
                    selected = showKeyboard,
                    modifier = Modifier.weight(1f)
                )
            }

            if (showKeyboard) {
                KeyboardPanel(
                    value = keyboardText,
                    onValueChange = { newText ->
                        val edit = computeTextEdit(keyboardText, newText)
                        if (edit.backspaces > 0 || edit.insert.isNotEmpty()) {
                            viewModel.sendTextEdit(edit.backspaces, edit.insert)
                        }
                        keyboardText = newText
                    },
                    onSpecialKey = { key ->
                        if (key == "BackSpace" && keyboardText.isNotEmpty()) {
                            // Remove the last character in the field so the normal
                            // diff path sends exactly one backspace to the PC.
                            val cut = keyboardText.offsetByCodePoints(keyboardText.length, -1)
                            val newText = keyboardText.substring(0, cut)
                            val edit = computeTextEdit(keyboardText, newText)
                            viewModel.sendTextEdit(edit.backspaces, edit.insert)
                            keyboardText = newText
                        } else {
                            viewModel.pressKey(key)
                        }
                    },
                    onClose = {
                        showKeyboard = false
                        keyboardText = ""
                    },
                    enabled = inputEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                Touchpad(
                    enabled = inputEnabled,
                    onMove = { dx, dy -> viewModel.movePointer(dx, dy) },
                    onScroll = { dx, dy -> viewModel.scrollPointer(dy, dx) },
                    onClick = { viewModel.clickMouse(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                Text(
                    text = stringResource(R.string.mouse_pad_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MissingToolsCard(tools: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = stringResource(R.string.input_tools_missing_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = stringResource(
                        R.string.input_tools_missing_message,
                        tools.joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.input_tools_install_command),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun MouseActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(72.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        colors = if (selected) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            ButtonDefaults.filledTonalButtonColors()
        }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        }
    }
}

/**
 * Touchpad surface:
 *  - one finger drag: move pointer
 *  - two finger drag: scroll (natural direction)
 *  - tap / two-finger tap: left / right click
 */
@Composable
private fun Touchpad(
    enabled: Boolean,
    onMove: (dx: Float, dy: Float) -> Unit,
    onScroll: (dx: Float, dy: Float) -> Unit,
    onClick: (button: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(surfaceColor)
            .border(1.dp, borderColor, RoundedCornerShape(28.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var pointerCount = 1
                    var maxPointers = 1
                    var lastCentroid = firstDown.position
                    var totalTravel = 0f
                    var lastUptime = firstDown.uptimeMillis
                    var endedCleanly = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            endedCleanly = true
                            break
                        }
                        lastUptime = event.changes.firstOrNull()?.uptimeMillis ?: lastUptime
                        val count = pressed.size
                        if (count != pointerCount) {
                            // Fingers were added or removed; re-anchor the
                            // centroid so the pointer does not jump.
                            pointerCount = count
                            maxPointers = maxOf(maxPointers, count)
                            lastCentroid = centroidOf(pressed)
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val current = centroidOf(pressed)
                        val delta = current - lastCentroid
                        lastCentroid = current
                        if (count >= 2) {
                            // Negate for natural scrolling: dragging fingers down
                            // moves the content down (= wheel up).
                            onScroll(-delta.x, -delta.y)
                        } else {
                            onMove(delta.x, delta.y)
                        }
                        totalTravel += delta.getDistance()
                        event.changes.forEach { it.consume() }
                    }

                    val isTap = endedCleanly &&
                        totalTravel <= viewConfiguration.touchSlop &&
                        lastUptime - firstDown.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                    if (isTap) {
                        onClick(if (maxPointers >= 2) "right" else "left")
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                Icons.Default.TouchApp,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.55f),
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.mouse_pad_title),
                style = MaterialTheme.typography.titleMedium,
                color = contentColor
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.mouse_pad_gestures),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun centroidOf(changes: List<PointerInputChange>): Offset {
    var sum = Offset.Zero
    for (change in changes) {
        sum += change.position
    }
    return sum / changes.size.toFloat()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KeyboardPanel(
    value: String,
    onValueChange: (String) -> Unit,
    onSpecialKey: (String) -> Unit,
    onClose: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        // Give the text field a frame to attach before requesting focus.
        delay(120)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.keyboard_panel_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    keyboardController?.hide()
                    onClose()
                }) {
                    Text(stringResource(R.string.close))
                }
            }

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text(stringResource(R.string.keyboard_input_label)) },
                placeholder = { Text(stringResource(R.string.keyboard_input_placeholder)) },
                minLines = 3,
                maxLines = 5
            )

            Text(
                text = stringResource(R.string.keyboard_panel_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpecialKeyButton("⌫", "BackSpace", enabled, onSpecialKey)
                SpecialKeyButton(stringResource(R.string.key_tab), "Tab", enabled, onSpecialKey)
                SpecialKeyButton(stringResource(R.string.key_enter), "Return", enabled, onSpecialKey)
                SpecialKeyButton(stringResource(R.string.key_esc), "Escape", enabled, onSpecialKey)
                SpecialKeyButton("←", "Left", enabled, onSpecialKey)
                SpecialKeyButton("↑", "Up", enabled, onSpecialKey)
                SpecialKeyButton("↓", "Down", enabled, onSpecialKey)
                SpecialKeyButton("→", "Right", enabled, onSpecialKey)
                SpecialKeyButton(stringResource(R.string.key_home), "Home", enabled, onSpecialKey)
                SpecialKeyButton(stringResource(R.string.key_end), "End", enabled, onSpecialKey)
            }
        }
    }
}

@Composable
private fun SpecialKeyButton(
    label: String,
    keysym: String,
    enabled: Boolean,
    onSpecialKey: (String) -> Unit
) {
    FilledTonalButton(
        onClick = { onSpecialKey(keysym) },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label)
    }
}

private data class TextEdit(val backspaces: Int, val insert: String)

/**
 * Turns a text field change into the minimal sequence of PC key events. Fast
 * path: appending or deleting at the end. Anything else (mid-string edit, IME
 * replacement, paste) is reduced to deleting the differing middle then typing
 * the replacement.
 */
private fun computeTextEdit(old: String, new: String): TextEdit {
    if (old == new) return TextEdit(0, "")
    val prefix = commonPrefixLength(old, new)
    if (prefix == old.length) {
        return TextEdit(0, new.substring(prefix))
    }
    if (prefix == new.length) {
        return TextEdit(countCodePoints(old, prefix, old.length), "")
    }
    var suffix = 0
    val maxSuffix = minOf(old.length - prefix, new.length - prefix)
    while (suffix < maxSuffix &&
        old[old.length - 1 - suffix] == new[new.length - 1 - suffix]
    ) {
        suffix++
    }
    val removed = old.substring(prefix, old.length - suffix)
    val insert = new.substring(prefix, new.length - suffix)
    return TextEdit(
        backspaces = removed.codePointCount(0, removed.length),
        insert = insert
    )
}

private fun commonPrefixLength(a: String, b: String): Int {
    val limit = minOf(a.length, b.length)
    var i = 0
    while (i < limit && a[i] == b[i]) i++
    return i
}

private fun countCodePoints(text: String, start: Int, end: Int): Int {
    if (end <= start) return 0
    return text.substring(start, end).codePointCount(0, end - start)
}
