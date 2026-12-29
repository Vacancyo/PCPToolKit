package com.pcptoolkit.app.feature.sandbox

import org.junit.Assert.assertEquals
import org.junit.Test
import com.pcptoolkit.sandbox.core.system.am.GameTaskStateCode

class GameTaskStateTest {
    @Test
    fun mapsEveryServerCodeAndTreatsUnknownAsUnknown() {
        assertEquals(GameTaskState.NOT_RUNNING, mapGameTaskState(GameTaskStateCode.NOT_RUNNING))
        assertEquals(GameTaskState.PROCESS_ONLY, mapGameTaskState(GameTaskStateCode.PROCESS_ONLY))
        assertEquals(GameTaskState.STARTING, mapGameTaskState(GameTaskStateCode.STARTING))
        assertEquals(GameTaskState.RETURNABLE, mapGameTaskState(GameTaskStateCode.RETURNABLE))
        assertEquals(GameTaskState.UNKNOWN, mapGameTaskState(GameTaskStateCode.UNKNOWN))
        assertEquals(GameTaskState.UNKNOWN, mapGameTaskState(-99))
    }
}
