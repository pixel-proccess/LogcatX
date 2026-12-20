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
        DarkDialog("Confirm overwrite", 460, 155, { task.overwrite.complete(false) }) {
            Label("A file with this name already exists on the device", mod = Modifier.padding(12.dp))
            Bar(48) {
                Label(task.conflict, amber, mod = Modifier.weight(1f))
                Tool(Icons.Outlined.Check, "Overwrite", true) { task.overwrite.complete(true) }
            }
        }
    }
    LaunchedEffect(task) {
        try {
            val adb = AdbClient(findAdb() ?: error("ADB not found"))
            val entry = task.entry
            if (entry == null) {
                val file = chooseLocal("Upload to · ${task.dir.path}") ?: return@LaunchedEffect
                val existing = adb.listDirectory(task.serial,task.dir).find { it.name == file.name }
                if (existing != null) {
                    check(existing.regular) { "A folder or link with this name already exists" }
                    task.conflict = file.name
                    if (!task.overwrite.await()) return@LaunchedEffect
                    task.conflict = ""
                }
                adb.uploadFile(task.serial,task.dir,file,existing != null)
                task.browser.refresh++
                notice = "Uploaded · ${file.name}"
            } else {
                val file = chooseLocal("Download file",entry.name) ?: return@LaunchedEffect
                adb.downloadFile(task.serial,task.dir,entry,file,replace = true)
                notice = "Downloaded · ${file.path}"
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            notice = "Transfer failed · ${e.message}"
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
        Label("Select an authorized device", muted, mod = Modifier.padding(16.dp))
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
        } catch (_: IllegalArgumentException) { notice = "Enter a valid absolute path" }
    }
    key(browser, dir, browser.refresh) {
        var entries by remember { mutableStateOf<List<DeviceFile>?>(null) }
        var error by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf<DeviceFile?>(null) }
        LaunchedEffect(Unit) {
            try {
                val adb = AdbClient(findAdb() ?: error("ADB not found"))
                entries = adb.listDirectory(serial,dir)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (cache != null && !cache.external && browser.fallback && browser.dir == dir) {
                    notice = "Internal cache unavailable. Switched to external cache."
                    browser.dir = DeviceDir.cache(cache.app,true)
                } else error = when {
                    e.message?.contains("No such file") == true -> "Folder does not exist"
                    cache?.external == false -> "Cannot read internal cache. Check whether the app is debuggable."
                    else -> "Cannot read folder · ${e.message}"
                }
            } finally { browser.fallback = false }
        }
        Bar(46) {
            Tool(Icons.Outlined.Home,"Shared storage") { browser.dir = DeviceDir() }
            dir.parent?.let { parent -> Tool(Icons.Outlined.ArrowUpward,"Up one level") { browser.dir = parent } }
            if (cache != null) {
                Tool(Icons.Outlined.Lock,"Internal cache",on = !cache.external) { browser.dir = DeviceDir.cache(cache.app,false) }
                Tool(Icons.Outlined.SdStorage,"External cache",on = cache.external) { browser.dir = DeviceDir.cache(cache.app,true) }
            }
            PathField(path, { path = it }, ::go)
            Tool(Icons.Outlined.ArrowForward,"Go",action = ::go)
            Tool(Icons.Outlined.Refresh,"Refresh") { path = dir.path; browser.refresh++ }
            if (transfer == null && entries != null && path == dir.path) {
                Tool(Icons.Outlined.FileUpload,"Upload file") { transfer = FileTransfer(serial,browser,null) }
                selected?.let { file ->
                    Tool(Icons.Outlined.FileDownload,"Download selected file") { transfer = FileTransfer(serial,browser,file) }
                }
            }
        }
        Bar(33) {
            Label("Name", muted, mod = Modifier.weight(1f))
            Label("Size", muted, mod = Modifier.width(90.dp))
            Label("Modified", muted, mod = Modifier.width(179.dp))
        }
        if (entries.isNullOrEmpty()) {
            Label(error.ifBlank { if (entries == null) "Loading…" else "Empty folder" },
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
                                    else -> notice = "Links and special files cannot be transferred"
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
                                if (file.regular && transfer == null) Tool(Icons.Outlined.FileDownload,"Download") {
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
