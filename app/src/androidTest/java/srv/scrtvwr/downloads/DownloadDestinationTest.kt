package srv.scrtvwr.downloads

import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DownloadDestinationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File

    @Before
    fun createDestination() {
        root = File(context.cacheDir, "download-destination-${UUID.randomUUID()}")
        assertTrue(root.mkdir())
    }

    @After
    fun removeDestination() {
        root.deleteRecursively()
    }

    @Test
    fun matchingFileIsSkippedWithoutChangingItsContents() {
        File(root, "photo.jpg").writeText("existing contents")
        val destination = DownloadDestination.open(context, root.path)

        assertNull(destination.pendingFile("photo.jpg"))
        assertEquals("existing contents", File(root, "photo.jpg").readText())
        assertEquals(listOf("photo.jpg"), root.list().orEmpty().toList())
    }

    @Test
    fun matchingFoldersAreReusedRecursivelyAndOnlyMissingFilesAreWritten() {
        val existing = File(root, "Photos/Trip")
        assertTrue(existing.mkdirs())
        File(existing, "old.jpg").writeText("keep")

        val trip = DownloadDestination.open(context, root.path).directory("Photos").directory("Trip")
        assertNull(trip.pendingFile("old.jpg"))
        val missing = requireNotNull(trip.pendingFile("new.jpg"))
        missing.open().use { it.write("new image".toByteArray()) }
        missing.commit()

        assertEquals("keep", File(existing, "old.jpg").readText())
        assertEquals("new image", File(existing, "new.jpg").readText())
        assertEquals(setOf("old.jpg", "new.jpg"), existing.list().orEmpty().toSet())
        assertEquals(listOf("Photos"), root.list().orEmpty().toList())
        assertEquals(listOf("Trip"), File(root, "Photos").list().orEmpty().toList())
        assertNull(trip.pendingFile("new.jpg"))
    }

    @Test
    fun fileBlockingAFolderReportsFailureAndIsPreserved() {
        File(root, "Photos").writeText("keep")

        val result = runCatching { DownloadDestination.open(context, root.path).directory("Photos") }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals("keep", File(root, "Photos").readText())
    }

    @Test
    fun existingDirectoryAlsoBlocksAFileWithTheSameName() {
        assertTrue(File(root, "photo.jpg").mkdir())

        assertNull(DownloadDestination.open(context, root.path).pendingFile("photo.jpg"))
        assertTrue(File(root, "photo.jpg").isDirectory)
    }

    @Test
    fun reusingAFolderCannotFollowASymbolicLinkOutsideTheDestination() {
        val target = File(context.cacheDir, "download-link-target-${UUID.randomUUID()}")
        assertTrue(target.mkdir())
        val link = File(root, "Photos")
        try {
            Os.symlink(target.path, link.path)

            val result = runCatching { DownloadDestination.open(context, root.path).directory("Photos") }

            assertTrue(result.exceptionOrNull() is IOException)
            assertTrue(target.list().orEmpty().isEmpty())
        } finally {
            link.delete()
            target.delete()
        }
    }
}
