package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun Workspace.DevicePane() {
    Column(Modifier.fillMaxWidth().fillMaxHeight().background(Color(0xff1f2127))) {
        Bar(40) {
            Label("Device info", bold = true)
            Space()
            Tool(
                if (paneWidth > 320.dp) Icons.Outlined.FullscreenExit
                else Icons.Outlined.Fullscreen,
                "Resize",
            ) {
                paneWidth = if (paneWidth > 320.dp) 320.dp else 410.dp
            }
            Tool(Icons.Outlined.Close, "Collapse") { mirror = false }
        }
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Label(title, accent, 16, true)
            Label(connection, if (active?.online == true) green else amber)
            active?.let { Label("Serial   ${it.serial}", muted) }
            Divider(color = line)
            Label("Logcat", bold = true)
            Label(streamMessage.ifEmpty { "Waiting for device" }, muted)
            Label("Received   $lastId")
            Label("Buffered   ${logs.size} / 5000", muted)
            Label("Processes   ${processes.size}", muted)
        }
    }
}
