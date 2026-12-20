package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*
import java.awt.Dimension
import java.awt.Window
import java.awt.Insets
import java.awt.Rectangle
import java.awt.Toolkit
import kotlinx.coroutines.*

val bg = Color(0xff191b20)
val panel = Color(0xff25272e)
val line = Color(0xff383b44)
val fg = Color(0xffdce0e8)
val muted = Color(0xffa0aaba)
val accent = Color(0xffa5b5ff)
val activeColor = Color(0xff394363)
val green = Color(0xff62d6a3)
val red = Color(0xffff858e)
val amber = Color(0xfff7be67)
val blue = Color(0xff80b5ff)
val round = RoundedCornerShape(5.dp)
val devices = listOf("Pixel 8 Pro   ·   API 35", "Pixel 7   ·   API 34")
val apps = listOf("com.stride.run", "所有应用", "com.android.systemui")
val pages = listOf("日志", "文件", "应用", "设备", "收藏", "设置")

class LogTab(val number: Int, followLatest: Boolean = true) {
    var query by mutableStateOf("")
    var minimum by mutableStateOf(Level.VERBOSE)
    var selected by mutableStateOf<Int?>(null)
    var after by mutableIntStateOf(-1)
    var frozen by mutableStateOf<List<LogEntry>?>(null)
    val paused
        get() = frozen != null

    var follow by mutableStateOf(followLatest)
    var scroll = androidx.compose.foundation.lazy.LazyListState()
}

class Workspace(initialFollow: Boolean = true) {
    var followDefault by mutableStateOf(initialFollow)
        private set
    var appRequest by mutableStateOf<AppRequest?>(null)
    var fileBrowser by mutableStateOf(FileBrowserState())
    var transfer by mutableStateOf<FileTransfer?>(null)
    var prompt by mutableStateOf<FilePrompt?>(null)
    var lastFolder: java.io.File? = null
    var exporting by mutableStateOf(false)

    fun setScrollMode(follow: Boolean) {
        followDefault = follow
        tabs.forEach { it.follow = follow }
    }

    fun openAppAction(app: InstalledApp, action: AppAction) {
        val target = active?.takeIf { it.online } ?: return
        if (action == AppAction.CACHE) {
            fileBrowser = FileBrowserState(DeviceDir.cache(app, false))
            page = 1
            return
        }
        if (appRequest != null) {
            notice = "请等待当前操作完成"
            return
        }
        appRequest = AppRequest(app, action, target.serial)
    }

    var page by mutableStateOf(0)
    var device by mutableStateOf(0)
    var mirror by mutableStateOf(true)
    var paneWidth by mutableStateOf(320.dp)
    var detailHeight by mutableStateOf(132.dp)
    var demoMode by mutableStateOf(false)
    var discovered by mutableStateOf<List<AdbDevice>>(emptyList())
    var active by mutableStateOf<AdbDevice?>(null)
    var scanMessage by mutableStateOf("正在检测 ADB…")
    var streamMessage by mutableStateOf("")
    var generation by mutableIntStateOf(0)
    var selectedProcesses by mutableStateOf<Set<String>>(emptySet())
        private set
    val processFilter get() = selectedProcesses.singleOrNull()
    var packageScope by mutableStateOf(false)
        private set
    var processKinds by mutableStateOf<Set<AppKind>>(emptySet())
        private set

    fun chooseProcess(name: String? = null, includeChildren: Boolean = false) {
        processKinds = emptySet()
        selectedProcesses = setOfNotNull(name)
        packageScope = includeChildren
    }

    fun toggleProcess(name: String) {
        selectedProcesses = if (name in selectedProcesses) selectedProcesses - name else selectedProcesses + name
        packageScope = false
    }

    fun toggleProcessKind(kind: AppKind) {
        processKinds = if (kind in processKinds) processKinds - kind else processKinds + kind
    }

    fun kindOf(entry: LogEntry): AppKind =
        if (demoMode) when (entry.app) {
            apps[0] -> AppKind.USER
            apps[2] -> AppKind.SYSTEM
            else -> AppKind.OTHER
        } else packages?.classify(entry.app, entry.uid) ?: AppKind.OTHER

