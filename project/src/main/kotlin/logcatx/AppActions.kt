package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import kotlinx.coroutines.*

enum class AppAction(val title: String) {
    CACHE("缓存目录"), PERMISSIONS("权限清单"), EXPORT("导出 APK")
}

data class AppRequest(val app: InstalledApp, val action: AppAction, val serial: String)

@Composable
fun Workspace.AppActions() {
    val request = appRequest ?: return
    val app = request.app
    val client = remember(request) { findAdb()?.let(::AdbClient) }
    if (request.action == AppAction.EXPORT) {
        LaunchedEffect(request) {
            try {
                val adb = client ?: throw IOException("未找到 ADB")
                val paths = adb.apkPaths(request.serial, app)
                val ext = if (paths.size > 1) ".zip" else ".apk"
                val file = chooseLocal("导出 APK", app.packageName + ext, ext) ?: return@LaunchedEffect
                ensureActive()
                exporting = true
                adb.exportApks(request.serial, paths, file)
                notice = "已导出 ${paths.size} 个 APK · ${file.name}"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                notice = "导出失败：${e.message}"
            } finally {
                if (appRequest === request) {
                    exporting = false
                    appRequest = null
                }
            }
        }
        return
    }
    key(request) {
        DarkDialog("权限清单 · ${app.packageName}", 710, 535, { appRequest = null }) {
            Bar(44) {
                KindIcon(app.kind)
                Label(app.label.ifBlank { app.packageName }, accent, bold = true)
                Label(app.packageName, muted, mod = Modifier.weight(1f))
            }
            if (client == null) Label("未找到 ADB") else Permissions(request, client)
        }
    }
}

@Composable
private fun Permissions(request: AppRequest, client: AdbClient) {
    var items by remember { mutableStateOf(request.app.permissions) }
    var error by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (items == null) try {
            items = client.declaredPermissions(request.serial, request.app)
        } catch (_: IOException) {
            error = true
        }
    }
    val all = items
    if (all.isNullOrEmpty()) {
        Label(when {
            error -> "设备未返回权限清单"
            all == null -> "读取中…"
            else -> "应用未声明权限"
        }, muted, mod = Modifier.padding(16.dp))
        return
    }
    val matches = all.filter { it.name.contains(query.trim(), true) }
    Bar(45) {
        Icon(Icons.Outlined.Search, "搜索权限", Modifier.size(18.dp), muted)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Label("搜索权限", muted)
            BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = fg, fontSize = 13.sp), cursorBrush = SolidColor(accent))
        }
        Label("${matches.size} / ${all.size}", muted)
    }
    if (matches.isEmpty()) Label("没有匹配的权限", muted, mod = Modifier.padding(14.dp))
    key(query) {
        ScrollList(matches) { permission ->
            Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val (label, color) = when (permission.granted) {
                    true -> "已授予" to green
                    false -> "未授予" to amber
                    null -> "未知" to muted
                }
                Dot(color)
                Box(Modifier.weight(1f)) {
                    SelectionContainer { Text(permission.name, color = fg, fontSize = 13.sp) }
                }
                Label(label, color, 12)
            }
        }
    }
}

@Composable
private fun <T> ScrollList(entries: List<T>, row: @Composable (T) -> Unit) {
    val scroll = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = scroll) {
            items(entries) { value ->
                row(value)
                Divider(color = line)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}
