package logcatx

import androidx.compose.ui.ImageComposeScene
import androidx.compose.material.*
import javax.swing.SwingUtilities
import kotlin.test.*

class EnglishUiTest {
    @Test fun englishNavigationAndCompactPages() = SwingUtilities.invokeAndWait {
        assertEquals(listOf("Logs", "Files", "Apps", "Device", "Favorites", "Settings"), pages)
        assertEquals(listOf("Help", "About the Developer"), AboutPage.entries.map { it.title })
        val w = Workspace()
        val scene = ImageComposeScene(width = 920, height = 480) {
            MaterialTheme(colors = darkColors(surface = panel, background = bg, onSurface = fg)) {
                Surface(color = bg) { w.WorkspaceBody {} }
            }
        }
        try {
            for (index in pages.indices) {
                w.page = index
                scene.render(System.nanoTime()).close()
            }
        } finally { scene.close() }
    }
}
