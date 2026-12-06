package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZoneMathTest {
    // A 1000 x 500 image shown in a 500 x 500 view: scale 0.5, bands of 125 px above and below.
    @Test
    fun dragOverWholeImageGivesWholeImage() {
        val rect = ZoneMath.toImageRect(0f, 125f, 500f, 375f, 1000, 500, 500, 500)
        assertEquals(ImageRect(0, 0, 1000, 500), rect)
    }

    @Test
    fun dragIsConvertedWithScaleAndOffset() {
        // View (100,225)-(300,325) is image (200,200)-(600,400).
        val rect = ZoneMath.toImageRect(100f, 225f, 300f, 325f, 1000, 500, 500, 500)
        assertEquals(ImageRect(200, 200, 600, 400), rect)
    }

    @Test
    fun dragOrderDoesNotMatter() {
        val rect = ZoneMath.toImageRect(300f, 325f, 100f, 225f, 1000, 500, 500, 500)
        assertEquals(ImageRect(200, 200, 600, 400), rect)
    }

    @Test
    fun dragOutsideTheImageIsClampedToIt() {
        val rect = ZoneMath.toImageRect(-100f, 0f, 900f, 600f, 1000, 500, 500, 500)
        assertEquals(ImageRect(0, 0, 1000, 500), rect)
    }

    @Test
    fun tapOrTinyDragGivesNoZone() {
        assertNull(ZoneMath.toImageRect(100f, 200f, 102f, 203f, 1000, 500, 500, 500))
        assertNull(ZoneMath.toImageRect(100f, 200f, 100f, 200f, 1000, 500, 500, 500))
    }

    @Test
    fun invalidSizesGiveNoZone() {
        assertNull(ZoneMath.toImageRect(0f, 0f, 100f, 100f, 0, 500, 500, 500))
        assertNull(ZoneMath.toImageRect(0f, 0f, 100f, 100f, 1000, 500, 0, 500))
    }
}
