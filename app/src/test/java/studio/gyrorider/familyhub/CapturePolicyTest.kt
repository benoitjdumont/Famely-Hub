package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapturePolicyTest {
    private val mb = 1024L * 1024

    private fun file(name: String, sizeMb: Long, addedAt: Long, inUse: Boolean = false) =
        CaptureFile(path = name, sizeBytes = sizeMb * mb, addedAt = addedAt, inUse = inUse)

    @Test
    fun nothingRemovedWhenUnderLimit() {
        val result = CapturePolicy.removalsToFitLimit(listOf(file("a", 40, 1), file("b", 40, 2)), 100 * mb)
        assertTrue(result.files.isEmpty())
        assertFalse(result.stillOverLimit)
    }

    @Test
    fun oldestUnusedRemovedFirstUntilUnderLimit() {
        val files = listOf(file("new", 40, 30), file("old", 40, 10), file("mid", 40, 20))
        // Total 120 MB, limit 100 MB: removing the oldest (40 MB) is enough.
        val result = CapturePolicy.removalsToFitLimit(files, 100 * mb)
        assertEquals(listOf("old"), result.files.map { it.path })
        assertFalse(result.stillOverLimit)
    }

    @Test
    fun captureInUseIsNeverRemoved() {
        val files = listOf(file("kept", 60, 1, inUse = true), file("other", 60, 2))
        val result = CapturePolicy.removalsToFitLimit(files, 100 * mb)
        assertEquals(listOf("other"), result.files.map { it.path })
        assertFalse(result.stillOverLimit)
    }

    @Test
    fun reportsWhenCapturesInUseStillExceedLimit() {
        val files = listOf(file("a", 70, 1, inUse = true), file("b", 70, 2, inUse = true), file("c", 10, 3))
        val result = CapturePolicy.removalsToFitLimit(files, 100 * mb)
        assertEquals(listOf("c"), result.files.map { it.path })
        assertTrue(result.stillOverLimit)
    }

    @Test
    fun reducedSizeKeepsAspectRatioAndNeverEnlarges() {
        assertEquals(1600 to 900, CapturePolicy.reducedSize(3200, 1800))
        assertEquals(900 to 1600, CapturePolicy.reducedSize(1800, 3200))
        assertEquals(800 to 600, CapturePolicy.reducedSize(800, 600))
        assertEquals(0 to 0, CapturePolicy.reducedSize(0, 600))
    }
}
