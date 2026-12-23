package com.github.damontecres.wholphin.ui.components.reef

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

class ReefTankTest {
    private val frame = 1 / 30f

    private fun tank(seed: Int) = ReefTank(ReefFrame.load(File("src/main/assets/reef/people.bin").inputStream()), Random(seed))

    private fun ReefTank.run(
        minutes: Int,
        look: () -> Unit,
    ) = repeat(30 * 60 * minutes) {
        step(frame)
        look()
    }

    @Test
    fun `fish never turn around where you can see them`() {
        val tank = tank(4)
        val animals = tank.animals.associateWith { it.way }.toMutableMap()
        val schools = tank.schools.associateWith { it.way }.toMutableMap()
        tank.run(15) {
            for (a in tank.animals) {
                if (animals[a] != a.way) {
                    assertTrue("${a.kind} turned at ${a.x}", abs(a.x) > a.z / ReefTank.WIDE + a.length / 2)
                    animals[a] = a.way
                }
            }
            for (s in tank.schools) {
                if (schools[s] != s.way) {
                    for (i in 0 until s.count) {
                        val at = abs(s.places[i * 4])
                        assertTrue("${s.kind} turned at $at", at > s.places[i * 4 + 2] / ReefTank.WIDE)
                    }
                    schools[s] = s.way
                }
            }
        }
    }

    @Test
    fun `there is always a whale shark or another big animal in view`() {
        val tank = tank(9)
        tank.run(10) {
            assertTrue(tank.animals.count { !it.away && abs(it.x) < it.z / ReefTank.WIDE } >= 2)
            for (a in tank.animals) {
                if (a.away || ReefTank.outOfSight(a.x, a.z, a.length)) continue
                assertTrue("${a.kind} at ${a.x} ${a.y} ${a.z}", a.y in -1f..13f && a.z in 10.3f..45f)
            }
            assertTrue(tank.jellies.all { abs(it.x) < 14f && it.y in 4f..11f })
        }
    }

    @Test
    fun `a struggling TV gets smaller schools and fewer visitors but every kind stays`() {
        val tank = tank(2)
        tank.fewerFish = true
        assertTrue(tank.schools.all { tank.shown(it) in 1 until it.count })
        assertEquals(ReefSchoolKind.entries.toSet(), tank.schools.map { it.kind }.toSet())
        assertEquals(ReefKind.entries.toSet(), tank.animals.map { it.kind }.toSet())
        var most = 0
        tank.run(20) { most = maxOf(most, tank.crowd.guests.size) }
        assertTrue("$most people", most in 5..15)
    }

    @Test
    fun `visitors come and go, everyone gets a turn, and nobody stands inside someone else`() {
        val tank = tank(7)
        val seen = HashSet<ReefPerson>()
        val kinds = HashSet<ReefPartyKind>()
        var most = 0
        tank.run(40) {
            val crowd = tank.crowd
            most = maxOf(most, crowd.guests.size)
            for (g in crowd.guests) {
                seen += g.person
                assertTrue(g.x.isFinite() && g.z in 6f..9.9f && g.body.bones.all { it.isFinite() })
            }
            for (p in crowd.parties) {
                kinds += p.kind
                val stands = p.bench == null && p.width > 0f && !p.leaving
                if (!stands) continue
                for (o in crowd.parties) {
                    if (o !== p && o.bench == null && o.width > 0f && !o.leaving) {
                        assertTrue(abs(o.x - p.x) >= (o.width + p.width) / 2)
                    }
                }
            }
        }
        assertEquals(ReefPerson.entries.toSet(), seen)
        assertEquals(ReefPartyKind.entries.toSet(), kinds)
        assertTrue("$most people", most in 12..34)
    }

    @Test
    fun `sitting people sit and standing people have their feet on the floor`() {
        val tank = tank(3)
        tank.run(10) {
            for (g in tank.crowd.guests) {
                if (!g.looking || g.walk > 0f || g.next > 4f) continue
                val feet = minOf(g.body.place(13, 1), g.body.place(16, 1)) + g.lift
                val hips = g.body.place(0, 1) + g.lift
                assertTrue("${g.person} ${g.pose}: feet at $feet", feet > -.12f)
                if (g.pose == ReefPose.LOOK && !g.rolls) assertTrue("feet at $feet", feet < .2f)
                if (g.pose.sits) assertTrue("${g.person} ${g.pose}: hips at $hips", hips in 0.4f..0.75f)
            }
        }
    }
}
