package com.github.damontecres.wholphin.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameCheckTest {
    private val day = 24L * 60 * 60 * 1000

    private fun run(
        height: Int,
        ms: Double,
        codec: String = "HEVC",
        keepsUp: Boolean = true,
    ) = DecodeRun(height, codec, ms, keepsUp)

    private fun judge(
        mbps: Double = 90.0,
        networkMs: Double = 2.0,
        late: Double = 0.0,
        runs: List<DecodeRun> = listOf(run(1080, 24.0), run(1080, 32.0, "H.264")),
    ) = GameCheckRules.judge(1000, "home", mbps, networkMs, late, runs)

    @Test
    fun theLivingRoomTvsNovemberNumbersAreGood() {
        val r = judge()
        assertEquals(StreamFit.GOOD, r.fit)
        assertEquals(StreamPicture.SHARP, r.picture)
        assertEquals("HEVC", r.codec)
        assertEquals(26.0, r.delayMs, 0.01)
    }

    @Test
    fun passMarksSitWhereTheDesignPutThem() {
        assertEquals(StreamFit.GOOD, GameCheckRules.speedFit(25.0))
        assertEquals(StreamFit.OK, GameCheckRules.speedFit(24.9))
        assertEquals(StreamFit.OK, GameCheckRules.speedFit(12.0))
        assertEquals(StreamFit.BAD, GameCheckRules.speedFit(11.9))
        assertEquals(StreamFit.GOOD, GameCheckRules.delayFit(39.9))
        assertEquals(StreamFit.OK, GameCheckRules.delayFit(70.0))
        assertEquals(StreamFit.BAD, GameCheckRules.delayFit(70.1))
    }

    @Test
    fun aSlowerLinkGetsTheLighterPictureAndIsOnlyOk() {
        val r = judge(mbps = 15.0, runs = listOf(run(1080, 20.0), run(720, 12.0)))
        assertEquals(StreamFit.OK, r.fit)
        assertEquals(StreamPicture.BALANCED, r.picture)
    }

    @Test
    fun aChipThatIsSlowAtFullSizeDropsToTheLighterPicture() {
        val r = judge(runs = listOf(run(1080, 50.0), run(720, 20.0)))
        assertEquals(StreamPicture.BALANCED, r.picture)
        assertEquals(StreamFit.OK, r.fit)
        // No quicker at the smaller size: the full picture stays, and the delay decides
        val same = judge(runs = listOf(run(1080, 50.0), run(720, 49.0)))
        assertEquals(StreamPicture.SHARP, same.picture)
        assertEquals(StreamFit.OK, same.fit)
    }

    @Test
    fun aChipThatCantKeepUpGetsTheLightestPicture() {
        val r = judge(runs = listOf(run(1080, 90.0, keepsUp = false), run(720, 30.0, keepsUp = false)))
        assertEquals(StreamPicture.LIGHT, r.picture)
        assertEquals(StreamFit.OK, r.fit)
    }

    @Test
    fun aStutteringLinkIsNotGoodEnough() {
        assertEquals(StreamFit.BAD, judge(late = 0.2).fit)
        assertEquals(StreamFit.OK, judge(late = 0.05).fit)
        val answers = List(95) { 3.0 } + List(5) { 80.0 }
        assertEquals(0.05, GameCheckRules.lateShare(answers), 0.0001)
        assertEquals(0.5, GameCheckRules.lateShare(List(10) { 3.0 }, lost = 10), 0.0001)
        assertEquals(1.0, GameCheckRules.lateShare(emptyList()), 0.0001)
    }

    @Test
    fun theFirstSlowPicturesDontCount() {
        val r = GameCheckRules.decodeRun(1080, "HEVC", List(15) { 200.0 } + List(165) { 24.0 }, 180)
        assertEquals(24.0, r!!.delayMs, 0.01)
        assertTrue(r.keepsUp)
    }

    @Test
    fun fallingFurtherBehindIsNoticed() {
        val behind = GameCheckRules.decodeRun(1080, "H.264", List(180) { it.toDouble() }, 180)
        assertFalse(behind!!.keepsUp)
        val lostSome = GameCheckRules.decodeRun(1080, "H.264", List(120) { 20.0 }, 180)
        assertFalse(lostSome!!.keepsUp)
        assertNull(GameCheckRules.decodeRun(1080, "H.264", List(20) { 20.0 }, 180))
    }

    @Test
    fun checksAgainOnAnotherNetworkOrAfterAMonth() {
        val r = judge()
        assertTrue(GameCheckRules.needsCheck(null, "home", 1000))
        assertFalse(GameCheckRules.needsCheck(r, "home", 1000 + day))
        assertTrue(GameCheckRules.needsCheck(r, "cabin", 1000 + day))
        assertTrue(GameCheckRules.needsCheck(r, "home", 1000 + 31 * day))
        // The clips weren't ready: asked again after an hour, not at every press
        val half = judge(runs = emptyList())
        assertFalse(half.complete)
        assertFalse(GameCheckRules.needsCheck(half, "home", 1000 + 60_000))
        assertTrue(GameCheckRules.needsCheck(half, "home", 1000 + 2 * 60 * 60 * 1000))
    }

    @Test
    fun theWordsSayWhyAndNeverNameTheServer() {
        val slow = judge(mbps = 5.0)
        assertTrue(GameWords.streamOffReason(PowerNeed.HEAVY, slow).contains("too slow"))
        val away = GameCheckRules.awayResult(1000, "cafe")
        assertEquals("Only at home", GameWords.fitWord(away))
        assertTrue(GameWords.streamOffReason(PowerNeed.HEAVY, away).contains("at home"))
        val ok = judge(mbps = 15.0)
        assertTrue(GameWords.checkLine(ok, fast = true).contains("late"))
        assertFalse(GameWords.checkLine(ok).contains("late"))
        for (r in listOf(slow, away, ok, judge())) {
            assertFalse(GameWords.streamOffReason(PowerNeed.HEAVY, r).contains("Tower"))
        }
    }

    @Test
    fun fastGamesAreFightingMusicAndShooting() {
        assertTrue(GameWords.isFast(listOf("Fighting")))
        assertTrue(GameWords.isFast(listOf("Adventure", "Shooter")))
        assertFalse(GameWords.isFast(listOf("Role-playing (RPG)", "Racing")))
    }
}
