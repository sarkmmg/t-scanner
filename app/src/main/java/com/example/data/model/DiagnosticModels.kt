package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class ScanStatus(val storageKey: String, val georgianLabel: String) {
    OBSERVED("OBSERVED", "დავაკვირდი"),
    PART_REPLACED("PART_REPLACED", "შევცვალე ნაწილი"),
    RESOLVED("RESOLVED", "გამოსწორდა");

    companion object {
        fun fromKey(key: String?): ScanStatus =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: OBSERVED
    }
}

enum class DriveabilityLevel(val key: String, val georgianLabel: String) {
    SAFE("SAFE", "მგზავრობა უსაფრთხოა"),
    CAUTION("CAUTION", "საჭიროებს შემოწმებას"),
    DO_NOT_DRIVE("DO_NOT_DRIVE", "მგზავრობა არ არის რეკომენდებული");

    companion object {
        fun fromKey(key: String?): DriveabilityLevel =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CAUTION
    }
}

data class DecodedVehicleDraft(
    val vin: String = "",
    val customName: String = "",
    val brand: String = "",
    val model: String = "",
    val year: String = "",
    val trim: String = "",
    val drivetrain: String = "",
    val heatPump: String = "",
    val hvBatteryType: String = "",
    val lvBatteryType: String = "",
    val factory: String = "",
    val sourceNote: String = ""
)

data class RootCauseBlock(
    val primaryCodes: List<String>,
    val title: String,
    val affectedSystem: String,
    val explanation: String,
    val crossCorrelationReason: String,
    val confidence: String
)

data class DominoEffectItem(
    val code: String,
    val title: String,
    val linkedExplanation: String
)

data class BenignInfoItem(
    val code: String,
    val title: String,
    val explanation: String
)

data class ActionStep(
    val stepNumber: Int,
    val title: String,
    val detail: String,
    val priority: String
)

data class PreviousScanComparison(
    val hasPreviousScan: Boolean,
    val resolvedCodes: List<String>,
    val persistingCodes: List<String>,
    val newCodes: List<String>,
    val summary: String
)

data class DiagnosticAnalysisResult(
    val summary: String,
    val driveability: DriveabilityLevel,
    val detectedCodes: List<String>,
    val rootCause: RootCauseBlock,
    val dominoEffects: List<DominoEffectItem>,
    val benignInfo: List<BenignInfoItem>,
    val actionPlan: List<ActionStep>,
    val previousComparison: PreviousScanComparison
)

data class FollowUpEntry(
    val id: String,
    val question: String,
    val answer: String,
    val timestamp: Long
)

data class ParsedChangelog(
    val added: List<String> = emptyList(),
    val changed: List<String> = emptyList(),
    val fixed: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = added.isEmpty() && changed.isEmpty() && fixed.isEmpty()
}

data class GitHubReleaseInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String?,
    val sha256Checksum: String?,
    val rawBody: String,
    val changelog: ParsedChangelog
)

data class UpdateCheckResult(
    val currentVersion: String,
    val latestRelease: GitHubReleaseInfo?,
    val recentReleases: List<GitHubReleaseInfo>,
    val isUpdateAvailable: Boolean,
    val fromCache: Boolean,
    val errorMessage: String? = null
)

