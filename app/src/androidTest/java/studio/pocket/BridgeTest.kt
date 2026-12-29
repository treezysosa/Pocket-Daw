package studio.pocket

import org.junit.Assert.assertEquals
import org.junit.Test

class BridgeTest {
    @Test fun nativeTiming() {
        assertEquals(88200L, NativeEngine.frameAtTick(3840, 120, 44100))
    }
}
