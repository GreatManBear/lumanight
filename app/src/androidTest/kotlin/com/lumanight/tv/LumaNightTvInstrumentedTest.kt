package com.lumanight.tv

import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumanight.tv.capabilities.TvCapabilityDetector
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.service.NightFilterService
import com.lumanight.tv.ui.LumaNightTvScreen
import com.lumanight.tv.ui.MainUiState
import com.lumanight.tv.ui.TvActions
import com.lumanight.tv.ui.theme.LumaNightTvTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class LumaNightTvInstrumentedTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun leanbackLauncherAndTvBanner_areRegisteredForAndroidTv() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            setPackage(context.packageName)
        }
        // Launcher intent filters do not carry CATEGORY_DEFAULT, so query with flags = 0
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(leanbackIntent, 0)

        assertTrue("Expected LEANBACK_LAUNCHER activity to resolve", resolved.isNotEmpty())
        assertEquals(MainActivity::class.java.name, resolved.first().activityInfo.name)
        assertNotEquals("Expected TV banner drawable to be set", 0, context.applicationInfo.banner)
    }

    @Test
    fun dreamServiceAndQuickActions_areRegisteredInPackageManager() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val dreamIntent = Intent("android.service.dreams.DreamService").apply {
            setPackage(context.packageName)
        }
        @Suppress("DEPRECATION")
        val dreamServices = pm.queryIntentServices(dreamIntent, 0)
        assertTrue("Expected DreamService to be registered", dreamServices.isNotEmpty())

        val actions = listOf(
            QuickActionActivity.ACTION_QUICK_TOGGLE,
            QuickActionActivity.ACTION_QUICK_CURTAIN,
            QuickActionActivity.ACTION_QUICK_CYCLE_PRESET,
        )
        actions.forEach { action ->
            val quickIntent = Intent(action).apply { setPackage(context.packageName) }
            @Suppress("DEPRECATION")
            val activities = pm.queryIntentActivities(quickIntent, 0)
            assertTrue("Expected QuickActionActivity to resolve for $action", activities.isNotEmpty())
        }
    }

    @Test
    fun tvCapabilityDetector_probesLiveAndroidTvEmulatorCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val detector = TvCapabilityDetector(context)
        val caps = detector.refreshCapabilities(forceReprobeDsp = true)

        assertTrue(caps.displayResolutionAndHz.isNotBlank())
        assertTrue(caps.volumeStepsRange.last >= caps.volumeStepsRange.first)
        assertTrue(caps.brandGuidance.sleepOptimizationTips.isNotEmpty())
        assertTrue(caps.panelDetection.edidSinkSummary.isNotBlank())
    }

    @Test
    fun everyPage_opens() {
        show(
            MainUiState(
                settings = AppSettings(advancedMode = true, phoneRemoteEnabled = true, phoneRemoteCode = "123456"),
                phoneRemoteAvailable = true,
                phoneRemoteAddress = "http://192.168.1.20:8765",
            ),
        )
        see("How Strong")
        see("Sleep Sound")
        press("Schedule")
        see("Which Nights")
        press("Picture")
        see("Warmth")
        see("Screen Type")
        press("Sound")
        see("Lower the Volume")
        press("Phone Remote")
        see("http://192.168.1.20:8765")
        see("Code  123 456")
        composeTestRule.onNodeWithContentDescription("QR code for the phone page").assertIsDisplayed()
        press("Help")
        press("Privacy Policy")
        composeTestRule.onNodeWithText("LumaNight privacy policy").assertIsDisplayed()
        press("Close")
        see("Dark Clock Screensaver")
    }

    @Test
    fun simpleView_hidesTheExtraPages() {
        val advancedOn = AtomicBoolean(false)
        show(MainUiState(), TvActions(onAdvancedChange = { advancedOn.set(it) }))
        listOf("Picture", "Sound", "Phone Remote").forEach { composeTestRule.onNodeWithText(it).assertDoesNotExist() }
        press("More Settings")
        assertTrue(advancedOn.get())
    }

    @Test
    fun tonight_offersAutoLevelsAndSounds() {
        val level = AtomicReference<AutoLevel>()
        val sound = AtomicReference<SleepNoiseMode>()
        val auto = AtomicBoolean(false)
        show(
            MainUiState(),
            TvActions(onAutoLevelChange = level::set, onSleepSoundChange = sound::set, onAutoNightChange = auto::set),
        )
        press("Auto 2")
        assertEquals(AutoLevel.MEDIUM, level.get())
        press("Ocean Waves")
        assertEquals(SleepNoiseMode.OCEAN, sound.get())
        press("Auto Night Light")
        assertTrue(auto.get())
    }

    @Test
    fun pickNights_editsTheChosenNight() {
        val changed = AtomicReference<Pair<DayOfWeek, NightPlan>>()
        val settings = AppSettings(
            scheduleEnabled = true,
            scheduleRepeatId = ScheduleRepeat.PICK_NIGHTS.id,
            nightPicks = DayOfWeek.entries.map { NightPlan(true, 1350, 420) },
        )
        show(
            MainUiState(settings = settings),
            TvActions(onPickedNightChange = { day, plan -> changed.set(day to plan) }),
        )
        press("Schedule")
        composeTestRule.onNodeWithText("Sat").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sunday Morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Saturday Night").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(DayOfWeek.SATURDAY to NightPlan(false, 1350, 420), changed.get())
    }

    @Test
    fun disclosureDialog_displaysAndDismissesCleanly() {
        val dismissed = AtomicBoolean(false)
        show(MainUiState(showDisclosureDialog = true), TvActions(onDismissDisclosure = { dismissed.set(true) }))
        composeTestRule.onNodeWithText("Allow Display Over Other Apps").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue to TV Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not Now").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        assertTrue("Expected Not Now click to invoke onDismissDisclosure", dismissed.get())
    }

    @Test
    fun sleepCurtainServiceAction_engagesEvenWhenFilterIsOffAndDismissesCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as LumaNightApplication

        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
            .use { ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
        assertTrue("Expected SYSTEM_ALERT_WINDOW to be granted", Settings.canDrawOverlays(context))

        runBlocking {
            app.settingsRepository.setFilterEnabled(false)
            app.settingsRepository.setScheduleEnabled(false)
        }

        val quickIntent = Intent(QuickActionActivity.ACTION_QUICK_CURTAIN).apply {
            setClass(context, QuickActionActivity::class.java)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(quickIntent)
        runBlocking {
            app.scheduleManager.syncRuntimeState(app.settingsRepository.settingsFlow.first())
        }

        val engagedDeadline = SystemClock.uptimeMillis() + 3_000L
        while (!app.overlayManager.isCurtainActiveFlow.value && SystemClock.uptimeMillis() < engagedDeadline) {
            SystemClock.sleep(50L)
        }
        assertTrue("Expected Sleep Curtain to engage via QuickActionActivity even when filter & schedule are OFF", app.overlayManager.isCurtainActiveFlow.value)

        runBlocking {
            app.scheduleManager.syncRuntimeState(app.settingsRepository.settingsFlow.first())
        }
        SystemClock.sleep(200L)
        assertTrue("Expected Sleep Curtain to stay active across schedule/resume sync", app.overlayManager.isCurtainActiveFlow.value)

        val dismissIntent = Intent(context, NightFilterService::class.java).apply {
            action = NightFilterService.ACTION_DISMISS_CURTAIN
        }
        ContextCompat.startForegroundService(context, dismissIntent)

        val dismissedDeadline = SystemClock.uptimeMillis() + 3_000L
        while (app.overlayManager.isCurtainActiveFlow.value && SystemClock.uptimeMillis() < dismissedDeadline) {
            SystemClock.sleep(50L)
        }
        assertFalse("Expected Sleep Curtain to dismiss cleanly on ACTION_DISMISS_CURTAIN", app.overlayManager.isCurtainActiveFlow.value)
    }

    private fun show(uiState: MainUiState, actions: TvActions = TvActions()) {
        composeTestRule.setContent { LumaNightTvTheme { LumaNightTvScreen(uiState, actions) } }
        composeTestRule.waitForIdle()
    }

    private fun press(text: String) {
        composeTestRule.onAllNodesWithText(text).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
    }

    private fun see(text: String) = composeTestRule.onAllNodesWithText(text).onFirst().performScrollTo().assertIsDisplayed()
}
