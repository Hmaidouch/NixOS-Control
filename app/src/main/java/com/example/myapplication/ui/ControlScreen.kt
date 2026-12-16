package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.myapplication.model.ConnectionState
import com.example.myapplication.model.CustomAction
import com.example.myapplication.viewmodel.ControlViewModel
import kotlinx.coroutines.flow.collect
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(viewModel: ControlViewModel, onNavigateToSettings: () -> Unit) {
    val connectionState by viewModel.connectionState.collectAsState()
    val actions by viewModel.actions.collectAsState()
    val volumePercent by viewModel.volumePercent.collectAsState()
    val isSettingVolume by viewModel.isSettingVolume.collectAsState()
    val firefoxRunning by viewModel.firefoxRunning.collectAsState()
    val firefoxBusy by viewModel.firefoxBusy.collectAsState()
    var actionToConfirm by remember { mutableStateOf<CustomAction?>(null) }
    var volumeSliderValue by remember { mutableFloatStateOf(volumePercent.toFloat()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val controlsEnabled = connectionState !is ConnectionState.Connecting &&
        connectionState !is ConnectionState.NotConfigured

    LaunchedEffect(Unit) {
        viewModel.refreshVolume()
        viewModel.refreshFirefoxStatus()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.retry != null) "Retry" else null,
                withDismissAction = true,
                duration = if (event.isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.retry?.invoke()
            }
        }
    }

    LaunchedEffect(volumePercent, isSettingVolume) {
        if (!isSettingVolume) {
            volumeSliderValue = volumePercent.toFloat()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("NixOS Control") },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.refreshVolume()
                            viewModel.refreshFirefoxStatus()
                        },
                        enabled = controlsEnabled
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh status")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ConnectionStatus(connectionState)

            if (connectionState is ConnectionState.NotConfigured) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "Configure SSH in Settings to connect.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onNavigateToSettings) {
                        Text("Open Settings")
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Volume", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.weight(1f))
                        Text("${volumeSliderValue.roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = volumeSliderValue,
                        onValueChange = {
                            volumeSliderValue = it
                            viewModel.onVolumeChange(it)
                        },
                        onValueChangeFinished = { viewModel.commitVolume(volumeSliderValue) },
                        valueRange = 0f..100f,
                        enabled = controlsEnabled && !isSettingVolume
                    )
                    Text(
                        text = if (isSettingVolume) "Applying volume..." else "Drag to adjust volume (uses wpctl)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FirefoxToggleCard(
                running = firefoxRunning,
                busy = firefoxBusy,
                enabled = controlsEnabled,
                onClick = { viewModel.toggleFirefox() },
                onRefresh = { viewModel.refreshFirefoxStatus() }
            )

            Text(
                text = "Custom Buttons",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(actions, key = { it.id }) { action ->
                    ActionButton(
                        title = action.name,
                        icon = getIconForName(action.iconName),
                        color = getActionColor(action.colorName),
                        onClick = {
                            if (action.requiresConfirmation) {
                                actionToConfirm = action
                            } else {
                                viewModel.executeAction(action)
                            }
                        },
                        enabled = controlsEnabled
                    )
                }
            }

        }
    }

    actionToConfirm?.let { action ->
        AlertDialog(
            onDismissRequest = { actionToConfirm = null },
            title = { Text("${action.name}?") },
            text = { Text("Are you sure you want to execute this action?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.executeAction(action)
                    actionToConfirm = null
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { actionToConfirm = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirefoxToggleCard(
    running: Boolean?,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val dotColor = when (running) {
        true -> Color(0xFF16A34A)
        false -> Color(0xFFDC2626)
        null -> MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Card(
            onClick = onClick,
            enabled = enabled && !busy,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Language, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Firefox Network", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (running) {
                            true -> "Tap to turn off"
                            false -> "Tap to turn on"
                            null -> "Tap to check status"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = when (running) {
                            true -> "ON"
                            false -> "OFF"
                            null -> "Unknown"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = dotColor
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = enabled && !busy
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Firefox status")
                }
            }
        }
        // Status dot overlapping the top edge of the card.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-7).dp)
                .size(14.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
        )
    }
}

@Composable
fun ConnectionStatus(state: ConnectionState) {
    val statusText = when (state) {
        is ConnectionState.Idle -> "Disconnected"
        is ConnectionState.NotConfigured -> "Not configured"
        is ConnectionState.Connecting -> "Connecting..."
        is ConnectionState.Connected -> "Connected"
        is ConnectionState.Error -> "Error"
    }
    Text(
        text = "Status: $statusText",
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(bottom = 16.dp)
    )
}

@Composable
fun ActionButton(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    enabled: Boolean
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp), // Slightly shorter for grid
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color.White
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                title, 
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}
