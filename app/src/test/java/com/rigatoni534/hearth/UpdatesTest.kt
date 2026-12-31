package com.rigatoni534.hearth

import com.rigatoni534.hearth.update.compareVersions
import com.rigatoni534.hearth.update.fileOf
import com.rigatoni534.hearth.update.plain
import com.rigatoni534.hearth.update.versionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun newerIsNewer() {
        assertTrue(compareVersions("0.1.1", "0.1.0") > 0)
        assertTrue(compareVersions("0.10.0", "0.9.9") > 0)
        assertTrue(compareVersions("1.0.0", "0.99.99") > 0)
        assertTrue(compareVersions("0.1.0", "0.2.0") < 0)
        assertEquals(0, compareVersions("0.1.0", "0.1.0"))
    }

    @Test
    fun eachTakesItsOwnFile() {
        assertEquals("Hearth-0.1.0.apk", fileOf("0.1.0", tv = false))
        assertEquals("Hearth-TV-0.1.0.apk", fileOf("0.1.0", tv = true))
    }

    @Test
    fun onlyVersionTags() {
        assertEquals("0.1.0", versionOf("v0.1.0"))
        assertNull(versionOf("v0.1.0-test"))
        assertNull(versionOf("nightly"))
    }

    @Test
    fun notesArePlain() {
        assertEquals(
            "Hearth 0.2.0: more.\n\nNew\n• One\n• Two",
            plain("Hearth 0.2.0: more.\n\n**New**\n- One\n- Two\n\n**Phones and tablets:** `Hearth-0.2.0.apk` · SHA-256 `abc`\n\n**Android TV:** `Hearth-TV-0.2.0.apk` · SHA-256 `def`\n"),
        )
    }
}
