package com.example.data.util

import com.example.data.model.ParsedChangelog

object ChangelogParser {

    private val TECHNICAL_FILTER_PATTERNS = listOf(
        "dist.zip",
        "release apk signed",
        "sha-256",
        "sha256",
        "full changelog",
        "checksum",
        "github.com/",
        "compare/v"
    )

    private val ARTIFACT_APK_REGEX = Regex("(?i)(?:^|\\s)\\S+\\.apk\\b")
    private val SHA256_REGEX = Regex("(?i)sha-?256[:\\s`]*([a-f0-9]{64})")
    private val MERGE_COMMIT_REGEX = Regex("(?i)^merge\\s+(pull request|branch|remote-tracking branch)\\b")
    private val CONVENTIONAL_PREFIX_REGEX = Regex(
        "^(feat|feature|fix|bugfix|hotfix|ui|style|refactor|perf|chore|ci|build|docs|test|revert|update|improve)(?:\\(([^)]+)\\))?!?\\s*:\\s*(.+)$",
        RegexOption.IGNORE_CASE
    )
    private val ISSUE_OR_HASH_SUFFIX_REGEX = Regex("\\s*\\(#\\d+\\)\\s*$")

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
                .replace(ISSUE_OR_HASH_SUFFIX_REGEX, "")
                .trim()

            if (cleaned.length < 3 || isTechnicalNoise(cleaned.lowercase())) return@forEach
            if (MERGE_COMMIT_REGEX.containsMatchIn(cleaned)) return@forEach

            val parsedCommit = parseConventionalCommit(cleaned)
            val targetBucket = resolveBucket(parsedCommit, currentBucket)
            val localizedText = localizeCommitToGeorgian(parsedCommit, targetBucket)

            if (localizedText.isBlank()) return@forEach

