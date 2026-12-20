package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val lime = Color(0xffaeff72)

@Composable
fun Workspace.DevicePane() {
    Column(Modifier.fillMaxWidth().fillMaxHeight().background(Color(0xff1f2127))) {
        Bar(40) {
            Label(if (demoMode) "设备画面" else "设备信息", bold = true)
            Space()
            Tool(
                if (paneWidth > 320.dp) Icons.Outlined.FullscreenExit
                else Icons.Outlined.Fullscreen,
                "调整大小",
            ) {
                paneWidth = if (paneWidth > 320.dp) 320.dp else 410.dp
            }
            Tool(Icons.Outlined.Close, "收起") { mirror = false }
        }
        if (!demoMode) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Label(title, accent, 16, true)
                Label(connection, if (active?.online == true) green else amber)
                active?.let { Label("序列号   ${it.serial}", muted) }
                Divider(color = line)
                Label("Logcat", bold = true)
                Label(streamMessage.ifEmpty { "等待设备" }, muted)
                Label("已接收   $lastId 条")
                Label("本地缓存   ${logs.size} / 5000 条", muted)
                Label("进程   ${processes.size} 个", muted)
            }
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot()
            Label("  " + devices[device].substringBefore("   "))
            Space()
            Label("1080 × 2244", muted, 12)
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Phone()
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tool(Icons.Outlined.ChevronLeft, "返回") { demo() }
            Tool(Icons.Outlined.RadioButtonUnchecked, "主页") { demo() }
            Tool(Icons.Outlined.CropSquare, "最近任务") { demo() }
            Rule()
            Tool(Icons.Outlined.PhotoCamera, "模拟截图") { preview = true }
        }
    }
}

@Composable
fun Workspace.Phone() {
    val frame = RoundedCornerShape(14)
    BoxWithConstraints(
        Modifier.aspectRatio(300f / 612f)
            .background(Color.Black, frame)
            .border(1.dp, line, frame)
            .padding(5.dp)
            .clip(frame)
            .background(Color(0xff222b30))
    ) {
        val scale = maxWidth.value / 300f
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / 300f, size.height / 612f, Offset.Zero) {
                rotate(-24f, Offset(150f, 160f)) {
                    drawRect(
                        Color(0xff244736),
                        Offset(1f, 96f),
                        androidx.compose.ui.geometry.Size(105f, 62f),
                    )
                    for (i in -6..16) {
                        val color = if (i % 4 == 0) Color(0xff44535a) else Color(0xff313e44)
                        drawLine(color, Offset(i * 36f, -80f), Offset(i * 36f, 520f), 4f)
                        drawLine(color, Offset(-180f, i * 32f), Offset(600f, i * 32f), 4f)
                    }
                }
                drawPath(
                    Path().apply {
                        moveTo(-20f, 340f)
                        quadraticTo(40f, 240f, 128f, 247f)
                        quadraticTo(216f, 254f, 330f, 110f)
                    },
                    Color(0xff285571),
                    style = Stroke(37f),
                )
                drawLine(Color(0xff506068), Offset(0f, 74f), Offset(305f, 310f), 5f)
                drawLine(Color(0xff506068), Offset(15f, 0f), Offset(185f, 385f), 5f)
                drawPath(
                    Path().apply {
                        moveTo(92f, 242f)
                        lineTo(65f, 181f)
                        lineTo(96f, 166f)
                        lineTo(81f, 134f)
                        lineTo(174f, 92f)
                        lineTo(204f, 157f)
                        lineTo(240f, 141f)
                        lineTo(258f, 182f)
                        lineTo(220f, 199f)
                        lineTo(192f, 238f)
                        lineTo(146f, 259f)
                        lineTo(135f, 235f)
                        lineTo(112f, 246f)
                    },
                    lime,
                    style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawCircle(Color.White, 7f, Offset(92f, 242f))
                drawCircle(bg, 4f, Offset(92f, 242f))
                drawCircle(lime.copy(alpha = .25f), 17f, Offset(112f, 246f))
                drawCircle(Color.White, 8f, Offset(112f, 246f))
                drawCircle(lime, 6f, Offset(112f, 246f))
                drawCircle(Color.Black, 6f, Offset(150f, 14f))
            }
        }
        @Composable
        fun Txt(s: String, n: Int, c: Color = Color.White) =
            Text(
                s,
                color = c,
                fontSize = (n * scale).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        Column(Modifier.padding(horizontal = maxWidth * .065f, vertical = maxWidth * .02f)) {
            Row {
                Txt("10:24", 12)
                Space()
                Icon(Icons.Outlined.Wifi, null, Modifier.size((16 * scale).dp), Color.White)
            }
            Spacer(Modifier.height((22 * scale).dp))
            Row {
                Txt("STRIDE.", 18)
                Space()
                Txt("● GPS", 12, lime)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xff141b1c), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(horizontal = maxWidth * .07f)
        ) {
            Spacer(Modifier.height((19 * scale).dp))
            Txt("跑步距离 / km", 12, muted)
            Txt("5.24", 51)
            Row(
                Modifier.fillMaxWidth().padding(vertical = (15 * scale).dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("运动时长" to "28:36", "平均配速" to "5′27″", "心率" to "152").forEach { (label, value)
                    ->
                    Column {
                        Txt(label, 12, muted)
                        Txt(value, 20)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .height((44 * scale).dp)
                    .background(lime, RoundedCornerShape(50))
                    .clickable { running = !running },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    null,
                    Modifier.size((16 * scale).dp),
                    bg,
                )
                Txt(if (running) " 暂停运动" else " 继续运动", 13, bg)
            }
            Spacer(
                Modifier.padding(top = (16 * scale).dp, bottom = (9 * scale).dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth(.38f)
                    .height(3.dp)
                    .background(Color.White, round)
            )
        }
    }
}
