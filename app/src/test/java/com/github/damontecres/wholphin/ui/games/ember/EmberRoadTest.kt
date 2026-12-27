package com.github.damontecres.wholphin.ui.games.ember

import com.github.damontecres.wholphin.services.BenflixHighScores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class EmberRoadTest {
    private val story = EmberSimulator.loadStory()

    @Test
    fun storyHasEverything() {
        assertTrue(story.events.size >= 150)
        assertTrue(story.endings.size >= 10)
        story.lands.forEach { assertTrue("Scene ${it.scene} has art", EmberArt.hasScene(it.scene)) }
        story.stops.forEach { assertTrue("Scene ${it.scene} has art", EmberArt.hasScene(it.scene)) }
        story.endings.forEach { assertTrue("Scene ${it.scene} has art", EmberArt.hasScene(it.scene)) }
        story.events.mapNotNull { it.scene }.forEach { assertTrue("Scene $it has art", EmberArt.hasScene(it)) }
    }

    @Test
    fun runsNeverGetStuck() {
        for (length in listOf("short", "medium", "long")) {
            for ((difficulty, kids) in listOf("easy" to false, "normal" to false, "hard" to false, "normal" to true)) {
                repeat(40) { i ->
                    val r = EmberSimulator.play(story, i * 31L + length.length, length, difficulty, kids)
                    assertTrue(r.ending.isNotBlank())
                    if (kids) assertTrue("Kids runs never fail", r.ending != "turned_back")
                }
            }
        }
    }

    @Test
    fun savesComeBackTheSame() {
        val members = listOf(Member("Ben", "human", listOf("brave"), leader = true), Member("Amy", "elf", listOf("lucky")))
        val e = EmberEngine.newRun(story, RunSetup(members, "healer", "owl", seed = 42))
        repeat(5) { e.travel() }
        val json = EmberJson.encodeToString(RunState.serializer(), e.state)
        val back = EmberJson.decodeFromString(RunState.serializer(), json)
        assertEquals(e.state, back)
    }

    @Test
    fun eachPersonBringsTheirOwnSkill() {
        val members =
            listOf(
                Member("Ben", "human", listOf("brave"), leader = true, role = "merchant"),
                Member("Amy", "elf", listOf("lucky"), role = "healer"),
            )
        val e = EmberEngine.newRun(story, RunSetup(members, "merchant", null, seed = 7))
        assertEquals(setOf("merchant", "healer"), e.roles)
        // Both skills' starting gifts: merchant gold (30 + 40) and healer herbs (2 + 3)
        assertEquals(70, e.state.gold)
        assertEquals(5, e.state.herbs)
        // Someone going home takes their skill with them
        e.state.members[1].gone = true
        assertEquals(setOf("merchant"), e.roles)
        // Old saves without per-person skills use the party's skill
        val old =
            EmberEngine.newRun(
                story,
                RunSetup(listOf(Member("Ben", "human", listOf("brave"), leader = true)), "bard", null, seed = 7),
            )
        assertEquals(setOf("bard"), old.roles)
    }

    private fun four(vararg roles: String) =
        roles.mapIndexed { i, role -> Member("P$i", "human", emptyList(), leader = i == 0, role = role) }

    @Test
    fun lookingForFoodAlwaysHelps() {
        val e = EmberEngine.newRun(story, RunSetup(four("healer", "bard"), "healer", null, seed = 5))
        e.state.food = 3
        assertTrue(e.foodLow)
        val first = e.decider.name
        e.forage()
        assertTrue("Only ${e.state.food} food", e.state.food >= 10)
        assertTrue("The next player decides", e.decider.name != first)
    }

    @Test
    fun aWarmEggHatchesOnTheRoadAndGetsItsOwnPage() {
        val e = EmberEngine.newRun(story, RunSetup(four("healer"), "healer", null, seed = 5))
        e.state.hatchIn = 1
        e.state.warmth = 10
        e.travel()
        assertTrue(e.hatched)
        assertEquals(Phase.RESULT, e.state.phase)
        assertTrue("CRACK" in e.state.shown!!.text)
        e.continueOn()
        assertEquals(Phase.TRAVEL, e.state.phase)
        // From now on the story talks about her, not about an egg
        assertEquals("Hold Ember tight", e.fill("Hold the egg tight"))
        assertEquals("the egg-bearer", e.fill("the egg-bearer"))
        assertTrue("Ember rides on top" in e.endingText(story.ending("turned_back")))
    }

    @Test
    fun everyoneDecidesInTurnAndNobodyDropsOut() {
        val e = EmberEngine.newRun(story, RunSetup(four("healer", "bard", "ranger"), "healer", null, seed = 11))
        val order = mutableListOf<String>()
        repeat(6) {
            order += e.decider.name
            e.camp()
            e.leaveCamp()
        }
        assertEquals(listOf("P0", "P1", "P2", "P0", "P1", "P2"), order)
        repeat(60) { i ->
            val r = EmberSimulator.play(story, i * 17L, "long", "hard", false)
            assertTrue("Party of ${r.party}", r.party >= 4)
        }
    }

    @Test
    fun companyAlongTheWayNeverGetsATurn() {
        val party = four("healer", "bard").mapIndexed { i, m -> if (i == 1) m.copy(plays = false) else m }
        val e = EmberEngine.newRun(story, RunSetup(party, "healer", null, seed = 5))
        repeat(4) {
            assertEquals("P0", e.decider.name)
            e.camp()
            e.leaveCamp()
        }
    }

    @Test
    fun beingGoodAtSomethingHelps() {
        val e = EmberEngine.newRun(story, RunSetup(four("healer", "bard"), "healer", null, seed = 5))
        val riddle =
            story.events
                .flatMap { it.choices }
                .mapNotNull { it.roll }
                .first { (it.bonus["role:bard"] ?: 0) > 0 && it.chance <= 50 }
        val before = e.rollChance(riddle)
        e.camp()
        e.leaveCamp()
        assertEquals("P1", e.decider.name)
        assertTrue(e.deciderHelps(riddle))
        assertTrue(e.rollChance(riddle) > before)
    }

    @Test
    fun aTripSavedByTheOldVersionCarriesOn() {
        // Written before turns, Ember's help and company were saved. Amy had already gone home.
        val old =
            """
            {"setup":{"members":[{"name":"Ben","folk":"human","traits":["brave"],"leader":true}],"role":"healer","pet":"owl","seed":42},
            "rng":42,"day":6,"food":40,"gold":12,"hatchIn":21,"route":["hearthvale"],"miles":10,
            "members":[{"name":"Ben","folk":"human","traits":["brave"],"leader":true,"role":"healer"},
            {"name":"Amy","folk":"elf","traits":["lucky"],"health":0,"gone":true,"goneWhy":"lost hope and went home","role":"bard"},
            {"name":"Theo","folk":"dwarf","traits":["lucky"],"role":"ranger"}]}
            """.trimIndent()
        val e = EmberEngine(story, EmberJson.decodeFromString(RunState.serializer(), old))
        assertEquals("Ben", e.decider.name)
        e.camp()
        e.leaveCamp()
        assertEquals("Theo", e.decider.name)
        e.travel()
        assertTrue(e.state.day > 6)
        assertTrue(e.state.miles > 10)
        assertEquals(e.state, EmberJson.decodeFromString(RunState.serializer(), EmberJson.encodeToString(RunState.serializer(), e.state)))
    }

    @Test
    fun campfireTalesDontRepeat() {
        val members = listOf(Member("Ben", "human", listOf("brave"), leader = true, role = "healer"))
        val e = EmberEngine.newRun(story, RunSetup(members, "healer", null, seed = 3))
        val heard = mutableSetOf<String>()
        repeat(10) {
            e.camp()
            val text = e.state.shown!!.text
            assertEquals(1, text.split("\n").count { it.startsWith("You make camp.") })
            val tale = text.split("\n").first { it.startsWith("You make camp.") }
            assertTrue(tale, heard.add(tale))
            assertTrue(tale, !tale.contains("{"))
            e.leaveCamp()
        }
    }

    @Test
    fun sameNamesGetDifferentCodes() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val codes = BenflixHighScores.uniqueCodes(listOf(a to "Ben", b to "Benny", c to "Amy"))
        assertEquals("BEN", codes[a])
        assertEquals("BE2", codes[b])
        assertEquals("AMY", codes[c])
    }
}