    var loadingApps by mutableStateOf(false)
    var packages by mutableStateOf<PackageIndex?>(null)
    var packageError by mutableStateOf(false)
    var packageRefresh by mutableIntStateOf(0)
    var logs by mutableStateOf<List<LogEntry>>(emptyList())
    var lastId by mutableIntStateOf(0)
    val connection
        get() = if (demoMode) "模拟连接" else active?.status ?: scanMessage

    val title
        get() = if (demoMode) devices[device] else active?.model ?: "未选择设备"

    val source
        get() = if (demoMode) demoLogs else logs

    val processes by derivedStateOf {
        (current.frozen ?: source).mapNotNull { it.app.ifEmpty { null } }.distinct().sorted()
    }

    fun updateDevices(found: List<AdbDevice>) {
        discovered = found
        if (demoMode) return
        val old = active
        val next =
            if (old == null) found.firstOrNull { it.online } ?: found.firstOrNull()
            else found.find { it.serial == old.serial } ?: old.copy(state = "missing")
        if (old != next) select(next)
    }

    fun select(target: AdbDevice?, demoIndex: Int? = null) {
        val reset = active?.serial != target?.serial || demoMode != (demoIndex != null)
        generation++
        transfer = null
        fileBrowser = FileBrowserState()
        appRequest = null
        exporting = false
        packages = null
        loadingApps = false
        packageError = false
        active = target
        demoMode = demoIndex != null
        if (demoIndex != null) device = demoIndex
        streamMessage = ""
        if (!reset) return
        logs = emptyList()
        lastId = 0
        chooseProcess()
        marks.clear()
        preview = false
        tabs.forEach {
            it.selected = if (demoMode) 15 else null
            it.frozen = null
            it.after = -1
            it.follow = followDefault
            it.scroll = androidx.compose.foundation.lazy.LazyListState()
        }
    }

    fun append(epoch: Int, batch: List<LogEntry>) {
        if (epoch != generation || demoMode || active?.online != true) return
        var id = lastId
        val incoming = batch.map { it.copy(id = ++id) }
        lastId = id
        logs = (logs + incoming).takeLast(5000)
        streamMessage = "实时采集"
    }

    var wrap by mutableStateOf(false)
    var preview by mutableStateOf(false)
    var running by mutableStateOf(true)
    var aboutPage by mutableStateOf<AboutPage?>(null)
    var notice by mutableStateOf("")
    val tabs = mutableStateListOf(LogTab(1, initialFollow))
    var current by mutableStateOf(tabs.first())
    var nextNumber = 2
    val favorites = mutableStateListOf("level:ERROR", "tag:OkHttp", "message:timeout")
    val history = mutableStateListOf<String>()
    val marks = mutableStateMapOf<Int, LogEntry>()
    val displayed by derivedStateOf {
        val rows = current.frozen ?: source
        if (current.after < 0) rows else rows.dropWhile { it.id <= current.after }
    }
    val visible by derivedStateOf {
        filterLogs(
            when {
                selectedProcesses.size > 1 -> displayed.filter { it.app in selectedProcesses }
                selectedProcesses.isNotEmpty() || processKinds.isEmpty() -> displayed
                else -> displayed.filter { kindOf(it) in processKinds }
            },
            processFilter,
            current.minimum,
            current.query,
            includeChildren = packageScope && !demoMode,
        )
    }

    fun search(text: String, select: Int? = null) {
        page = 0
        current.query = text
        current.selected = select
        current.after = -1
        current.minimum = Level.VERBOSE
        current.follow = select == null && followDefault
    }

    fun record() {
        val q = current.query.trim()
        if (q.isEmpty()) return
        history.remove(q)
        history.add(0, q)
        if (history.size > 20) history.removeLast()
    }

    fun demo() {
        notice = "演示模式 · 未连接真实设备"
    }
}

@Composable
fun Label(
    text: String,
    color: Color = fg,
    size: Int = 13,
    bold: Boolean = false,
    mod: Modifier = Modifier,
) =
    Text(
        text,
        mod,
        color,
        size.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )

@Composable fun RowScope.Space() = Spacer(Modifier.weight(1f))

