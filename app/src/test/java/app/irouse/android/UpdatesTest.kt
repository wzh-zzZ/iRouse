package app.irouse.android

import org.junit.Assert.*
import org.junit.Test
import java.net.URL

class UpdatesTest {
    @Test fun comparesNumbersAndNeverDowngrades() {
        assertEquals("1.10.0", newerRelease("v1.10.0", "1.9.9"))
        assertEquals("2.0.0", newerRelease("v2.0.0", "1.99.99"))
        assertNull(newerRelease("v1.8.0", "1.8.0"))
        assertNull(newerRelease("v1.7.9", "1.8.0"))
        for (s in listOf("v1.8.1-rc1", "1.8.1", "v1.08.1", "v2.0.1/other.apk", "v2.0")) {
            assertThrows(IllegalArgumentException::class.java) { newerRelease(s, "1.8.0") }
        }
    }

    @Test fun enforcesDownloadBoundaries() {
        assertTrue(allowedReleaseUrl(URL("https://release-assets.githubusercontent.com/item")))
        for (s in listOf("http://github.com/", "https://github.com.attacker.example/", "https://github.com:1234/",
            "https://attacker.example@github.com/", "https://example.org")) {
            assertFalse(allowedReleaseUrl(URL(s)))
        }
    }

    @Test fun checksAssetSizeAndHash() {
        val hash = "abc".toByteArray().sha256()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash)
        val r = GithubRelease("1.8.0", 3, "sha256:$hash")
        assertTrue(r.matches(3, hash))
        assertFalse(r.matches(2, hash))
        assertFalse(r.matches(3, "abd".toByteArray().sha256()))
        listOf(0L, -1L, 134217729L).forEach { bytes ->
            assertThrows(IllegalArgumentException::class.java) { GithubRelease("1.8.0", bytes, "sha256:$hash") }
        }
        assertThrows(IllegalArgumentException::class.java) { GithubRelease("1.8.0", 10, "missing") }
    }

    @Test fun protectsRingingSnoozedAndUpcomingAlarms() {
        val now = 900000L
        val alarm = WakeAlarm(hour = 7, minute = 0, nextAt = now + 300000)
        assertFalse(canReplaceApp(now, listOf(alarm), false))
        assertFalse(canReplaceApp(now, listOf(alarm.copy(nextAt = now - 1000)), false))
        assertFalse(canReplaceApp(now, emptyList(), true))
        assertTrue(canReplaceApp(now, listOf(alarm.copy(enabled = false)), false))
        assertTrue(canReplaceApp(now, listOf(alarm.copy(nextAt = now + 300001)), false))
    }
}
