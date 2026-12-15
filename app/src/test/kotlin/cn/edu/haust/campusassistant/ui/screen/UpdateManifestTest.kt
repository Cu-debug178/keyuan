package cn.edu.haust.campusassistant.ui.screen

import org.junit.Assert.*
import org.junit.Test

class UpdateManifestTest {
    private val raw = """{
        "stable":{"versionName":"0.3.4","versionCode":41,"apkUrl":"https://github.com/q/project/releases/x.apk","sha256":"abcd"},
        "beta":{"versionName":"0.4.0-beta.1","versionCode":42,"apkUrl":"https://github.com/q/project/releases/b.apk"}
    }"""

    @Test fun betaChannelAndSameVersionCodeUpgradeFollowReference() {
        assertEquals("0.3.4", parseManifest(raw, false, "0.3.4", 40)?.best?.versionName)
        assertEquals("0.4.0-beta.1", parseManifest(raw, true, "0.3.4", 40)?.best?.versionName)
        assertNull(parseManifest(raw, false, "0.3.4", 41)?.best)
        assertEquals("stable", parseManifest(raw, false, "0.3.4-beta.2", 37)?.best?.channel)
        assertNull(parseManifest("""{"stable":{"versionName":"1.0.0"}}""", false)?.best)
    }

    @Test fun apkHashMatchesKnownSha256AndChangesOnTampering() {
        val apk = java.io.File.createTempFile("campus-update-test-", ".apk")
        try {
            apk.writeText("abc")
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", apkSha256(apk))
            apk.appendText("d")
            assertNotEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", apkSha256(apk))
        } finally { apk.delete() }
    }
}
