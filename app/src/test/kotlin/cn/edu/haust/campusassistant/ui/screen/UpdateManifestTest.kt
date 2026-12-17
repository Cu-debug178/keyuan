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

    @Test fun realV0_3_5ManifestBeatsInstalledV0_3_4AndEqualsSelf() {
        val stable035 = """{"versionName":"0.3.5","versionCode":41,"apkUrl":"https://github.com/q/project/releases/v0.3.5.apk","sha256":"f8c0","channel":"stable"}"""
        val raw035 = """{"stable":$stable035,"beta":{"versionName":"0.2.3-beta.5","versionCode":29,"apkUrl":"https://github.com/q/project/releases/b.apk"}}"""
        val best = parseManifest(raw035, false, "0.3.4", 40)?.best
        assertEquals("0.3.5", best?.versionName)
        assertEquals(41L, best?.versionCode)
        assertNull(parseManifest(raw035, false, "0.3.5", 41)?.best)
        // 同版本号但 versionCode 更高仍视为可升级（参考端 `pickBestRelease` 语义）
        assertEquals("0.3.5", parseManifest(raw035, false, "0.3.5", 40)?.best?.versionName)
    }

    @Test fun changelogHonorsInstalledAndTargetBuildsOfTheSameVersion() {
        val raw = """
            {"stable":{"versionName":"1.1.0","versionCode":13,"apkUrl":"https://example.test/a.apk"},
             "changelog":[
               {"versionName":"1.1.0","versionCode":14,"notes":"future"},
               {"versionName":"1.1.0","versionCode":13,"notes":" target "},
               {"versionName":"1.1.0","versionCode":12,"notes":" previous "},
               {"versionName":"1.1.0","versionCode":11,"notes":"installed"}
             ]}
        """.trimIndent()
        assertEquals("【v1.1.0】\ntarget\n【v1.1.0】\nprevious",
            parseManifest(raw, false, "1.1.0", 11)?.best?.notes)
        assertEquals(" target ", parseManifest(raw, false, "1.1.0", 12)?.best?.notes)
    }

    @Test fun changelogHistoryFiltersBetaAndDeduplicatesByVersionAndBuild() {
        val raw = """{"changelog":[
            {"versionName":"1.1.0","versionCode":5,"notes":"first"},
            {"versionName":"1.1.0","versionCode":5,"notes":"duplicate"},
            {"versionName":"1.0.0","versionCode":6,"notes":"higher build"},
            {"versionName":"1.2.0-beta.1","versionCode":7,"channel":"stable","notes":"prerelease"}
        ]}"""
        assertEquals(
            listOf("higher build", "first"),
            parseManifest(raw, false)?.changelog?.map { it.notes },
        )
        assertEquals(
            listOf("prerelease", "higher build", "first"),
            parseManifest(raw, true)?.changelog?.map { it.notes },
        )
    }

    @Test fun manifestAndApkCandidatesFollowUpstreamMirrorThenRawThenJsdelivrOrder() {
        val manifest = UpdateCenter.buildRepoJsonUrls(UpdateCenter.MANIFEST_FILE, cacheBuster = 42L)
        val raw = "https://raw.githubusercontent.com/${UpdateCenter.UPDATE_REPO}/main/update-manifest.json?t=42"
        val expected = UpdateCenter.GITHUB_MIRROR_PREFIXES.map { it + raw } + raw +
            "https://cdn.jsdelivr.net/gh/${UpdateCenter.UPDATE_REPO}@main/update-manifest.json"
        assertEquals(expected, manifest)
        assertEquals(manifest.size, manifest.distinct().size)

        val githubApk = "https://github.com/q/project/releases/a.apk"
        val apk = UpdateCenter.buildApkDownloadUrls(githubApk, listOf(" https://mirror.example/a.apk ", "http://ignored"))
        assertEquals(
            listOf("https://mirror.example/a.apk") +
                UpdateCenter.GITHUB_MIRROR_PREFIXES.map { it + githubApk } + githubApk,
            apk,
        )
        val direct = "https://cdn.example/a.apk"
        assertEquals(listOf(direct), UpdateCenter.buildApkDownloadUrls(direct))
        assertEquals(emptyList<String>(), UpdateCenter.buildApkDownloadUrls("http://cdn.example/a.apk"))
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
