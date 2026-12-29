package dev.vitreo.launcher.data

import org.junit.Assert.*
import org.junit.Test

class AppSearchIndexTest {
    private val camera = AppRecord("com.example.photo/Camera", "Cámara", "com.example.photo", null)
    private val music = AppRecord("com.player/Music", "Música", "com.player", null)
    private val index = AppSearchIndex(listOf(music, camera))

    @Test fun searchPreservesOrderAndClearsWithoutLosingResults() {
        val all = index.results("")
        assertEquals(listOf(camera, music), all)
        assertEquals(listOf(camera), index.results(" CAMÁRA "))
        assertEquals(listOf(music), index.results("musica"))
        assertTrue(index.results("unknown").isEmpty())
        assertSame(all, index.results("   "))
    }

    @Test fun folderPickerOnlySearchesLabelsAndCatalogChangesRebuildKeys() {
        assertEquals(listOf(camera), index.results("PHOTO"))
        assertTrue(index.results("photo", includePackages = false).isEmpty())
        val renamed = camera.copy(label = "Fotos")
        val changed = AppSearchIndex(listOf(renamed))
        assertTrue(changed.results("camara").isEmpty())
        assertEquals(listOf(renamed), changed.results("fotos"))
    }
}
