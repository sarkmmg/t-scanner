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
    fun `voice service strips markdown and tesla codes for clean Georgian TTS and supports mute toggle`() {
        assertEquals("https://ekonails-app.onrender.com/tts", AppConfig.DEFAULT_TTS_ENDPOINT_URL)
        assertFalse(com.example.data.local.AppSettings().autoReadResponses)

        val dirty = "### **შეჯამება** (Root Cause)\n• შეამოწმეთ `GTW_w038_RCMVersionMismatch`, `VCSEC_a222` და `BMS_a079` [სერვისი](https://example.com)!\n* მნიშვნელოვანია"
        val clean = VoiceService.cleanTextForSpeech(dirty)
        assertFalse(clean.contains("*"))
        assertFalse(clean.contains("#"))
        assertFalse(clean.contains("`"))
        assertFalse(clean.contains("_"))
        assertFalse(clean.contains("GTW_w038_RCMVersionMismatch"))
        assertFalse(clean.contains("VCSEC_a222"))
        assertFalse(clean.contains("BMS_a079"))
        assertFalse(clean.contains("Root Cause"))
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
    fun `changelog parser preserves real English and Georgian release commits`() {
        val notes = """
            ### ცვლილებები
            - Add in-app APK download with progress bar
            - დაემატა ხმის გათიშვის ღილაკი და მობილური UI გასწორება
            - Fix yellow domino card wrapping on mobile
        """.trimIndent()
        val parsed = ChangelogParser.parse(notes)
        assertTrue(parsed.added.any { it.contains("in-app APK download") })
        assertTrue(parsed.added.any { it.contains("ხმის გათიშვის") })
        assertTrue(parsed.fixed.any { it.contains("yellow domino card") })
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
}
