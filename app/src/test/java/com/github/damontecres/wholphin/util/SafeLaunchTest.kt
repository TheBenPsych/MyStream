package com.github.damontecres.wholphin.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class SafeLaunchTest {
    /** Runs [block] and returns what would have closed the app */
    private fun closedBy(block: () -> Unit): Throwable? {
        var fault: Throwable? = null
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, ex -> fault = ex }
        try {
            block()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
        return fault
    }

    @Test
    fun `a job that fails does not close the app`() {
        val fault =
            closedBy {
                val job = CoroutineScope(Job() + Dispatchers.Default).launch { error("a bad answer") }
                runBlocking { job.join() }
            }
        assertNull(fault)
    }

    @Test
    fun `a failed press leaves the page and the next press alone`() {
        val page = CoroutineScope(Job() + Dispatchers.Default)
        val presses = standAlone(page)
        var second = false
        runBlocking {
            presses.launch { error("a bad answer") }.join()
            presses.launch { second = true }.join()
        }
        assertTrue(second)
        assertTrue((page.coroutineContext[Job]!!).isActive)
    }

    @Test
    fun `leaving the page still stops its jobs`() {
        val page = CoroutineScope(Job() + Dispatchers.Default)
        val job = standAlone(page).launch { kotlinx.coroutines.awaitCancellation() }
        page.coroutineContext[Job]!!.cancel()
        runBlocking { joinAll(job) }
        assertFalse(job.isActive)
    }

    @Test
    fun `only mistakes of our own are told to Tower`() {
        assertNull(HiddenFaults.describe(IOException("Tower is away")))
        assertTrue(HiddenFaults.describe(NoSuchElementException("List is empty"))!!.contains("NoSuchElementException"))
    }

    /** Kotlin's and Compose's own ones close the app or end the page when a job fails */
    @Test
    fun `nothing starts a job that can close the app`() {
        val unsafe =
            Regex(
                "^import (kotlinx\\.coroutines\\.(launch|\\*)|androidx\\.compose\\.runtime\\.(rememberCoroutineScope|\\*))$",
                RegexOption.MULTILINE,
            )
        val sources = File("src/main/java")
        assertTrue("Run from the app folder", sources.isDirectory)
        val found =
            sources
                .walkTopDown()
                .filter { it.extension == "kt" && unsafe.containsMatchIn(it.readText()) }
                .map { it.name }
                .toList()
        assertEquals("Import com.github.damontecres.wholphin.util.launch instead", emptyList<String>(), found)
    }
}
