package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal const val projectUrl = "https://github.com/pixel-proccess/LogcatX"

enum class AboutPage(val title: String) {
    HELP("Help"), DEVELOPER("About the Developer")
}

internal val appVersion by lazy {
    AboutPage::class.java.getResourceAsStream("/logcatx-version.txt")
        ?.bufferedReader()?.use { it.readText().trim() } ?: "dev"
}

@Composable
fun AboutMenu(open: (AboutPage) -> Unit) {
    Menu(AboutPage.entries.map { it.title }, { open(AboutPage.entries[it]) }) { show ->
        Tool(null, "About", action = show)
    }
}

@Composable
fun AboutContent(section: AboutPage) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(24.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(LogcatIcon, null, Modifier.size(34.dp))
                Label("Logcat X", size = 20, bold = true)
                Label("v$appVersion", muted)
                Space()
                if (section == AboutPage.DEVELOPER) {
                    Label("Developer", muted, 12)
                    Label("WOIOIOW", accent, 14, true)
                }
            }
            Divider(color = line)
            if (section == AboutPage.DEVELOPER) {
                SelectionContainer {
                    Text(buildAnnotatedString {
                        val style = SpanStyle(color = accent, textDecoration = TextDecoration.Underline)
                        withLink(LinkAnnotation.Url(projectUrl, TextLinkStyles(style = style))) {
                            append(projectUrl)
                        }
                    }, fontSize = 14.sp)
                }
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (section) {
                        AboutPage.DEVELOPER -> {
                            Paragraph("As steam engines roared to life, the weaver’s spinning wheel fell quiet. Today, AI writes code. One day, we may close our last IDE.")
                            Paragraph("The weaver’s fingers still remember the tension of a thread. I remember late nights watching logs race past until a single line of red gave me a thread to follow.")
                            Paragraph("That’s why I built Logcat X. I wanted to carry the parts of the IDE I’d miss most into whatever comes next.")
                            Text("Logcat X is open source. I hope it helps you find that thread a little sooner.", color = accent, fontSize = 13.sp, lineHeight = 21.sp)
                        }
                        AboutPage.HELP -> {
                            Paragraph("Connect a device — Enable USB debugging, approve the prompt on your phone, then select the device at the top.")
                            Paragraph("Control the device — Click, hold or drag on the live scrcpy video. Use the camera to save the displayed frame. Switch to device info or collapse the panel to stop streaming.")
                            Paragraph("Filter processes — Select categories or individual processes. Selected processes appear below the categories. Choose All processes to reset.")
                            Paragraph("Search logs — Use keywords or tag:, package:, message: and level:. Separate terms with spaces to match all of them. Use a minus sign to exclude a term, as in level:ERROR -tag:Network.")
                            Paragraph("Inspect logs — Click a row for details or use the flag to mark it. In Settings, choose whether to follow new logs or keep your position.")
                            Paragraph("Manage files — Start at / or open shared storage. Hover over Access to see permissions. Right-click a file to download it or a folder to upload there. Rename and delete are available in writable locations.")
                        }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, color = fg, fontSize = 14.sp, lineHeight = 23.sp)
}
