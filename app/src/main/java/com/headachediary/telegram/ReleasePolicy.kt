package com.headachediary.telegram

import java.net.URL

/** Pure release metadata policy; no credentials or device/user data. */
internal object ReleasePolicy {
    private val tagPattern = Regex("""v0\.3\.([1-9][0-9]*)""")
    private val digestLine = Regex("""^([a-fA-F0-9]{64})[ \t]+\*?headache-diary\.apk$""")
    private val downloadHosts = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

    fun newerVersion(tag: String, current: Int): Int? =
        tagPattern.matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > current && it <= 65534 }

    fun apkChecksum(sums: String): String {
        val matches = sums.lineSequence().mapNotNull { digestLine.matchEntire(it.trim()) }.toList()
        require(matches.size == 1) { "В релизе должен быть ровно один SHA256 для APK" }
        return matches.single().groupValues[1].lowercase()
    }

    fun assetUrl(tag: String, name: String): URL {
        require(newerVersion(tag, 0) != null)
        require(name == "headache-diary.apk" || name == "SHA256SUMS.txt")
        return URL("https://github.com/yozzhik/health-tracker-opensource/releases/download/$tag/$name")
    }

    fun isDownloadHost(url: URL): Boolean =
        url.protocol == "https" && url.host.lowercase() in downloadHosts &&
            (url.port == -1 || url.port == 443) && url.userInfo == null
}
