package com.example.data.util

import com.example.data.model.ParsedChangelog

object ChangelogParser {

    private val TECHNICAL_FILTER_PATTERNS = listOf(
        "dist.zip",
        ".apk",
        "sha-256",
        "sha256",
        "full changelog",
        "checksum",
        "workflow",
        "github.com/",
        "compare/v"
    )

    private val STANDALONE_APK_REGEX = Regex("\\bapk\\b", RegexOption.IGNORE_CASE)
    private val SHA256_REGEX = Regex("(?i)sha-?256[:\\s`]*([a-f0-9]{64})")

    fun extractSha256(body: String): String? =
        SHA256_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase()

    fun parse(markdown: String): ParsedChangelog {
        val added = mutableListOf<String>()
        val changed = mutableListOf<String>()
        val fixed = mutableListOf<String>()

        var currentBucket = Bucket.CHANGED

        markdown.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val lower = trimmed.lowercase()

            if (trimmed.startsWith("#")) {
                currentBucket = when {
                    lower.contains("დაემატ") || lower.contains("added") || lower.contains("feat") || lower.contains("ახალ") ->
                        Bucket.ADDED
                    lower.contains("გასწორ") || lower.contains("fix") || lower.contains("bug") || lower.contains("ხარვეზ") ->
                        Bucket.FIXED
                    else -> Bucket.CHANGED
                }
                return@forEach
            }

            if (isTechnicalNoise(lower)) return@forEach

            val cleaned = trimmed
                .removePrefix("- ")
                .removePrefix("* ")
                .removePrefix("• ")
                .replace(Regex("^\\[[^]]+]\\s*"), "")
                .replace("**", "")
                .replace("`", "")
                .trim()

            if (cleaned.length < 3 || isTechnicalNoise(cleaned.lowercase())) return@forEach

            val targetBucket = when {
                cleaned.startsWith("დაემატ", ignoreCase = true) ||
                    cleaned.startsWith("feat", ignoreCase = true) ||
                    cleaned.startsWith("add", ignoreCase = true) -> Bucket.ADDED
                cleaned.startsWith("გასწორ", ignoreCase = true) ||
                    cleaned.startsWith("fix", ignoreCase = true) -> Bucket.FIXED
                cleaned.startsWith("შეიცვალ", ignoreCase = true) ||
                    cleaned.startsWith("ცვლილ", ignoreCase = true) ||
                    cleaned.startsWith("გაუმჯობეს", ignoreCase = true) -> Bucket.CHANGED
                else -> currentBucket
            }

            when (targetBucket) {
                Bucket.ADDED -> if (cleaned !in added) added.add(cleaned)
                Bucket.CHANGED -> if (cleaned !in changed) changed.add(cleaned)
                Bucket.FIXED -> if (cleaned !in fixed) fixed.add(cleaned)
            }
        }

        if (added.isEmpty() && changed.isEmpty() && fixed.isEmpty()) {
            changed.add("აპლიკაციის გაუმჯობესება და ხარვეზების გასწორება")
        }

        return ParsedChangelog(added = added, changed = changed, fixed = fixed)
    }

    fun normalizeVersion(tagOrVersion: String): String =
        tagOrVersion.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = normalizeVersion(remoteTag).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val currentParts = normalizeVersion(currentVersion).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun isTechnicalNoise(lower: String): Boolean {
        if (TECHNICAL_FILTER_PATTERNS.any { lower.contains(it) }) return true
        if (STANDALONE_APK_REGEX.containsMatchIn(lower)) return true
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.startsWith("---")) return true
        return false
    }

    private enum class Bucket { ADDED, CHANGED, FIXED }
}
