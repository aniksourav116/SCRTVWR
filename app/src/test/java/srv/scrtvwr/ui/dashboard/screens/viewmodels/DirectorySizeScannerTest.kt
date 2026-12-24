package srv.scrtvwr.ui.dashboard.screens.viewmodels

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import srv.scrtvwr.ui.sort.DirectorySortOrder
import java.io.File
import java.nio.file.Files

class DirectorySizeScannerTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun countsNestedAndHiddenFilesAndEmptyFolders() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        root.resolve("photos/one.jpg").writeSizedFile(12)
        root.resolve("photos/nested/two.mp4").writeSizedFile(30)
        root.resolve("photos/.hidden").writeSizedFile(8)
        root.resolve("photos/.hidden-folder/three.bin").writeSizedFile(5)
        assertTrue(root.resolve("photos/empty").mkdirs())
        val scanner = DirectorySizeScanner(root)

        assertEquals(DirectorySize(55, DirectorySizeStatus.Complete), scanner.measure(root.resolve("photos")))
        assertEquals(DirectorySize(30, DirectorySizeStatus.Complete), scanner.measure(root.resolve("photos/nested")))
        assertEquals(DirectorySize(0, DirectorySizeStatus.Complete), scanner.measure(root.resolve("photos/empty")))
    }

    @Test
    fun skipsAndroidTreeAndPathsOutsideInternalRoot() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        root.resolve("Android/data/app/cache.bin").writeSizedFile(100)
        root.resolve("Download/file.bin").writeSizedFile(7)
        val outside = temporaryFolder.newFolder("internal-other")
        outside.resolve("file.bin").writeSizedFile(200)
        val scanner = DirectorySizeScanner(root)

        assertEquals(DirectorySizeStatus.Skipped, scanner.measure(root.resolve("Android")).status)
        assertEquals(DirectorySizeStatus.Skipped, scanner.measure(root.resolve("Android/data/app")).status)
        assertEquals(DirectorySizeStatus.Skipped, scanner.measure(outside).status)
        assertEquals(DirectorySize(7, DirectorySizeStatus.Partial), scanner.measure(root))
    }

    @Test
    fun distinguishesMissingDirectoryFromEmptyDirectory() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        assertEquals(DirectorySizeStatus.Unavailable, DirectorySizeScanner(root).measure(root.resolve("gone")).status)
    }

    @Test
    fun skipsSymbolicLinkLoopsAndFilesOutsideTheRoot() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        val outside = temporaryFolder.newFile("outside.bin").apply { writeBytes(ByteArray(100)) }
        root.resolve("actual.bin").writeSizedFile(5)
        try {
            try {
                Files.createSymbolicLink(root.resolve("loop").toPath(), root.toPath())
                Files.createSymbolicLink(root.resolve("outside").toPath(), outside.toPath())
            } catch (error: Exception) {
                assumeNoException("Symbolic link creation is unavailable on this host", error)
            }
            assertEquals(DirectorySizeStatus.Skipped, DirectorySizeScanner(root).measure(root.resolve("loop")).status)
            assertEquals(DirectorySize(5, DirectorySizeStatus.Partial), DirectorySizeScanner(root).measure(root))
        } finally {
            // Remove links before TemporaryFolder recursively cleans up the fixture.
            Files.deleteIfExists(root.resolve("loop").toPath())
            Files.deleteIfExists(root.resolve("outside").toPath())
        }
    }

    @Test
    fun cancelledScansDoNotReturnASize() = runBlocking {
        val scanner = DirectorySizeScanner(temporaryFolder.newFolder("internal"))
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().cancel()
            scanner.measure(temporaryFolder.root)
            fail("A cancelled scan must stop")
        }
        job.join()
        assertTrue(job.isCancelled)
    }

    @Test
    fun freshScannerRecalculatesAfterFilesChange() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        val file = root.resolve("file.bin").apply { writeSizedFile(4) }
        assertEquals(4L, DirectorySizeScanner(root).measure(root).bytes)
        file.writeSizedFile(9)
        assertEquals(9L, DirectorySizeScanner(root).measure(root).bytes)
    }

    @Test
    fun savedDescendantsAreReusedAcrossScannersUntilExplicitReload() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        val file = root.resolve("photos/nested/file.bin").apply { writeSizedFile(4) }
        val totals = HashMap<String, DirectorySize>()
        DirectorySizeScanner(root, totals).measure(root)
        file.writeSizedFile(9)

        val scanner = DirectorySizeScanner(root, totals)
        var calculations = 0
        assertEquals(4L, scanner.measure(root.resolve("photos/nested")) { calculations++ }.bytes)
        assertEquals(4L, scanner.measure(root.resolve("photos")) { calculations++ }.bytes)
        assertEquals(4L, scanner.measure(root) { calculations++ }.bytes)
        assertEquals(0, calculations)
        assertEquals(DirectorySize(4, DirectorySizeStatus.Complete), scanner.cached(root.resolve("photos/nested")))
    }

    @Test
    fun explicitReloadReplacesAllDescendantsAndKeepsPreviousParentVisibleUntilComplete() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        val file = root.resolve("photos/nested/file.bin").apply { writeSizedFile(4) }
        val scanner = DirectorySizeScanner(root)
        scanner.measure(root)
        file.writeSizedFile(9)

        var sawPreviousParent = false
        val result = scanner.measure(root, recalculate = true) {
            if (scanner.cached(root.resolve("photos/nested"))?.bytes == 9L && scanner.cached(root)?.bytes == 4L) {
                sawPreviousParent = true
            }
        }
        assertTrue(sawPreviousParent)
        assertEquals(9L, result.bytes)
        assertEquals(9L, scanner.cached(root.resolve("photos"))?.bytes)
        assertEquals(9L, scanner.cached(root.resolve("photos/nested"))?.bytes)
    }

    @Test
    fun cancellingAParentKeepsCompletedDescendantsWithoutSavingIncompleteTotals() = runBlocking {
        val root = temporaryFolder.newFolder("internal")
        root.resolve("photos/nested/file.bin").writeSizedFile(4)
        val totals = HashMap<String, DirectorySize>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            DirectorySizeScanner(root, totals).measure(root) { currentCoroutineContext().cancel() }
        }
        job.join()
        assertTrue(job.isCancelled)
        val scanner = DirectorySizeScanner(root, totals)
        assertEquals(DirectorySize(4, DirectorySizeStatus.Complete), scanner.cached(root.resolve("photos/nested")))
        assertEquals(null, scanner.cached(root.resolve("photos")))
        assertEquals(null, scanner.cached(root))
    }

    @Test
    fun sizeSortingOrdersFoldersByTotalsAndKeepsUnknownFoldersLast() {
        val small = folder("small", DirectorySize(1, DirectorySizeStatus.Complete))
        val large = folder("large", DirectorySize(100, DirectorySizeStatus.Partial))
        val skipped = folder("Android", DirectorySize(status = DirectorySizeStatus.Skipped))
        val file = DirectoryEntry("file.bin", "/file.bin", false, 1_000, 0)
        val entries = listOf(skipped, small, file, large)
        assertEquals(listOf(large, small, skipped, file), entries.sortedForPurgeMode(DirectorySortOrder.LargestFirst))
        assertEquals(listOf(small, large, skipped, file), entries.sortedForPurgeMode(DirectorySortOrder.SmallestFirst))
    }

    @Test
    fun purgeModeOnlyActivatesWithinInternalStorage() {
        val root = temporaryFolder.root.path
        val state = DirectoryUiState(rootPath = root, internalStorageRoot = root, purgeModeEnabled = true)
        assertTrue(state.isPurgeModeActive)
        assertTrue(state.copy(currentPath = File(root, "photos").path).isPurgeModeActive)
        assertFalse(state.copy(currentPath = "$root-other").purgeModeAvailable)
        assertFalse(state.copy(currentPath = "http://192.168.1.20/").isPurgeModeActive)
        assertFalse(state.copy(internalStorageRoot = null).purgeModeAvailable)
        assertFalse(state.copy(purgeModeEnabled = false).isPurgeModeActive)
    }

    private fun File.writeSizedFile(bytes: Int) {
        parentFile?.mkdirs()
        writeBytes(ByteArray(bytes))
    }

    private fun folder(name: String, size: DirectorySize) =
        DirectoryEntry(name, "/$name", true, 0, 0, directorySize = size)
}
