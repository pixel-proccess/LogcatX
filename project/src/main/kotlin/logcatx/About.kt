package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AboutPage(val title: String) {
    HELP("帮助"), DEVELOPER("关于开发者")
}

internal val appVersion by lazy {
    AboutPage::class.java.getResourceAsStream("/logcatx-version.txt")
        ?.bufferedReader()?.use { it.readText().trim() } ?: "dev"
}

@Composable
fun AboutMenu(open: (AboutPage) -> Unit) {
    Menu(AboutPage.entries.map { it.title }, { open(AboutPage.entries[it]) }) { show ->
        Tool(null, "关于", action = show)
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
                    Label("开发者", muted, 12)
                    Label("WOIOIOW", accent, 14, true)
                }
            }
            Divider(color = line)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (section) {
                        AboutPage.DEVELOPER -> {
                            Paragraph("蒸汽机轰鸣的年代，织女手中的纺车渐渐停了下来。如今，AI 开始写代码。也许有一天，我们也会关掉最后一个 IDE。")
                            Paragraph("织女的指尖，依然记得一根线该有的松紧。我也记得，无数个深夜，日志飞快地滚过屏幕，一行红字让我找到了线头。")
                            Paragraph("这就是我做 Logcat X 的初衷。我想把 IDE 里那些用得顺手、舍不得丢的好东西，带到下一个时代。")
                            Text("Logcat X 是一款开源软件。愿我们一起，把这件工具磨得更称手。", color = accent, fontSize = 13.sp, lineHeight = 21.sp)
                        }
                        AboutPage.HELP -> {
                            Paragraph("连接设备　开启 USB 调试并在手机上授权，在顶部选择设备。没有设备时可使用演示模式。")
                            Paragraph("筛选进程　可复选分类或具体进程。已选进程排在分类下方，点击「全部进程」清除筛选。")
                            Paragraph("查找日志　支持关键词、tag:、package:、message:、level:。空格表示同时满足，减号用于排除，例如 level:ERROR -tag:Network。")
                            Paragraph("查看详情　点击日志行展开详情，使用旗帜标记。可在设置中切换跟随最新或停在当前位置。")
                            Paragraph("管理文件　在应用列表点击文件夹图标进入缓存目录。上传和下载受设备权限限制。截图和投屏仅在演示模式展示。")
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
