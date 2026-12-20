package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

private val tagColors =
    listOf(blue, Color(0xffdb9bd2), accent, Color(0xff76d9c6), amber, Color(0xffceabff))
private val levelColors = listOf(muted, blue, green, amber, red, red)

@Composable
fun Workspace.Logs(export: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val limit = (maxHeight - 238.dp).coerceAtLeast(90.dp)
        val height = detailHeight.coerceIn(90.dp, limit)
        Column(Modifier.fillMaxSize()) {
            Bar(40) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Tool(Icons.Outlined.Terminal, "Logcat ${tab.number}", true) {
                                    current = tab
                                }
                                if (tabs.size > 1)
                                    Tool(Icons.Outlined.Close, "Close tab") {
                                        tabs.remove(tab)
                                        if (current == tab) current = tabs.last()
                                    }
                            }
                            Spacer(
                                Modifier.width(94.dp)
                                    .height(2.dp)
                                    .background(if (current == tab) accent else Color.Transparent)
                            )
                        }
                    }
                    Tool(Icons.Outlined.Add, "New tab") {
                        current = LogTab(nextNumber++, followDefault)
                        tabs.add(current)
                    }
                }
                Tool(Icons.Outlined.FileDownload, "Export", action = export)
            }
            key(current, active?.serial) {
                Filters(current)
                val rows = visible
                val selected = current.selected?.let { id -> rows.find { it.id == id } }
                val scroll = current.scroll
                LaunchedEffect(rows.lastOrNull()?.id, current.follow) {
                    if (current.follow && rows.isNotEmpty()) scroll.scrollToItem(rows.lastIndex)
                }
                LaunchedEffect(selected?.id) {
                    if (selected != null && !current.follow) {
                        val index = rows.indexOf(selected)
                        if (scroll.layoutInfo.visibleItemsInfo.none { it.index == index })
                            scroll.scrollToItem((index - 7).coerceAtLeast(0))
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val wide = maxWidth >= 1000.dp
                    val ids = maxWidth >= 690.dp
                    Column {
                        LogLine(null, wide, ids)
                        Box(Modifier.fillMaxSize()) {
                            LazyColumn(Modifier.fillMaxSize(), state = scroll) {
                                items(rows, key = { it.id }) { LogLine(it, wide, ids) }
                            }
                            VerticalScrollbar(
                                rememberScrollbarAdapter(scroll),
                                Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            )
                            if (rows.isEmpty())
                                Row(
                                    Modifier.align(Alignment.Center),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Label(
                                        when {
                                            displayed.isNotEmpty() -> "No matching logs"
                                            current.paused -> "Paused"
                                            active?.online == true -> "Waiting for new logs…"
                                            else -> connection
                                        },
                                        muted,
                                    )
                                    if (displayed.isNotEmpty() || current.after >= 0)
                                        Tool(Icons.Outlined.Refresh, "Reset view", true) {
                                            chooseProcess()
                                            current.frozen = null
                                            search("")
                                        }
                                }
                        }
                    }
                }
                if (selected != null) {
                    SplitHandle(false) { delta ->
                        detailHeight =
                            (detailHeight.coerceIn(90.dp, limit) - delta).coerceIn(90.dp, limit)
                    }
                    Column(Modifier.fillMaxWidth().height(height).background(Color(0xff1d2026))) {
                        Details(selected)
                    }
                }
            }
        }
    }
}

@Composable
private fun Workspace.Filters(tab: LogTab) {
    Bar(54) {
        Tool(
            if (tab.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
            if (tab.paused) "Resume" else "Pause",
            on = tab.paused,
        ) {
            tab.frozen = if (tab.paused) null else logs
            notice = if (tab.paused) "Display paused" else "Display resumed"
        }
        Tool(Icons.Outlined.DeleteOutline, "Clear view") {
            tab.after = logs.lastOrNull()?.id ?: -1
            tab.selected = null
        }
        Row(
            Modifier.weight(1f)
                .height(34.dp)
                .background(bg, round)
                .border(1.dp, Color(0xff596790), round)
                .padding(start = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, "Search", Modifier.size(17.dp), muted)
            Spacer(Modifier.width(7.dp))
            BoxWithConstraints(Modifier.weight(1f)) {
                if (tab.query.isEmpty()) {
                    val hint = if (maxWidth >= 360.dp) "Filter logs     tag:    package:    message:    level:" else "Filter logs"
                    Label(hint, muted)
                }
                BasicTextField(
                    tab.query,
                    { tab.query = it },
                    Modifier.fillMaxWidth()
                        .onFocusChanged { if (!it.isFocused && current == tab) record() }
                        .onPreviewKeyEvent {
                            if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) {
                                record()
                                true
                            } else false
                        },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle =
                        TextStyle(
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                        ),
                )
            }
            Tool(Icons.Outlined.Close, "Clear query") { tab.query = "" }
            val recent = (history + favorites).distinct()
            Menu(
                recent.ifEmpty { listOf("No recent searches") },
                { recent.getOrNull(it)?.let { text -> tab.query = text } },
            ) {
                Tool(Icons.Outlined.History, "Search history", action = it)
            }
            val q = tab.query.trim()
            Tool(
                if (q in favorites) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                "Save query",
                on = q in favorites,
            ) {
                if (q.isBlank()) notice = "Enter a filter first" else if (!favorites.remove(q)) favorites.add(q)
            }
        }
        Picker(
            Level.entries.map { if (it == Level.VERBOSE) "All levels" else it.name },
            tab.minimum.ordinal,
        ) {
            tab.minimum = Level.entries[it]
        }
        Tool(Icons.AutoMirrored.Outlined.WrapText, "Wrap lines", on = wrap) { wrap = !wrap }
        Tool(Icons.Outlined.VerticalAlignBottom, "Follow latest logs", on = tab.follow) {
            setScrollMode(!tab.follow)
        }
    }
}

