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
            Label(listOf("", "File manager", "App manager", "Device info", "Favorites", "Settings")[page], bold = true)
            Space()
            Label(title, muted)
        }
        if (page == 1) {
            RemoteFiles()
            return@Column
        }
        if (page == 2) {
            InstalledApps()
            return@Column
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            when (page) {
                3 -> {
                    Item {
                        Label("Device status")
                        Space()
                        Label(connection, accent)
                    }
                    Item {
                        Label("Serial number")
                        Space()
                        Label(active?.serial ?: "—")
                    }
                    Item {
                        Label("ADB")
                        Space()
                        val path = client?.executable ?: "Unavailable"
                        Hint(path) { Label(path, muted) }
                    }
                }
                4 -> {
                    Bar(45) { Label("Saved queries", accent) }
                    if (favorites.isEmpty()) Item { Label("Click the star in the filter bar to save a query", muted) }
                    favorites.forEach { q ->
                        Item {
                            Icon(Icons.Outlined.Star, null, tint = amber)
                            Label(q, mod = Modifier.weight(1f))
                            Tool(Icons.Outlined.PlayArrow, "Apply query") { search(q) }
                            Tool(Icons.Outlined.DeleteOutline, "Remove") { favorites.remove(q) }
                        }
                    }
                    Bar(45) { Label("Flagged entries", accent) }
                    if (marks.isEmpty()) Item { Label("Click the flag in log details to mark an entry", muted) }
                    marks.forEach { (id, r) ->
                        Item {
                            Label(r.time, muted)
                            Label(r.tag, accent)
                            Label(r.message, mod = Modifier.weight(1f))
                            Tool(Icons.Outlined.MyLocation, "Go to entry") {
                                chooseProcess()
                                current.frozen =
                                    if (logs.none { it.id == id }) listOf(r) else null
                                search("", id)
                            }
                            Tool(Icons.Outlined.Close, "Remove") { marks.remove(id) }
                        }
                    }
                }
                5 -> {
                    Bar(45) { Label("Log display", accent) }
                    Item {
                        Label("Wrap lines")
                        Space()
                        Switch(wrap, { wrap = it })
                    }
                    Item {
                        Label("Auto-scroll")
                        Space()
                        Tool(Icons.Outlined.VerticalAlignBottom, "Follow latest", true, current.follow) {
                            setScrollMode(true)
                        }
                        Tool(Icons.Outlined.PushPin, "Keep position", true, !current.follow) {
                            setScrollMode(false)
                        }
                    }
                    Item {
                        Label("Show device panel")
                        Space()
                        Switch(mirror, { mirror = it })
                    }
                    Item {
                        Label("When closing the window")
                        Space()
                        Picker(CloseAction.entries.map(closing::label), closing.action.ordinal) {
                            closing.configure(CloseAction.entries[it])
                        }
                    }
                    Item { Label("Logcat X  ·  Compose Desktop", muted) }
                }
            }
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
    val title = kind?.label ?: "Unclassified"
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
                if (kind == null) Hint("All apps") { Icon(Icons.Outlined.Apps, "All apps", Modifier.size(18.dp), fg) }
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
            Icon(Icons.Outlined.Search, "Search apps", Modifier.size(17.dp), muted)
            Spacer(Modifier.width(7.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Label("Name / package / UID", muted, 12)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    cursorBrush = SolidColor(accent), textStyle = TextStyle(color = fg, fontSize = 13.sp))
            }
            if (query.isNotEmpty()) Tool(Icons.Outlined.Close, "Clear search") { query = "" }
        }
        Tool(Icons.Outlined.Refresh, "Refresh apps") { packageRefresh++ }
    }
    val status = when {
        active?.online != true -> connection
        packageError -> "Cannot load apps. Refresh and try again."
        loadingApps -> "Loading app info…"
        index != null && !index.hasLabels -> "App names unavailable. Showing packages and versions."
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
        if (filtered.isEmpty() && status == null) Label("No matching apps", muted, mod = Modifier.align(Alignment.Center))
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
                    if (order.ascending) "Ascending" else "Descending",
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
            Tool(Icons.Outlined.Terminal, "View app logs", action = openLog)
            Tool(Icons.Outlined.FileDownload, "Export APK") { action(AppAction.EXPORT) }
            Tool(Icons.Outlined.FolderOpen, "Open cache folder") { action(AppAction.CACHE) }
            Tool(Icons.Outlined.Key, "Permissions") { action(AppAction.PERMISSIONS) }
        }
    }
}
