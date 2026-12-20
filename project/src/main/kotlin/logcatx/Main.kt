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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.unit.Density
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
val pages = listOf("Logs", "Files", "Apps", "Device", "Favorites", "Settings")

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
    internal var closing = CloseState()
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
            notice = "Wait for the current operation to finish"
            return
        }
        appRequest = AppRequest(app, action, target.serial)
    }

    var page by mutableStateOf(0)
    var mirror by mutableStateOf(true)
    var screenVisible by mutableStateOf(true)
    internal var client by mutableStateOf<AdbClient?>(null)
    var paneWidth by mutableStateOf(320.dp)
    var detailHeight by mutableStateOf(132.dp)
    var discovered by mutableStateOf<List<AdbDevice>>(emptyList())
    var active by mutableStateOf<AdbDevice?>(null)
    var scanMessage by mutableStateOf("Looking for ADB…")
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
        packages?.classify(entry.app, entry.uid) ?: AppKind.OTHER

    var loadingApps by mutableStateOf(false)
    var packages by mutableStateOf<PackageIndex?>(null)
    var packageError by mutableStateOf(false)
    var packageRefresh by mutableIntStateOf(0)
    var logs by mutableStateOf<List<LogEntry>>(emptyList())
    var lastId by mutableIntStateOf(0)
    val connection
        get() = active?.status ?: scanMessage

    val title
        get() = active?.model ?: "No device selected"

    val processes by derivedStateOf {
        (current.frozen ?: logs).mapNotNull { it.app.ifEmpty { null } }.distinct().sorted()
    }

    fun updateDevices(found: List<AdbDevice>) {
        discovered = found
        val old = active
        val next =
            if (old == null) found.firstOrNull { it.online } ?: found.firstOrNull()
            else found.find { it.serial == old.serial } ?: old.copy(state = "missing")
        if (old != next) select(next)
    }

    fun select(target: AdbDevice?) {
        val reset = active?.serial != target?.serial
        generation++
        transfer = null
        fileBrowser = FileBrowserState()
        appRequest = null
        exporting = false
        packages = null
        loadingApps = false
        packageError = false
        active = target
        streamMessage = ""
        if (!reset) return
        logs = emptyList()
        lastId = 0
        chooseProcess()
        marks.clear()
        tabs.forEach {
            it.selected = null
            it.frozen = null
            it.after = -1
            it.follow = followDefault
            it.scroll = androidx.compose.foundation.lazy.LazyListState()
        }
    }

    fun append(epoch: Int, batch: List<LogEntry>) {
        if (epoch != generation || active?.online != true) return
        var id = lastId
        val incoming = batch.map { it.copy(id = ++id) }
        lastId = id
        logs = (logs + incoming).takeLast(5000)
        streamMessage = "Streaming"
    }

    var wrap by mutableStateOf(false)
    var aboutPage by mutableStateOf<AboutPage?>(null)
    var notice by mutableStateOf("")
    val tabs = mutableStateListOf(LogTab(1, initialFollow))
    var current by mutableStateOf(tabs.first())
    var nextNumber = 2
    val favorites = mutableStateListOf<String>()
    val history = mutableStateListOf<String>()
    val marks = mutableStateMapOf<Int, LogEntry>()
    val displayed by derivedStateOf {
        val rows = current.frozen ?: logs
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
            includeChildren = packageScope,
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
            Icon(Icons.Outlined.KeyboardArrowDown, "Select", Modifier.size(16.dp))
        }
    }
}

