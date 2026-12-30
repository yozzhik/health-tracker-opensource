package com.headachediary.telegram

import org.junit.Assert.*
import org.junit.Test
import java.net.URL

class ReleasePolicyTest {
    @Test fun onlyStrictlyNewStableVersionAccepted() {
        assertEquals(1, ReleasePolicy.newerVersion("v0.3.1", 0))
        assertEquals(72, ReleasePolicy.newerVersion("v0.3.72", 71))
        assertNull(ReleasePolicy.newerVersion("v0.3.71", 71))
        assertNull(ReleasePolicy.newerVersion("v0.3.72-preview", 71))
        assertNull(ReleasePolicy.newerVersion("v0.3.999999999999999", 71))
        assertNull(ReleasePolicy.newerVersion("v0.3.072", 71))
        assertEquals(65534, ReleasePolicy.newerVersion("v0.3.65534", 65533))
        assertNull(ReleasePolicy.newerVersion("v0.3.65535", 1))
        assertNull(ReleasePolicy.newerVersion("v0.3.1", 2))
    }

    @Test fun checksumMustIdentifyExactlyOneApk() {
        val hash = "ab".repeat(32)
        assertEquals(hash, ReleasePolicy.apkChecksum("$hash  headache-diary.apk\n"))
        assertThrows(IllegalArgumentException::class.java) {
            ReleasePolicy.apkChecksum("$hash  other.apk\n")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReleasePolicy.apkChecksum("$hash  headache-diary.apk\n$hash  headache-diary.apk")
        }
    }

    @Test fun onlyExactRepositoryAssetsAreConstructedAndRedirectsStayHttps() {
        assertEquals("https://github.com/yozzhik/health-tracker-opensource/releases/download/v0.3.72/headache-diary.apk",
            ReleasePolicy.assetUrl("v0.3.72", "headache-diary.apk").toString())
        assertThrows(IllegalArgumentException::class.java) {
            ReleasePolicy.assetUrl("../../../private", "headache-diary.apk")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReleasePolicy.assetUrl("v0.3.72", "arbitrary.apk")
        }
        assertTrue(ReleasePolicy.isDownloadHost(URL("https://release-assets.githubusercontent.com/path")))
        assertFalse(ReleasePolicy.isDownloadHost(URL("https://github.com.evil.example/file")))
        assertFalse(ReleasePolicy.isDownloadHost(URL("http://github.com/file")))
        assertFalse(ReleasePolicy.isDownloadHost(URL("https://github.com:444/file")))
    }
}
