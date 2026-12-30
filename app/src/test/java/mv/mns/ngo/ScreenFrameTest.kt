package mv.mns.ngo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The black "Activity history" heading on the dark theme (reviewer, 2026-12-31) came from a screen that built its own
 * frame instead of the shared one (PageFrame), which is what gives every text the theme's colour. Only the shared
 * frame and the main sections' navigation frame may lay a screen out from the phone's edges.
 */
class ScreenFrameTest {
    @Test
    fun onlyTheSharedFramesLayOutAScreenFromThePhonesEdges() {
        val root = File("src/main/java/mv/mns/ngo")
        val own = root.walkTopDown().filter { it.extension == "kt" && it.readText().contains("windowInsetsPadding(WindowInsets.safeDrawing)") }
            .map { it.relativeTo(root).path }.sorted().toList()
        assertEquals(listOf("ui/Components.kt"), own)
    }
}
