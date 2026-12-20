package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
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

class FileTransfer(val serial: String, val browser: FileBrowserState, val entry: DeviceFile?,
                   val dir: DeviceDir = browser.dir) {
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
            val adb = client ?: error("ADB unavailable")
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

private data class EditRequest(val item: DeviceFile, val deleting: Boolean)

@Composable
private fun Workspace.EditDialog(serial: String, dir: DeviceDir, request: EditRequest, finish: (Boolean) -> Unit) {
    val item = request.item
    val deleting = request.deleting
    val action = if (deleting) "Delete" else "Rename"
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(item.name) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun submit() {
        if (busy) return
        if (!deleting && (!validLeaf(name) || '"' in name || name == item.name)) {
            error = "Enter a different, valid name"
            return
        }
        busy = true
        scope.launch {
            try {
                val adb = client ?: error("ADB unavailable")
                adb.changeEntry(serial, dir, item, if (deleting) null else name)
                finish(true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = e.message?.takeIf { it.isNotBlank() } ?: "Operation failed. Check folder permissions."
                busy = false
            }
        }
    }
    DarkDialog("$action " + if (item.directory) "folder" else "file", 510, 243, { if (!busy) finish(false) }) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(dir.file(item.name), color = fg, fontSize = 13.sp)
            if (deleting) {
                Text(if (item.directory) "Permanently delete this folder and all its contents?"
                     else "Permanently delete this file?", color = red, fontSize = 14.sp)
            } else Row { PathField(name, { name = it; error = "" }, ::submit) }
            if (error.isNotBlank()) Text(error, color = amber, fontSize = 12.sp)
        }
        Bar(48) {
            Space()
            if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else {
                Tool(null, "Cancel") { finish(false) }
                Tool(if (deleting) Icons.Outlined.Delete else Icons.Outlined.Check, action, true, true, ::submit)
            }
        }
    }
}