            when (targetBucket) {
                Bucket.ADDED -> if (localizedText !in added) added.add(localizedText)
                Bucket.CHANGED -> if (localizedText !in changed) changed.add(localizedText)
                Bucket.FIXED -> if (localizedText !in fixed) fixed.add(localizedText)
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

    private fun parseConventionalCommit(line: String): ParsedCommit {
        val match = CONVENTIONAL_PREFIX_REGEX.matchEntire(line)
        return if (match != null) {
            ParsedCommit(
                type = match.groupValues[1].lowercase(),
                scope = match.groupValues[2].trim().lowercase().ifBlank { null },
                message = match.groupValues[3].trim()
            )
        } else {
            ParsedCommit(type = null, scope = null, message = line)
        }
    }

    private fun resolveBucket(commit: ParsedCommit, fallbackBucket: Bucket): Bucket {
        val type = commit.type
        if (type != null) {
            return when (type) {
                "feat", "feature" -> Bucket.ADDED
                "fix", "bugfix", "hotfix" -> Bucket.FIXED
                else -> Bucket.CHANGED
            }
        }

        val msg = commit.message
        return when {
            msg.startsWith("დაემატ", ignoreCase = true) ||
                msg.startsWith("add ", ignoreCase = true) ||
                msg.startsWith("added ", ignoreCase = true) ||
                msg.startsWith("implement", ignoreCase = true) ||
                msg.startsWith("introduce", ignoreCase = true) -> Bucket.ADDED
            msg.startsWith("გასწორ", ignoreCase = true) ||
                msg.startsWith("fix ", ignoreCase = true) ||
                msg.startsWith("fixed ", ignoreCase = true) ||
                msg.startsWith("resolve", ignoreCase = true) ||
                msg.startsWith("prevent ", ignoreCase = true) -> Bucket.FIXED
            msg.startsWith("შეიცვალ", ignoreCase = true) ||
                msg.startsWith("ცვლილ", ignoreCase = true) ||
                msg.startsWith("გაუმჯობეს", ignoreCase = true) ||
                msg.startsWith("განახლდ", ignoreCase = true) ||
                msg.startsWith("update", ignoreCase = true) ||
                msg.startsWith("improve", ignoreCase = true) ||
                msg.startsWith("change", ignoreCase = true) ||
                msg.startsWith("set ", ignoreCase = true) ||
                msg.startsWith("refactor", ignoreCase = true) -> Bucket.CHANGED
            else -> fallbackBucket
        }
    }

    private fun localizeCommitToGeorgian(commit: ParsedCommit, bucket: Bucket): String {
        val message = commit.message.trim()
        if (message.isEmpty()) return ""

        // Keep real Georgian commit messages intact (with conventional prefix already stripped)
        if (containsGeorgian(message)) {
            return message
        }

        val lower = message.lowercase()
        val scope = commit.scope.orEmpty()
        val combined = "$scope $lower"

        // 1. Specific TScanner feature & fix mappings
        when {
            // TTS multiple providers / switcher
            containsAny(combined, "tts", "voice", "speech") &&
                containsAny(combined, "multiple", "provider", "switch", "eko", "giuu") &&
                !containsAny(lower, "default url", "workers.dev") ->
                return "დაემატა რამდენიმე ხმოვანი სერვისის (Eko / Giuu) მხარდაჭერა და არჩევა"

            // Default Giuu TTS endpoint URL
            containsAny(combined, "giuu", "workers.dev", "tscanner-tts") &&
                containsAny(combined, "default", "url", "endpoint", "tts") ->
                return "განახლდა Giuu ხმოვანი სერვისის ნაგულისხმევი მისამართი"

            // TTS speech speed / playback rate
            containsAny(combined, "tts", "voice", "speech", "playback") &&
                containsAny(combined, "speed", "rate", "slider", "slow") ->
                return "დაემატა ხმის სიჩქარის რეგულირების ფუნქცია"

            // Truncated buttons in TTS / Settings card
            containsAny(combined, "tts", "settings") &&
                containsAny(combined, "truncat", "clip", "cut off", "overflow", "button") ->
                return "გასწორდა ხმოვანი პარამეტრების ღილაკების მოჭრის ხარვეზი მობილურზე"

            // Voice mute / stop button
            containsAny(combined, "mute", "silence", "stop") &&
                containsAny(combined, "voice", "tts", "audio", "speak", "sound") ->
                return "დაემატა ხმოვანი წაკითხვის სწრაფი გათიშვის ღილაკი"

            // Voice input / STT / Azure Neural TTS
            containsAny(combined, "azure", "neural", "stt", "microphone", "mic", "speech recognition", "voice chat") ->
                return "დაემატა ხმოვანი საუბრისა და Azure Neural გახმოვანების მხარდაჭერა"

            // In-app APK download & installation
            containsAny(combined, "apk") &&
                containsAny(combined, "download", "install", "in-app", "progress", "fileprovider", "package") ->
                return "დაემატა განახლების APK-ის პირდაპირ აპში ჩამოტვირთვა და დაინსტალირება"

            // Default GitHub repo change
            containsAny(combined, "github", "repo", "sarkmmg") &&
                containsAny(combined, "default", "change", "update", "set", "url") ->
                return "განახლდა განახლებების ნაგულისხმევი GitHub რეპოზიტორია"

            // OTA / in-app updater general
            containsAny(combined, "ota", "updater", "update check", "release check") ||
                (scope in setOf("update", "updater", "ota") && bucket == Bucket.ADDED) ->
                return "დაემატა აპლიკაციის შიდა განახლებისა და ვერსიის შემოწმების სისტემა"

            // Changelog translation / Georgian release notes
            containsAny(combined, "changelog", "what's new", "release notes") ->
                return "განახლდა ცვლილებების ისტორიის ქართულ ენაზე ჩვენება"

            // Read-only / locked text fields
            containsAny(combined, "read-only", "readonly", "locked", "double-tap", "double tap", "long-press", "keyboard") ->
                return "დაემატა ტექსტური ველების შემთხვევითი კლავიატურისგან დაცვა"

            // Gemini Auto Fallback / model list
            containsAny(combined, "fallback", "auto mode", "model list", "neon", "helium", "model switch") ||
                (containsAny(combined, "gemini", "model") && containsAny(combined, "auto", "sort", "retry", "order")) ->
                return "დაემატა AI მოდელების ავტომატური გადართვის (Auto Fallback) რეჟიმი"

            // Multimodal Vision scanner / Gemini analysis
            containsAny(combined, "vision", "multimodal", "photo", "screenshot", "camera") &&
                containsAny(combined, "scan", "gemini", "analy", "diagnos", "upload") ->
                return "დაემატა მულტიმოდალური ფოტო-სკანერი და Gemini Vision ანალიზი"

            // Yellow / Domino / Red diagnostic card wrapping & mobile layout
            containsAny(combined, "domino", "yellow", "red card", "green card", "badge", "wrap", "wrapping") ->
                return "გასწორდა დიაგნოსტიკის ბარათების განლაგება მობილურ ეკრანზე"

            // Copy button / clipboard
            containsAny(combined, "copy", "clipboard") ->
                return "დაემატა დიაგნოსტიკის შედეგების კოპირების ღილაკი"

            // Navigation bar / bottom bar
            containsAny(combined, "bottom bar", "navigation bar", "navbar", "nav bar", "bottom nav") ->
                return "გასწორდა ქვედა ნავიგაციის პანელის განლაგება"

            // Georgian language / prompt improvements
            containsAny(combined, "georgian", "prompt", "localization", "translate") ->
                return "გაუმჯობესდა დიაგნოსტიკის ქართულენოვანი პასუხები და ინტერფეისი"

            // Garage / VIN decoder
            containsAny(combined, "vin", "garage", "vehicle") ->
                return when (bucket) {
                    Bucket.ADDED -> "დაემატა ახალი შესაძლებლობები გარაჟსა და VIN დეკოდერში"
                    Bucket.FIXED -> "გასწორდა გარაჟისა და VIN დეკოდერის ხარვეზი"
                    Bucket.CHANGED -> "გაუმჯობესდა გარაჟისა და VIN დეკოდერის მუშაობა"
                }

            // Follow-up / Second Opinion chat / History
            containsAny(combined, "follow-up", "followup", "second opinion", "chat", "history") ->
                return when (bucket) {
                    Bucket.ADDED -> "დაემატა სიახლეები დიაგნოსტიკის ისტორიასა და ჩათში"
                    Bucket.FIXED -> "გასწორდა ისტორიისა და „მეორე აზრი“ ჩათის ხარვეზი"
                    Bucket.CHANGED -> "გაუმჯობესდა დიაგნოსტიკის ისტორია და „მეორე აზრი“ ჩათი"
                }

            // Export / Import / Backup / Offline Room DB
            containsAny(combined, "backup", "export", "import", "json", "room", "database", "offline") ->
                return when (bucket) {
                    Bucket.ADDED -> "დაემატა მონაცემების ოფლაინ შენახვისა და სარეზერვო ასლის მხარდაჭერა"
                    Bucket.FIXED -> "გასწორდა მონაცემების შენახვისა და იმპორტის ხარვეზი"
                    Bucket.CHANGED -> "გაუმჯობესდა მონაცემების შენახვა და ექსპორტ-იმპორტი"
                }

            // Permissions
            containsAny(combined, "permission", "manifest") ->
                return "გაუმჯობესდა კამერის, მიკროფონისა და სისტემური ნებართვების მართვა"

            // CI / GitHub workflow / Signed release / Version bump
            scope in setOf("ci", "build", "release", "workflow") ||
                containsAny(combined, "workflow", "github actions", "keystore", "signing", "version_code", "version_name", "gradle") ->
                return "გაუმჯობესდა აპლიკაციის ავტომატური აწყობისა და რელიზის პროცესი"
        }

        // 2. Scope + type clean Georgian fallback for any other English commit message
        val scopeLabels = mapScopeToGeorgian(scope, lower)
        return when {
            commit.type == "perf" || containsAny(lower, "performance", "faster", "optimize", "latency") ->
                if (scopeLabels != null) "გაუმჯობესდა ${scopeLabels.genitive} წარმადობა და სისწრაფე"
                else "გაუმჯობესდა აპლიკაციის წარმადობა და სისწრაფე"

            commit.type == "ui" || commit.type == "style" || containsAny(lower, "ui", "layout", "mobile", "screen", "theme", "icon") ->
                when (bucket) {
                    Bucket.FIXED -> "გასწორდა მობილური ინტერფეისის განლაგების ხარვეზი"
                    Bucket.ADDED -> "დაემატა ვიზუალური და ინტერფეისის გაუმჯობესებები"
                    Bucket.CHANGED -> "გაუმჯობესდა მობილური ინტერფეისი და დიზაინი"
                }

            commit.type == "refactor" ->
                if (scopeLabels != null) "გაუმჯობესდა ${scopeLabels.genitive} შიდა სტრუქტურა და სტაბილურობა"
                else "გაუმჯობესდა აპლიკაციის კოდის სტრუქტურა და სტაბილურობა"

            commit.type == "test" ->
                "დაემატა და განახლდა ავტომატური ტესტები"

            commit.type == "docs" ->
                "განახლდა აპლიკაციის დოკუმენტაცია"

            commit.type == "chore" ->
                if (scopeLabels != null) "განახლდა ${scopeLabels.genitive} ტექნიკური პარამეტრები"
                else "გაუმჯობესდა აპლიკაციის სტაბილურობა და ტექნიკური მხარე"

            bucket == Bucket.ADDED ->
                if (scopeLabels != null) "დაემატა ახალი ფუნქციონალი (${scopeLabels.nominative})"
                else "დაემატა ახალი ფუნქციონალი აპლიკაციაში"

            bucket == Bucket.FIXED ->
                if (scopeLabels != null) "გასწორდა ${scopeLabels.genitive} ხარვეზი"
                else "გასწორდა აპლიკაციის ხარვეზი და გაუმჯობესდა სტაბილურობა"

            else ->
                if (scopeLabels != null) "გაუმჯობესდა ${scopeLabels.genitive} მუშაობა"
                else "აპლიკაციის გაუმჯობესება და მცირე განახლებები"
        }
    }

    private fun mapScopeToGeorgian(scope: String, lowerMessage: String): ScopeLabels? {
        val text = "$scope $lowerMessage"
        return when {
            containsAny(text, "tts", "voice", "audio", "speech") ->
                ScopeLabels("ხმოვანი სისტემა", "ხმოვანი სისტემის")
            containsAny(text, "update", "ota", "release") ->
                ScopeLabels("განახლების სისტემა", "განახლების სისტემის")
            containsAny(text, "scan", "scanner", "camera") ->
                ScopeLabels("სკანერი", "სკანერის")
            containsAny(text, "setting", "config", "pref") ->
                ScopeLabels("პარამეტრები", "პარამეტრების")
            containsAny(text, "gemini", "ai", "model") ->
                ScopeLabels("AI დიაგნოსტიკა", "AI დიაგნოსტიკის")
            containsAny(text, "garage", "vin", "vehicle") ->
                ScopeLabels("გარაჟი", "გარაჟის")
            containsAny(text, "history", "chat") ->
                ScopeLabels("ისტორია და ჩათი", "ისტორიისა და ჩათის")
            containsAny(text, "ui", "layout", "theme", "screen") ->
                ScopeLabels("ინტერფეისი", "ინტერფეისის")
            else -> null
        }
    }

    private fun containsGeorgian(text: String): Boolean =
        text.any { ch -> ch in '\u10A0'..'\u10FF' || ch in '\u1C90'..'\u1CBF' }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }

    private fun isTechnicalNoise(lower: String): Boolean {
        if (TECHNICAL_FILTER_PATTERNS.any { lower.contains(it) }) return true
        if (ARTIFACT_APK_REGEX.containsMatchIn(lower)) return true
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.startsWith("---")) return true
        return false
    }

    private data class ScopeLabels(
        val nominative: String,
        val genitive: String
    )

    private data class ParsedCommit(
        val type: String?,
        val scope: String?,
        val message: String
    )

    private enum class Bucket { ADDED, CHANGED, FIXED }
}
