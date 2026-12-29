package studio.pocket

import org.junit.Assert.assertEquals
import org.junit.Test

class BridgeTest {
    @Test fun outputProcessesBuffers() {
        try {
            NativeEngine.clearSong()
            NativeEngine.clip(0, 16, 0, -1, 1, 60, 8000, 0, false, false, false)
            check(NativeEngine.start(120) > 0)
            repeat(100) {
                if (NativeEngine.callbackCount() >= 3) {
                    check(NativeEngine.info(0) > 0)
                    NativeEngine.pause(true)
                    Thread.sleep(100)
                    val held = NativeEngine.position()
                    Thread.sleep(100)
                    check(held > 0 && held == NativeEngine.position())
                    NativeEngine.pause(false)
                    Thread.sleep(250)
                    check(NativeEngine.position() > held)
                    return
                }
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
