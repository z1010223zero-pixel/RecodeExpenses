package com.example.recordexpenses

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoDecoderTest {
    @Test fun orientationMapsAnAsymmetricPointIncludingMirrorCases() {
        val expected = listOf(2 to 3, -2 to 3, -2 to -3, 2 to -3,
            3 to 2, -3 to 2, -3 to -2, 3 to -2)
        expected.forEachIndexed { index, point ->
            val m = PhotoDecoder.transform(index + 1)
            assertEquals(point, (2 * m[0] + 3 * m[1]).toInt() to (2 * m[3] + 3 * m[4]).toInt())
        }
        assertEquals(PhotoDecoder.transform(1).toList(), PhotoDecoder.transform(0).toList())
    }

    @Test fun rotatedPreviewSamplesAgainstDisplayedBounds() {
        assertEquals(4, PhotoDecoder.sample(1600, 800, 6, 200, 400))
        assertEquals(2, PhotoDecoder.sample(1600, 800, 1, 200, 400))
    }

    @Test fun recognitionKeepsDetailWithinMemoryAndDimensionLimits() {
        assertEquals(1, PhotoDecoder.sample(1600, 800, 6, 0, 0))
        assertEquals(4, PhotoDecoder.sample(4001, 4000, 1, 0, 0))
        assertEquals(8, PhotoDecoder.sample(100, 20000, 8, 0, 0))
    }
}
