package studio.pocket

import kotlin.test.*

class CurveToolsTest {
    private val lane=Lane(MASTER,1,listOf(Knot(10,-80),Knot(20,95),Knot(50,80,Curve.Step),Knot(60,0)))
    private val group=setOf(10,20,50)
    private val range=-100..100

    @Test fun movesPreserveSpacingAndRejectCollisions() {
        assertNull(lane.shiftPoints(group,10,0,range))
        val shifted=lane.shiftPoints(group,-100,50,range)!!
        assertEquals(listOf(0,10,40),shifted.map { it.tick })
        assertEquals(listOf(-75,100,85),shifted.map { it.value })
        assertEquals(Curve.Step,shifted.last().curve)
    }

    @Test fun reshapeKeepsOtherPointsAndUsesTime() {
        fun values(edit:LaneEdit)=lane.reshape(group,edit,range).points.map { it.value }
        assertEquals(listOf(-80,-40,80,0),values(LaneEdit.RAMP))
        assertEquals(listOf(80,-95,-80,0),values(LaneEdit.INVERT))
        assertEquals(listOf(80,95,-80,0),values(LaneEdit.REVERSE))
        assertEquals(listOf(-80,-80,-80,0),values(LaneEdit.FLAT))
        assertEquals(Curve.Step,lane.reshape(group,LaneEdit.RAMP,range).points[2].curve)
    }

    @Test fun recordedCurveControlsPlaybackAndTouchReturns() {
        for(curve in Curve.entries) {
            val pass=Pass(lane,Ride.Touch,0,curve)
            pass.sample(100,0)
            pass.sample(200,100)
            pass.release(300)
            assertEquals(curve,pass.lane.points.first { it.tick==100 }.curve)
            assertEquals(listOf(50,50,0,25)[curve.ordinal],pass.lane.at(150,0))
            assertEquals(lane.at(300,0),pass.lane.at(300,0))
        }
    }
}
