package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class FileBrowserState(initial: DeviceDir = DeviceDir()) {
    var dir by mutableStateOf(initial)
    var refresh by mutableIntStateOf(0)
    var fallback = initial.cache?.external == false
}

class FileTransfer(val serial: String, val browser: FileBrowserState, val entry: DeviceFile?) {
    val dir = browser.dir
    var conflict by mutableStateOf("")
    val overwrite = CompletableDeferred<Boolean>()
}

@Composable
fun Workspace.FileTransfers() {
    val task = transfer ?: return
    if (task.conflict.isNotEmpty()) {
        DarkDialog("确认覆盖", 460, 155, { task.overwrite.complete(false) }) {
            Label("设备中已存在同名文件", mod = Modifier.padding(12.dp))
            Bar(48) {
                Label(task.conflict, amber, mod = Modifier.weight(1f))
                Tool(Icons.Outlined.Check, "覆盖", true) { task.overwrite.complete(true) }
            }
        }
    }
    LaunchedEffect(task) {
        try {
            val adb = AdbClient(findAdb() ?: error("未找到 ADB"))
            val entry = task.entry
            if (entry == null) {
                val file = chooseLocal("上传到 · ${task.dir.path}") ?: return@LaunchedEffect
                val existing = adb.listDirectory(task.serial,task.dir).find { it.name == file.name }
                if (existing != null) {
                    check(existing.regular) { "同名目录或链接已存在" }
                    task.conflict = file.name
                    if (!task.overwrite.await()) return@LaunchedEffect
                    task.conflict = ""
                }
                adb.uploadFile(task.serial,task.dir,file,existing != null)
                task.browser.refresh++
                notice = "上传完成 · ${file.name}"
            } else {
                val file = chooseLocal("下载文件",entry.name) ?: return@LaunchedEffect
                adb.downloadFile(task.serial,task.dir,entry,file,replace = true)
                notice = "下载完成 · ${file.path}"
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            notice = "传输失败 · ${e.message}"
        } finally {
            if (transfer === task) transfer = null
        }
    }
}

private val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
private fun fileSize(bytes: Long) = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1048576 -> "%.1f KiB".format(bytes / 1024.0)
    else -> "%.1f MiB".format(bytes / 1048576.0)
}

@Composable
fun Workspace.RemoteFiles() {
    val serial = active?.takeIf { it.online }?.serial
    if (serial == null) {
        Label("请选择已授权的设备", muted, mod = Modifier.padding(16.dp))
        return
    }
    val browser = fileBrowser
    val dir = browser.dir
    val cache = dir.cache
    var path by remember(browser,dir) { mutableStateOf(dir.path) }
    fun go() {
        val target = path.trimEnd('/').ifEmpty { "/" }
        try {
            if (target != dir.path) browser.dir = DeviceDir(target)
            path = target
        } catch (_: IllegalArgumentException) { notice = "请输入有效的绝对路径" }
    }
    key(browser, dir, browser.refresh) {
        var entries by remember { mutableStateOf<List<DeviceFile>?>(null) }
        var error by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf<DeviceFile?>(null) }
        LaunchedEffect(Unit) {
            try {
                val adb = AdbClient(findAdb() ?: error("未找到 ADB"))
                entries = adb.listDirectory(serial,dir)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (cache != null && !cache.external && browser.fallback && browser.dir == dir) {
                    notice = "内部缓存不可读，已切换到外部缓存"
                    browser.dir = DeviceDir.cache(cache.app,true)
                } else error = when {
                    e.message?.contains("No such file") == true -> "目录不存在或尚未创建"
                    cache?.external == false -> "内部缓存不可读，请检查应用是否允许调试"
                    else -> "无法读取目录 · ${e.message}"
                }
            } finally { browser.fallback = false }
        }
        Bar(46) {
            Tool(Icons.Outlined.Home,"共享存储") { browser.dir = DeviceDir() }
            dir.parent?.let { parent -> Tool(Icons.Outlined.ArrowUpward,"上一级") { browser.dir = parent } }
            if (cache != null) {
                Tool(Icons.Outlined.Lock,"内部缓存",on = !cache.external) { browser.dir = DeviceDir.cache(cache.app,false) }
                Tool(Icons.Outlined.SdStorage,"外部缓存",on = cache.external) { browser.dir = DeviceDir.cache(cache.app,true) }
            }
            PathField(path, { path = it }, ::go)
            Tool(Icons.Outlined.ArrowForward,"前往",action = ::go)
            Tool(Icons.Outlined.Refresh,"刷新") { path = dir.path; browser.refresh++ }
            if (transfer == null && entries != null && path == dir.path) {
                Tool(Icons.Outlined.FileUpload,"上传文件") { transfer = FileTransfer(serial,browser,null) }
                selected?.let { file ->
                    Tool(Icons.Outlined.FileDownload,"下载所选文件") { transfer = FileTransfer(serial,browser,file) }
                }
            }
        }
        Bar(33) {
            Label("名称", muted, mod = Modifier.weight(1f))
            Label("大小", muted, mod = Modifier.width(90.dp))
            Label("修改时间", muted, mod = Modifier.width(179.dp))
        }
        if (entries.isNullOrEmpty()) {
            Label(error.ifBlank { if (entries == null) "读取中…" else "目录为空" },
                if (error.isEmpty()) muted else amber, mod = Modifier.padding(16.dp))
        } else {
            val scroll = rememberLazyListState()
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), state = scroll) {
                    items(entries.orEmpty(), key = { it.name }) { file ->
                        Row(Modifier.fillMaxWidth().height(39.dp).background(if (selected == file) activeColor else bg)
                            .clickable {
                                when {
                                    file.directory -> browser.dir = dir.child(file.name)
                                    file.regular -> selected = if (selected == file) null else file
                                    else -> notice = "不支持传输链接或特殊文件"
                                }
                            }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(when {
                                file.directory -> Icons.Outlined.Folder
                                file.regular -> Icons.Outlined.Description
                                else -> Icons.Outlined.Link
                            }, null, Modifier.size(18.dp), if (file.directory) accent else muted)
                            Box(Modifier.weight(1f)) { Hint(file.name) { Label(file.name) } }
                            Label(if (file.regular) fileSize(file.size) else "—", muted, 12, mod = Modifier.width(90.dp))
                            Label(timestamp.format(Instant.ofEpochSecond(file.modified)), muted, 12, mod = Modifier.width(142.dp))
                            Box(Modifier.width(31.dp)) {
                                if (file.regular && transfer == null) Tool(Icons.Outlined.FileDownload,"下载") {
                                    transfer = FileTransfer(serial,browser,file)
                                }
                            }
                        }
                        Divider(color = line)
                    }
                }
                VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}
