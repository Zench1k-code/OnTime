package com.example.ontime.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmDelayTest {

    @Test
    fun secondsOfTheCurrentMinuteAreTakenAway() {
        // 10 minutes left, 20 seconds of this minute already passed -> 9 min 40 s
        assertEquals(580_000L, delayMillis(minutesUntil = 10, secondsIntoMinute = 20))
    }

    @Test
    fun exactMinuteGivesFullDelay() {
        assertEquals(600_000L, delayMillis(minutesUntil = 10, secondsIntoMinute = 0))
    }

    @Test
    fun ringMinuteAlreadyStartedRingsRightAway() {
        assertEquals(0L, delayMillis(minutesUntil = 0, secondsIntoMinute = 30))
    }
}