data class ApkDownloadState(
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val progressPercent: Int = 0,
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

object DiagnosticJsonCodec {

    fun encodeAnalysis(result: DiagnosticAnalysisResult): String {
        val root = JSONObject()
        root.put("summary", result.summary)
        root.put("driveability", result.driveability.key)
        root.put("detectedCodes", JSONArray(result.detectedCodes))

        val rc = JSONObject().apply {
            put("primaryCodes", JSONArray(result.rootCause.primaryCodes))
            put("title", result.rootCause.title)
            put("affectedSystem", result.rootCause.affectedSystem)
            put("explanation", result.rootCause.explanation)
            put("crossCorrelationReason", result.rootCause.crossCorrelationReason)
            put("confidence", result.rootCause.confidence)
        }
        root.put("rootCause", rc)

        val domino = JSONArray()
        result.dominoEffects.forEach { item ->
            domino.put(
                JSONObject().apply {
                    put("code", item.code)
                    put("title", item.title)
                    put("linkedExplanation", item.linkedExplanation)
                }
            )
        }
        root.put("dominoEffects", domino)

        val benign = JSONArray()
        result.benignInfo.forEach { item ->
            benign.put(
                JSONObject().apply {
                    put("code", item.code)
                    put("title", item.title)
                    put("explanation", item.explanation)
                }
            )
        }
        root.put("benignInfo", benign)

        val plan = JSONArray()
        result.actionPlan.forEach { step ->
            plan.put(
                JSONObject().apply {
                    put("stepNumber", step.stepNumber)
                    put("title", step.title)
                    put("detail", step.detail)
                    put("priority", step.priority)
                }
            )
        }
        root.put("actionPlan", plan)

        val comp = JSONObject().apply {
            put("hasPreviousScan", result.previousComparison.hasPreviousScan)
            put("resolvedCodes", JSONArray(result.previousComparison.resolvedCodes))
            put("persistingCodes", JSONArray(result.previousComparison.persistingCodes))
            put("newCodes", JSONArray(result.previousComparison.newCodes))
            put("summary", result.previousComparison.summary)
        }
        root.put("previousComparison", comp)
        return root.toString()
    }

    fun decodeAnalysis(rawJson: String): DiagnosticAnalysisResult {
        val obj = JSONObject(rawJson)
        val rcObj = obj.optJSONObject("rootCause") ?: JSONObject()
        val rootCause = RootCauseBlock(
            primaryCodes = rcObj.optJSONArray("primaryCodes").toStringList(),
            title = rcObj.optString("title", "პირველადი მიზეზი"),
            affectedSystem = rcObj.optString("affectedSystem", "ზოგადი სისტემა"),
            explanation = rcObj.optString("explanation", ""),
            crossCorrelationReason = rcObj.optString("crossCorrelationReason", ""),
            confidence = rcObj.optString("confidence", "საშუალო")
        )

        val dominoArray = obj.optJSONArray("dominoEffects") ?: JSONArray()
        val dominoList = buildList {
            for (i in 0 until dominoArray.length()) {
                val item = dominoArray.optJSONObject(i) ?: continue
                add(
                    DominoEffectItem(
                        code = item.optString("code", ""),
                        title = item.optString("title", ""),
                        linkedExplanation = item.optString("linkedExplanation", "")
                    )
                )
            }
        }

        val benignArray = obj.optJSONArray("benignInfo") ?: JSONArray()
        val benignList = buildList {
            for (i in 0 until benignArray.length()) {
                val item = benignArray.optJSONObject(i) ?: continue
                add(
                    BenignInfoItem(
                        code = item.optString("code", ""),
                        title = item.optString("title", ""),
                        explanation = item.optString("explanation", "")
                    )
                )
            }
        }

        val planArray = obj.optJSONArray("actionPlan") ?: JSONArray()
        val planList = buildList {
            for (i in 0 until planArray.length()) {
                val item = planArray.optJSONObject(i) ?: continue
                add(
                    ActionStep(
                        stepNumber = item.optInt("stepNumber", i + 1),
                        title = item.optString("title", ""),
                        detail = item.optString("detail", ""),
                        priority = item.optString("priority", "საშუალო")
                    )
                )
            }
        }

        val compObj = obj.optJSONObject("previousComparison") ?: JSONObject()
        val comparison = PreviousScanComparison(
            hasPreviousScan = compObj.optBoolean("hasPreviousScan", false),
            resolvedCodes = compObj.optJSONArray("resolvedCodes").toStringList(),
            persistingCodes = compObj.optJSONArray("persistingCodes").toStringList(),
            newCodes = compObj.optJSONArray("newCodes").toStringList(),
            summary = compObj.optString("summary", "")
        )

        return DiagnosticAnalysisResult(
            summary = obj.optString("summary", ""),
            driveability = DriveabilityLevel.fromKey(obj.optString("driveability")),
            detectedCodes = obj.optJSONArray("detectedCodes").toStringList(),
            rootCause = rootCause,
            dominoEffects = dominoList,
            benignInfo = benignList,
            actionPlan = planList,
            previousComparison = comparison
        )
    }

    fun encodeStringList(items: List<String>): String = JSONArray(items).toString()

    fun decodeStringList(raw: String): List<String> = runCatching {
        JSONArray(raw).toStringList()
    }.getOrDefault(emptyList())

    fun encodeFollowUps(entries: List<FollowUpEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("question", entry.question)
                    put("answer", entry.answer)
                    put("timestamp", entry.timestamp)
                }
            )
        }
        return arr.toString()
    }

    fun decodeFollowUps(raw: String): List<FollowUpEntry> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(
                    FollowUpEntry(
                        id = item.optString("id", i.toString()),
                        question = item.optString("question", ""),
                        answer = item.optString("answer", ""),
                        timestamp = item.optLong("timestamp", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeReleases(releases: List<GitHubReleaseInfo>): String {
        val arr = JSONArray()
        releases.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("tagName", r.tagName)
                    put("version", r.version)
                    put("title", r.title)
                    put("publishedAt", r.publishedAt)
                    put("htmlUrl", r.htmlUrl)
                    put("apkDownloadUrl", r.apkDownloadUrl ?: JSONObject.NULL)
                    put("apkAssetName", r.apkAssetName ?: JSONObject.NULL)
                    put("sha256Checksum", r.sha256Checksum ?: JSONObject.NULL)
                    put("rawBody", r.rawBody)
                    put(
                        "changelog",
                        JSONObject().apply {
                            put("added", JSONArray(r.changelog.added))
                            put("changed", JSONArray(r.changelog.changed))
                            put("fixed", JSONArray(r.changelog.fixed))
                        }
                    )
                }
            )
        }
        return arr.toString()
    }

    fun decodeReleases(raw: String): List<GitHubReleaseInfo> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val cl = obj.optJSONObject("changelog") ?: JSONObject()
                add(
                    GitHubReleaseInfo(
                        tagName = obj.optString("tagName", ""),
                        version = obj.optString("version", ""),
                        title = obj.optString("title", ""),
                        publishedAt = obj.optString("publishedAt", ""),
                        htmlUrl = obj.optString("htmlUrl", ""),
                        apkDownloadUrl = obj.optString("apkDownloadUrl", "").ifBlank { null },
                        apkAssetName = obj.optString("apkAssetName", "").ifBlank { null },
                        sha256Checksum = obj.optString("sha256Checksum", "").ifBlank { null },
                        rawBody = obj.optString("rawBody", ""),
                        changelog = ParsedChangelog(
                            added = cl.optJSONArray("added").toStringList(),
                            changed = cl.optJSONArray("changed").toStringList(),
                            fixed = cl.optJSONArray("fixed").toStringList()
                        )
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }
}
