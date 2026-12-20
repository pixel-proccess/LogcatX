package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.loadSvgPainter

@Composable
private fun Item(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
    Divider(color = line)
}

@Composable
fun Workspace.OtherPages() {
    Column(Modifier.fillMaxSize()) {
        Bar(40) {
            Label(listOf("", "文件管理", "应用管理", "设备信息", "收藏", "设置")[page], bold = true)
            Space()
            Label(title, muted)
        }
        if (page == 1 && !demoMode) {
            RemoteFiles()
            return@Column
        }
        if (page == 2 && !demoMode) {
            InstalledApps()
            return@Column
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (!demoMode && page in 1..3) {
                when (page) {
                    3 -> {
                        Item {
                            Label("设备状态")
                            Space()
                            Label(connection, accent)
                        }
                        Item {
                            Label("序列号")
                            Space()
                            Label(active?.serial ?: "—")
                        }
                        Item {
                            Label("ADB")
                            Space()
                            Label(findAdb() ?: "未找到", muted)
                        }
                    }
                }
            } else
                when (page) {
                    1 -> Files()
                    2 -> {
                        Bar(50) {
                            Label("示例应用")
                            Space()
                            Tool(Icons.Outlined.Add, "安装 APK") { demo() }
                        }
                        listOf(0, 2).forEach { i ->
                            Item {
                                KindIcon(if (i == 0) AppKind.USER else AppKind.SYSTEM)
                                Label(if (i == 0) "Stride" else "系统界面")
                                Label(apps[i], muted, mod = Modifier.weight(1f))
                                Tool(Icons.Outlined.Terminal, "查看日志") {
                                    chooseProcess(apps[i])
                                    search("")
                                }
                            }
                        }
                    }
                    3 -> {
                        listOf(
                                "型号" to devices[device],
                                "Android 版本" to if (device == 0) "15" else "14",
                                "连接方式" to if (device == 0) "USB" else "模拟器",
                                "电池电量" to "87%",
                                "可用存储" to "83.2 GB / 128 GB",
                            )
                            .forEach { (key, value) ->
                                Item {
                                    Label(key)
                                    Space()
                                    Label(value, accent)
                                }
                            }
                        Item {
                            Tool(Icons.Outlined.PhotoCamera, "截图") { preview = true }
                            Tool(Icons.AutoMirrored.Outlined.ViewSidebar, "切换投屏") {
                                mirror = !mirror
                            }
                        }
                    }
                    4 -> {
                        Bar(45) { Label("常用查询", accent) }
                        if (favorites.isEmpty()) Item { Label("在过滤栏点击星标添加查询", muted) }
                        favorites.forEach { q ->
                            Item {
                                Icon(Icons.Outlined.Star, null, tint = amber)
                                Label(q, mod = Modifier.weight(1f))
                                Tool(Icons.Outlined.PlayArrow, "应用") { search(q) }
                                Tool(Icons.Outlined.DeleteOutline, "移除") { favorites.remove(q) }
                            }
                        }
                        Bar(45) { Label("标记日志", accent) }
                        if (marks.isEmpty()) Item { Label("点击日志详情中的旗帜即可标记", muted) }
                        marks.forEach { (id, r) ->
                            Item {
                                Label(r.time, muted)
                                Label(r.tag, accent)
                                Label(r.message, mod = Modifier.weight(1f))
                                Tool(Icons.Outlined.MyLocation, "定位") {
                                    chooseProcess()
                                    current.frozen =
                                        if (source.none { it.id == id }) listOf(r) else null
                                    search("", id)
                                }
                                Tool(Icons.Outlined.Close, "移除") { marks.remove(id) }
                            }
                        }
                    }
                    5 -> {
                        Bar(45) { Label("日志显示", accent) }
                        Item {
                            Label("自动换行")
                            Space()
                            Switch(wrap, { wrap = it })
                        }
                        Item {
                            Label("日志滚动方式")
                            Space()
                            Tool(Icons.Outlined.VerticalAlignBottom, "跟随最新", true, current.follow) {
                                setScrollMode(true)
                            }
                            Tool(Icons.Outlined.PushPin, "停在当前位置", true, !current.follow) {
                                setScrollMode(false)
                            }
                        }
                        Item {
                            Label("显示设备面板")
                            Space()
                            Switch(mirror, { mirror = it })
                        }
                        Item { Label("Logcat X  ·  Compose Desktop", muted) }
                    }
                }
        }
    }
}

