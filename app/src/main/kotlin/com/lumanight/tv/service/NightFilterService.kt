package com.lumanight.tv.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.MainActivity
import com.lumanight.tv.Preview
import com.lumanight.tv.R
import com.lumanight.tv.capabilities.TvCapabilities
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.ManualOverride
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.SchedulePhase
import com.lumanight.tv.scheduler.formatWhen
import com.lumanight.tv.widget.NightWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/**
 * Foreground service synchronizing the overlay filter, edge vignette, Audio-Only Sleep Curtain,
 * optional system brightness, sleep drift curve, dynamic DSP audio shaping, and ambient sleep bed.
 */
class NightFilterService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observationJob: Job? = null
    private var lastAppliedVolumeTargetPercent: Int? = null
    private var isStopping: Boolean = false
    private var lastStartId = 0
    private var shownContent = NotificationContent("Starting")
    private var settleJob: Job? = null
    private var warnedTimerEnd = 0L
    private var turnOffJob: Job? = null
    private val isTv by lazy { isTvDevice() }
    private val isScreenOn = MutableStateFlow(true)
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            isScreenOn.value = intent.action != Intent.ACTION_SCREEN_OFF
            if (intent.action == Intent.ACTION_SCREEN_OFF && turnOffJob?.isActive == true) onTurnedOff()
        }
    }

    private data class NotificationContent(
        val statusText: String,
        val waiting: Boolean = false,
        val timerRunning: Boolean = false,
    )

    private val app: LumaNightApplication
        get() = applicationContext as LumaNightApplication

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        promoteToForeground()
        app.capabilityDetector.setAudioMonitoringEnabled(true)
        isScreenOn.value = getSystemService(PowerManager::class.java).isInteractive
        val screenEvents = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(this, screenReceiver, screenEvents, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isStopping = false
        lastStartId = startId
        promoteToForeground()

        when (intent?.action) {
            ACTION_DISABLE_FILTER ->
                app.overlayManager.setSleepCurtainActive(active = false, showDimClock = false)

            ACTION_ENGAGE_CURTAIN -> {
                app.overlayManager.markCurtainRequested(true)
            }

            ACTION_DISMISS_CURTAIN -> {
                app.overlayManager.setSleepCurtainActive(active = false, showDimClock = false)
            }
        }

        val action = intent?.action
        serviceScope.launch {
            when (action) {
                ACTION_DISABLE_FILTER -> app.setFilterByHand(false)
                ACTION_ENABLE_FILTER -> app.setFilterByHand(true)
                ACTION_EXTEND_TIMER -> app.settingsRepository.extendSleepDrift(AppSettings.DRIFT_EXTEND_MINUTES)
                ACTION_STOP_AUTOMATIC -> {
                    app.settingsRepository.setScheduleEnabled(false)
                    app.settingsRepository.setDarkRoomEnabled(false)
                    app.settingsRepository.setFilterEnabled(false)
                }
            }
            val settings = app.settingsRepository.settingsFlow.first()
            val caps = app.capabilityDetector.refreshCapabilities(forceReprobeDsp = false)
            if (app.overlayManager.hasPendingCurtainRequest()) {
                app.overlayManager.setSleepCurtainActive(
                    active = true,
                    showDimClock = settings.darkClockOnCurtain,
                )
            }
            applyState(settings, caps)
            if (!isStopping && observationJob == null) {
                startObservingRuntimeState()
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        serviceScope.launch {
            val current = app.settingsRepository.settingsFlow.first()
            if (current.filterEnabled || current.isAutomatic || current.driftStartEpochMillis > 0L) {
                app.scheduleManager.syncRuntimeState(current)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        app.capabilityDetector.setAudioMonitoringEnabled(false)
        app.capabilityDetector.setDarkRoomMonitoring(false)
        app.outsideLight.follow(outside = false, screenOn = false)
        app.overlayManager.removeOverlay()
        app.deepControls?.release()
        app.deepControls?.endTurnOff()
        app.audioController.releaseAllEffects()
        app.sleepSoundGenerator.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startObservingRuntimeState() {
        observationJob?.cancel()
        val ticker = flow {
            while (true) {
                emit(Unit)
                delay(20_000L)
            }
        }
        observationJob = serviceScope.launch {
            val surroundings = combine(
                app.overlayManager.isCurtainActiveFlow,
                app.capabilityDetector.isRoomDarkFlow,
                app.preview,
                isScreenOn,
                app.outsideLight.state,
                ticker,
            ) { _: Array<Any?> -> }
            combine(
                app.settingsRepository.settingsFlow,
                app.capabilityDetector.capabilitiesFlow,
                surroundings,
            ) { settings, caps, _ -> settings to caps }
                .collectLatest { (settings, caps) ->
                    applyState(settings, caps)
                }
        }
    }

    private suspend fun applyState(settings: AppSettings, capabilities: TvCapabilities) {
        app.capabilityDetector.setDarkRoomMonitoring(settings.darkRoomEnabled)
        val nowZoned = ZonedDateTime.now()
        val nowEpochMillis = nowZoned.toInstant().toEpochMilli()
        val evaluation = ScheduleCalculator.evaluateSchedule(
            now = nowZoned,
            settings = settings,
            roomIsDark = app.capabilityDetector.isRoomDarkFlow.value,
        )
        // The room now agrees with the manual switch, so go back to following the light.
        if (settings.darkRoomEnabled && !evaluation.isOverridden &&
            ScheduleCalculator.hasActiveOverride(settings, nowEpochMillis)
        ) {
            app.settingsRepository.setManualOverride(ManualOverride.NONE, stopTimer = false)
        }

        val resolved = AutoSleepResolver.resolveEffectiveState(
            settings = settings,
            scheduleEvaluation = evaluation,
            nowEpochMillis = nowEpochMillis,
        )

        val outsideLeft = settings.outsideMinutesLeft(nowEpochMillis)
        followOutside(outsideLeft != null, settings)

        // Extra dim is for now, never a surprise on the next evening.
        if (settings.extraDimEnabled && !resolved.isFilterActive) app.settingsRepository.setExtraDim(false)

        // A preview clears itself, so an idle service must not cut it short.
        val preview = app.preview.value
        val layer = app.deepControls?.apply(resolved, paused = app.overlayManager.isPaused)?.let { (dim, warmth) ->
            resolved.copy(dimPercent = dim, warmthPercent = warmth)
        } ?: resolved
        if (resolved.isFilterActive || preview != Preview.PICTURE) app.overlayManager.applyResolved(layer)
        app.overlayManager.applySystemBrightnessSync(
            enabled = resolved.systemBrightnessSyncEnabled,
            targetPercent = resolved.systemBrightnessPercent,
            strength = resolved.systemBrightnessStrength,
        )

        app.deepControls?.let { deep ->
            val sessions = if (resolved.audioConfig.dspEnabled) withContext(Dispatchers.IO) { deep.findSoundSessions() } else emptySet()
            app.audioController.setFoundSessions(sessions)
        }
        app.audioController.applyResolvedAudioConfig(
            config = resolved.audioConfig,
            capabilities = capabilities,
        )

        if (resolved.isFilterActive || preview != Preview.SOUND) {
            // A TV in standby can still send sound to a speaker, so the sleep sound stops with the picture there.
            val mode = resolved.noiseBedMode.takeIf { !isTv || isScreenOn.value } ?: SleepNoiseMode.OFF
            app.sleepSoundGenerator.update(
                mode = mode,
                levelPercent = resolved.noiseBedLevelPercent,
                liftDb = app.audioController.ownSoundLiftDb,
            )
        }

        val volCap = resolved.targetVolumeCapPercent
        if (resolved.isFilterActive && volCap != null) {
            val phaseChanged = settings.scheduleEnabled &&
                evaluation.phase != SchedulePhase.DAY &&
                settings.lastAutoPhaseApplied != evaluation.phase.name
            val driftSteppedLower = lastAppliedVolumeTargetPercent == null ||
                volCap < lastAppliedVolumeTargetPercent!!
            if (phaseChanged || driftSteppedLower) {
                app.audioController.applyNightVolumeStepDown(volCap)
                lastAppliedVolumeTargetPercent = volCap
                if (phaseChanged) {
                    app.settingsRepository.setLastAutoPhaseApplied(evaluation.phase.name)
                }
            }
        } else {
            lastAppliedVolumeTargetPercent = null
            if (settings.scheduleEnabled && evaluation.phase == SchedulePhase.DAY && settings.lastAutoPhaseApplied.isNotEmpty()) {
                app.settingsRepository.setLastAutoPhaseApplied("")
            }
        }

        if (resolved.shouldTriggerMediaPause || resolved.shouldEngageSleepCurtain) {
            if (resolved.shouldTriggerMediaPause) {
                app.audioController.dispatchMediaPause()
            }
            val turningOff = resolved.shouldTurnOff && turnOff()
            if (resolved.shouldEngageSleepCurtain || resolved.shouldTurnOff && !turningOff) {
                app.overlayManager.setSleepCurtainActive(
                    active = true,
                    showDimClock = settings.darkClockOnCurtain,
                )
            }
            app.settingsRepository.markDriftCompletedHandled(true)
        }

        // Stopped or given more time while the TV was about to go off.
        if (turnOffJob?.isActive == true && (resolved.driftProgress ?: 0f) < 1f) cancelTurnOff()

        if ((resolved.driftProgress ?: 0f) >= 1f) {
            when {
                // A timer that ran out while the filter was off must not pause or black out the next evening.
                !resolved.isFilterActive -> app.settingsRepository.cancelSleepDrift()
                // In the morning the extra dimming goes, and the filter too if only the timer had switched it on.
                !nowZoned.isBefore(ScheduleCalculator.morningAfterTimer(settings, nowZoned.zone)) ->
                    if (settings.isAutomatic) app.settingsRepository.cancelSleepDrift() else app.cancelSleepTimer()
            }
        }

        if (settings.scheduleEnabled) {
            app.scheduleManager.scheduleNextEvaluationAlarm(
                ScheduleCalculator.nextAlarmTriggerTime(nowZoned, settings),
            )
        } else {
            app.scheduleManager.cancelScheduledAlarm()
        }

        if (!resolved.isFilterActive &&
            !settings.isAutomatic &&
            settings.driftStartEpochMillis == 0L &&
            outsideLeft == null &&
            !app.overlayManager.isCurtainActiveOrRequested()
        ) {
            isStopping = true
            // Only if no newer start is on its way: Android crashes an app whose service ends before answering one.
            stopSelf(lastStartId)
            return
        }

        NightWidget.refresh(this)
        val curtainOn = app.overlayManager.isCurtainActiveFlow.value
        val timerLeft = resolved.driftRemainingMinutes?.takeIf { it > 0 && resolved.isFilterActive }
        warnBeforeTimerEnds(settings, timerLeft)
        val statusText = when {
            curtainOn -> "Black screen is on. Sound keeps playing."
            outsideLeft != null -> "Outside mode: full brightness, $outsideLeft min left"
            resolved.isFilterActive -> buildString {
                append("${resolved.dimPercent}% dim, ${resolved.warmthPercent}% warm")
                if (timerLeft != null) append(". Timer: $timerLeft min left")
            }
            settings.darkRoomEnabled -> "Turns on when the room is dark"
            settings.scheduleEnabled -> {
                val time = evaluation.nextTransition?.let { formatWhen(this, it, nowZoned) }
                when {
                    time == null -> "No nights picked in the schedule"
                    evaluation.isOverridden -> "Off for now. Back $time"
                    else -> "Turns on $time"
                }
            }
            else -> getString(R.string.app_name)
        }
        showContent(
            NotificationContent(
                statusText = statusText,
                waiting = !resolved.isFilterActive && !curtainOn,
                timerRunning = timerLeft != null,
            ),
        )
    }

    /**
     * Full brightness, except in full sun with adaptive brightness on: an app can only ask for the normal maximum, and
     * asking switches off the brighter range that Android keeps for the sun.
     */
    private suspend fun followOutside(outside: Boolean, settings: AppSettings) {
        app.outsideLight.follow(outside, isScreenOn.value)
        val light = app.outsideLight.state.value
        val androidGoesHigher = light.fullSun && app.capabilityDetector.isAdaptiveBrightnessOn()
        app.overlayManager.setFullBrightness(outside && !androidGoesHigher && !app.overlayManager.isCurtainActiveOrRequested())
        if (outside && light.wentInside || !outside && settings.outsideUntilEpochMillis != 0L) app.settingsRepository.setOutsideUntil(0L)
    }

    /** The TV goes to standby once nobody has pressed a button for a while. If somebody does, it simply stays on. */
    private fun turnOff(): Boolean {
        val deep = app.deepControls ?: return false
        if (!deep.startTurnOff()) return false
        turnOffJob?.cancel()
        turnOffJob = serviceScope.launch {
            delay(TURN_OFF_WAIT_MILLIS)
            deep.endTurnOff()
        }
        return true
    }

    private fun cancelTurnOff() {
        turnOffJob?.cancel()
        app.deepControls?.endTurnOff()
    }

    /** Some TVs end apps right after going off, so the setting goes back first. Then the timer's changes go. */
    private fun onTurnedOff() {
        cancelTurnOff()
        app.appScope.launch { app.cancelSleepTimer() }
    }

    /** On a TV the notification with "+15 min" is hard to reach, so say it on screen before anything stops. */
    private fun warnBeforeTimerEnds(settings: AppSettings, minutesLeft: Int?) {
        val changesPicture = DriftEndAction.fromId(settings.driftEndActionId) != DriftEndAction.KEEP_PLAYING_WHISPER
        if (!isTv || !changesPicture || minutesLeft == null || minutesLeft > TIMER_WARNING_MINUTES) return
        val endsAt = settings.driftStartEpochMillis + settings.driftDurationMinutes * 60_000L
        if (warnedTimerEnd == endsAt) return
        warnedTimerEnd = endsAt
        Toast.makeText(this, R.string.timer_ending_soon, Toast.LENGTH_LONG).show()
    }

    /**
     * Android drops notification updates that come faster than about five a second, which left old text showing.
     * So only real changes are posted, and the final one is posted once more after things settle.
     */
    private fun showContent(content: NotificationContent) {
        if (content == shownContent) return
        shownContent = content
        promoteToForeground()
        settleJob?.cancel()
        settleJob = serviceScope.launch {
            delay(1_500L)
            if (!isStopping) promoteToForeground()
        }
    }

    private fun promoteToForeground() {
        val notification = buildNotification(shownContent.statusText, shownContent.waiting, shownContent.timerRunning)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun buildNotification(statusText: String, waiting: Boolean, timerRunning: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_night_tile)
            .setContentTitle(
                getString(if (waiting) R.string.notification_title_waiting else R.string.notification_title_active),
            )
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
        if (waiting) {
            builder.addAction(0, getString(R.string.notification_action_enable), serviceAction(2, ACTION_ENABLE_FILTER))
            builder.addAction(0, getString(R.string.notification_action_stop_auto), serviceAction(3, ACTION_STOP_AUTOMATIC))
        } else {
            builder.addAction(0, getString(R.string.notification_action_disable), serviceAction(1, ACTION_DISABLE_FILTER))
            builder.addAction(0, getString(R.string.notification_action_black), serviceAction(4, ACTION_ENGAGE_CURTAIN))
            if (timerRunning) {
                builder.addAction(0, getString(R.string.notification_action_extend), serviceAction(5, ACTION_EXTEND_TIMER))
            }
        }
        return builder.build()
    }

    private fun serviceAction(requestCode: Int, action: String): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, NightFilterService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_SYNC_STATE = "com.lumanight.tv.action.SYNC_STATE"
        const val ACTION_DISABLE_FILTER = "com.lumanight.tv.action.DISABLE_FILTER"
        const val ACTION_ENABLE_FILTER = "com.lumanight.tv.action.ENABLE_FILTER"
        const val ACTION_EXTEND_TIMER = "com.lumanight.tv.action.EXTEND_TIMER"
        const val ACTION_STOP_AUTOMATIC = "com.lumanight.tv.action.STOP_AUTOMATIC"
        const val ACTION_ENGAGE_CURTAIN = "com.lumanight.tv.action.ENGAGE_CURTAIN"
        const val ACTION_DISMISS_CURTAIN = "com.lumanight.tv.action.DISMISS_CURTAIN"
        private const val CHANNEL_ID = "lumanight_filter_channel"
        private const val NOTIFICATION_ID = 1001
        private const val TIMER_WARNING_MINUTES = 2

        /** A little longer than the TV waits for a button before it goes off. */
        private const val TURN_OFF_WAIT_MILLIS = 310_000L
    }
}
