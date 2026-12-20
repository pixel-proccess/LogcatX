package logcatx

import androidx.compose.foundation.layout.*
import androidx.compose.material.Checkbox
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class CloseAction(val label: String) {
    ASK("Ask every time"), TRAY("Minimize to tray"), EXIT("Exit")
}

internal class CloseState(initial: CloseAction = CloseAction.ASK, val hasTray: Boolean = false,
                          val persist: (CloseAction) -> Unit = {}) {
    var action by mutableStateOf(initial)
        private set
    var asking by mutableStateOf(false)
        private set
    var visible by mutableStateOf(true)
        private set
    var openRequest by mutableIntStateOf(0)
        private set

    fun configure(value: CloseAction) {
        action = value
        persist(value)
    }

    fun open() {
        // The tray can also be clicked while the visible window is behind another app.
        visible = true
        openRequest++
    }

    fun cancel() { asking = false }

    fun request(minimize: () -> Unit, exit: () -> Unit) = applyChoice(action, false, minimize, exit)

    fun applyChoice(choice: CloseAction, remember: Boolean, minimize: () -> Unit, exit: () -> Unit) {
        asking = choice == CloseAction.ASK
        if (remember) configure(choice)
        when (choice) {
            CloseAction.ASK -> Unit
            CloseAction.TRAY -> if (hasTray) visible = false else minimize()
            CloseAction.EXIT -> exit()
        }
    }

    fun label(choice: CloseAction) =
        if (!hasTray && choice == CloseAction.TRAY) "Minimize" else choice.label
}

@Composable
internal fun CloseState.CloseDialog(minimize: () -> Unit, exit: () -> Unit) {
    var save by remember { mutableStateOf(false) }
    DarkDialog("Close Logcat X", 430, 202, ::cancel) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp, 12.dp)) {
            Text(if (hasTray) "Minimize to the system tray to keep collecting logs. Right-click the tray icon to open Logcat X or exit."
                 else "The system tray is unavailable. Minimize the window to keep collecting logs or exit Logcat X.",
                color = fg, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(save, { save = it })
                Label("Remember my choice")
            }
        }
        Bar(48) {
            Tool(null, "Cancel", action = ::cancel)
            Space()
            Tool(Icons.Outlined.PowerSettingsNew, "Exit", true) {
                applyChoice(CloseAction.EXIT, save, minimize, exit)
            }
            Tool(Icons.Outlined.Remove, label(CloseAction.TRAY), true, true) {
                applyChoice(CloseAction.TRAY, save, minimize, exit)
            }
        }
    }
}