@Composable
private fun Workspace.Files() {
    var folder by remember(device) { mutableStateOf("") }
    Bar(50) {
        Tool(Icons.Outlined.ArrowUpward, "上一级") { folder = "" }
        Label("/sdcard/$folder", mod = Modifier.weight(1f))
        Tool(Icons.Outlined.FileUpload, "上传") { demo() }
        Tool(Icons.Outlined.FileDownload, "下载") { demo() }
    }
    Item {
        Label("名称", muted, mod = Modifier.weight(2f))
        for (title in listOf("类型", "大小", "修改时间")) Label(title, muted, mod = Modifier.weight(1f))
    }
    val root = folder.isEmpty()
    val names =
        if (root)
            listOf(
                "Android",
                "DCIM",
                "Documents",
                "Download",
                "Movies",
                "Music",
                "Pictures",
                "Recordings",
            )
        else listOf(if (folder == "DCIM") "Camera.jpg" else "stride-demo.json")
    names.forEach { name ->
        Item {
            Row(
                Modifier.weight(2f)
                    .clickable { if (root) folder = name else demo() }
                    .padding(vertical = 10.dp)
            ) {
                Icon(
                    if (root) Icons.Outlined.Folder else Icons.Outlined.Description,
                    null,
                    Modifier.size(18.dp),
                    accent,
                )
                Label("   $name")
            }
            Label(if (root) "文件夹" else "文件", mod = Modifier.weight(1f))
            Label(if (root) "—" else "824 KB", mod = Modifier.weight(1f))
            Label("今天 09:41", muted, mod = Modifier.weight(1f))
        }
    }
}

@Composable
fun KindIcon(kind: AppKind?) {
    val tint = when (kind) {
        AppKind.SYSTEM -> blue
        AppKind.USER -> green
        AppKind.SERVICE -> amber
        else -> muted
    }
    val title = kind?.label ?: "未分类"
    val density = LocalDensity.current
    Hint(title) {
        if (kind == null) {
            Icon(Icons.AutoMirrored.Outlined.HelpOutline, title, Modifier.size(18.dp), tint)
        } else {
            val painter = remember(kind, density) {
                val path = "/icons/${kind.name.lowercase()}.svg"
                checkNotNull(AppKind::class.java.getResourceAsStream(path)).use {
                    loadSvgPainter(it, density)
                }
            }
            Icon(painter, title, Modifier.size(18.dp), tint)
        }
    }
}