@Composable
private fun Access(value: String, folder: Boolean) {
    val text = listOfNotNull(if ('r' in value) "Read" else null, if ('w' in value) "Write" else null,
        if ('x' in value) (if (folder) "Enter folder" else "Execute") else null)
    Hint(text.joinToString(" · ").ifBlank { "No access" }) {
        Text(value, color = when {
            'w' in value -> green
            'r' in value -> fg
            else -> amber
        }, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun FileMenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, click: () -> Unit) {
    DropdownMenuItem(click, Modifier.height(35.dp)) {
        Icon(icon, title, Modifier.size(17.dp), if (title == "Delete") red else muted)
        Spacer(Modifier.width(10.dp))
        Label(title)
    }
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
        var access by remember { mutableStateOf("") }
        var edit by remember { mutableStateOf<EditRequest?>(null) }
        var error by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf<DeviceFile?>(null) }
        LaunchedEffect(client) {
            val adb = client ?: return@LaunchedEffect
            try {
                val listing = adb.readDirectory(serial,dir)
                entries = listing.entries
                access = listing.access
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
        edit?.let { request ->
            EditDialog(serial, dir, request) { changed ->
                edit = null
                if (changed) {
                    browser.refresh++
                    notice = if (request.deleting) "Deleted · ${request.item.name}" else "Renamed · ${request.item.name}"
                }
            }
        }
        Bar(46) {
            Tool(Icons.Outlined.Home,"Device root") { browser.dir = DeviceDir(); path = "/" }
            Tool(Icons.Outlined.SdStorage,"Shared storage") { browser.dir = DeviceDir("/sdcard"); path = "/sdcard" }
            dir.parent?.let { parent -> Tool(Icons.Outlined.ArrowUpward,"Up one level") { browser.dir = parent } }
            if (cache != null) {
                Tool(Icons.Outlined.Lock,"Internal cache",on = !cache.external) { browser.dir = DeviceDir.cache(cache.app,false) }
                Tool(Icons.Outlined.SdStorage,"External cache",on = cache.external) { browser.dir = DeviceDir.cache(cache.app,true) }
            }
            PathField(path, { path = it }, ::go)
            if (access.isNotEmpty() && path == dir.path) Access(access, true)
            Tool(Icons.AutoMirrored.Outlined.ArrowForward,"Go",action = ::go)
            Tool(Icons.Outlined.Refresh,"Refresh") { path = dir.path; browser.refresh++ }
            if (transfer == null && entries != null && path == dir.path) {
                if ('w' in access) Tool(Icons.Outlined.FileUpload,"Upload file") { transfer = FileTransfer(serial,browser,null) }
                selected?.let { file ->
                    Tool(Icons.Outlined.FileDownload,"Download selected file") { transfer = FileTransfer(serial,browser,file) }
                }
            }
        }
        Bar(33) {
            Label("Name", muted, mod = Modifier.weight(1f))
            Label("Access", muted, mod = Modifier.width(70.dp))
            Label("Size", muted, mod = Modifier.width(90.dp))
            Label("Modified", muted, mod = Modifier.width(185.dp))
        }
        if (entries.isNullOrEmpty()) {
            Label(error.ifBlank { if (entries == null) "Loading…" else "Empty folder" },
                if (error.isEmpty()) muted else amber, mod = Modifier.padding(16.dp))
        } else {
            val scroll = rememberLazyListState()
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), state = scroll) {
                    items(entries.orEmpty(), key = { it.name }) { file ->
                        RemoteFileRow(serial, browser, file, access, selected == file, path == dir.path,
                            toggle = { selected = if (selected == file) null else file },
                            edit = { deleting -> edit = EditRequest(file, deleting) })
                        Divider(color = line)
                    }
                }
                VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun Workspace.RemoteFileRow(
    serial: String, browser: FileBrowserState, file: DeviceFile, access: String,
    selected: Boolean, actionsEnabled: Boolean, toggle: () -> Unit, edit: (Boolean) -> Unit,
) {
    val dir = browser.dir
    var menu by remember { mutableStateOf<DpOffset?>(null) }
    val density = LocalDensity.current
    val supported = '"' !in file.name
    val canUpload = file.directory && supported && 'w' in file.access && 'x' in file.access
    val canDownload = file.regular && supported && 'r' in file.access
    val canEdit = file.editable && 'w' in access
    Box {
        Row(Modifier.fillMaxWidth().height(39.dp).background(if (selected) activeColor else bg)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary && transfer == null && actionsEnabled) {
                    val pos = event.changes.first().position
                    menu = with(density) { DpOffset(pos.x.toDp(), pos.y.toDp() - 39.dp) }
                }
            }
            .clickable {
                when {
                    !supported -> notice = "This name contains an unsupported quote"
                    file.directory -> browser.dir = dir.child(file.name)
                    canDownload -> toggle()
                    file.regular -> notice = "Read permission denied"
                    else -> notice = "Links and special files cannot be transferred"
                }
            }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(when {
                file.link -> Icons.Outlined.Link
                file.directory -> Icons.Outlined.Folder
                file.regular -> Icons.Outlined.Description
                else -> Icons.Outlined.Link
            }, if (file.link) "Link" else if (file.directory) "Folder" else "File",
                Modifier.size(18.dp), if (file.directory) accent else muted)
            Box(Modifier.weight(1f)) { Hint(file.name) { Label(file.name) } }
            Box(Modifier.width(64.dp)) { Access(file.access, file.directory) }
            Label(if (file.regular) fileSize(file.size) else "—", muted, 12, mod = Modifier.width(90.dp))
            Label(timestamp.format(Instant.ofEpochSecond(file.modified)), muted, 12, mod = Modifier.width(142.dp))
            Box(Modifier.width(31.dp)) {
                if (canDownload && transfer == null && actionsEnabled) Tool(Icons.Outlined.FileDownload,"Download") {
                    transfer = FileTransfer(serial,browser,file)
                }
            }
        }
        menu?.let { offset ->
            DropdownMenu(true, { menu = null }, offset = offset) {
                if (file.directory && supported) FileMenuItem(Icons.Outlined.FolderOpen, "Open") {
                    menu = null
                    browser.dir = dir.child(file.name)
                }
                if (canUpload) FileMenuItem(Icons.Outlined.FileUpload, "Upload here") {
                    menu = null
                    transfer = FileTransfer(serial, browser, null, dir.child(file.name))
                }
                if (canDownload) FileMenuItem(Icons.Outlined.FileDownload, "Download") {
                    menu = null
                    transfer = FileTransfer(serial, browser, file)
                }
                if (canEdit) {
                    FileMenuItem(Icons.Outlined.Edit, "Rename") {
                        menu = null
                        edit(false)
                    }
                    FileMenuItem(Icons.Outlined.Delete, "Delete") {
                        menu = null
                        edit(true)
                    }
                }
                if (!canUpload && !canDownload && !canEdit) {
                    Label("No file operations available", muted, mod = Modifier.padding(12.dp))
                }
            }
        }
    }
}
