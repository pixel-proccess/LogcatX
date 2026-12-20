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
    var client by remember { mutableStateOf<AdbClient?>(null) }
    LaunchedEffect(Unit) {
        while (isActive) {
            val adb = client ?: withContext(Dispatchers.IO) { findAdb()?.let(::AdbClient) }
            client = adb
            if (adb == null) {
                scanMessage = "未找到 ADB，请配置 ADB_PATH 或 Android SDK"
            } else {
                try {
                    val found = adb.devices()
                    scanMessage = "未检测到设备，请连接手机并开启 USB 调试"
                    updateDevices(found)
                } catch (e: IOException) {
                    scanMessage = "ADB 检测失败：${e.message}"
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
            streamMessage = "正在启动 Logcat…"
            try {
                adb.stream(target.serial, lastId > 0) { append(epoch, it) }
                if (generation == epoch) streamMessage = "日志流中断，正在重试"
            } catch (e: IOException) {
                if (generation == epoch) streamMessage = "正在重试：${e.message}"
            }
            delay(2000)
        }
    }
}

@Composable
fun Workspace.DeviceSelector() {
    val found = discovered
    val options =
        found.map { "${it.name}  ·  ${it.status}" } +
            listOf("ADB 自动检测") +
            devices.map { "演示 · $it" }
    Menu(
        options,
        { index ->
            when {
                index < found.size -> select(found[index])
                index == found.size ->
                    select(found.firstOrNull { it.online } ?: found.firstOrNull())
                else -> select(null, index - found.size - 1)
            }
        },
    ) { open ->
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
            Dot(if (demoMode || active?.online == true) green else amber)
            Label(active?.name ?: if (demoMode) title else "选择设备", mod = Modifier.weight(1f))
            Icon(Icons.Outlined.KeyboardArrowDown, "选择设备", Modifier.size(16.dp))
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
