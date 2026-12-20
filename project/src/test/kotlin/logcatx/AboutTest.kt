package logcatx

import androidx.compose.ui.ImageComposeScene
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import javax.swing.SwingUtilities
import kotlin.test.*

class AboutTest {
    @Test fun developerLinkOpensRepository() = SwingUtilities.invokeAndWait {
        var opened: String? = null
        val handler = object : UriHandler {
            override fun openUri(uri: String) { opened = uri }
        }
        val scene = ImageComposeScene(width = 526, height = 368) {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                AboutContent(AboutPage.DEVELOPER)
            }
        }
        try {
            repeat(2) { scene.render(System.nanoTime()).close() }
            val link = Offset(95f, 92f)
            scene.sendPointerEvent(PointerEventType.Move, link)
            scene.sendPointerEvent(PointerEventType.Press, link, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, link, button = PointerButton.Primary)
            assertEquals("https://github.com/pixel-proccess/LogcatX", opened)
        } finally { scene.close() }
    }

    @Test fun versionAndPages() = SwingUtilities.invokeAndWait {
        assertTrue(appVersion.matches(Regex("""\d+\.\d+\.\d+.*""")), appVersion)
        AboutPage.entries.forEach { section ->
            val scene = ImageComposeScene(width = 526, height = 368) { AboutContent(section) }
            try { scene.render(System.nanoTime()).close() } finally { scene.close() }
        }
    }
}