internal val LogcatIcon: Painter by lazy {
    checkNotNull(Workspace::class.java.getResourceAsStream("/icons/logcatx.svg")).use {
        loadSvgPainter(it, Density(1f))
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
        Label("X", Color(0xff54ebd0), 18, true)
        Spacer(Modifier.width(12.dp))
        Menu(listOf("Device files", "Export logs"), { if (it == 0) page = 1 else export() }) {
            Tool(null, "File", action = it)
        }
        Menu(listOf("Toggle device panel", "Wrap lines"), { if (it == 0) mirror = !mirror else wrap = !wrap }) {
            Tool(null, "View", action = it)
        }
        AboutMenu { aboutPage = it }
        with(windowScope) {
            val area = Modifier.weight(1f).fillMaxHeight().pointerInput(sizing) {
                detectTapGestures(onDoubleTap = { toggleMaximize() })
            }
            val caption: @Composable () -> Unit = {
                Label("ADB · Android", muted, 12)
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
        Tool(Icons.Outlined.Tune, "Settings") { page = 5 }
        Rule()
        Tool(Icons.Outlined.Remove, "Minimize") { sizing.state.isMinimized = true }
        if (sizing.maximized) {
            Tool(Icons.Outlined.FilterNone, "Restore") { toggleMaximize() }
        } else {
            Tool(Icons.Outlined.CropSquare, "Maximize") { toggleMaximize() }
        }
        Tool(Icons.Outlined.Close, "Close", action = close)
    }
    Bar(51) {
        DeviceSelector()
        ProcessPicker()
        Rule()
        Label(if (active?.online == true) streamMessage else connection, muted, mod = Modifier.weight(1f))
        Tool(
            Icons.AutoMirrored.Outlined.ViewSidebar,
            "Device panel",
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
        Dot(if (active?.online == true) green else amber)
        Label(title, muted, 12, mod = Modifier.widthIn(max = 205.dp))
        Rule()
        if (page == 0) {
            Label(
                "${if(current.paused) "Paused" else "Logs"}    ${visible.size} / ${displayed.size}",
                muted,
                12,
            )
            Rule()
            Dot(red)
            Label("Errors: ${visible.count { it.level>=Level.ERROR }}", fg, 12)
            Dot(amber)
            Label("Warnings: ${visible.count { it.level==Level.WARN }}", fg, 12)
        }
        Space()
        transfer?.let { task ->
            Label(if (task.entry == null) "Uploading…" else "Downloading…", accent, 12)
            Tool(Icons.Outlined.Cancel, "Cancel transfer") { transfer = null }
        }
        if (exporting) Label("Exporting APK…", accent, 12)
        Label(if (current.follow) "Follow latest" else "Keep position", muted, 12)
        Rule()
        Label("UTF-8", muted, 12)
    }
}

fun main() {
    java.util.Locale.setDefault(java.util.Locale.ENGLISH)
    launchDesktop()
}

private fun launchDesktop() = application {
    val state = rememberWindowState(width = 1500.dp, height = 940.dp)
    val sizing = remember(state) { WindowSizing(state) }
    val preferences = remember {
        runCatching { java.util.prefs.Preferences.userRoot().node("logcatx") }.getOrNull()
    }
    val w = remember {
        Workspace(preferences?.getBoolean("followLatest", true) ?: true).apply {
            val saved = preferences?.get("closeAction", null)
            closing = CloseState(CloseAction.entries.find { it.name == saved } ?: CloseAction.ASK, isTraySupported) {
                runCatching { preferences?.put("closeAction", it.name); preferences?.flush() }
            }
        }
    }
    val closing = w.closing
    val minimize = { state.isMinimized = true }
    val close = { closing.request(minimize, ::exitApplication) }
    if (closing.hasTray) {
        Tray(icon = LogcatIcon, tooltip = "Logcat X", onAction = closing::open) {
            Item("Open", onClick = closing::open)
            Separator()
            Item("Exit", onClick = ::exitApplication)
        }
    }
    Window(
        onCloseRequest = close,
        visible = closing.visible,
        title = "Logcat X",
        icon = LogcatIcon,
        undecorated = true,
        state = state,
    ) {
        val windowScope = this
        LaunchedEffect(closing.openRequest) {
            if (closing.openRequest > 0) {
                state.isMinimized = false
                withFrameNanos { }
                window.toFront()
                window.requestFocus()
            }
        }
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
            val name = "LogcatX.log"
            scope.launch {
                val target = w.chooseLocal("Export logs", name) ?: return@launch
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
                                "Log entries exported: ${snapshot.size}"
                            }
                            .getOrElse { "Export failed: ${it.message}" }
            }
        }
        MaterialTheme(
            colors = darkColors(primary = accent, surface = panel, background = bg, onSurface = fg)
        ) {
            Surface(color = bg, modifier = Modifier.fillMaxSize()) {
                with(w) {
                    Box {
                        Column {
                            Header(export, windowScope, sizing, close)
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
                    if (closing.asking) closing.CloseDialog(minimize, ::exitApplication)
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
