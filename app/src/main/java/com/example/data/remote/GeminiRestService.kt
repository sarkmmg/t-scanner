package com.example.data.remote

import android.util.Base64
import android.util.Log
import com.example.config.AppConfig
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.VehicleEntity
import com.example.data.model.DecodedVehicleDraft
import com.example.data.model.DiagnosticAnalysisResult
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.FollowUpEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiRestService"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private const val STRICT_GEORGIAN_RULE =
    "მკაცრი ენობრივი წესი: წერე მხოლოდ გამართული, სუფთა ქართული ასოებით. არასოდეს შეურიო ლათინური ასოები ქართულ სიტყვებში (მაგალითად, არასოდეს დაწერო „გაithიშეთ“ — ყოველთვის დაწერე „გათიშეთ“). ლათინური სიმბოლოები გამოიყენე მხოლოდ Tesla-ს ორიგინალი შეცდომის კოდებისთვის (მაგ. BMS_a079, DI_a138, GTW_w038) და სტანდარტული ტექნიკური აბრევიატურებისთვის (VIN, CAN, HV, 12V, 16V)."

class GeminiRestService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {

    suspend fun enrichTeslaProfileFromVin(
        apiKey: String,
        preferredModel: String,
        vin: String,
        baseDraft: DecodedVehicleDraft,
        nhtsaSummary: String
    ): DecodedVehicleDraft = withContext(Dispatchers.IO) {
        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("model", stringSchema("Tesla მოდელი (მაგ. Tesla Model Y)"))
                    put("year", stringSchema("გამოშვების წელი (მაგ. 2022)"))
                    put("trim", stringSchema("კომპლექტაცია: Performance / Long Range / Standard Range / Plaid"))
                    put("drivetrain", stringSchema("ამძრავი: Dual Motor AWD / Tri-Motor AWD / RWD"))
                    put("heatPump", stringSchema("სითბური ტუმბო ქართულად (მაგ. დიახ — Octovalve სითბური ტუმბო ან არა — PTC გამათბობელი)"))
                    put("hvBatteryType", stringSchema("მთავარი მაღალი ძაბვის ბატარეის ტიპი ქართულად (მაგ. LFP / NCA / NMC)"))
                    put("lvBatteryType", stringSchema("დაბალი ძაბვის აკუმულატორის ტიპი ქართულად (12V ტყვია-მჟავა ან 16V Li-Ion)"))
                    put("factory", stringSchema("ქარხანა ქართულად (მაგ. Fremont / Giga Shanghai / Giga Berlin / Giga Texas)"))
                }
            )
            put(
                "required",
                JSONArray(listOf("model", "year", "trim", "drivetrain", "heatPump", "hvBatteryType", "lvBatteryType", "factory"))
            )
        }

        val prompt = buildString {
            appendLine("შენ ხარ Tesla-ს ავტომობილების სერტიფიცირებული ტექნიკური ექსპერტი.")
            appendLine("გაშიფრე და დააზუსტე Tesla-ს პროფილი მოცემული VIN კოდისა და NHTSA vPIC მონაცემების მიხედვით.")
            appendLine("პასუხი დააბრუნე მკაცრად JSON ფორმატში, ქართულ ენაზე (ტექნიკური ტერმინები Performance, Long Range, Dual Motor AWD, LFP, NCA, NMC, 12V, 16V Li-Ion, Octovalve შეინარჩუნე ორიგინალში).")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine("VIN: $vin")
            appendLine("NHTSA მონაცემები: ${nhtsaSummary.ifBlank { "არ არის" }}")
            appendLine("საწყისი დეკოდირება: მოდელი=${baseDraft.model}, წელი=${baseDraft.year}, კომპლექტაცია=${baseDraft.trim}, ამძრავი=${baseDraft.drivetrain}, სითბური ტუმბო=${baseDraft.heatPump}, HV=${baseDraft.hvBatteryType}, LV=${baseDraft.lvBatteryType}, ქარხანა=${baseDraft.factory}")
        }

        val responseText = executeWithFallback(
            apiKey = apiKey,
            preferredModel = preferredModel,
            parts = JSONArray().put(JSONObject().put("text", prompt)),
            responseSchema = schema,
            maxOutputTokens = 2048
        )

        val json = JSONObject(responseText)
        val model = json.optString("model").ifBlank { baseDraft.model }
        val year = json.optString("year").ifBlank { baseDraft.year }
        baseDraft.copy(
            customName = baseDraft.customName.ifBlank { "$model $year".trim() },
            model = model,
            year = year,
            trim = json.optString("trim").ifBlank { baseDraft.trim },
            drivetrain = json.optString("drivetrain").ifBlank { baseDraft.drivetrain },
            heatPump = json.optString("heatPump").ifBlank { baseDraft.heatPump },
            hvBatteryType = json.optString("hvBatteryType").ifBlank { baseDraft.hvBatteryType },
            lvBatteryType = json.optString("lvBatteryType").ifBlank { baseDraft.lvBatteryType },
            factory = json.optString("factory").ifBlank { baseDraft.factory },
            sourceNote = "NHTSA vPIC API + Gemini AI პროფილი"
        )
    }

    suspend fun analyzeDiagnostics(
        apiKey: String,
        preferredModel: String,
        vehicle: VehicleEntity,
        photoFiles: List<File>,
        manualCodes: String,
        userNotes: String,
        previousScan: DiagnosticScanEntity?,
        ignoredCodes: List<String>,
        offlineKnowledgeContext: String = ""
    ): DiagnosticAnalysisResult = withContext(Dispatchers.IO) {
        val parts = JSONArray()

        val systemPrompt = buildString {
            appendLine("შენ ხარ Tesla-ს უმაღლესი კატეგორიის დიაგნოსტიკოსი და ელექტრო-ინჟინერი (TScanner AI).")
            appendLine("ყველა ტექსტი, სათაური, ახსნა და რეკომენდაცია დაწერე გამართულ, გასაგებ **ქართულ ენაზე**.")
            appendLine("მხოლოდ Tesla-ს ორიგინალი ტექნიკური კოდები (მაგ. BMS_a079, DI_a138, THC_a001, VCFRONT_a192, CP_a051) დატოვე ორიგინალში.")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine()
            appendLine("=== ავტომობილის VIN პროფილი ===")
            appendLine("სახელი: ${vehicle.customName}")
            appendLine("VIN: ${vehicle.vin}")
            appendLine("მოდელი: ${vehicle.model} (${vehicle.year})")
            appendLine("კომპლექტაცია: ${vehicle.trim}")
            appendLine("ამძრავი: ${vehicle.drivetrain}")
            appendLine("სითბური ტუმბო: ${vehicle.heatPump}")
            appendLine("HV ბატარეა: ${vehicle.hvBatteryType}")
            appendLine("12V/16V აკუმულატორი: ${vehicle.lvBatteryType}")
            appendLine("ქარხანა: ${vehicle.factory}")
            appendLine()
            appendLine("=== იგნორირებული უვნებელი კოდები ===")
            appendLine(if (ignoredCodes.isEmpty()) "არცერთი" else ignoredCodes.joinToString(", "))
            appendLine("მნიშვნელოვანია: იგნორირებული კოდები არ შეიტანო benignInfo სიაში.")
            appendLine()
            appendLine("=== ხელით შეყვანილი კოდები და მომხმარებლის შენიშვნა ===")
            appendLine("კოდები: ${manualCodes.ifBlank { "ხელით არ არის მითითებული — ამოიკითხე ატვირთული ფოტოებიდან" }}")
            appendLine("მომხმარებლის შენიშვნა: ${userNotes.ifBlank { "არ არის" }}")
            if (offlineKnowledgeContext.isNotBlank()) {
                appendLine()
                appendLine("=== ოფიციალური Tesla ოფლაინ ცოდნის ბაზა (დამთხვეული კოდები და პატერნები) ===")
                appendLine(offlineKnowledgeContext)
                appendLine("დაეყრდენი ამ ოფიციალურ Tesla განმარტებებს, შესამოწმებელ სიგნალებს, პლატფორმის ძაბვის არქიტექტურას და ჯვარედინ პატერნებს Root Cause-ისა და Action Plan-ის მაქსიმალური სიზუსტისთვის.")
            }
            appendLine()
            if (previousScan != null) {
                val prevParsed = runCatching { DiagnosticJsonCodec.decodeAnalysis(previousScan.analysisJson) }.getOrNull()
                appendLine("=== წინა სკანირების მონაცემები (შედარებისთვის) ===")
                appendLine("წინა სტატუსი: ${previousScan.scanStatus().georgianLabel}")
                appendLine("წინა კოდები: ${prevParsed?.detectedCodes?.joinToString(", ") ?: previousScan.manualCodes}")
                appendLine("წინა Root Cause: ${prevParsed?.rootCause?.primaryCodes?.joinToString(", ").orEmpty()} - ${prevParsed?.rootCause?.title.orEmpty()}")
                appendLine("წინა შეჯამება: ${prevParsed?.summary.orEmpty()}")
                appendLine("შეადარე ახლანდელი სკანირება წინა სკანირებას: რომელი კოდი გაქრა (resolvedCodes), რომელი დარჩა (persistingCodes) და რომელი ახალი გაჩნდა (newCodes).")
            } else {
                appendLine("=== წინა სკანირება ===")
                appendLine("ეს ამ ავტომობილის პირველი სკანირებაა. previousComparison.hasPreviousScan = false.")
            }
            appendLine()
            appendLine("=== ანალიზის ინსტრუქცია ===")
            appendLine("1. წაიკითხე ყველა Tesla Service Mode / ეკრანის / სკანერის შეცდომის კოდი ატვირთული ფოტოებიდან და ხელით შეყვანილი ტექსტიდან.")
            appendLine("2. იპოვე ჯვარედინი კავშირები (Cross-Correlation / Root Cause): გამოავლინე ერთი მთავარი წყარო (მაგ. 12V/16V კვების ვარდნა, Octovalve/სითბური ტუმბო, CAN შინი, სენსორი, HVIL, კონტაქტორი) და ახსენი რატომ გამოიწვია მან სხვა, ერთი შეხედვით დამოუკიდებელი კოდები.")
            appendLine("3. დაყავი კოდები 3 ფერად კატეგორიად: rootCause (წითელი), dominoEffects (ყვითელი — თანმდევი დომინოს ეფექტი), benignInfo (მწვანე — უვნებელი/საინფორმაციო).")
            appendLine("4. შეადგინე პრაქტიკული ნაბიჯ-ნაბიჯ მოქმედების გეგმა (actionPlan) — რა შემოწმდეს პირველ რიგში, ამ მანქანის კონკრეტული კონფიგურაციის გათვალისწინებით (${vehicle.heatPump}, ${vehicle.lvBatteryType}).")
            appendLine("5. დააბრუნე პასუხი მკაცრად JSON სქემის მიხედვით.")
        }

        parts.put(JSONObject().put("text", systemPrompt))

        photoFiles.forEach { file ->
            if (file.exists() && file.length() > 0) {
                val bytes = file.readBytes()
                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", base64)
                        }
                    )
                )
            }
        }

        val responseJson = executeWithFallback(
            apiKey = apiKey,
            preferredModel = preferredModel,
            parts = parts,
            responseSchema = buildDiagnosticSchema(),
            maxOutputTokens = 8192
        )

        val parsed = DiagnosticJsonCodec.decodeAnalysis(responseJson)
        val ignoredSet = ignoredCodes.map { it.uppercase() }.toSet()
        parsed.copy(
            benignInfo = parsed.benignInfo.filterNot { it.code.uppercase() in ignoredSet }
        )
    }

    suspend fun askSecondOpinion(
        apiKey: String,
        preferredModel: String,
        vehicle: VehicleEntity,
        scan: DiagnosticScanEntity,
        existingFollowUps: List<FollowUpEntry>,
        userQuestion: String,
        offlineKnowledgeContext: String = ""
    ): String = withContext(Dispatchers.IO) {
        val prompt = buildString {
            appendLine("შენ ხარ Tesla-ს დიაგნოსტიკის AI კონსულტანტი („მეორე აზრი“).")
            appendLine("უპასუხე მოკლედ, ზუსტად და პრაქტიკულად ქართულ ენაზე. Tesla-ს ტექნიკური კოდები დატოვე ორიგინალში.")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine()
            appendLine("მანქანა: ${vehicle.customName} | VIN: ${vehicle.vin} | ${vehicle.model} ${vehicle.year} ${vehicle.trim} (${vehicle.drivetrain}, ${vehicle.heatPump}, ${vehicle.hvBatteryType}, ${vehicle.lvBatteryType})")
            appendLine("სკანირების სტატუსი: ${scan.scanStatus().georgianLabel}")
            appendLine("სკანირების JSON შედეგი: ${scan.analysisJson}")
            if (offlineKnowledgeContext.isNotBlank()) {
                appendLine()
                appendLine("ოფიციალური Tesla ბაზის კონტექსტი (მხოლოდ შესაბამისი კოდები):")
                appendLine(offlineKnowledgeContext)
            }
            if (existingFollowUps.isNotEmpty()) {
                appendLine()
                appendLine("წინა კითხვა-პასუხები:")
                existingFollowUps.takeLast(5).forEach { entry ->
                    appendLine("მომხმარებელი: ${entry.question}")
                    appendLine("ექსპერტი: ${entry.answer}")
                }
            }
            appendLine()
            appendLine("ახალი კითხვა: $userQuestion")
        }

        executeWithFallback(
            apiKey = apiKey,
            preferredModel = preferredModel,
            parts = JSONArray().put(JSONObject().put("text", prompt)),
            responseSchema = null,
            maxOutputTokens = 2048
        ).trim()
    }

    private fun executeWithFallback(
        apiKey: String,
        preferredModel: String,
        parts: JSONArray,
        responseSchema: JSONObject?,
        maxOutputTokens: Int
    ): String {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "Gemini API გასაღები არ არის შეყვანილი." }

        val modelsToTry = resolveModelFallbackOrder(preferredModel)

        var lastError: Exception? = null
        for (modelName in modelsToTry) {
            try {
                return callGenerateContent(
                    apiKey = cleanKey,
                    modelName = modelName,
                    parts = parts,
                    responseSchema = responseSchema,
                    maxOutputTokens = maxOutputTokens
                )
            } catch (e: GeminiHttpException) {
                lastError = e
                val authFailure = e.statusCode == 401 || e.statusCode == 403
                Log.w(TAG, "Model $modelName failed with HTTP ${e.statusCode}: ${e.message}")
                if (authFailure) throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Model $modelName failed: ${e.message}")
            }
        }
        throw lastError ?: IllegalStateException("Gemini API-სთან დაკავშირება ვერ მოხერხდა.")
    }

    companion object {
        fun resolveModelFallbackOrder(preferredModel: String): List<String> {
            val clean = preferredModel.trim().removePrefix("models/")
            if (clean.isBlank() || clean.equals(AppConfig.AI_MODEL_AUTO, ignoreCase = true)) {
                return AppConfig.SORTED_GEMINI_MODELS
            }
            return buildList {
                add(clean)
                AppConfig.SORTED_GEMINI_MODELS.forEach { candidate ->
                    if (!candidate.equals(clean, ignoreCase = true)) {
                        add(candidate)
                    }
                }
            }
        }
    }

    private fun callGenerateContent(
        apiKey: String,
        modelName: String,
        parts: JSONArray,
        responseSchema: JSONObject?,
        maxOutputTokens: Int
    ): String {
        val sanitizedModel = modelName.removePrefix("models/")
        val url = "${AppConfig.GEMINI_API_BASE_URL}$sanitizedModel:generateContent"

        val generationConfig = JSONObject().apply {
            put("temperature", 0.2)
            put("maxOutputTokens", maxOutputTokens)
            if (responseSchema != null) {
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
            }
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put("generationConfig", generationConfig)
        }

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { "HTTP ${response.code}" }
                throw GeminiHttpException(response.code, mapFriendlyError(response.code, errMsg))
            }

            val root = JSONObject(bodyStr)
            val candidates = root.optJSONArray("candidates")
            val first = candidates?.optJSONObject(0)
                ?: throw IllegalStateException("Gemini-მ ცარიელი პასუხი დააბრუნა.")
            val contentParts = first.optJSONObject("content")?.optJSONArray("parts")
            val textBuilder = StringBuilder()
            if (contentParts != null) {
                for (i in 0 until contentParts.length()) {
                    val partText = contentParts.optJSONObject(i)?.optString("text").orEmpty()
                    if (partText.isNotEmpty()) textBuilder.append(partText)
                }
            }
            val result = textBuilder.toString().trim()
            if (result.isBlank()) {
                throw IllegalStateException("Gemini-ს პასუხი ცარიელია.")
            }
            return result
        }
    }

    private fun mapFriendlyError(code: Int, raw: String): String = when (code) {
        400 -> "მოთხოვნის ფორმატის შეცდომა (400): $raw"
        401, 403 -> "Gemini API გასაღები არასწორია ან შეზღუდულია ($code). შეამოწმეთ პარამეტრებში."
        429 -> "API ლიმიტი ამოიწურა (429). სცადეთ რამდენიმე წამში."
        503, 504 -> "Gemini სერვერი დროებით გადატვირთულია ($code). სცადეთ ხელახლა."
        else -> "Gemini API შეცდომა ($code): $raw"
    }

    private fun stringSchema(description: String): JSONObject = JSONObject().apply {
        put("type", "STRING")
        put("description", description)
    }

    private fun stringArraySchema(description: String): JSONObject = JSONObject().apply {
        put("type", "ARRAY")
        put("description", description)
        put("items", JSONObject().put("type", "STRING"))
    }

    private fun buildDiagnosticSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("summary", stringSchema("მოკლე ტექნიკური შეჯამება ქართულად"))
                put(
                    "driveability",
                    JSONObject().apply {
                        put("type", "STRING")
                        put("enum", JSONArray(listOf("SAFE", "CAUTION", "DO_NOT_DRIVE")))
                        put("description", "მგზავრობის უსაფრთხოების შეფასება")
                    }
                )
                put("detectedCodes", stringArraySchema("ყველა ამოცნობილი Tesla შეცდომის კოდი"))
                put(
                    "rootCause",
                    JSONObject().apply {
                        put("type", "OBJECT")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("primaryCodes", stringArraySchema("პირველადი მიზეზის Tesla კოდები"))
                                put("title", stringSchema("პირველადი პრობლემის სათაური ქართულად"))
                                put("affectedSystem", stringSchema("დაზიანებული სისტემა ქართულად (მაგ. 12V კვება / Octovalve / CAN შინი / BMS)"))
                                put("explanation", stringSchema("დეტალური ახსნა ქართულად რა ხდება"))
                                put("crossCorrelationReason", stringSchema("ჯვარედინი კავშირის ახსნა — რატომ გამოიწვია ამ წყარომ სხვა კოდები"))
                                put("confidence", stringSchema("სანდოობის დონე (მაღალი / საშუალო / დაბალი)"))
                            }
                        )
                        put("required", JSONArray(listOf("primaryCodes", "title", "affectedSystem", "explanation", "crossCorrelationReason", "confidence")))
                    }
                )
                put(
                    "dominoEffects",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put("code", stringSchema("თანმდევი Tesla კოდი"))
                                        put("title", stringSchema("კოდის მოკლე დასახელება ქართულად"))
                                        put("linkedExplanation", stringSchema("როგორ გამოიწვია პირველადმა მიზეზმა ეს შეცდომა"))
                                    }
                                )
                                put("required", JSONArray(listOf("code", "title", "linkedExplanation")))
                            }
                        )
                    }
                )
                put(
                    "benignInfo",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put("code", stringSchema("უვნებელი / საინფორმაციო კოდი"))
                                        put("title", stringSchema("მოკლე აღწერა ქართულად"))
                                        put("explanation", stringSchema("რატომ არ არის საშიში"))
                                    }
                                )
                                put("required", JSONArray(listOf("code", "title", "explanation")))
                            }
                        )
                    }
                )
                put(
                    "actionPlan",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put("stepNumber", JSONObject().put("type", "INTEGER"))
                                        put("title", stringSchema("ნაბიჯის სათაური ქართულად"))
                                        put("detail", stringSchema("კონკრეტული ინსტრუქცია რა შემოწმდეს"))
                                        put("priority", stringSchema("პრიორიტეტი: სასწრაფო / მაღალი / საშუალო / დაბალი"))
                                    }
                                )
                                put("required", JSONArray(listOf("stepNumber", "title", "detail", "priority")))
                            }
                        )
                    }
                )
                put(
                    "previousComparison",
                    JSONObject().apply {
                        put("type", "OBJECT")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("hasPreviousScan", JSONObject().put("type", "BOOLEAN"))
                                put("resolvedCodes", stringArraySchema("კოდები რომლებიც გაქრა წინა სკანირებასთან შედარებით"))
                                put("persistingCodes", stringArraySchema("კოდები რომლებიც კვლავ დარჩა"))
                                put("newCodes", stringArraySchema("ახალი კოდები"))
                                put("summary", stringSchema("შედარების მოკლე შეჯამება ქართულად"))
                            }
                        )
                        put("required", JSONArray(listOf("hasPreviousScan", "resolvedCodes", "persistingCodes", "newCodes", "summary")))
                    }
                )
            }
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "summary",
                    "driveability",
                    "detectedCodes",
                    "rootCause",
                    "dominoEffects",
                    "benignInfo",
                    "actionPlan",
                    "previousComparison"
                )
            )
        )
    }

    private class GeminiHttpException(val statusCode: Int, message: String) : Exception(message)
}
