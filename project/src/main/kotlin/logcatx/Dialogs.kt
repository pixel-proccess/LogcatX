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
import java.io.File
import kotlinx.coroutines.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*

@Composable
fun DarkDialog(title: String, width: Int, height: Int, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    DialogWindow(onCloseRequest = close, title = title, undecorated = true, resizable = false,
        state = rememberDialogState(width = width.dp, height = height.dp),
        onPreviewKeyEvent = {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { close(); true } else false
        }) {
        Surface(Modifier.fillMaxSize().border(1.dp, line).padding(1.dp), color = bg) {
            Column {
                Bar(39) {
                    WindowDraggableArea(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            Label(title, bold = true)
                        }
                    }
                    Tool(Icons.Outlined.Close, "关闭", action = close)
                }
                body()
            }
        }
    }
}

@Composable
fun RowScope.PathField(value: String, edit: (String) -> Unit, enter: () -> Unit) {
    BasicTextField(value, edit, Modifier.weight(1f).background(bg, round).border(1.dp,line,round)
        .padding(9.dp,6.dp).onPreviewKeyEvent {
            if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { enter(); true } else false
        }, singleLine = true, textStyle = TextStyle(color = fg, fontSize = 13.sp), cursorBrush = SolidColor(accent))
}

class FilePrompt(val title: String, val suggested: String?, val extension: String?) {
    val result = CompletableDeferred<File?>()
}

suspend fun Workspace.chooseLocal(title: String, suggested: String? = null, extension: String? = null): File? {
    check(prompt == null) { "请先完成文件选择" }
    val request = FilePrompt(title, suggested, extension)
    prompt = request
    return try { request.result.await() } finally { if (prompt === request) prompt = null }
}

@Composable
fun Workspace.LocalPicker() {
    val request = prompt ?: return
    key(request) {
        DarkDialog(request.title, 680, 484, { request.result.complete(null) }) {
            val home = File(System.getProperty("user.home"))
            var dir by remember { mutableStateOf(lastFolder ?: home) }
            var path by remember(dir) { mutableStateOf(dir.path) }
            var name by remember { mutableStateOf(request.suggested.orEmpty()) }
            var warning by remember(dir, name) { mutableStateOf("") }
            var overwrite by remember(dir, name) { mutableStateOf(false) }
            val save = request.suggested != null
            fun navigate(folder: File) {
                if (!folder.isDirectory) { warning = "无法打开该目录"; return }
                dir = folder.absoluteFile.normalize()
                path = dir.path
                if (!save) name = ""
                warning = ""
                overwrite = false
            }
            fun submit() {
                val file = File(dir,name)
                when {
                    !validLeaf(name) || '\\' in name || ':' in name -> warning = "请选择文件或输入有效文件名"
                    file.isDirectory -> navigate(file)
                    !save && !file.isFile -> warning = "文件不存在"
                    request.extension != null && !name.endsWith(request.extension,true) -> warning = "需要以 ${request.extension} 结尾"
                    save && file.exists() && !overwrite -> { overwrite = true; warning = "文件已存在，再次确认将覆盖" }
                    else -> { lastFolder = dir; request.result.complete(file) }
                }
            }
            Bar(44) {
                val roots = remember { File.listRoots().toList() }
                Menu(roots.map { it.path }, { navigate(roots[it]) }) { Tool(Icons.Outlined.Storage,"磁盘", action = it) }
                Tool(Icons.Outlined.Home,"主目录") { navigate(home) }
                Tool(Icons.Outlined.ArrowUpward,"上一级") { dir.parentFile?.let(::navigate) }
                PathField(path, { path = it }) { navigate(File(path)) }
                Tool(Icons.Outlined.ArrowForward,"前往") { navigate(File(path)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(dir) {
                    var files by remember { mutableStateOf<List<Pair<File,Boolean>>?>(null) }
                    LaunchedEffect(dir) {
                        files = withContext(Dispatchers.IO) {
                            dir.listFiles()?.map { it to it.isDirectory }
                                ?.sortedWith(compareBy({ !it.second }, { it.first.name.lowercase() }))
                        }
                        if (files == null) warning = "无权读取此目录"
                    }
                    val scroll = rememberLazyListState()
                    LazyColumn(Modifier.fillMaxSize(), state = scroll) {
                        items(files.orEmpty()) { (file, folder) ->
                            Row(Modifier.fillMaxWidth().background(if (file.name == name) activeColor else bg)
                                .clickable { if (folder) navigate(file) else name = file.name }.padding(14.dp,8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(if (folder) Icons.Outlined.Folder else Icons.Outlined.Description, null,
                                    Modifier.size(18.dp), if (folder) accent else muted)
                                Label(file.name)
                            }
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }
            if (warning.isNotEmpty()) Label(warning, amber, mod = Modifier.padding(10.dp))
            Bar(48) {
                PathField(name, { name = it }, ::submit)
                Tool(Icons.Outlined.Check, if (overwrite) "确认覆盖" else if (save) "保存" else "打开", true, true, ::submit)
            }
        }
    }
}
