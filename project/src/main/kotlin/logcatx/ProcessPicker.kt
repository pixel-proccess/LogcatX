package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val groups = listOf(AppKind.USER, AppKind.SYSTEM, AppKind.SERVICE, AppKind.OTHER)

@Composable
fun Workspace.ProcessPicker() {
    var open by remember(generation) { mutableStateOf(false) }
    Box {
        Row(
            Modifier.width(220.dp).height(33.dp).background(bg, round)
                .border(1.dp, if (open) accent else line, round)
                .clickable { open = true }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            groups.filter { it in processKinds }.forEach { KindIcon(it) }
            val summary = when {
                selectedProcesses.size > 1 -> "${selectedProcesses.size} selected"
                processFilter != null -> processFilter.orEmpty()
                processKinds.isEmpty() -> "All processes"
                processKinds.size == 1 -> processKinds.first().label
                else -> "${processKinds.size} categories"
            }
            Label(summary, mod = Modifier.weight(1f))
            if (processKinds.isNotEmpty() || selectedProcesses.isNotEmpty()) {
                Tool(Icons.Outlined.Close, "Clear process filter") { chooseProcess() }
            }
            Icon(Icons.Outlined.KeyboardArrowDown, "Select processes", Modifier.size(16.dp))
        }
        DropdownMenu(open, { open = false }, Modifier.width(352.dp)) {
            ProcessOptions { open = false }
        }
    }
}

@Composable
internal fun Workspace.ProcessOptions(dismiss: () -> Unit) {
    val selected = selectedProcesses
    val all = selected.isEmpty() && processKinds.isEmpty()
    val rows = current.frozen ?: logs
    val latest = remember(rows) { rows.associateBy { it.app } }
    val byKind = processes.associateWith { kindOf(latest.getValue(it)) }
    val remaining = processes.filter { it !in selected && (processKinds.isEmpty() || byKind[it] in processKinds) }
    val list = rememberLazyListState()
    val count = selected.size + remaining.size
    Box(Modifier.width(352.dp).height((184 + minOf(count.coerceAtLeast(1), 7) * 36).dp)) {
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            item(key = "all") {
                Row(Modifier.fillMaxWidth().height(38.dp).clickable { chooseProcess(); dismiss() }
                    .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Apps, null, Modifier.size(18.dp), accent)
                    Label("All processes", if (all) accent else fg, mod = Modifier.weight(1f))
                    if (all) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), accent)
                }
                Divider(color = line)
            }
            items(groups, key = { "kind:$it" }) { kind ->
                ProcessCheck(kind, kind.label, kind in processKinds, byKind.values.count { it == kind }) {
                    toggleProcessKind(kind)
                }
            }
            item { Divider(color = line) }
            items(selected.toList(), key = { "selected:$it" }) { name ->
                ProcessCheck(byKind[name] ?: packages?.classify(name), name, true) { toggleProcess(name) }
            }
            if (selected.isNotEmpty()) item { Divider(color = accent) }
            items(remaining, key = { "available:$it" }) { name ->
                ProcessCheck(byKind[name], name, false) { toggleProcess(name) }
            }
            if (count == 0) item { Label("No matching processes", muted, mod = Modifier.padding(10.dp)) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun ProcessCheck(kind: AppKind?, name: String, checked: Boolean, count: Int? = null, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(36.dp)
        .toggleable(checked, role = Role.Checkbox) { toggle() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KindIcon(kind)
        Box(Modifier.weight(1f)) { Hint(name) { Label(name, if (checked) accent else fg) } }
        if (count != null) Label(count.toString(), muted, 12)
        Checkbox(checked, onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = muted))
    }
}
