package logcatx

import androidx.compose.ui.ImageComposeScene
import javax.swing.SwingUtilities
import kotlin.test.*

class AboutTest {
    @Test fun versionAndPages() = SwingUtilities.invokeAndWait {
        assertTrue(appVersion.matches(Regex("""\d+\.\d+\.\d+.*""")), appVersion)
        AboutPage.entries.forEach { section ->
            val scene = ImageComposeScene(width = 526, height = 368) { AboutContent(section) }
            try { scene.render(System.nanoTime()).close() } finally { scene.close() }
        }
    }
}
