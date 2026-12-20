package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import java.awt.Cursor
import java.io.IOException
import kotlinx.coroutines.*

@Composable
fun Workspace.ObserveAdb() {
    LaunchedEffect(Unit) {
        while (isActive) {
            val adb = try {
                client ?: withContext(Dispatchers.IO) { findAdb()?.let(::AdbClient) }
            } catch (e: IOException) {
                scanMessage = "Cannot prepare bundled ADB. Set ADB_PATH or check cache permissions."
                delay(5000)
                continue
            }
            client = adb
            if (adb == null) {
                scanMessage = "No ADB for this platform. Set ADB_PATH to your ADB executable."
            } else {
                try {
                    val found = adb.devices()
                    scanMessage = "No devices found. Connect a device and enable USB debugging."
                    updateDevices(found)
                } catch (e: IOException) {
                    scanMessage = "ADB scan failed: ${e.message}"
                    updateDevices(emptyList())
                    client = null
                }
            }
            delay(2000)
        }
    }
    LaunchedEffect(client, generation, page == 2, packageRefresh) {
        val adb = client ?: return@LaunchedEffect
        val target = active?.takeIf { it.online } ?: return@LaunchedEffect
        if (page != 2 && packages != null) return@LaunchedEffect
        val epoch = generation
        packageError = false
        loadingApps = page == 2
        try {
            val index = adb.packageIndex(target.serial, labels = page == 2)
            if (generation == epoch) packages = index
        } catch (_: IOException) {
            if (generation == epoch) packageError = true
        } finally {
            if (generation == epoch) loadingApps = false
        }
    }
    LaunchedEffect(client, generation) {
        val adb = client ?: return@LaunchedEffect
        val target = active?.takeIf { it.online } ?: return@LaunchedEffect
        val epoch = generation
        while (isActive && generation == epoch) {
            streamMessage = "Starting Logcat…"
            try {
                adb.stream(target.serial, lastId > 0) { append(epoch, it) }
                if (generation == epoch) streamMessage = "Log stream interrupted. Retrying…"
            } catch (e: IOException) {
                if (generation == epoch) streamMessage = "Retrying: ${e.message}"
            }
            delay(2000)
        }
    }
}

@Composable
fun Workspace.DeviceSelector() {
    val found = discovered
    val options = found.map { "${it.name}  ·  ${it.status}" } + "Auto-detect via ADB"
    Menu(options, { index ->
        select(found.getOrNull(index) ?: found.firstOrNull { it.online } ?: found.firstOrNull())
    }) { open ->
        Row(
            Modifier.widthIn(max = 285.dp)
                .height(33.dp)
                .background(bg, round)
                .border(1.dp, line, round)
                .clickable { open() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Dot(if (active?.online == true) green else amber)
            Label(active?.name ?: "Select device", mod = Modifier.weight(1f))
            Icon(Icons.Outlined.KeyboardArrowDown, "Select device", Modifier.size(16.dp))
        }
    }
}

@Composable
fun SplitHandle(vertical: Boolean, move: (Dp) -> Unit) {
    val density = LocalDensity.current
    val interactions = remember { MutableInteractionSource() }
    val hover by interactions.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    val cursor = if (vertical) Cursor.E_RESIZE_CURSOR else Cursor.S_RESIZE_CURSOR
    val onMove by rememberUpdatedState(move)
    val area =
        if (vertical) Modifier.fillMaxHeight().width(8.dp) else Modifier.fillMaxWidth().height(8.dp)
    val stroke =
        if (vertical) Modifier.fillMaxHeight().width(2.dp) else Modifier.fillMaxWidth().height(2.dp)
    Box(
        area
            .background(panel)
            .hoverable(interactions)
            .pointerHoverIcon(PointerIcon(Cursor(cursor)))
            .pointerInput(vertical, density) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    dragging = true
                    try {
                        drag(down.id) { change ->
                            val distance = change.positionChange()
                            val pixels = if (vertical) distance.x else distance.y
                            change.consume()
                            onMove(with(density) { pixels.toDp() })
                        }
                    } finally {
                        dragging = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(stroke.background(if (hover || dragging) accent else line))
    }
}
