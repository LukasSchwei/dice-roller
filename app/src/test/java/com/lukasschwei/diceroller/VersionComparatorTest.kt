package com.lukasschwei.diceroller

import com.lukasschwei.diceroller.update.VersionComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun detectsNewerVersionsAccurately() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.10.0", "1.2.0"))
        assertTrue(VersionComparator.isNewer("2.0.0", "1.9.9"))
        assertTrue(VersionComparator.isNewer("v1.0.1-beta", "1.0.0"))

        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "v1.0.0"))
        assertFalse(VersionComparator.isNewer("v0.9.9", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v1.2.0", "1.10.0"))
    }
}