@Composable
fun Rule() = Spacer(Modifier.padding(horizontal = 6.dp).width(1.dp).height(18.dp).background(line))

@Composable
fun Dot(color: Color = green) = Box(Modifier.size(7.dp).background(color, RoundedCornerShape(50)))

@Composable
fun Bar(height: Int, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(height.dp).background(panel).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
    Divider(color = line)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Hint(title: String, content: @Composable () -> Unit) {
    TooltipArea(
        tooltip = { Surface(color = line, shape = round) { Label(title, mod = Modifier.padding(6.dp)) } },
        content = content,
    )
}

@Composable
fun Tool(
    icon: ImageVector?,
    title: String,
    show: Boolean = false,
    on: Boolean = false,
    action: () -> Unit,
) {
    Hint(title) {
        Row(
            Modifier.background(if (on) activeColor else Color.Transparent, round)
                .clickable(onClick = action)
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, title, Modifier.size(17.dp), if (on) accent else fg)
            if (show || icon == null) Label(title, if (on) accent else fg)
        }
    }
}

@Composable
fun Menu(items: List<String>, choose: (Int) -> Unit, leading: (@Composable (Int) -> Unit)? = null, trigger: @Composable (() -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        trigger { open = true }
        DropdownMenu(open, { open = false }) {
            items.forEachIndexed { i, title ->
                DropdownMenuItem(
                    {
                        open = false
                        choose(i)
                    },
                    Modifier.height(36.dp),
                ) {
                    leading?.invoke(i)
                    Label(title)
                }
            }
        }
    }
}

