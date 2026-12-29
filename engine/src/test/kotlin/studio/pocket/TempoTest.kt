package studio.pocket

import kotlin.test.*

class TempoTest {
    @Test fun meter() {
        assertEquals(2.0, Tempo(120).barSeconds())
        assertEquals(3.0, Tempo(60).barSeconds(3))
    }

    @Test fun invalidInputs() {
        assertFailsWith<IllegalArgumentException> { Tempo(0) }
        assertFailsWith<IllegalArgumentException> { Tempo(90).barSeconds(-1) }
    }
}
