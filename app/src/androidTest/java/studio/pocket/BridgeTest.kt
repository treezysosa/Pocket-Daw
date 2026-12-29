package studio.pocket

import org.junit.Assert.assertEquals
import org.junit.Test

class BridgeTest {
    @Test fun outputProcessesBuffers() {
        try {
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.callbackCount() >= 3) return
                Thread.sleep(20)
            }
            error("No sustained Android output callbacks")
        } finally {
            NativeEngine.stop()
        }
    }

    @Test fun nativeTiming() {
        assertEquals(88200L, NativeEngine.frameAtTick(3840, 120, 44100))
    }
}