@Composable
private fun Workspace.LogLine(row: LogEntry?, wide: Boolean, ids: Boolean) {
    val selected = row != null && current.selected == row.id
    val color =
        when {
            row == null -> Color(0xff22252b)
            selected -> Color(0xff303d60)
            row.level >= Level.ERROR -> Color(0xff382329)
            else -> bg
        }
    val mono = if (row == null) FontFamily.Default else FontFamily.Monospace
    val size = if (row == null) 12.sp else if (wide) 14.sp else 13.sp
    @Composable
    fun Cell(text: String, width: Int, color: Color = muted) =
        Text(
            text,
            Modifier.width(width.dp),
            color,
            size,
            fontFamily = mono,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    Row(
        Modifier.fillMaxWidth()
            .background(color)
            .clickable(enabled = row != null) {
                current.selected = row?.id
            }
            .heightIn(min = if (row == null) 32.dp else if (wide) 27.dp else 25.dp)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(3.dp, 26.dp).background(if (selected) accent else Color.Transparent))
        Box(Modifier.width(if (ids) 28.dp else 19.dp), contentAlignment = Alignment.Center) {
            if (row?.id in marks) Icon(Icons.Outlined.Flag, "Flagged", Modifier.size(14.dp), amber)
        }
        Cell(row?.time ?: "Time", if (wide) 119 else 106)
        if (ids) Cell(row?.pidTid ?: "PID-TID", if (wide) 108 else 91)
        val tagColor = row?.let { tagColors[it.tag.hashCode().mod(tagColors.size)] } ?: muted
        Cell(row?.tag ?: "Tag", if (wide) 140 else 120, tagColor)
        if (wide) Cell(row?.app ?: "Process", 163)
        if (row == null) Cell("Level", 46)
        else {
            Box(Modifier.width(46.dp)) {
                Box(
                    Modifier.size(19.dp, 18.dp)
                        .background(levelColors[row.level.ordinal], RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        row.level.name.take(1),
                        color = bg,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text(
            row?.message ?: "Message",
            color =
                when (row?.level) {
                    null -> muted
                    Level.ERROR,
                    Level.FATAL -> red
                    Level.WARN -> amber
                    else -> fg
                },
            fontSize = size,
            fontFamily = mono,
            maxLines = if (wrap) Int.MAX_VALUE else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Workspace.Details(row: LogEntry) {
    Divider(color = line)
    Bar(39) {
        Label("Log details")
        Label("   ${row.time}   ·   ${row.tag}", muted, 12)
        Space()
        Tool(Icons.Outlined.Flag, "Flag log entry", on = row.id in marks) {
            if (marks.remove(row.id) == null) marks[row.id] = row
        }
        Tool(Icons.Outlined.ContentCopy, "Copy details") {
            notice =
                runCatching {
                        Toolkit.getDefaultToolkit()
                            .systemClipboard
                            .setContents(StringSelection(row.detail), null)
                        "Details copied"
                    }
                    .getOrDefault("Clipboard unavailable")
        }
        Tool(Icons.Outlined.Close, "Close details") { current.selected = null }
    }
    SelectionContainer {
        Column(
            Modifier.fillMaxWidth()
                .background(Color(0xff1d2026))
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(16.dp, 10.dp)
        ) {
            row.detail.lines().forEachIndexed { n, text ->
                Text(
                    text,
                    Modifier.height(23.dp),
                    if (n == 0 && row.level >= Level.ERROR) red else fg,
                    14.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}
