package com.lx.tracklist.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MinSpacingGateTest {

    @Test
    fun backToBackCallsAtZeroSleepZeroThreeThousandAndThreeThousand() = runTest {
        var now = 0L
        val sleeps = mutableListOf<Long>()
        val gate = MinSpacingGate(
            minSpacingMs = 3_000L,
            clock = { now },
            sleeper = { ms ->
                sleeps.add(ms)
                now += ms
            }
        )

        gate.await()
        assertEquals(emptyList<Long>(), sleeps)
        gate.await()
        assertEquals(listOf(3_000L), sleeps)
        gate.await()
        assertEquals(listOf(3_000L, 3_000L), sleeps)
    }

    @Test
    fun callAfterFiveThousandMsDoesNotSleep() = runTest {
        var now = 0L
        val sleeps = mutableListOf<Long>()
        val gate = MinSpacingGate(
            minSpacingMs = 3_000L,
            clock = { now },
            sleeper = { ms ->
                sleeps.add(ms)
                now += ms
            }
        )

        gate.await()
        now += 5_000L
        gate.await()
        assertEquals(emptyList<Long>(), sleeps)
    }

    @Test
    fun callAfterOneThousandMsSleepsTwoThousandMs() = runTest {
        var now = 0L
        val sleeps = mutableListOf<Long>()
        val gate = MinSpacingGate(
            minSpacingMs = 3_000L,
            clock = { now },
            sleeper = { ms ->
                sleeps.add(ms)
                now += ms
            }
        )

        gate.await()
        now += 1_000L
        gate.await()
        assertEquals(listOf(2_000L), sleeps)
        assertEquals(3_000L, now)
    }
}
