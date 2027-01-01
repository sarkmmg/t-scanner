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
    "მკაცრი ენობრივი წესი: წერე მხოლოდ გამართული, სუფთა ქართული ასოებით. არასოდეს შეურიო ლათინური ასოები ქართულ სიტყვებში (მაგალითად, არასოდეს დაწერო „გაithიშეთ“ — ყოველთვის დაწერე „გათიშეთ“). ლათინური სიმბოლოები გამოიყენე მხოლოდ შეცდომის ორიგინალი კოდებისთვის (მაგ. P0300, U0100, C0035, B1200, BMS_a079, GTW_w072) და სტანდარტული ტექნიკური აბრევიატურებისთვის (VIN, OBD2, ECU, CAN, HV, 12V, 16V, ABS, DPF, EGR)."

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
        val isTesla = baseDraft.brand.equals("Tesla", ignoreCase = true) ||
            baseDraft.model.contains("tesla", ignoreCase = true)

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("brand", stringSchema("ავტომობილის ბრენდი (მაგ. Tesla, BMW, Mercedes-Benz, Toyota, Audi)"))
                    put("model", stringSchema("ავტომობილის მოდელი (მაგ. Model Y, X5, E-Class, Camry)"))
                    put("year", stringSchema("გამოშვების წელი (მაგ. 2022)"))
                    put("trim", stringSchema("კომპლექტაცია (მაგ. Long Range, xDrive40i, AMG Line, Hybrid XLE)"))
                    put("drivetrain", stringSchema("ამძრავი: AWD / xDrive / 4MATIC / FWD / RWD"))
                    put("heatPump", stringSchema("ძრავა / თერმული სისტემა (Tesla-სთვის სითბური ტუმბო / PTC, სხვა ბრენდებისთვის ძრავის ტიპი ან საწვავი)"))
                    put("hvBatteryType", stringSchema("ძრავა / მაღალი ძაბვის ბატარეა (მაგ. LFP / NCA / NMC ან 3.0L I6 Turbo / 2.5L Hybrid)"))
                    put("lvBatteryType", stringSchema("ელექტრო სისტემა / დაბალი ძაბვის აკუმულატორი (მაგ. 12V, 16V Li-Ion, 48V Mild Hybrid)"))
                    put("factory", stringSchema("წარმოების ქარხანა / ქვეყანა"))
                }
            )
            put(
                "required",
                JSONArray(listOf("brand", "model", "year", "trim", "drivetrain", "heatPump", "hvBatteryType", "lvBatteryType", "factory"))
            )
        }

        val prompt = buildString {
            appendLine("შენ ხარ ავტომობილების მულტიბრენდული სერტიფიცირებული ტექნიკური ექსპერტი.")
            appendLine("გაშიფრე და დააზუსტე ავტომობილის პროფილი მოცემული VIN კოდისა და NHTSA vPIC მონაცემების მიხედვით.")
            if (isTesla) {
                appendLine("ეს Tesla-ს ავტომობილია — დააზუსტე Octovalve სითბური ტუმბო, HV ბატარეა (LFP/NCA/NMC) და 12V/16V Li-Ion არქიტექტურა.")
            } else {
                appendLine("დააზუსტე ზუსტი ბრენდი, მოდელი, ძრავის მოცულობა/ტიპი, ამძრავი და 12V/48V/Hybrid სისტემა.")
            }
            appendLine("პასუხი დააბრუნე მკაცრად JSON ფორმატში, ქართულ ენაზე (სტანდარტული ტექნიკური ტერმინები შეინარჩუნე ორიგინალში).")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine("VIN: $vin")
            appendLine("NHTSA მონაცემები: ${nhtsaSummary.ifBlank { "არ არის" }}")
            appendLine("საწყისი დეკოდირება: ბრენდი=${baseDraft.brand}, მოდელი=${baseDraft.model}, წელი=${baseDraft.year}, კომპლექტაცია=${baseDraft.trim}, ამძრავი=${baseDraft.drivetrain}, თერმული/ძრავა=${baseDraft.heatPump}, HV/ძრავა=${baseDraft.hvBatteryType}, LV=${baseDraft.lvBatteryType}, ქარხანა=${baseDraft.factory}")
        }

        val responseText = executeWithFallback(
            apiKey = apiKey,
            preferredModel = preferredModel,
            parts = JSONArray().put(JSONObject().put("text", prompt)),
            responseSchema = schema,
            maxOutputTokens = 2048
        )

        val json = JSONObject(responseText)
        val brand = com.example.data.model.VehicleBrandCatalog.inferBrand(
            explicitBrand = json.optString("brand").ifBlank { baseDraft.brand },
            model = json.optString("model").ifBlank { baseDraft.model },
            vin = vin
        )
        val model = json.optString("model").ifBlank { baseDraft.model }
        val year = json.optString("year").ifBlank { baseDraft.year }
        val displayTitle = if (model.startsWith(brand, ignoreCase = true)) {
            "$model $year".trim()
        } else {
            "$brand $model $year".trim()
        }
        baseDraft.copy(
            brand = brand,
            customName = baseDraft.customName.ifBlank { displayTitle },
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
        val brand = vehicle.resolvedBrand()
        val isTesla = vehicle.isTesla()

        val systemPrompt = buildString {
            appendLine("შენ ხარ მულტიბრენდული ავტომობილების უმაღლესი კატეგორიის დიაგნოსტიკოსი და ავტო-ინჟინერი (TScanner AI).")
            appendLine("მუშაობ როგორც სტანდარტულ OBD2 (P/B/C/U) კოდებზე, ისე მწარმოებლის სპეციფიკურ კოდებზე ($brand — Tesla, BMW, Mercedes-Benz, Toyota, Audi, VW და სხვ.).")
            appendLine("ყველა ტექსტი, სათაური, ახსნა და რეკომენდაცია დაწერე გამართულ, გასაგებ **ქართულ ენაზე**.")
            appendLine("მხოლოდ ორიგინალი დიაგნოსტიკური კოდები (მაგ. P0300, U0100, C0035, BMS_a079, GTW_w072) დატოვე ორიგინალში.")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine()
            appendLine("=== ავტომობილის პროფილი ===")
            appendLine("ბრენდი: $brand")
            appendLine("სახელი: ${vehicle.customName}")
            appendLine("მოდელი: ${vehicle.model}")
            appendLine("წელი: ${vehicle.year}")
            appendLine("VIN: ${vehicle.vin}")
            appendLine("კომპლექტაცია: ${vehicle.trim}")
            appendLine("ამძრავი: ${vehicle.drivetrain}")
            if (isTesla) {
                appendLine("სითბური ტუმბო: ${vehicle.heatPump}")
                appendLine("HV ბატარეა: ${vehicle.hvBatteryType}")
                appendLine("12V/16V აკუმულატორი: ${vehicle.lvBatteryType}")
            } else {
                appendLine("ძრავა / სისტემა: ${vehicle.hvBatteryType}")
                appendLine("თერმული / საწვავი: ${vehicle.heatPump}")
                appendLine("ელექტრო არქიტექტურა: ${vehicle.lvBatteryType}")
            }
            if (vehicle.factory.isNotBlank()) {
                appendLine("ქარხანა: ${vehicle.factory}")
            }
            appendLine()
            appendLine("=== იგნორირებული უვნებელი კოდები ===")
            appendLine(if (ignoredCodes.isEmpty()) "არცერთი" else ignoredCodes.joinToString(", "))
            appendLine("მნიშვნელოვანია: იგნორირებული კოდები არ შეიტანო benignInfo სიაში.")
            appendLine()
            appendLine("=== ხელით შეყვანილი კოდები და მომხმარებლის შენიშვნა ===")
            appendLine("კოდები: ${manualCodes.ifBlank { "ხელით არ არის მითითებული — ამოიკითხე ატვირთული ფოტოებიდან ან ტექსტიდან" }}")
            appendLine("მომხმარებლის შენიშვნა: ${userNotes.ifBlank { "არ არის" }}")
            if (offlineKnowledgeContext.isNotBlank()) {
                appendLine()
                appendLine("=== ოფლაინ კოდების ბაზა (დამთხვეული კოდები და პატერნები) ===")
                appendLine(offlineKnowledgeContext)
                appendLine("დაეყრდენი ამ ოფლაინ ბაზის განმარტებებს, შესამოწმებელ სიგნალებს, ავტომობილის ბრენდს/არქიტექტურას და ჯვარედინ პატერნებს Root Cause-ისა და Action Plan-ის მაქსიმალური სიზუსტისთვის.")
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
            appendLine("1. წაიკითხე ყველა OBD2 (P/B/C/U) და $brand-ის მწარმოებლის სპეციფიკური შეცდომის კოდი ატვირთული ფოტოებიდან (სკანერის ეკრანი, ISTA, XENTRY, Techstream, Tesla Service Mode, Launch/Autel და სხვ.) და ტექსტიდან.")
            appendLine("2. იპოვე ჯვარედინი კავშირები (Cross-Correlation / Root Cause): გამოავლინე ერთი მთავარი პირველადი მიზეზი და ახსენი რატომ გამოიწვია მან სხვა თანმდევი კოდები.")
            appendLine("3. დაყავი კოდები 3 ფერად კატეგორიად: rootCause (წითელი), dominoEffects (ყვითელი — თანმდევი დომინოს ეფექტი), benignInfo (მწვანე — უვნებელი/საინფორმაციო).")
            appendLine("4. შეადგინე პრაქტიკული ნაბიჯ-ნაბიჯ მოქმედების გეგმა (actionPlan) — რა შემოწმდეს პირველ რიგში, ზუსტად ამ ავტომობილის ($brand ${vehicle.model} ${vehicle.year}) სპეციფიკის გათვალისწინებით.")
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
        val brand = vehicle.resolvedBrand()
        val prompt = buildString {
            appendLine("შენ ხარ ავტომობილების მულტიბრენდული დიაგნოსტიკის AI კონსულტანტი („მეორე აზრი“).")
            appendLine("უპასუხე მოკლედ, ზუსტად და პრაქტიკულად ქართულ ენაზე. ტექნიკური კოდები დატოვე ორიგინალში.")
            appendLine(STRICT_GEORGIAN_RULE)
            appendLine()
            appendLine("მანქანა: ბრენდი=$brand | სახელი=${vehicle.customName} | VIN: ${vehicle.vin} | ${vehicle.model} ${vehicle.year} ${vehicle.trim} (${vehicle.drivetrain}, ${vehicle.hvBatteryType}, ${vehicle.lvBatteryType})")
            appendLine("სკანირების სტატუსი: ${scan.scanStatus().georgianLabel}")
            appendLine("სკანირების JSON შედეგი: ${scan.analysisJson}")
            if (offlineKnowledgeContext.isNotBlank()) {
                appendLine()
                appendLine("ოფლაინ კოდების ბაზის კონტექსტი (მხოლოდ შესაბამისი კოდები):")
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
                put("detectedCodes", stringArraySchema("ყველა ამოცნობილი დიაგნოსტიკური კოდი (OBD2 ან მწარმოებლის)"))
                put(
                    "rootCause",
                    JSONObject().apply {
                        put("type", "OBJECT")
                        put(
                            "properties",
                            JSONObject().apply {
                                put("primaryCodes", stringArraySchema("პირველადი მიზეზის დიაგნოსტიკური კოდები"))
                                put("title", stringSchema("პირველადი პრობლემის სათაური ქართულად"))
                                put("affectedSystem", stringSchema("დაზიანებული სისტემა ქართულად (მაგ. 12V კვება / ძრავის აალება / CAN შინი / BMS / ABS)"))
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
                                        put("code", stringSchema("თანმდევი დიაგნოსტიკური კოდი"))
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