@Composable
private fun Workspace.InstalledApps() {
    val index = packages
    var filter by remember(generation) { mutableStateOf<AppKind?>(null) }
    var query by remember(generation) { mutableStateOf("") }
    val rows = remember(index, query) {
        val term = query.trim()
        index?.apps.orEmpty().filter {
            it.packageName.contains(term, true) || it.label.contains(term, true) || it.uid == term
        }
    }
    var order by remember { mutableStateOf(AppOrder()) }
    val filtered = remember(rows, filter, order) {
        order.sorted(rows.filter { filter == null || it.kind == filter })
    }
    val list = key(filter, query, order) { rememberLazyListState() }
    Bar(46) {
        for (kind in listOf(null, AppKind.SYSTEM, AppKind.USER)) {
            val count = if (kind == null) rows.size else rows.count { it.kind == kind }
            Row(
                Modifier.background(if (filter == kind) activeColor else Color.Transparent, round)
                    .clickable { filter = kind }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (kind == null) Hint("全部应用") { Icon(Icons.Outlined.Apps, "全部应用", Modifier.size(18.dp), fg) }
                else KindIcon(kind)
                Label(count.toString(), fg, 12)
            }
        }
        Space()
        Row(
            Modifier.widthIn(max = 300.dp).height(31.dp).background(bg, round)
                .border(1.dp, line, round).padding(start = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, "搜索应用", Modifier.size(17.dp), muted)
            Spacer(Modifier.width(7.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Label("名称 / 包名 / UID", muted, 12)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    cursorBrush = SolidColor(accent), textStyle = TextStyle(color = fg, fontSize = 13.sp))
            }
            if (query.isNotEmpty()) Tool(Icons.Outlined.Close, "清除搜索") { query = "" }
        }
        Tool(Icons.Outlined.Refresh, "刷新应用列表") { packageRefresh++ }
    }
    val status = when {
        active?.online != true -> connection
        packageError -> "无法读取应用列表，请刷新重试"
        loadingApps -> "正在读取应用信息…"
        index != null && !index.hasLabels -> "设备未返回应用名称，当前显示包名和版本号"
        else -> null
    }
    if (status != null) Bar(30) { Label(status, if (packageError) amber else muted, 12) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val table = Modifier.width(width.coerceAtLeast(740.dp))
        Column(Modifier.horizontalScroll(rememberScrollState()).then(table)) {
            AppHeader(order) { order = order.click(it) }
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                items(filtered, key = { it.packageName }) { entry ->
                    AppRow(entry, { openAppAction(entry, it) }) {
                        chooseProcess(entry.packageName, includeChildren = true)
                        current.frozen = null
                        search("")
                        if (!current.follow) current.selected = visible.lastOrNull()?.id
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        if (filtered.isEmpty() && status == null) Label("没有匹配的应用", muted, mod = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun AppTableLine(header: Boolean, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(if (header) 34.dp else 43.dp)
            .background(if (header) panel else Color.Transparent).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
    Divider(color = line)
}

private fun RowScope.columnWidth(column: AppColumn) = when (column) {
    AppColumn.PACKAGE -> Modifier.weight(1.65f)
    AppColumn.NAME -> Modifier.weight(1f)
    AppColumn.VERSION -> Modifier.weight(.65f)
    AppColumn.USER -> Modifier.width(52.dp)
    AppColumn.UID -> Modifier.width(72.dp)
}

@Composable
private fun AppHeader(order: AppOrder, sort: (AppColumn) -> Unit) {
    AppTableLine(true) {
        Spacer(Modifier.width(18.dp))
        for (column in AppColumn.entries) {
            val selected = order.column == column
            Row(
                columnWidth(column).fillMaxHeight().clickable { sort(column) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Label(column.title, if (selected) accent else muted)
                if (selected) Icon(
                    if (order.ascending) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                    if (order.ascending) "升序" else "降序",
                    Modifier.size(14.dp), accent,
                )
            }
        }
        Spacer(Modifier.width(124.dp))
    }
}

@Composable
private fun AppRow(entry: InstalledApp, action: (AppAction) -> Unit, openLog: () -> Unit) {
    AppTableLine(false) {
        KindIcon(entry.kind)
        Box(columnWidth(AppColumn.PACKAGE)) { Hint(entry.packageName) { Label(entry.packageName) } }
        val label = entry.label.ifBlank { "—" }
        Box(columnWidth(AppColumn.NAME)) { Hint(label) { Label(label) } }
        val version = entry.displayVersion.ifBlank { "—" }
        Box(columnWidth(AppColumn.VERSION)) {
            Hint("$version  (${entry.versionCode})") { Label(version) }
        }
        Label(entry.userId.toString(), muted, mod = columnWidth(AppColumn.USER))
        Label(entry.uid.ifBlank { "—" }, muted, mod = columnWidth(AppColumn.UID))
        Row(Modifier.width(124.dp)) {
            Tool(Icons.Outlined.Terminal, "查看应用日志", action = openLog)
            Tool(Icons.Outlined.FileDownload, "导出 APK") { action(AppAction.EXPORT) }
            Tool(Icons.Outlined.FolderOpen, "打开缓存目录") { action(AppAction.CACHE) }
            Tool(Icons.Outlined.Key, "权限清单") { action(AppAction.PERMISSIONS) }
        }
    }
}