@Composable
fun Picker(items: List<String>, index: Int, connected: Boolean = false, choose: (Int) -> Unit) {
    Menu(items, choose) { open ->
        Row(
            Modifier.height(33.dp)
                .background(bg, round)
                .border(1.dp, line, round)
                .clickable { open() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (connected) Dot()
            Label(items[index])
            Icon(Icons.Outlined.KeyboardArrowDown, "选择", Modifier.size(16.dp))
        }
    }
}

internal object LogcatIcon : Painter() {
    override val intrinsicSize = Size(64f, 64f)

    override fun DrawScope.onDraw() {
        fun wing(x: Float, dir: Float, color: Color) {
            val w = size.width
            drawPath(
                Path().apply {
                    moveTo(x, w * .12f)
                    lineTo(x + dir * w * .26f, w * .12f)
                    lineTo(x + dir * w * .54f, w * .5f)
                    lineTo(x + dir * w * .26f, w * .88f)
                    lineTo(x, w * .88f)
                    lineTo(x + dir * w * .28f, w * .5f)
                    close()
                },
                color,
            )
        }
        wing(0f, 1f, accent)
        wing(size.width, -1f, Color(0xff798afa))
    }
}

internal fun workArea(screen: Rectangle, insets: Insets) = Rectangle(
    screen.x + insets.left,
    screen.y + insets.top,
    screen.width - insets.left - insets.right,
    screen.height - insets.top - insets.bottom,
)

private fun Window.workArea(): Rectangle {
    val monitor = graphicsConfiguration
    return workArea(monitor.bounds, Toolkit.getDefaultToolkit().getScreenInsets(monitor))
}

// On Windows, native maximization of an undecorated frame covers the taskbar.
// Keep the frame floating and use the current monitor's logical work area.
private class WindowSizing(val state: WindowState) {
    private var restore by mutableStateOf<Rectangle?>(null)
    val maximized get() = restore != null || state.placement == WindowPlacement.Maximized

    fun toggle(window: Window) {
        val previous = restore
        when {
            previous != null -> {
                window.bounds = previous
                restore = null
            }
            state.placement == WindowPlacement.Maximized -> state.placement = WindowPlacement.Floating
            !System.getProperty("os.name").startsWith("Windows") ->
                state.placement = WindowPlacement.Maximized
            else -> {
                val area = window.workArea()
                val width = minOf(window.width, area.width * 9 / 10).coerceAtLeast(window.minimumSize.width)
                val height = minOf(window.height, area.height * 9 / 10).coerceAtLeast(window.minimumSize.height)
                restore = if (area.contains(window.bounds) && window.bounds != area) window.bounds
                    else Rectangle(area.x + (area.width - width) / 2, area.y + (area.height - height) / 2, width, height)
                window.bounds = area
            }
        }
    }
}

@Composable
private fun Workspace.Header(
    export: () -> Unit,
    windowScope: WindowScope,
    sizing: WindowSizing,
    close: () -> Unit,
) {
    fun toggleMaximize() = sizing.toggle(windowScope.window)
    Bar(47) {
        Image(LogcatIcon, "Logcat X", Modifier.size(29.dp))
        Label("Logcat", size = 18, bold = true)
        Label("X", accent, 18, true)
        Spacer(Modifier.width(12.dp))
        Menu(listOf("设备文件", "导出日志"), { if (it == 0) page = 1 else export() }) {
            Tool(null, "文件", action = it)
        }
        Menu(listOf("切换设备面板", "自动换行"), { if (it == 0) mirror = !mirror else wrap = !wrap }) {
            Tool(null, "视图", action = it)
        }
        Menu(
            listOf("模拟截图", "设置"),
            {
                if (it == 0) {
                    if (demoMode) preview = true else notice = "截图仅限演示模式"
                } else page = 5
            },
        ) {
            Tool(null, "工具", action = it)
        }
        AboutMenu { aboutPage = it }
        with(windowScope) {
            val area = Modifier.weight(1f).fillMaxHeight().pointerInput(sizing) {
                detectTapGestures(onDoubleTap = { toggleMaximize() })
            }
            val caption: @Composable () -> Unit = {
                Label(if (demoMode) "演示模式 · 模拟数据" else "ADB · Android", muted, 12)
            }
            if (sizing.maximized) {
                Box(area, contentAlignment = Alignment.CenterEnd) { caption() }
            } else {
                WindowDraggableArea(area) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { caption() }
                }
            }
        }
        Rule()
        Tool(Icons.Outlined.Tune, "设置") { page = 5 }
        Rule()
        Tool(Icons.Outlined.Remove, "最小化") { sizing.state.isMinimized = true }
        if (sizing.maximized) {
            Tool(Icons.Outlined.FilterNone, "还原") { toggleMaximize() }
        } else {
            Tool(Icons.Outlined.CropSquare, "最大化") { toggleMaximize() }
        }
        Tool(Icons.Outlined.Close, "关闭", action = close)
    }
    Bar(51) {
        DeviceSelector()
        ProcessPicker()
        if (demoMode) {
            Space()
            Tool(Icons.Outlined.PhotoCamera, "截图") { preview = true }
        } else {
            Rule()
            Label(
                if (active?.online == true) streamMessage else connection,
                muted,
                mod = Modifier.weight(1f),
            )
        }
        Tool(
            Icons.AutoMirrored.Outlined.ViewSidebar,
            if (demoMode) "设备投屏" else "设备面板",
            on = mirror,
        ) {
            mirror = !mirror
        }
    }
}

@Composable
private fun Workspace.Navigation() {
    val icons =
        with(Icons.Outlined) { listOf(Terminal, Folder, GridView, Smartphone, StarOutline, Tune) }
    Column(
        Modifier.width(66.dp)
            .fillMaxHeight()
            .background(Color(0xff23252c))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        pages.forEachIndexed { i, title ->
            if (i == 5) Spacer(Modifier.weight(1f))
            val color = if (page == i) accent else muted
            Hint(title) {
                Box(
                    Modifier.size(44.dp)
                        .background(if (page == i) activeColor else Color.Transparent, round)
                        .clickable { page = i },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icons[i], title, Modifier.size(21.dp), color)
                }
            }
        }
    }
}

@Composable
private fun Workspace.Status() {
    Bar(28) {
        Dot(if (demoMode || active?.online == true) green else amber)
        Label(title, muted, 12, mod = Modifier.widthIn(max = 205.dp))
        Rule()
        if (page == 0) {
            Label(
                "${if(current.paused) "已暂停" else if (demoMode) "示例日志" else "日志"}    ${visible.size} / ${displayed.size} 条",
                muted,
                12,
            )
            Rule()
            Dot(red)
            Label("${visible.count { it.level>=Level.ERROR }} 错误", fg, 12)
            Dot(amber)
            Label("${visible.count { it.level==Level.WARN }} 警告", fg, 12)
        }
        Space()
        transfer?.let { task ->
            Label(if (task.entry == null) "正在上传…" else "正在下载…", accent, 12)
            Tool(Icons.Outlined.Cancel, "取消传输") { transfer = null }
        }
        if (exporting) Label("正在导出 APK…", accent, 12)
        Label(if (current.follow) "跟随最新" else "停在当前位置", muted, 12)
        Rule()
        Label("UTF-8", muted, 12)
    }
}

