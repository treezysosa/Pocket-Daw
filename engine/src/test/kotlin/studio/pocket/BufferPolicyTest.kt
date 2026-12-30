package studio.pocket

import kotlin.test.*

class BufferPolicyTest {
    @Test fun responsiveGrowsOnlyOnNewDropouts() {
        val p=BufferPolicy(PlaybackMode.LIVE)
        assertEquals(384,p.request(192,700,576,5))
        assertNull(p.request(192,700,384,5))
        assertEquals(576,p.request(192,700,384,7))
        assertEquals(700,p.request(192,700,576,8))
        assertNull(p.request(192,700,700,9))
        assertNull(p.request(192,700,700,0))
    }
    @Test fun leaveUnavailableRoutesAlone() {
        for(mode in PlaybackMode.entries) {
            val p=BufferPolicy(mode)
            assertNull(p.request(0,768,384,0))
            assertNull(p.request(192,768,384,-1))
            assertNull(p.request(192,300,192,0))
        }
        assertNull(BufferPolicy(PlaybackMode.SYSTEM).request(192,768,576,0))
    }
    @Test fun stableNeverShrinks() {
        assertNull(BufferPolicy(PlaybackMode.STABLE).request(128,1024,768,0))
        assertEquals(512,BufferPolicy(PlaybackMode.STABLE).request(128,1024,256,0))
    }
}
