package com.github.damontecres.wholphin.ui.door

import org.junit.Assert.assertEquals
import org.junit.Test

class TestRowOrder {
    private val all = listOf("holiday", "top10", "justreleased", "because", "new").map { it to it.uppercase() }

    private fun words(list: List<PageRows.Choice>) = RowOrder.write(list)

    @Test
    fun `Nothing saved is every row in its usual order`() {
        assertEquals("holiday,top10,justreleased,because,new", words(RowOrder.read("", all)))
    }

    @Test
    fun `The saved order stays as it is and a new row joins after the one it follows`() {
        assertEquals("new,-top10,justreleased,because,holiday", words(RowOrder.read("new,-top10,because,holiday,gone,new", all)))
    }

    @Test
    fun `An order from before keeps Top 10 and Just released on top`() {
        assertEquals(
            "holiday,top10,justreleased,new,-because",
            words(RowOrder.asBefore(RowOrder.read("new,-because,justreleased,top10,holiday", all))),
        )
        assertEquals(
            "new,justreleased,-top10,because",
            words(RowOrder.asBefore(RowOrder.read("new,justreleased,-top10,because", all.drop(1)))),
        )
    }

    @Test
    fun `Saving one page leaves the other pages alone`() {
        val saved = RowOrder.merged("""{"HOME":"keep,-new","MOVIES":"new"}""", mapOf("MOVIES" to "top10,new"))
        assertEquals(mapOf("HOME" to "keep,-new", "MOVIES" to "top10,new"), RowOrder.pages(saved))
        assertEquals(emptyMap<String, String>(), RowOrder.pages("not right"))
    }
}
