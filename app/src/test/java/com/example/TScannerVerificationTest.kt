package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.TScannerDatabase
import com.example.data.local.VehicleEntity
import com.example.data.model.ActionStep
import com.example.data.model.BenignInfoItem
import com.example.data.model.DiagnosticAnalysisResult
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.DominoEffectItem
import com.example.data.model.DriveabilityLevel
import com.example.data.model.FollowUpEntry
import com.example.data.model.PreviousScanComparison
import com.example.data.model.RootCauseBlock
import com.example.data.model.ScanStatus
import com.example.config.AppConfig
import com.example.data.util.BackupManager
import com.example.data.util.ChangelogParser
import com.example.data.util.TeslaVinDecoder
import com.example.data.util.VoiceService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TScannerVerificationTest {

    private lateinit var context: Context
    private lateinit var db: TScannerDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TScannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app branding strings match Georgian TScanner specification`() {
        assertEquals("TScanner", context.getString(R.string.app_name))
        assertEquals("სკანერი", context.getString(R.string.nav_scanner))
        assertEquals("გარაჟი", context.getString(R.string.nav_garage))
        assertEquals("ისტორია", context.getString(R.string.nav_history))
        assertEquals("პარამეტრები", context.getString(R.string.nav_settings))
    }

    @Test
    fun `tesla vin decoder extracts and decodes Model Y heat pump and 16V architecture`() {
        val ocrNoise = "TESLA MOTORS INC  VIN: 7SAYGDEF4NF123456  GVWR 2500KG"
        val extracted = TeslaVinDecoder.extractVinFromText(ocrNoise)
        assertEquals("7SAYGDEF4NF123456", extracted)

        val decoded = TeslaVinDecoder.decodeLocally(extracted!!)
        assertEquals("Tesla Model Y", decoded.model)
        assertEquals("2022", decoded.year)
        assertEquals("Performance", decoded.trim)
        assertEquals("Dual Motor AWD", decoded.drivetrain)
        assertTrue(decoded.heatPump.contains("დიახ"))
        assertTrue(decoded.lvBatteryType.contains("16V"))
    }

    @Test
    fun `diagnostic json codec preserves root cause domino benign comparison and follow ups`() {
        val sample = DiagnosticAnalysisResult(
            summary = "აღმოჩენილია 12V კვების ვარდნა, რამაც გამოიწვია თანმდევი CAN შეცდომები.",
            driveability = DriveabilityLevel.CAUTION,
            detectedCodes = listOf("VCFRONT_a192", "DI_a138", "GTW_w157"),
            rootCause = RootCauseBlock(
                primaryCodes = listOf("VCFRONT_a192"),
                title = "დაბალი ძაბვის კვების ვარდნა",
                affectedSystem = "12V კვების სისტემა",
                explanation = "12V აკუმულატორის ძაბვა ჩამოვარდა 11.4V-მდე.",
                crossCorrelationReason = "ძაბვის ვარდნამ გამოიწვია ინვერტორის დროებითი შეცდომა DI_a138.",
                confidence = "მაღალი"
            ),
            dominoEffects = listOf(
                DominoEffectItem("DI_a138", "ინვერტორის შეზღუდვა", "გამოწვეულია 12V კვების არასტაბილურობით")
            ),
            benignInfo = listOf(
                BenignInfoItem("GTW_w157", "დროებითი კავშირის შეტყობინება", "სერვისული ჩანაწერი, საფრთხეს არ წარმოადგენს")
            ),
            actionPlan = listOf(
                ActionStep(1, "შეამოწმეთ 12V აკუმულატორი", "გაზომეთ ძაბვა დატვირთვის ქვეშ", "მაღალი")
            ),
            previousComparison = PreviousScanComparison(
                hasPreviousScan = true,
                resolvedCodes = listOf("THC_a001"),
                persistingCodes = listOf("VCFRONT_a192"),
                newCodes = listOf("DI_a138"),
                summary = "THC_a001 გაქრა, მაგრამ VCFRONT_a192 კვლავ აქტიურია."
            )
        )

        val encoded = DiagnosticJsonCodec.encodeAnalysis(sample)
        val decoded = DiagnosticJsonCodec.decodeAnalysis(encoded)

        assertEquals(sample.summary, decoded.summary)
        assertEquals(DriveabilityLevel.CAUTION, decoded.driveability)
        assertEquals(listOf("VCFRONT_a192"), decoded.rootCause.primaryCodes)
        assertEquals(1, decoded.dominoEffects.size)
        assertEquals("DI_a138", decoded.dominoEffects.first().code)
        assertEquals("GTW_w157", decoded.benignInfo.first().code)
        assertEquals(listOf("THC_a001"), decoded.previousComparison.resolvedCodes)
        assertEquals(listOf("DI_a138"), decoded.previousComparison.newCodes)
    }

    @Test
    fun `georgian changelog parser categorizes lines filters technical artifacts and extracts sha256`() {
        val sampleSha = "a".repeat(64)
        val markdown = """
            ### დაემატა
            - მულტიმოდალური Gemini Vision ანალიზი
            - dist.zip bundle uploaded
            ### ცვლილებები
            - გაუმჯობესდა VIN დეკოდერის სიჩქარე
            - Release APK signed successfully
            ### გასწორდა
            - გასწორდა ისტორიის ფილტრაციის ხარვეზი
            - Full Changelog: https://github.com/sarkmmg/t-scanner/compare/v1.0.1...v1.0.2
            SHA-256: `$sampleSha`
        """.trimIndent()

        val parsed = ChangelogParser.parse(markdown)
        assertEquals(listOf("მულტიმოდალური Gemini Vision ანალიზი"), parsed.added)
        assertEquals(listOf("გაუმჯობესდა VIN დეკოდერის სიჩქარე"), parsed.changed)
        assertEquals(listOf("გასწორდა ისტორიის ფილტრაციის ხარვეზი"), parsed.fixed)
        assertEquals(sampleSha, ChangelogParser.extractSha256(markdown))
        assertTrue(ChangelogParser.isNewerVersion("v1.0.5", "1.0.4"))
        assertFalse(ChangelogParser.isNewerVersion("v1.0.4", "1.0.4"))
    }

    @Test
    fun `offline room persistence and json backup export import round trip preserves all data`() = runTest {
        val dao = db.tScannerDao()
        val vehicleId = dao.insertVehicle(
            VehicleEntity(
                vin = "5YJ3E1EA1MF000123",
                customName = "ჩემი Model 3",
                model = "Tesla Model 3",
                year = "2021",
                trim = "Standard Range / RWD",
                drivetrain = "RWD (უკანა წამყვანი)",
                heatPump = "დიახ (Octovalve სითბური ტუმბო)",
                hvBatteryType = "LFP",
                lvBatteryType = "12V ტყვია-მჟავა (Lead-Acid)",
                ignoredCodesJson = DiagnosticJsonCodec.encodeStringList(listOf("GTW_w157"))
            )
        )

        val analysisJson = DiagnosticJsonCodec.encodeAnalysis(
            DiagnosticAnalysisResult(
                summary = "BMS შემოწმება",
                driveability = DriveabilityLevel.DO_NOT_DRIVE,
                detectedCodes = listOf("BMS_a079"),
                rootCause = RootCauseBlock(
                    primaryCodes = listOf("BMS_a079"),
                    title = "HV ბატარეის იზოლაციის/მუხტის შეზღუდვა",
                    affectedSystem = "BMS",
                    explanation = "მაქსიმალური დამუხტვის დონე შემცირებულია.",
                    crossCorrelationReason = "პირდაპირი HV პაკეტის გაფრთხილება.",
                    confidence = "მაღალი"
                ),
                dominoEffects = emptyList(),
                benignInfo = emptyList(),
                actionPlan = listOf(ActionStep(1, "სერვის ცენტრში მიმართვა", "HV დიაგნოსტიკა", "სასწრაფო")),
                previousComparison = PreviousScanComparison(false, emptyList(), emptyList(), emptyList(), "")
            )
        )

        val scanId = dao.insertScan(
            DiagnosticScanEntity(
                vehicleId = vehicleId,
                vin = "5YJ3E1EA1MF000123",
                manualCodes = "BMS_a079",
                userNotes = "დატენვა გაჩერდა 50%-ზე",
                analysisJson = analysisJson,
                status = ScanStatus.PART_REPLACED.storageKey,
                followUpsJson = DiagnosticJsonCodec.encodeFollowUps(
                    listOf(FollowUpEntry("1", "საშიშია მგზავრობა?", "მიმართეთ სერვისს.", 1700000000L))
                )
            )
        )
        assertTrue(scanId > 0L)

        val backupManager = BackupManager(context, dao)
        val exportedJson = backupManager.exportJsonString()

        // Import into a brand-new offline Room database
        val restoredDb = Room.inMemoryDatabaseBuilder(context, TScannerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restoredManager = BackupManager(context, restoredDb.tScannerDao())
            val summary = restoredManager.importFromJsonString(exportedJson)

            assertEquals(1, summary.vehiclesImported)
            assertEquals(1, summary.scansImported)

            val restoredVehicle = restoredDb.tScannerDao().getVehicleByVin("5YJ3E1EA1MF000123")
            assertNotNull(restoredVehicle)
            assertEquals(listOf("GTW_w157"), restoredVehicle!!.ignoredCodes())

            val restoredScan = restoredDb.tScannerDao().getLatestScanForVehicle(restoredVehicle.id)
            assertNotNull(restoredScan)
            assertEquals(ScanStatus.PART_REPLACED, restoredScan!!.scanStatus())
            assertEquals(1, restoredScan.followUps().size)
            assertEquals("საშიშია მგზავრობა?", restoredScan.followUps().first().question)
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun `voice service strips markdown keeps English diagnostic codes with spaces and supports mute toggle`() {
        assertEquals("https://ekonails-app.onrender.com/tts", AppConfig.DEFAULT_TTS_ENDPOINT_URL)
        assertFalse(com.example.data.local.AppSettings().autoReadResponses)

        val dirty = "### **შეჯამება**\n• შეამოწმეთ **`GTW_w072_updateFailure`**, `RCM` და `TPMS` [სერვისი](https://example.com)!\n* მნიშვნელოვანია"
        val clean = VoiceService.cleanTextForSpeech(dirty)
        assertFalse(clean.contains("*"))
        assertFalse(clean.contains("#"))
        assertFalse(clean.contains("`"))
        assertFalse(clean.contains("_"))
        assertTrue(clean.contains("GTW w072 updateFailure"))
        assertTrue(clean.contains("RCM"))
        assertTrue(clean.contains("TPMS"))
        assertTrue(clean.contains("შეჯამება"))
        assertTrue(clean.contains("შეამოწმეთ"))
        assertTrue(clean.contains("სერვისი"))
        assertTrue(clean.contains("მნიშვნელოვანია"))

        val voiceService = VoiceService(context)
        assertFalse(voiceService.isMuted.value)
        assertTrue(voiceService.toggleMuteOrStop())
        assertTrue(voiceService.isMuted.value)
        assertFalse(voiceService.toggleMuteOrStop())
        assertFalse(voiceService.isMuted.value)
    }

    @Test
    fun `markdown parser formats bold and code pills without leaving raw markdown symbols`() {
        val raw = "### **დიაგნოზი**\n- კოდი **`GTW_w072_updateFailure`** და `RCM` საჭიროებს შემოწმებას.\n- **მთავარი:** გადაამოწმეთ TPMS."
        val formatted = com.example.ui.components.parseFormattedMarkdown(raw)
        assertFalse(formatted.text.contains("**"))
        assertFalse(formatted.text.contains("`"))
        assertFalse(formatted.text.contains("###"))
        assertTrue(formatted.text.contains("GTW_w072_updateFailure"))
        assertTrue(formatted.text.contains("RCM"))
        assertTrue(formatted.text.contains("• კოდი"))
        assertTrue(formatted.spanStyles.isNotEmpty())
    }

    @Test
    fun `default github repo is sarkmmg t-scanner and apk cache target uses updates directory`() {
        assertEquals("sarkmmg/t-scanner", AppConfig.GITHUB_REPO)
        assertEquals("sarkmmg/t-scanner", com.example.data.local.AppSettings().githubRepo)

        val target = com.example.data.util.ApkInstaller.getTargetApkFile(context)
        assertTrue(target.absolutePath.endsWith("/updates/TScanner-latest.apk"))
        assertEquals(
            "1.50 / 3.00 MB",
            com.example.data.util.ApkInstaller.formatProgressMb(
                downloadedBytes = 1572864L,
                totalBytes = 3145728L
            )
        )
    }

    @Test
    fun `gemini auto fallback defaults to auto and orders neon then helium then flash models`() {
        assertEquals(AppConfig.AI_MODEL_AUTO, AppConfig.DEFAULT_AI_MODEL)
        assertEquals(AppConfig.AI_MODEL_AUTO, com.example.data.local.AppSettings().aiModel)
        assertEquals("Auto (Fallback)", AppConfig.AI_MODEL_OPTIONS.first().label)

        val autoOrder = com.example.data.remote.GeminiRestService.resolveModelFallbackOrder("auto")
        assertEquals("gemini-4-neon", autoOrder[0])
        assertEquals("gemini-4-helium", autoOrder[1])
        assertEquals("gemini-3.8-flash", autoOrder[2])
        assertEquals("gemini-3.5-flash-lite", autoOrder[3])

        val manualOrder = com.example.data.remote.GeminiRestService.resolveModelFallbackOrder("gemini-3.8-flash")
        assertEquals("gemini-3.8-flash", manualOrder.first())
        assertTrue(manualOrder.contains("gemini-4-neon"))
        assertTrue(manualOrder.contains("gemini-4-helium"))
        assertTrue(manualOrder.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun `changelog parser translates English conventional commits to Georgian and preserves Georgian commits`() {
        val notes = """
            ### ცვლილებები
            - feat(tts): add support for multiple TTS providers and endpoints
            - feat(update): add in-app APK download and installation support
            - fix(ui): Fix yellow domino card wrapping on mobile
            - feat(ui): დაემატა ხმის გათიშვის ღილაკი და მობილური UI გასწორება
            - refactor(settings): simplify obscure internal cache state
            - chore: tidy minor repository metadata
        """.trimIndent()
        val parsed = ChangelogParser.parse(notes)

        assertTrue(parsed.added.any { it.contains("Eko / Giuu") })
        assertTrue(parsed.added.any { it.contains("APK-ის პირდაპირ აპში ჩამოტვირთვა") })
        assertTrue(parsed.added.any { it == "დაემატა ხმის გათიშვის ღილაკი და მობილური UI გასწორება" })
        assertTrue(parsed.fixed.any { it.contains("დიაგნოსტიკის ბარათების განლაგება") })
        assertTrue(parsed.changed.any { it.contains("პარამეტრების შიდა სტრუქტურა") })
        assertTrue(parsed.changed.any { it.contains("ტექნიკური მხარე") })

        val allItems = parsed.added + parsed.changed + parsed.fixed
        assertTrue(allItems.none { it.contains("feat(") || it.contains("fix(") || it.contains("refactor(") || it.contains("chore:") })
    }

    @Test
    fun `tts provider switcher persists Eko and Giuu endpoints independently`() = runTest {
        val prefs = com.example.data.local.PreferencesRepository(context)
        val initial = prefs.getSettingsSnapshot()
        assertEquals(AppConfig.TTS_PROVIDER_EKO, initial.ttsProvider)
        assertEquals("https://ekonails-app.onrender.com/tts", initial.ttsEndpointUrl)
        assertEquals(1.25f, AppConfig.DEFAULT_TTS_SPEED, 0.001f)
        assertEquals(1.25f, initial.ttsSpeechSpeed, 0.001f)

        prefs.saveTtsProvider(AppConfig.TTS_PROVIDER_GIUU)
        val giuuSettings = prefs.getSettingsSnapshot()
        assertEquals(AppConfig.TTS_PROVIDER_GIUU, giuuSettings.ttsProvider)
        assertEquals("https://tscanner-tts.sarkmmg.workers.dev/", giuuSettings.ttsEndpointUrl)

        prefs.saveTtsSpeechSpeed(1.5f)
        assertEquals(1.5f, prefs.getSettingsSnapshot().ttsSpeechSpeed, 0.001f)

        prefs.saveTtsProvider(AppConfig.TTS_PROVIDER_EKO)
        val backToEko = prefs.getSettingsSnapshot()
        assertEquals(AppConfig.TTS_PROVIDER_EKO, backToEko.ttsProvider)
        assertEquals("https://ekonails-app.onrender.com/tts", backToEko.ttsEndpointUrl)
    }

    @Test
    fun `offline tesla alerts knowledge base loads 272 codes matches patterns visual guides and builds compact context`() = runTest {
        val kb = com.example.data.local.TeslaAlertsKnowledgeBase(context)
        assertTrue(kb.ensureLoaded())
        assertEquals(272, kb.totalCodesCount())

        val highlandModel3 = VehicleEntity(
            vin = "5YJ3E1EA1RF000999",
            customName = "Highland M3",
            model = "Tesla Model 3",
            year = "2024",
            trim = "Long Range",
            drivetrain = "Dual Motor AWD",
            heatPump = "დიახ (Octovalve)",
            hvBatteryType = "NMC",
            lvBatteryType = "16V Li-Ion",
            factory = "Fremont"
        )

        val bundle = kb.lookupFromRawText(
            rawText = "GTW_w072_updateFailure, BMS_a064, VCFRONT_a192",
            vehicle = highlandModel3
        )
        assertEquals(3, bundle.matches.size)
        assertEquals("model_3_2024_plus", bundle.platformKey)
        assertEquals("16V Li-Ion", bundle.voltageArchitecture)

        val gtwMatch = bundle.matches.first { it.entry.code == "GTW_w072" }
        assertTrue(gtwMatch.entry.descriptionKa.contains("გეითვეი"))
        assertNotNull(gtwMatch.ecuInfo)
        assertTrue(gtwMatch.ecuInfo!!.nameKa.isNotBlank())
        assertNotNull(gtwMatch.visualGuide)
        assertTrue(gtwMatch.visualGuide!!.driveUrl.startsWith("https://drive.google.com/"))

        // Patterns should match update_failure_rcm_mismatch, hv_cell_imbalance_progression, and lv_power_collapse
        val patternIds = bundle.matchedPatterns.map { it.patternId }.toSet()
        assertTrue("update_failure_rcm_mismatch" in patternIds)
        assertTrue("hv_cell_imbalance_progression" in patternIds)
        assertTrue("lv_power_collapse" in patternIds)

        // Platform-specific variant test on APP_w048 for EU Model Y
        val euModelY = highlandModel3.copy(
            model = "Tesla Model Y",
            year = "2023",
            factory = "Giga Berlin"
        )
        val appBundle = kb.lookupFromRawText("APP_w048", euModelY)
        assertEquals("model_y_2020_2024_eu", appBundle.platformKey)
        assertNotNull(appBundle.matches.firstOrNull()?.matchedVariant)

        // Compact Gemini context must contain matched codes & patterns, NOT dump the entire 272-code JSON
        val compactContext = com.example.data.local.TeslaAlertsKnowledgeBase.buildCompactGeminiContext(
            bundle = bundle,
            vehicle = highlandModel3
        )
        assertTrue(compactContext.contains("GTW_w072"))
        assertTrue(compactContext.contains("BMS_a064"))
        assertTrue(compactContext.contains("VCFRONT_a192"))
        assertTrue(compactContext.contains("16V Li-Ion"))
        assertTrue(compactContext.contains("update_failure_rcm_mismatch"))
        assertTrue("Compact context must remain small to save tokens", compactContext.length < 6000)

        // Visual guide lookup by code works for DiagnosticResultView cards
        val guide = kb.resolveVisualGuide(listOf("GTW_w072_updateFailure"))
        assertNotNull(guide)
        assertEquals("visual_guides/02_Software_Reinstall_GTW_Fix.png", guide!!.localAssetPath)
        assertTrue(guide.driveUrl.startsWith("https://drive.google.com/"))
    }

    @Test
    fun `all ten visual guide IDs map to exact local asset PNG paths and detect missing files safely`() = runTest {
        val kbClass = com.example.data.local.TeslaAlertsKnowledgeBase
        val expectedMappings = mapOf(
            "service_alerts_panel" to "visual_guides/01_Service_Alerts_Panel.png",
            "software_reinstall" to "visual_guides/02_Software_Reinstall_GTW_Fix.png",
            "infotainment_modem" to "visual_guides/03_Infotainment_Modem_UI_a081_Fix.png",
            "driver_assist_cameras" to "visual_guides/04_Driver_Assist_Cameras_APP_DAS_Fix.png",
            "charging_pcs_cp" to "visual_guides/06_Charging_PCS_CP_Panel.png",
            "thermal_heatpump" to "visual_guides/07_Thermal_HeatPump_Panel.png",
            "ecu_update_status" to "visual_guides/08_ECU_Update_Status_GTW_w072_Fix.png",
            "hv_battery_bms" to "visual_guides/09_HV_Battery_BMS_Panel.png",
            "low_voltage_vcfront" to "visual_guides/10_Low_Voltage_VCFRONT_Panel.png",
            "safety_restraints_rcm" to "visual_guides/11_Safety_Restraints_RCM_Fix.png"
        )

        expectedMappings.forEach { (id, expectedPath) ->
            assertEquals(expectedPath, kbClass.resolveLocalAssetPath(id))
        }

        val kb = com.example.data.local.TeslaAlertsKnowledgeBase(context)
        assertTrue(kb.ensureLoaded())
        assertEquals(
            "visual_guides/09_HV_Battery_BMS_Panel.png",
            kb.resolveVisualGuide(listOf("BMS_a064"))?.localAssetPath
        )
        assertEquals(
            "visual_guides/10_Low_Voltage_VCFRONT_Panel.png",
            kb.resolveVisualGuide(listOf("VCFRONT_a192"))?.localAssetPath
        )
        assertEquals(
            "visual_guides/04_Driver_Assist_Cameras_APP_DAS_Fix.png",
            kb.resolveVisualGuide(listOf("APP_w048"))?.localAssetPath
        )
        assertEquals(
            "visual_guides/03_Infotainment_Modem_UI_a081_Fix.png",
            kb.resolveVisualGuide(listOf("UI_a081"))?.localAssetPath
        )
        assertEquals(
            "visual_guides/11_Safety_Restraints_RCM_Fix.png",
            kb.resolveVisualGuide(listOf("RCM_a001"))?.localAssetPath
        )

        // Existing bundled JSON asset returns true, while a missing PNG safely returns false for Drive fallback
        assertTrue(kbClass.hasLocalAsset(context, "tesla_master_alerts_ka.json"))
        assertFalse(kbClass.hasLocalAsset(context, "visual_guides/non_existent_panel.png"))
    }

    @Test
    fun `one-time quick session builds ephemeral vehicle with accurate platform and voltage without garage persistence`() {
        assertEquals(
            listOf("Model S", "Model 3", "Model X", "Model Y", "Cybertruck"),
            TeslaVinDecoder.ONE_TIME_MODELS
        )
        assertTrue(TeslaVinDecoder.availableYearsForModel("Cybertruck").all { it.toInt() >= 2024 })
        assertTrue(TeslaVinDecoder.availableYearsForModel("Model Y").all { it.toInt() >= 2020 })

        val oneTimeY = TeslaVinDecoder.createOneTimeVehicle("Model Y", "2025")
        assertTrue(oneTimeY.id < 0L)
        assertEquals("Model Y 2025", oneTimeY.customName)
        assertEquals("Tesla Model Y", oneTimeY.model)
        assertEquals(
            "model_y_2025_plus",
            com.example.data.local.TeslaAlertsKnowledgeBase.resolveVehiclePlatformKey(oneTimeY)
        )
        assertEquals(
            "16V Li-Ion",
            com.example.data.local.TeslaAlertsKnowledgeBase.resolveVoltageArchitecture(oneTimeY)
        )

        val oneTimeCybertruck = TeslaVinDecoder.createOneTimeVehicle("Cybertruck", "2024")
        assertTrue(oneTimeCybertruck.id < 0L)
        assertEquals(
            "cybertruck_2024_plus",
            com.example.data.local.TeslaAlertsKnowledgeBase.resolveVehiclePlatformKey(oneTimeCybertruck)
        )
        assertEquals(
            "48V Low-Voltage Architecture",
            com.example.data.local.TeslaAlertsKnowledgeBase.resolveVoltageArchitecture(oneTimeCybertruck)
        )
    }

    @Test
    fun `bottom navigation has exactly three tabs merging Garage and History`() {
        val tabs = com.example.ui.AppTab.entries
        assertEquals(3, tabs.size)
        assertEquals(
            listOf(com.example.ui.AppTab.SCANNER, com.example.ui.AppTab.GARAGE, com.example.ui.AppTab.SETTINGS),
            tabs
        )
        assertEquals("სკანერი", com.example.ui.AppTab.SCANNER.label)
        assertEquals("გარაჟი", com.example.ui.AppTab.GARAGE.label)
        assertEquals("პარამეტრები", com.example.ui.AppTab.SETTINGS.label)
    }

    @Test
    fun `multi-brand catalog supports Tesla BMW Mercedes-Benz and other brands with canonical DB filenames and WMI detection`() {
        val catalog = com.example.data.model.VehicleBrandCatalog
        assertEquals(
            listOf("Tesla", "BMW", "Mercedes-Benz"),
            catalog.POPULAR_BRANDS.map { it.name }
        )
        assertEquals("generic_obd2_ka.json", catalog.GENERIC_OBD2_OPTION.canonicalDbFileName)
        assertEquals("bmw_alerts_ka.json", catalog.canonicalDbFileNameForBrand("BMW"))
        assertEquals("mercedes_alerts_ka.json", catalog.canonicalDbFileNameForBrand("Mercedes-Benz"))
        assertEquals("toyota_alerts_ka.json", catalog.canonicalDbFileNameForBrand("Toyota"))

        assertEquals("BMW", catalog.detectBrandFromVin("WBA8E9G50GNU12345"))
        assertEquals("Mercedes-Benz", catalog.detectBrandFromVin("WDDWF4KB7FR123456"))
        assertEquals("Toyota", catalog.detectBrandFromVin("JTDKN3DU5A0123456"))
        assertEquals("Tesla", catalog.detectBrandFromVin("5YJ3E1EA1MF000123"))

        val bmwOneTime = TeslaVinDecoder.createOneTimeVehicle("BMW", "X5", "2022")
        assertTrue(bmwOneTime.id < 0L)
        assertEquals("BMW", bmwOneTime.resolvedBrand())
        assertFalse(bmwOneTime.isTesla())
        assertEquals("X5", bmwOneTime.displayModelWithoutBrand())
    }

    @Test
    fun `diagnostic code extractor captures both OBD2 P B C U codes and Tesla ECU codes`() {
        val extracted = com.example.data.local.TeslaAlertsKnowledgeBase.extractDiagnosticCodes(
            "შეცდომები: P0300, U0100, C0035, B0001 და GTW_w072_updateFailure"
        )
        assertTrue("P0300" in extracted)
        assertTrue("U0100" in extracted)
        assertTrue("C0035" in extracted)
        assertTrue("B0001" in extracted)
        assertTrue("GTW_w072_updateFailure" in extracted)
    }

    @Test
    fun `external code database parser handles array map and flat string JSON schemas`() {
        val arraySchema = """
            {
              "codes": [
                {
                  "code": "P0300",
                  "title_ka": "ცილინდრებში არეული აალება",
                  "description_ka": "ძრავში დაფიქსირდა შემთხვევითი მისფაიერი.",
                  "fix_steps_ka": "შეამოწმეთ სანთლები და კოჭები.",
                  "severity": "critical"
                }
              ]
            }
        """.trimIndent()
        val parsedArray = com.example.data.local.ExternalCodeDatabaseManager.parseExternalJson(
            rawJson = arraySchema,
            brandName = "Generic OBD2",
            brandSlug = "generic_obd2",
            fileName = "generic_obd2_ka.json"
        )
        assertEquals(1, parsedArray.codeCount)
        assertEquals("ცილინდრებში არეული აალება", parsedArray.byCode["P0300"]?.touchscreenMessageKa)

        val flatMapSchema = """
            {
              "2A87": "BMW VANOS გამშვები სარქვლის მექანიკური ხარვეზი",
              "2AAF": "საწვავის ტუმბოს წნევის შეუსაბამობა"
            }
        """.trimIndent()
        val parsedFlat = com.example.data.local.ExternalCodeDatabaseManager.parseExternalJson(
            rawJson = flatMapSchema,
            brandName = "BMW",
            brandSlug = "bmw",
            fileName = "bmw_alerts_ka.json"
        )
        assertEquals(2, parsedFlat.codeCount)
        assertTrue(parsedFlat.byCode["2A87"]?.descriptionKa?.contains("VANOS") == true)
    }

    @Test
    fun `all five bundled offline JSON assets are registered and combine Generic OBD2 plus brand DB including Toyota Lexus`() {
        val mgr = com.example.data.local.ExternalCodeDatabaseManager
        val bundledFiles = mgr.BUNDLED_ASSET_DATABASES.map { it.assetFileName }
        assertEquals(
            listOf(
                "generic_obd2_ka.json",
                "tesla_master_alerts_ka.json",
                "bmw_alerts_ka.json",
                "mercedes_alerts_ka.json",
                "toyota_alerts_ka.json",
                "hyundai_kia_alerts_ka.json"
            ),
            bundledFiles
        )

        val genericDb = mgr.parseExternalJson(
            rawJson = """
                {
                  "metadata": { "schema_version": "2.0.0", "name_ka": "Generic OBD2" },
                  "diagnostic_patterns": [
                    {
                      "pattern_id": "obd2_lean_misfire",
                      "title_ka": "ღარიბი ნარევი და აალების გამოტოვება",
                      "related_codes": ["P0171", "P0300"],
                      "analysis_ka": "ჰაერის გაჟონვა იწვევს P0171 და თანმდევ P0300 მისფაიერს.",
                      "recommended_steps_ka": ["შეამოწმეთ ვაკუუმის მილები", "შეამოწმეთ MAF სენსორი"]
                    }
                  ],
                  "codes": [
                    {
                      "code": "P0171",
                      "ecu": "ECM",
                      "severity": "warning",
                      "touchscreen_message_ka": "ღარიბი ნარევი (Bank 1)",
                      "description_ka": "საწვავ-ჰაერის ნარევი ზედმეტად ღარიბია.",
                      "fix_steps_ka": ["შეამოწმეთ ჰაერის შეწოვა", "გაწმინდეთ MAF სენსორი"]
                    }
                  ]
                }
            """.trimIndent(),
            brandName = "Generic OBD2",
            brandSlug = "generic_obd2",
            fileName = "generic_obd2_ka.json",
            isBundled = true
        )

        val toyotaDb = mgr.parseExternalJson(
            rawJson = """
                {
                  "metadata": { "schema_version": "2.0.0", "name_ka": "Toyota / Lexus" },
                  "diagnostic_patterns": [
                    {
                      "pattern_id": "toyota_vsc_check_engine",
                      "title_ka": "Toyota/Lexus VSC გათიშვა ძრავის შეცდომის გამო",
                      "related_codes": ["C1201", "P0171"],
                      "analysis_ka": "C1201 არის თანმდევი (დომინო) კოდი, რომელიც ჩნდება ძრავის Check Engine შეცდომისას.",
                      "recommended_steps_ka": ["პირველ რიგში მოაგვარეთ P0171 ძრავის შეცდომა"]
                    }
                  ],
                  "codes": [
                    {
                      "code": "C1201",
                      "ecu": "ABS/VSC",
                      "severity": "warning",
                      "touchscreen_message_ka": "ძრავის მართვის სისტემის გაუმართაობა (VSC)",
                      "description_ka": "ABS/VSC ბლოკმა მიიღო ძრავის შეცდომის სიგნალი ECM-დან.",
                      "fix_steps_ka": "წაიკითხეთ და მოაგვარეთ ECM-ის ძირითადი კოდი."
                    }
                  ]
                }
            """.trimIndent(),
            brandName = "Toyota / Lexus",
            brandSlug = "toyota",
            fileName = "toyota_alerts_ka.json",
            isBundled = true
        )

        val bmwDb = mgr.parseExternalJson(
            rawJson = """
                {
                  "metadata": { "schema_version": "2.0.0", "name_ka": "BMW" },
                  "diagnostic_patterns": [],
                  "codes": [
                    {
                      "code": "2A87",
                      "ecu": "DME",
                      "severity": "critical",
                      "touchscreen_message_ka": "VANOS გამშვები სარქვლის ხარვეზი",
                      "description_ka": "BMW VANOS სოლენოიდი გაჭედილია.",
                      "fix_steps_ka": "გაწმინდეთ ან შეცვალეთ VANOS სოლენოიდი."
                    }
                  ]
                }
            """.trimIndent(),
            brandName = "BMW",
            brandSlug = "bmw",
            fileName = "bmw_alerts_ka.json",
            isBundled = true
        )

        val allDbs = listOf(genericDb, toyotaDb, bmwDb)

        // Lexus vehicle MUST match BOTH toyota_alerts_ka.json (C1201) AND generic_obd2_ka.json (P0171), but NOT BMW (2A87)
        val lexusVehicle = TeslaVinDecoder.createOneTimeVehicle("Lexus", "RX", "2021")
        val lexusLookup = mgr.lookupFromParsedDatabases(
            allParsed = allDbs,
            rawText = "P0171, C1201, 2A87",
            explicitCodes = emptyList(),
            vehicle = lexusVehicle
        )
        val lexusCodes = lexusLookup.matches.map { it.entry.code }.toSet()
        assertTrue("P0171" in lexusCodes)
        assertTrue("C1201" in lexusCodes)
        assertFalse("2A87" in lexusCodes)
        assertTrue(lexusLookup.matchedPatterns.any { it.patternId == "obd2_lean_misfire" })
        assertTrue(lexusLookup.matchedPatterns.any { it.patternId == "toyota_vsc_check_engine" })

        val geminiContext = com.example.data.local.TeslaAlertsKnowledgeBase.buildCompactGeminiContext(
            bundle = com.example.data.local.OfflineLookupBundle(
                matches = lexusLookup.matches,
                matchedPatterns = lexusLookup.matchedPatterns,
                voltageArchitecture = "12V",
                totalCodesInDb = lexusLookup.totalExternalCodes
            ),
            vehicle = lexusVehicle
        )
        assertTrue(geminiContext.contains("Lexus"))
        assertTrue(geminiContext.contains("P0171"))
        assertTrue(geminiContext.contains("C1201"))
        assertTrue(geminiContext.contains("toyota_vsc_check_engine"))

        // BMW vehicle MUST match BOTH bmw_alerts_ka.json (2A87) AND generic_obd2_ka.json (P0171), but NOT Toyota (C1201)
        val bmwVehicle = TeslaVinDecoder.createOneTimeVehicle("BMW", "X5", "2022")
        val bmwLookup = mgr.lookupFromParsedDatabases(
            allParsed = allDbs,
            rawText = "2A87, P0171, C1201",
            explicitCodes = emptyList(),
            vehicle = bmwVehicle
        )
        val bmwCodes = bmwLookup.matches.map { it.entry.code }.toSet()
        assertTrue("2A87" in bmwCodes)
        assertTrue("P0171" in bmwCodes)
        assertFalse("C1201" in bmwCodes)
    }

    @Test
    fun `all six real bundled assets load from app assets and Hyundai Kia Genesis match hyundai_kia plus generic_obd2`() = runTest {
        val kb = com.example.data.local.TeslaAlertsKnowledgeBase(context)
        assertTrue(kb.ensureLoaded())
        val externalMgr = com.example.data.local.ExternalCodeDatabaseManager(context)
        val loaded = externalMgr.scanAndLoadAll(
            treeUriString = null,
            bundledTeslaCodeCount = kb.totalCodesCount()
        )

        val loadedFiles = loaded.map { it.fileName }.toSet()
        assertTrue("generic_obd2_ka.json" in loadedFiles)
        assertTrue("tesla_master_alerts_ka.json" in loadedFiles)
        assertTrue("bmw_alerts_ka.json" in loadedFiles)
        assertTrue("mercedes_alerts_ka.json" in loadedFiles)
        assertTrue("toyota_alerts_ka.json" in loadedFiles)
        assertTrue("hyundai_kia_alerts_ka.json" in loadedFiles)
        assertTrue(loaded.all { it.codeCount > 0 })

        // Verify Hyundai, Kia, and Genesis ALL match P1326 + diagnostic_patterns from hyundai_kia_alerts_ka.json AND P0300 from generic_obd2_ka.json
        listOf(
            TeslaVinDecoder.createOneTimeVehicle("Hyundai", "Sonata", "2020"),
            TeslaVinDecoder.createOneTimeVehicle("Kia", "K5", "2022"),
            TeslaVinDecoder.createOneTimeVehicle("Genesis", "GV70", "2023")
        ).forEach { vehicle ->
            val lookup = externalMgr.lookupExternal(
                rawText = "P1326, B1346, C1260, P0300",
                explicitCodes = emptyList(),
                vehicle = vehicle
            )
            val codes = lookup.matches.map { it.entry.code }.toSet()
            assertTrue("${vehicle.resolvedBrand()} should match P1326", "P1326" in codes)
            assertTrue("${vehicle.resolvedBrand()} should match B1346", "B1346" in codes)
            assertTrue("${vehicle.resolvedBrand()} should match C1260", "C1260" in codes)
            assertTrue("${vehicle.resolvedBrand()} should match generic P0300", "P0300" in codes)
            assertTrue(
                "${vehicle.resolvedBrand()} should match hyundai_p1326_ksds_warning pattern",
                lookup.matchedPatterns.any { it.patternId == "hyundai_p1326_ksds_warning" }
            )
            assertTrue(
                "${vehicle.resolvedBrand()} should match hyundai_clockspring_sas_combo pattern",
                lookup.matchedPatterns.any { it.patternId == "hyundai_clockspring_sas_combo" }
            )
        }
    }

    @Test
    fun `elm327 obd bluetooth dtc parser decodes CAN single-frame multi-frame ISO-TP legacy K-Line and pending codes`() {
        val obd = com.example.data.obd.ObdBluetoothManager

        // Likely OBD adapter name heuristic
        assertTrue(obd.isLikelyObdAdapterName("OBDII"))
        assertTrue(obd.isLikelyObdAdapterName("ELM327 v1.5"))
        assertTrue(obd.isLikelyObdAdapterName("V-LINK"))
        assertTrue(obd.isLikelyObdAdapterName("vLinker MC+"))
        assertFalse(obd.isLikelyObdAdapterName("AirPods Pro"))

        // CAN single-frame Mode 03: 43 <count=02> <0171=P0171> <0300=P0300>
        assertEquals(
            listOf("P0171", "P0300"),
            obd.parseDtcResponse("SEARCHING...\n43 02 01 71 03 00", expectedResponseByte = "43")
        )

        // CAN multi-frame ISO-TP Mode 03: P0171, P0300, C0120, U0100
        val isoTp = """
            00A
            0:430401710300
            1:4120C1000000
        """.trimIndent()
        assertEquals(
            listOf("P0171", "P0300", "C0120", "U0100"),
            obd.parseDtcResponse(isoTp, expectedResponseByte = "43")
        )

        // Legacy K-Line / J1850 (6 bytes padded with 0000): P0171, B0001
        assertEquals(
            listOf("P0171", "B0001"),
            obd.parseDtcResponse("43 01 71 80 01 00 00", expectedResponseByte = "43")
        )

        // Mode 07 pending DTC: P0420
        assertEquals(
            listOf("P0420"),
            obd.parseDtcResponse("47010420", expectedResponseByte = "47")
        )

        // Clean zero / NO DATA responses
        assertTrue(obd.parseDtcResponse("NO DATA", expectedResponseByte = "43").isEmpty())
        assertTrue(obd.parseDtcResponse("43 00", expectedResponseByte = "43").isEmpty())
    }

    @Test
    fun `preferences repository persists and forgets saved OBD2 adapter and auto-connect setting`() = runTest {
        val prefs = com.example.data.local.PreferencesRepository(context)
        assertTrue(prefs.getSettingsSnapshot().obdAutoConnect)
        assertEquals("", prefs.getSettingsSnapshot().savedObdDeviceAddress)

        prefs.saveObdAdapter("vLinker FD", "AA:BB:CC:11:22:33")
        prefs.saveObdAutoConnect(false)
        val saved = prefs.getSettingsSnapshot()
        assertEquals("vLinker FD", saved.savedObdDeviceName)
        assertEquals("AA:BB:CC:11:22:33", saved.savedObdDeviceAddress)
        assertFalse(saved.obdAutoConnect)

        prefs.clearObdAdapter()
        val cleared = prefs.getSettingsSnapshot()
        assertEquals("", cleared.savedObdDeviceName)
        assertEquals("", cleared.savedObdDeviceAddress)
    }

    @Test
    fun `toyota hybrid pid spec loads from assets suggests generations and maps all 17 P3011-P3027 block DTCs`() {
        val engine = com.example.data.obd.ToyotaHybridBatteryEngine
        val spec = engine.loadSpec(context)

        assertEquals("1.0.0", spec.version)
        assertEquals("3E00", spec.keepAliveCommand)
        assertEquals(2500L, spec.keepAliveIntervalMs)
        assertEquals(1500L, spec.fanRepeatIntervalMs)
        assertEquals(0.20, spec.thresholds.deltaHealthyMax, 0.001)
        assertEquals(46.0, spec.thresholds.tempHotCritical, 0.001)
        assertEquals(17, spec.blockDtcMap.size)
        assertEquals(1, spec.blockDtcMap["P3011"]?.block)
        assertEquals(14, spec.blockDtcMap["P3024"]?.block)
        assertEquals(17, spec.blockDtcMap["P3027"]?.block)

        val priusGen2 = TeslaVinDecoder.createOneTimeVehicle("Toyota", "Prius", "2008")
        val lexusCt200h = TeslaVinDecoder.createOneTimeVehicle("Lexus", "CT200h", "2013")
        val rav4Hybrid = TeslaVinDecoder.createOneTimeVehicle("Toyota", "RAV4 Hybrid", "2022")
        val bmwX5 = TeslaVinDecoder.createOneTimeVehicle("BMW", "X5", "2022")

        assertTrue(priusGen2.isToyotaOrLexus())
        assertTrue(lexusCt200h.isToyotaOrLexus())
        assertTrue(rav4Hybrid.isToyotaOrLexus())
        assertFalse(bmwX5.isToyotaOrLexus())

        assertEquals(
            com.example.data.obd.ToyotaHybridGeneration.GEN2_NHW20,
            engine.suggestGeneration(priusGen2)
        )
        assertEquals(
            com.example.data.obd.ToyotaHybridGeneration.GEN3_ZVW30_CT200H,
            engine.suggestGeneration(lexusCt200h)
        )
        assertEquals(
            com.example.data.obd.ToyotaHybridGeneration.GEN4_CAMRY_RAV4,
            engine.suggestGeneration(rav4Hybrid)
        )
    }

    @Test
    fun `toyota hybrid ISO-TP reassembler and exact Gen2 Gen3 Gen4 decoders compute voltages minus50 temps deltaV and safety fan curve`() {
        val engine = com.example.data.obd.ToyotaHybridBatteryEngine

        // 1) Gen 3 multi-frame ATH1 CAN response for 2181 (6181 + 14 blocks * 2 bytes = 30 bytes = 0x01E)
        // Target voltage: 15.00 V -> raw = round((15.00 * 65535.0) / 79.99) = 12289 = 0x3001
        // Make block 5 weaker: 14.10 V -> raw = round((14.10 * 65535.0) / 79.99) = 11552 = 0x2D20
        val payload2181 = buildString {
            append("6181")
            for (b in 1..14) {
                append(if (b == 5) "2D20" else "3001")
            }
        }
        assertEquals(60, payload2181.length) // 30 bytes = 0x01E
        val raw2181 = buildString {
            // Unrelated ECU frame 7E8 must be ignored by rxHeader filter 7EA
            appendLine("7E8037F2112")
            appendLine("7EA101E" + payload2181.substring(0, 12))
            appendLine("7EA21" + payload2181.substring(12, 26))
            appendLine("7EA22" + payload2181.substring(26, 40))
            appendLine("7EA23" + payload2181.substring(40, 54))
            appendLine("7EA24" + payload2181.substring(54, 60) + "00000000")
        }
        val bytes2181 = engine.reassembleIsoTpPayload(raw2181, "6181", "7EA")
        assertNotNull(bytes2181)
        assertEquals(28, bytes2181!!.size)

        val gen3Voltages = engine.decodeGen34_2181(bytes2181, maxBlocks = 14)
        assertEquals(14, gen3Voltages.size)
        assertEquals(15.00, gen3Voltages[0], 0.02)
        assertEquals(14.10, gen3Voltages[4], 0.02)

        // 2) Gen 3 2187 temperatures: verify STRICT -50.0 offset (NOT -40.0!)
        // For 25.0°C: raw = round(((25.0 + 50.0) * 65535.0) / 255.9) = 19207 = 0x4B07
        // For 44.0°C: raw = round(((44.0 + 50.0) * 65535.0) / 255.9) = 24073 = 0x5E09
        val raw2187 = """
            7EA100A61874B075E09
            7EA2156005800000000
        """.trimIndent()
        val bytes2187 = engine.reassembleIsoTpPayload(raw2187, "6187", "7EA")
        assertNotNull(bytes2187)
        val temps = engine.decodeGen34_2187(bytes2187!!)
        assertNotNull(temps)
        assertEquals(25.0, temps!!.intakeAirTempC!!, 0.2)
        assertEquals(44.0, temps.temp1C!!, 0.2)

        // 3) Single-frame SOC 2101 (6101 + 0x99 = 153 -> 60.0%) & Fan 219B (619B + 0x03 = level 3)
        val socBytes = engine.reassembleIsoTpPayload("7EA03610199", "6101", "7EA")
        assertEquals(60.0, engine.decodeGen34_2101(socBytes!!)!!, 0.2)
        val fanBytes = engine.reassembleIsoTpPayload("7EA03619B03", "619B", "7EA")
        assertEquals(3, engine.decodeGen34_219B(fanBytes!!))

        // 4) Current 2198: +20.00 A discharge -> raw = 32768 + 2000 = 34768 = 0x87D0
        val curBytes = engine.reassembleIsoTpPayload("7EA06619887D0A0B4", "6198", "7EA")
        val curDecoded = engine.decodeGen34_2198(curBytes!!)
        assertEquals(20.0, curDecoded!!.hvCurrentAmps, 0.05)

        // 5) Snapshot health, Pack V, Power kW, P3015 block 5 highlight & Fan Safety Curve
        val resistances = List(14) { if (it == 4) 38.0 else 22.0 }
        val dtcMap = engine.resolveHighlightedDtcBlocks(listOf("P3015", "P0A80"))
        assertEquals(mapOf(5 to "P3015"), dtcMap)

        val snapshot = engine.buildSnapshot(
            generation = com.example.data.obd.ToyotaHybridGeneration.GEN3_ZVW30_CT200H,
            blockVoltages = gen3Voltages,
            blockResistancesMohm = resistances,
            socPercent = 60.0,
            hvCurrentAmps = 20.0,
            intakeAirTempC = temps.intakeAirTempC,
            temp1C = temps.temp1C,
            temp2C = 36.0,
            temp3C = 38.0,
            fanSpeedMode = 3,
            dtcHighlightedBlocks = dtcMap
        )
        assertEquals(0.90, snapshot.deltaVoltageV!!, 0.03)
        assertEquals(com.example.data.obd.BatteryHealthGrade.CRITICAL, snapshot.healthGrade)
        assertEquals(5, snapshot.minBlockIndex)
        assertEquals("P3015", snapshot.blocks[4].linkedDtcCode)
        assertTrue(snapshot.blocks[4].isResistanceHigh)
        assertTrue(snapshot.packVoltageV!! in 208.0..210.0)
        assertTrue(snapshot.powerKw!! in 4.1..4.3)

        // At 44.0°C, safety curve mandates minimum fan speed 4!
        assertEquals(4, engine.minRequiredFanSpeedForTemp(44.0))
        assertEquals(4, engine.enforceFanSafetySpeed(requestedSpeed = 2, maxBatteryTempC = 44.0))
        assertEquals(6, engine.enforceFanSafetySpeed(requestedSpeed = 6, maxBatteryTempC = 44.0))
        assertEquals(0, engine.enforceFanSafetySpeed(requestedSpeed = 0, maxBatteryTempC = 44.0))
        assertEquals("30810604", engine.buildFanOverrideCommand(4))
        assertTrue(engine.isPositiveFanControlResponse("7EA027081"))

        // 6) Gen 2 21CE decoder check (SOC = 62.5% -> 125 = 0x7D, current = -10.00 A -> 31768 = 0x7C18, 14 blocks @ 15.20V -> 34288 = 0x85F0)
        val gen2Data = IntArray(31).apply {
            this[0] = 125
            this[1] = 0x7C
            this[2] = 0x18
            for (i in 0 until 14) {
                this[3 + 2 * i] = 0x85
                this[4 + 2 * i] = 0xF0
            }
        }
        val gen2Decoded = engine.decodeGen2_21CE(gen2Data)
        assertNotNull(gen2Decoded)
        assertEquals(62.5, gen2Decoded!!.socPercent, 0.01)
        assertEquals(-10.0, gen2Decoded.hvCurrentAmps, 0.02)
        assertEquals(14, gen2Decoded.blockVoltages.size)
        assertEquals(15.20, gen2Decoded.blockVoltages.first(), 0.02)

        // 7) Gen 4 17-block Camry / RAV4 decoder check
        val gen4Data = IntArray(34) { idx ->
            val raw = 12289 // 15.00 V
            if (idx % 2 == 0) (raw ushr 8) and 0xFF else raw and 0xFF
        }
        assertEquals(17, engine.decodeGen34_2181(gen4Data, maxBlocks = 17).size)

        // 8) Snapshot -> Georgian DiagnosticAnalysisResult for Garage history persistence
        val diag = engine.buildSnapshotDiagnosticResult(
            snapshot = snapshot,
            vehicle = TeslaVinDecoder.createOneTimeVehicle("Lexus", "CT200h", "2013")
        )
        assertTrue(diag.summary.contains("ΔV"))
        assertTrue("P3015" in diag.detectedCodes)
        assertTrue("P0A80" in diag.detectedCodes)
        assertEquals(DriveabilityLevel.DO_NOT_DRIVE, diag.driveability)
    }
}
