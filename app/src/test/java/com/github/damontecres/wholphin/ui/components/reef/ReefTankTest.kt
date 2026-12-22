package com.github.damontecres.wholphin.ui.components.reef

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ReefTankTest {
    private val frame = 1 / 30f

    @Test
    fun `fish never turn around where you can see them`() {
        for (night in listOf(false, true)) {
            val tank = ReefTank(night, Random(4))
            val before = tank.fish.associateWith { it.dir }.toMutableMap()
            repeat(30 * 60 * 10) {
                tank.step(frame)
                for (f in tank.fish) {
                    if (before[f] != f.dir) {
                        assertTrue("${f.kind} turned at ${f.x}", abs(f.x) > ReefTank.HALF_W * f.d + f.size / 2)
                        before[f] = f.dir
                    }
                }
            }
        }
    }

    @Test
    fun `there is always life in the tank and it is drawn from far to near`() {
        val tank = ReefTank(false, Random(9))
        repeat(30 * 60 * 5) {
            tank.step(frame)
            for (i in 1 until tank.fish.size) assertTrue(tank.fish[i - 1].d >= tank.fish[i].d)
            assertTrue(tank.fish.count { abs(it.x) < ReefTank.HALF_W * it.d } >= 2)
            assertTrue(tank.fish.all { it.x.isFinite() && it.z.isFinite() && it.effort > 0f && it.z in 0f..7f })
        }
    }

    @Test
    fun `a struggling TV gets smaller schools but every kind stays`() {
        val tank = ReefTank(false, Random(2))
        assertEquals(tank.fish.size, tank.fish.count { it.shown == 1f })
        tank.fewerFish = true
        tank.step(frame)
        assertTrue("They fade, they don't blink out", tank.fish.all { it.shown > .9f })
        repeat(120) { tank.step(frame) }
        val left = tank.fish.filter { it.shown > 0f }
        assertEquals(24, left.size)
        assertEquals(ReefFishKind.entries.toSet(), left.map { it.kind }.toSet())
    }

    @Test
    fun `night is from 10 PM to 7 AM`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 22, 23), (0..23).filter { ReefTank.isNightHour(it) })
    }
}
