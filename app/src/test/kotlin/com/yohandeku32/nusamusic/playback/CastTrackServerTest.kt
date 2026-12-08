package com.yohandeku32.nusamusic.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CastTrackServerTest {
    @Test
    fun byteRangesSupportReceiverSeekingAndClampToTrackLength() {
        assertEquals(30L..59L, castByteRange("bytes=30-59", 100))
        assertEquals(30L..99L, castByteRange("bytes=30-", 100))
        assertEquals(90L..99L, castByteRange("bytes=90-150", 100))
        assertEquals(90L..99L, castByteRange("bytes=-10", 100))
    }

    @Test
    fun byteRangesRejectInvalidOrMultipleSpans() {
        assertNull(castByteRange("bytes=100-", 100))
        assertNull(castByteRange("bytes=20-10", 100))
        assertNull(castByteRange("bytes=0-10,20-30", 100))
        assertNull(castByteRange("bytes=-0", 100))
    }
}
