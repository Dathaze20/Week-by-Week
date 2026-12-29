package io.github.dathaze20.weekbyweek.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which published build counts as an update: the same rule Android itself applies. */
class UpdateVersionTest {
    private val installed = 100 // 0.1.0

    @Test fun aHigherVersionCodeIsAnUpdate() {
        assertTrue(UpdateVersion.isNewer(101, installed))
        assertTrue(UpdateVersion.isNewer(10000, installed))
    }

    @Test fun theSameOrAnOlderBuildIsNeverOffered() {
        assertFalse(UpdateVersion.isNewer(100, installed))
        assertFalse(UpdateVersion.isNewer(99, installed))
        assertFalse(UpdateVersion.isNewer(null, installed))
    }

    @Test fun sizeIsReportedInMegabytesOrNotAtAll() {
        val update = AvailableUpdate(101, "0.1.1", "", "u", "WeekByWeek.apk", 15_728_640, "a".repeat(64))
        assertEquals("15.0 MB", update.readableSize)
        assertEquals("", update.copy(apkBytes = 0).readableSize)
    }
}
