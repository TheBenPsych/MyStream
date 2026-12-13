package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.services.isPutBackCopy
import com.github.damontecres.wholphin.services.isUpdateFor
import com.github.damontecres.wholphin.util.Version
import org.junit.Assert
import org.junit.Test

/** Bug batch 2 (P1): a put-back copy must not be offered the version it was put back from */
class TestPutBackUpdates {
    private fun v(n: Int) = Version.fromString("v1.0.$n")

    @Test
    fun `normal copy is offered anything newer`() {
        // Build 856 carries the hidden number 1712
        Assert.assertTrue(v(857).isUpdateFor(v(856), 1712))
        Assert.assertFalse(v(856).isUpdateFor(v(856), 1712))
        Assert.assertFalse(v(855).isUpdateFor(v(856), 1712))
        Assert.assertFalse(isPutBackCopy(1712))
    }

    @Test
    fun `put-back copy skips the version it left and takes the next one`() {
        // Put back from 857 (hidden 1714): version 856 again, under hidden number 1715
        Assert.assertTrue(isPutBackCopy(1715))
        Assert.assertFalse(v(857).isUpdateFor(v(856), 1715))
        Assert.assertTrue(v(858).isUpdateFor(v(856), 1715))
    }
}