fun main() = application {
    val state = rememberWindowState(width = 1500.dp, height = 940.dp)
    val sizing = remember(state) { WindowSizing(state) }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Logcat X",
        icon = LogcatIcon,
        undecorated = true,
        state = state,
    ) {
        val windowScope = this
        val preferences = remember {
            runCatching { java.util.prefs.Preferences.userRoot().node("logcatx") }.getOrNull()
        }
        val w = remember { Workspace(preferences?.getBoolean("followLatest", true) ?: true) }
        LaunchedEffect(w.followDefault) {
            val follow = w.followDefault
            withContext(Dispatchers.IO) {
                runCatching { preferences?.putBoolean("followLatest", follow); preferences?.flush() }
            }
        }
        w.ObserveAdb()
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            // Wait until Compose has applied its initial window size and position.
            withFrameNanos { }
            val bounds = window.workArea()
            window.minimumSize = Dimension(minOf(920, bounds.width), minOf(620, bounds.height))
            if (window.width > bounds.width || window.height > bounds.height) {
                sizing.toggle(window)
            }
        }
        val export: () -> Unit = {
            val snapshot = w.visible
            val name = if (w.demoMode) "LogcatX-demo.log" else "LogcatX.log"
            scope.launch {
                val target = w.chooseLocal("导出日志", name) ?: return@launch
                w.notice =
                        runCatching {
                                withContext(Dispatchers.IO) {
                                    target.writeText(
                                        snapshot.joinToString("\n") {
                                            it.line +
                                                if (it.stack.isBlank()) "" else "\n" + it.stack
                                        }
                                    )
                                }
                                "已导出 ${snapshot.size} 条日志"
                            }
                            .getOrElse { "导出失败：${it.message}" }
            }
        }
        MaterialTheme(
            colors = darkColors(primary = accent, surface = panel, background = bg, onSurface = fg)
        ) {
            Surface(color = bg, modifier = Modifier.fillMaxSize()) {
                with(w) {
                    Box {
                        Column {
                            Header(export, windowScope, sizing, ::exitApplication)
                            Box(Modifier.weight(1f)) { WorkspaceBody(export) }
                            Status()
                        }
                        if (notice.isNotBlank()) {
                            LaunchedEffect(notice) {
                                delay(2300)
                                notice = ""
                            }
                            Surface(
                                Modifier.align(Alignment.BottomCenter).padding(bottom = 45.dp),
                                color = activeColor,
                                shape = round,
                            ) {
                                Label(notice, mod = Modifier.padding(12.dp))
                            }
                        }
                    }
                    AppActions()
                    FileTransfers()
                    LocalPicker()
                    if (preview)
                        DarkDialog("截图预览 · 模拟", 360, 680, { preview = false }) {
                            Box(
                                Modifier.fillMaxSize().background(bg).padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Phone()
                            }
                        }
                    aboutPage?.let { section ->
                        DarkDialog(section.title, 528, 410, { aboutPage = null }) {
                            AboutContent(section)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Workspace.WorkspaceBody(export: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val limit = (maxWidth - 590.dp).coerceAtLeast(245.dp)
        val width = paneWidth.coerceIn(245.dp, limit)
        Row(Modifier.fillMaxSize()) {
            Navigation()
            Box(Modifier.weight(1f)) { if (page == 0) Logs(export) else OtherPages() }
            if (mirror) {
                SplitHandle(true) { delta ->
                    paneWidth = (paneWidth.coerceIn(245.dp, limit) - delta).coerceIn(245.dp, limit)
                }
                Box(Modifier.width(width)) { DevicePane() }
            }
        }
    }
}
