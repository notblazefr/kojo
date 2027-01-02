package com.kojo.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.KeyguardManager
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.Button
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kojo.assistant.CommandActivity
import kotlin.math.abs

class KojoOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var button: View? = null
    private var buttonMotion: FloatingButtonMotion? = null
    private var buttonType = FloatingButtonType.DEFAULT
    private var buttonParams: WindowManager.LayoutParams? = null
    private var buttonAttachRetryCount = 0
    private var buttonAttachRetryRunnable: Runnable? = null
    /** Window position of the collapsed orb; restored after every collapse. */
    private var anchorX = 0
    private var anchorY = 0
    /** Identifies the newest session, so callbacks from older hosts are ignored. */
    private var sessionId = 0L
    private var startTimeout: Runnable? = null
    private var phase = OrbPhase.COLLAPSED
    private var moveAnimator: android.animation.ValueAnimator? = null
    private var island: KojoIslandView? = null
    private var islandRoot: IslandSurface? = null
    private var islandParams: WindowManager.LayoutParams? = null
    private var islandMenu: LinearLayout? = null
    private var currentTaskBrief: String = "No task details available yet."
    private var currentTaskStatus: String = "Waiting for task status"
    private var taskBriefView: TextView? = null
    private var taskStatusView: TextView? = null
    private var pauseTaskButton: TextView? = null
    private var speechPaused: Boolean = false
    // Tracks the active voice/task session independently from whether the island is visible.
    private var voiceSessionActive: Boolean = false
    private var menuExpandedIsland: Boolean = false
    private var menuAnimator: android.animation.ValueAnimator? = null
    private var islandOverflowReported = false
    private var screenLocked = false
    private val statusHandler = Handler(Looper.getMainLooper())
    private var hideStatusRunnable: Runnable? = null
    // A command-complete status can arrive just before TTS announces SPEAKING.
    // Keep the overlay alive briefly so the speech state can take ownership.
    private var finishSessionRunnable: Runnable? = null
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenLocked = true
                    endVoiceSession()
                    hideFloatingButton()
                    hideStatus()
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    // Some Android skins deliver USER_PRESENT before KeyguardManager updates.
                    statusHandler.postDelayed({
                        screenLocked = (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
                        if (!screenLocked) showFloatingButton()
                    }, 500L)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        android.util.Log.i("KojoOverlayService", "Overlay service created; restoring floating button.")
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        screenLocked = (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
        getSharedPreferences(com.kojo.assistant.ui.theme.KojoAppearance.PREFS, MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(buttonTypeListener)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        showFloatingButton()
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, button != null).apply()
    }

    private val buttonTypeListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == FloatingButtonType.KEY && phase == OrbPhase.COLLAPSED) {
            statusHandler.post { refreshFloatingButtonTypeIfNeeded() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_STOP && !screenLocked && button == null) showFloatingButton()
        when (intent?.action) {
            ACTION_STATUS -> {
                currentTaskBrief = intent.getStringExtra(EXTRA_BRIEF).orEmpty().ifBlank { currentTaskBrief }
                refreshIslandPanel()
                handleSessionStatus(
                    intent.getStringExtra(EXTRA_STATUS).orEmpty(),
                    intent.getLongExtra(EXTRA_SESSION_ID, 0L),
                )
            }
            ACTION_HIDE_STATUS -> {
                // An earlier host closing must not end a newer session.
                if (intent.getLongExtra(EXTRA_SESSION_ID, 0L) != sessionId) return START_STICKY
                finishSession()
                hideStatus()
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun handleSessionStatus(message: String, reportId: Long) {
        if (message.isBlank()) return
        val current = reportId == sessionId
        when (SessionAction.from(current, voiceSessionActive, OverlayStatus.from(message))) {
            SessionAction.IGNORE -> Unit
            SessionAction.STOP_HOST -> sendEndTask(reportId)
            SessionAction.UPDATE -> {
                clearPendingSessionFinish()
                if (OverlayStatus.from(message).isActive) clearStartTimeout()
                showStatus(message)
            }
            SessionAction.FINISH -> {
                showStatus(message)
                scheduleSessionFinish()
            }
        }
    }

    private fun clearPendingSessionFinish() {
        finishSessionRunnable?.let(statusHandler::removeCallbacks)
        finishSessionRunnable = null
    }

    private fun scheduleSessionFinish() {
        clearPendingSessionFinish()
        finishSessionRunnable = Runnable {
            finishSessionRunnable = null
            if (voiceSessionActive) finishSession()
        }.also { statusHandler.postDelayed(it, SESSION_FINISH_GRACE_MS) }
    }

    /** The single exit for every session; safe to call repeatedly, with or without the island. */
    private fun finishSession() {
        clearPendingSessionFinish()
        voiceSessionActive = false
        clearStartTimeout()
        // End the matching hidden recognizer host as well as restoring the floating orb.
        sendEndTask(sessionId)
        returnAndShrink()
    }

    private fun beginVoiceSession() {
        val view = button ?: return
        if (phase != OrbPhase.COLLAPSED) return
        sessionId = android.os.SystemClock.elapsedRealtime()
        voiceSessionActive = true
        phase = OrbPhase.EXPANDING
        hideStatus(keepSession = true)
        if (buttonType == FloatingButtonType.MINIMAL_VIOLET) {
            // Minimal Violet stays anchored; only the status island appears.
            phase = OrbPhase.DOCKED_ACTIVE
            showStatus("Listening…")
            launchVoiceHostAfterFrame()
            return
        }
        resizeButton(expanded = true)
        showStatus("Listening…")
        launchVoiceHostAfterFrame()
        buttonMotion?.expand {
            if (phase != OrbPhase.EXPANDING || !voiceSessionActive || screenLocked) return@expand
            dock()
        }
    }

    private fun dock() {
        phase = OrbPhase.MOVING_TO_DOCK
        moveButton(dockRect()) { phase = OrbPhase.DOCKED_ACTIVE }
    }

    /** Back to the original spot first, and only then shrink. */
    private fun returnAndShrink() {
        val view = button ?: return
        if (phase == OrbPhase.COLLAPSED || phase == OrbPhase.MOVING_BACK || phase == OrbPhase.SHRINKING) return
        // Ended before docking: the orb has not left, so only shrink.
        if (buttonType == FloatingButtonType.MINIMAL_VIOLET) {
            phase = OrbPhase.COLLAPSED
            buttonMotion?.reset()
            refreshFloatingButtonTypeIfNeeded()
            return
        }
        if (phase == OrbPhase.EXPANDING) {
            phase = OrbPhase.SHRINKING
            buttonMotion?.collapse {
                resizeButton(expanded = false)
                phase = OrbPhase.COLLAPSED
                refreshFloatingButtonTypeIfNeeded()
            }
            return
        }
        phase = OrbPhase.MOVING_BACK
        val target = expandedRect()
        val half = (target.width() - dp(KojoParticleOrbView.COLLAPSED_DP)) / 2
        // Where the collapsed orb sits relative to the expanded window's centre.
        buttonMotion?.setOrigin(
            (target.left - (anchorX - half)).toFloat(),
            ((anchorY - half) - target.top).toFloat(),
        )
        moveButton(target) {
            phase = OrbPhase.SHRINKING
            buttonMotion?.collapse {
                resizeButton(expanded = false)
                phase = OrbPhase.COLLAPSED
                refreshFloatingButtonTypeIfNeeded()
            }
        }
    }

    private fun screenWidth(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width()
        } else {
            resources.displayMetrics.widthPixels
        }

    private fun screenWidthDp() = (screenWidth() / resources.displayMetrics.density).toInt()

    // Rects here use left = distance from the right edge, matching Gravity.END.
    private fun expandedRect(): android.graphics.Rect {
        val small = dp(KojoParticleOrbView.COLLAPSED_DP)
        val size = dp(KojoParticleOrbView.EXPANDED_DP)
        val half = (size - small) / 2
        val x = (anchorX - half).coerceIn(0, (screenWidth() - size).coerceAtLeast(0))
        val y = (anchorY - half).coerceIn(0, (resources.displayMetrics.heightPixels - size).coerceAtLeast(0))
        return android.graphics.Rect(x, y, x + size, y + size)
    }

    private fun dockRect(): android.graphics.Rect {
        val size = dp(OrbDock.orbSize(screenWidthDp()))
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
        // Centred on the island, but never under the status bar.
        val y = (dp(28) + dp(24) - size / 2).coerceAtLeast(statusBar)
        val x = screenWidth() - dp(OrbDock.MARGIN) - size
        return android.graphics.Rect(x, y, x + size, y + size)
    }

    private fun applyRect(rect: android.graphics.Rect) {
        val view = button ?: return
        val params = buttonParams ?: return
        params.x = rect.left
        params.y = rect.top
        params.width = rect.width()
        params.height = rect.height()
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun stopMoving() {
        moveAnimator?.removeAllListeners()
        moveAnimator?.removeAllUpdateListeners()
        moveAnimator?.cancel()
        moveAnimator = null
    }

    private fun moveButton(target: android.graphics.Rect, onArrived: () -> Unit) {
        val params = buttonParams ?: return
        stopMoving()
        val from = android.graphics.Rect(params.x, params.y, params.x + params.width, params.y + params.height)
        val evaluator = android.animation.RectEvaluator(android.graphics.Rect())
        moveAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MOVE_MS
            interpolator = android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { applyRect(evaluator.evaluate(it.animatedValue as Float, from, target)) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    applyRect(target)
                    onArrived()
                }
            })
            start()
        }
    }

    /** The island stays centred; only its width follows the screen. */
    private fun positionIsland() {
        val islandWidth = dp(OrbDock.islandWidth(screenWidthDp()))
        islandParams?.let { params ->
            params.width = islandWidth
            islandRoot?.let { root ->
                runCatching { windowManager.updateViewLayout(root, params) }
                resizeExpandedIsland()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        android.util.Log.i("KojoOverlayService", "Configuration changed; refreshing overlay geometry.")
        positionIsland()
        if (button == null) {
            if (phase == OrbPhase.COLLAPSED && !screenLocked) showFloatingButton()
            return
        }
        if (buttonType == FloatingButtonType.MINIMAL_VIOLET) {
            stopMoving()
            phase = if (voiceSessionActive) OrbPhase.DOCKED_ACTIVE else OrbPhase.COLLAPSED
            return
        }
        // Settle any movement immediately in the new screen geometry.
        stopMoving()
        when (phase) {
            OrbPhase.MOVING_TO_DOCK, OrbPhase.DOCKED_ACTIVE -> {
                phase = OrbPhase.DOCKED_ACTIVE
                applyRect(dockRect())
            }
            OrbPhase.MOVING_BACK, OrbPhase.SHRINKING -> {
                buttonMotion?.reset()
                phase = OrbPhase.COLLAPSED
                resizeButton(expanded = false)
            }
            OrbPhase.EXPANDING -> applyRect(expandedRect())
            OrbPhase.COLLAPSED -> resizeButton(expanded = false)
        }
    }

    /** Lets the tap's first frame reach the screen before the heavier activity start. */
    private fun launchVoiceHostAfterFrame() {
        val id = sessionId
        val view = button ?: return
        view.postOnAnimation {
            TapTrace.mark("first frame")
            statusHandler.post {
                if (id == sessionId && voiceSessionActive && !screenLocked) launchVoiceHost()
            }
        }
    }

    private fun launchVoiceHost() {
        TapTrace.mark("starting host")
        val launched = runCatching {
            startActivity(
                Intent(this, CommandActivity::class.java)
                    .putExtra(CommandActivity.EXTRA_START_VOICE, true)
                    .putExtra(CommandActivity.EXTRA_TOGGLE_LISTENING, true)
                    .putExtra(CommandActivity.EXTRA_OVERLAY_SESSION, true)
                    .putExtra(CommandActivity.EXTRA_SESSION_ID, sessionId)
                    // Keep the recognizer host in a separate task from the visible app.
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
            )
        }.isSuccess
        if (!launched) {
            cancelVoiceSession("Couldn't start voice.")
            return
        }
        clearStartTimeout()
        startTimeout = Runnable { cancelVoiceSession("Voice didn't start.") }
            .also { statusHandler.postDelayed(it, START_TIMEOUT_MS) }
    }

    private fun clearStartTimeout() {
        startTimeout?.let(statusHandler::removeCallbacks)
        startTimeout = null
    }

    private fun sendEndTask(targetSessionId: Long = sessionId) {
        sendBroadcast(
            Intent(ACTION_END_TASK)
                .setPackage(packageName)
                .putExtra(EXTRA_SESSION_ID, targetSessionId)
        )
    }

    private fun endVoiceSession() {
        if (voiceSessionActive) sendEndTask()
        voiceSessionActive = false
        clearStartTimeout()
    }

    private fun cancelVoiceSession(message: String = "Task cancelled.") {
        // Sent even without an active flag, to cover a host that outlived it.
        voiceSessionActive = false
        sendEndTask()
        showStatus(message)
        finishSession()
    }

    /** Grows or shrinks the window around the orb, keeping the formation on screen. */
    private fun resizeButton(expanded: Boolean) {
        val view = button ?: return
        val params = buttonParams ?: return
        val small = dp(KojoParticleOrbView.COLLAPSED_DP)
        val size = if (expanded) dp(KojoParticleOrbView.EXPANDED_DP) else small
        val half = (size - small) / 2
        val screen = resources.displayMetrics
        params.width = size
        params.height = size
        params.x = (anchorX - half).coerceIn(0, (screen.widthPixels - size).coerceAtLeast(0))
        params.y = (anchorY - half).coerceIn(0, (screen.heightPixels - size).coerceAtLeast(0))
        // Gravity is TOP|END, so a positive x offset moves the window left.
        if (expanded) {
            buttonMotion?.setOrigin((params.x - (anchorX - half)).toFloat(), ((anchorY - half) - params.y).toFloat())
        } else {
            params.x = anchorX
            params.y = anchorY
            buttonMotion?.setOrigin(0f, 0f)
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun scheduleButtonAttachRetry() {
        if (screenLocked || button != null || buttonAttachRetryRunnable != null ||
            !android.provider.Settings.canDrawOverlays(this) || buttonAttachRetryCount >= 5
        ) return
        buttonAttachRetryCount++
        val delay = (500L shl (buttonAttachRetryCount - 1)).coerceAtMost(8_000L)
        android.util.Log.w(
            "KojoOverlayService",
            "Retrying floating button attachment (attempt $buttonAttachRetryCount/5) in ${delay}ms.",
        )
        buttonAttachRetryRunnable = Runnable {
            buttonAttachRetryRunnable = null
            if (!screenLocked && button == null) showFloatingButton()
        }.also { statusHandler.postDelayed(it, delay) }
    }

    private fun hideFloatingButton() {
        buttonAttachRetryRunnable?.let(statusHandler::removeCallbacks)
        buttonAttachRetryRunnable = null
        buttonAttachRetryCount = 0
        stopMoving()
        phase = OrbPhase.COLLAPSED
        button?.let { view ->
            buttonMotion?.reset()
            runCatching { windowManager.removeView(view) }
        }
        button = null
        buttonMotion = null
        buttonParams = null
    }

    private fun refreshFloatingButtonTypeIfNeeded() {
        if (phase != OrbPhase.COLLAPSED || button == null) return
        val selected = FloatingButtonType.current(this)
        if (selected != buttonType) {
            hideFloatingButton()
            showFloatingButton()
        }
    }

    private fun showFloatingButton() {
        if (screenLocked || button != null) return
        if (!android.provider.Settings.canDrawOverlays(this)) {
            android.util.Log.w("KojoOverlayService", "Overlay permission is not granted; floating button not attached.")
            return
        }
        buttonType = FloatingButtonType.current(this)
        val view: View = when (buttonType) {
            FloatingButtonType.PARTICLE_ORB -> KojoParticleOrbView(this)
            FloatingButtonType.MINIMAL_VIOLET -> MinimalVioletButtonView(this)
        }
        view.contentDescription = "Activate KOJO voice assistant"
        buttonMotion = view as FloatingButtonMotion
        val params = WindowManager.LayoutParams(
            dp(58), dp(58),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14)
            y = dp(150)
        }
        anchorX = params.x
        anchorY = params.y
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        var longPressed = false
        val touchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        val longPress = Runnable {
            if (!dragged) {
                longPressed = true
                val launch = Intent(this, com.kojo.assistant.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(launch)
            }
        }
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = anchorX
                    startY = anchorY
                    dragged = false
                    longPressed = false
                    v.alpha = 0.72f // instant press feedback
                    statusHandler.postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout().toLong())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragged = true
                        statusHandler.removeCallbacks(longPress)
                    }
                    if (dragged && phase == OrbPhase.COLLAPSED) {
                        val screen = resources.displayMetrics
                        val small = dp(KojoParticleOrbView.COLLAPSED_DP)
                        anchorX = (startX - dx).coerceIn(0, (screen.widthPixels - small).coerceAtLeast(0))
                        anchorY = (startY + dy).coerceIn(0, (screen.heightPixels - small).coerceAtLeast(0))
                        resizeButton(expanded = false)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.alpha = 1f
                    statusHandler.removeCallbacks(longPress)
                    if (!dragged && !longPressed) {
                        TapTrace.begin()
                        // Taps during a transition are ignored, so animations never overlap.
                        when (phase) {
                            OrbPhase.COLLAPSED -> beginVoiceSession()
                            // While a voice session is active, tapping the floating button
                            // again is intentionally a no-op. Use the Island Stop control to end it.
                            OrbPhase.DOCKED_ACTIVE -> Unit
                            else -> Unit
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    statusHandler.removeCallbacks(longPress)
                    true
                }
                else -> true
            }
        }
        try {
            windowManager.addView(view, params)
            button = view
            buttonMotion = view as FloatingButtonMotion
            buttonParams = params
            buttonAttachRetryCount = 0
            buttonAttachRetryRunnable?.let(statusHandler::removeCallbacks)
            buttonAttachRetryRunnable = null
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, true).apply()
            android.util.Log.i("KojoOverlayService", "Floating KOJO button attached.")
        } catch (error: Exception) {
            button = null
            buttonMotion = null
            buttonParams = null
            android.util.Log.e("KojoOverlayService", "Unable to attach floating KOJO button; scheduling a bounded retry.", error)
            android.widget.Toast.makeText(
                this,
                "KOJO floating button couldn't appear: ${error.message ?: "overlay error"}",
                android.widget.Toast.LENGTH_LONG,
            ).show()
            scheduleButtonAttachRetry()
        }
    }

    private fun kojoButtonState(message: String) {
        val view = button ?: return
        val kind = OverlayStatus.from(message)
        buttonMotion?.setState(kind)
    }

    private fun showStatus(message: String) {
        kojoButtonState(message)
        if (screenLocked || message.isBlank() || !android.provider.Settings.canDrawOverlays(this)) return
        var view = island
        if (view == null) {
            val newView = KojoIslandView(this, drawChrome = false).apply {
                isClickable = true
                isFocusable = true
                contentDescription = "KOJO command status. Tap to expand task controls."
                setOnClickListener { toggleIslandMenu() }
            }
            view = newView
            val root = IslandSurface(this).apply {
                addView(newView, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, dp(56), Gravity.TOP,
                ))
            }
            val params = WindowManager.LayoutParams(
                dp(OrbDock.islandWidth(screenWidthDp())), dp(56),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(28) }
            try {
                windowManager.addView(root, params)
                island = view
                islandRoot = root
                islandParams = params
                root.alpha = 0f
                root.translationY = -dp(8).toFloat()
                root.scaleX = 0.97f
                root.scaleY = 0.97f
                root.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(260L).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            } catch (error: RuntimeException) {
                android.util.Log.e("KojoOverlayService", "Unable to attach Island status window.", error)
                island = null
                islandRoot = null
                islandParams = null
                return
            }
        }
        val kind = OverlayStatus.from(message)
        val detail = message.lineSequence().first().trim().take(72)
        currentTaskStatus = when {
            message.startsWith("Listening for a follow-up", ignoreCase = true) -> "Listening for next command"
            message.startsWith("Processing AI", ignoreCase = true) -> "Thinking with your AI provider"
            message.startsWith("Processing Android", ignoreCase = true) -> "Recognising your command"
            message.startsWith("Opening ", ignoreCase = true) -> detail
            message.startsWith("Command completed", ignoreCase = true) -> "Command completed"
            message.startsWith("Speaking", ignoreCase = true) -> "Speaking response"
            message.startsWith("Speech paused", ignoreCase = true) -> "Speech paused"
            else -> detail.ifBlank { "Working…" }
        }
        speechPaused = kind == OverlayStatus.PAUSED
        val activeState = kind.isActive
        val label = when {
            message.startsWith("Listening for a follow-up", ignoreCase = true) -> "Listening again…"
            message.startsWith("Processing AI", ignoreCase = true) -> "Thinking…"
            message.startsWith("Processing Android", ignoreCase = true) -> "Recognising…"
            message.startsWith("Opening ", ignoreCase = true) -> detail.take(26)
            message.startsWith("Command completed", ignoreCase = true) -> "Done"
            message.startsWith("Speaking", ignoreCase = true) -> "Speaking…"
            message.startsWith("Speech paused", ignoreCase = true) -> "Paused"
            else -> detail.take(26).ifBlank { "Working…" }
        }
        val state = when {
            label.startsWith("Listening") -> "listening"
            label.startsWith("Processing") -> "processing"
            label.startsWith("Speaking") -> "speaking"
            label.startsWith("Paused") -> "paused"
            else -> "idle"
        }
        view.setStatus(label, activeState, state)
        islandRoot?.setActive(activeState)
        refreshIslandPanel()
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        if (!activeState) {
            hideStatusRunnable = Runnable { hideStatus() }
            statusHandler.postDelayed(hideStatusRunnable!!, 4000L)
        }
    }
    private fun toggleIslandMenu() {
        try {
            toggleIslandMenuSafely()
        } catch (error: RuntimeException) {
            android.util.Log.e("KojoOverlayService", "Island menu interaction failed; restoring the collapsed Island.", error)
            runCatching { menuAnimator?.cancel() }
            menuAnimator = null
            menuExpandedIsland = false
            islandMenu?.let { panel -> runCatching { islandRoot?.removeView(panel) } }
            islandMenu = null
            taskBriefView = null
            taskStatusView = null
            pauseTaskButton = null
            islandRoot?.let { root ->
                runCatching {
                    root.progress = 0f
                    root.setExpandedHeight(dp(56))
                    islandParams?.let { params ->
                        params.height = dp(56)
                        windowManager.updateViewLayout(root, params)
                    }
                }.onFailure {
                    android.util.Log.w("KojoOverlayService", "Couldn't restore collapsed Island layout.", it)
                }
            }
        }
    }

    private fun toggleIslandMenuSafely() {
        if (menuExpandedIsland) {
            closeIslandMenu()
            return
        }
        if (!android.provider.Settings.canDrawOverlays(this) || screenLocked) return
        val root = islandRoot ?: return
        val params = islandParams ?: return

        // Reverse any in-flight collapse and discard its stale panel before opening.
        menuAnimator?.cancel()
        menuAnimator = null
        if (root.childCount > 1) root.removeViews(1, root.childCount - 1)
        islandMenu = null
        taskBriefView = null
        taskStatusView = null
        pauseTaskButton = null

        val theme = com.kojo.assistant.ui.theme.KojoThemes.current(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(16))
            alpha = root.progress
        }

        val eyebrow = TextView(this).apply {
            text = "CURRENT TASK"
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(theme.accent.toInt())
            typeface = android.graphics.Typeface.create(theme.font, android.graphics.Typeface.BOLD)
        }
        panel.addView(eyebrow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(5) })

        val status = TextView(this).apply {
            text = currentTaskStatus
            textSize = 17f
            setTextColor(theme.ink.toInt())
            typeface = android.graphics.Typeface.create(theme.font, android.graphics.Typeface.BOLD)
        }
        taskStatusView = status
        panel.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(7) })

        val brief = TextView(this).apply {
            textSize = 13f
            setTextColor(theme.sub.toInt())
            typeface = android.graphics.Typeface.create(theme.font, android.graphics.Typeface.NORMAL)
            setLineSpacing(dp(2).toFloat(), 1f)
            text = currentTaskBrief.ifBlank { "Waiting for KOJO to report the current step." }
            contentDescription = "Task details"
        }
        taskBriefView = brief
        panel.addView(brief, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(14) })

        val dividerColor = theme.accent.toInt()
        panel.addView(View(this).apply {
            setBackgroundColor(Color.argb(
                72,
                Color.red(dividerColor),
                Color.green(dividerColor),
                Color.blue(dividerColor),
            ))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1),
        ).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
            bottomMargin = dp(12)
        })

        fun actionButton(title: String, closeAfterAction: Boolean = true, action: () -> Unit) = TextView(this).apply {
            text = title
            contentDescription = title
            textSize = 13f
            maxLines = 1
            setTextColor(theme.onAccent.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create(theme.font, android.graphics.Typeface.BOLD)
            isClickable = true
            isFocusable = true
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.argb(48, 255, 255, 255)),
                GradientDrawable().apply {
                    setColor(theme.accent.toInt())
                    cornerRadius = dp(14).toFloat()
                },
                null,
            )
            setOnClickListener {
                action()
                if (closeAfterAction) closeIslandMenu()
            }
        }

        val pauseButton = actionButton(if (speechPaused) "Resume" else "Pause", closeAfterAction = false) {
            sendBroadcast(Intent(ACTION_TOGGLE_SPEECH_PAUSE).setPackage(packageName))
        }
        pauseTaskButton = pauseButton
        val stopButton = actionButton("Stop") { cancelVoiceSession("Task stopped.") }
        panel.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pauseButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
            addView(stopButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(5) })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))

        root.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP,
        ).apply {
            topMargin = dp(56)
            bottomMargin = dp(7)
        })
        islandMenu = panel
        menuExpandedIsland = true
        refreshIslandPanel()
        resizeExpandedIsland()

        val target = 1f
        menuAnimator = android.animation.ValueAnimator.ofFloat(root.progress, target).apply {
            duration = 320L
            interpolator = android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)
            addUpdateListener { animation ->
                val value = animation.animatedValue as Float
                root.progress = value
                panel.alpha = value
            }
            start()
        }
    }

    private fun resizeExpandedIsland() {
        try {
            resizeExpandedIslandSafely()
        } catch (error: RuntimeException) {
            android.util.Log.e("KojoOverlayService", "Island menu resize failed; collapsing the panel.", error)
            menuAnimator?.cancel()
            menuAnimator = null
            menuExpandedIsland = false
            islandMenu?.let { panel -> runCatching { islandRoot?.removeView(panel) } }
            islandMenu = null
            taskBriefView = null
            taskStatusView = null
            pauseTaskButton = null
            islandRoot?.let { root ->
                runCatching {
                    root.progress = 0f
                    root.setExpandedHeight(dp(56))
                    islandParams?.let { params ->
                        params.height = dp(56)
                        windowManager.updateViewLayout(root, params)
                    }
                }
            }
        }
    }

    private fun resizeExpandedIslandSafely() {
        if (!menuExpandedIsland) return
        val root = islandRoot ?: return
        val params = islandParams ?: return
        val panel = islandMenu ?: return
        val width = params.width
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val targetHeight = dp(56) + panel.measuredHeight + dp(7)
        val availableHeight = (resources.displayMetrics.heightPixels - dp(28)).coerceAtLeast(dp(56))
        val overflows = targetHeight > availableHeight
        if (overflows && !islandOverflowReported) {
            android.widget.Toast.makeText(
                this,
                "Island menu content exceeds the available screen height. Increase available space or reduce system font size.",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
        islandOverflowReported = overflows
        root.setExpandedHeight(targetHeight)
        if (params.height != targetHeight) {
            params.height = targetHeight
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun refreshIslandPanel() {
        taskBriefView?.text = currentTaskBrief.ifBlank { "Waiting for KOJO to report the current step." }
        taskStatusView?.text = currentTaskStatus
        pauseTaskButton?.let { button ->
            val canPause = currentTaskStatus == "Speaking" || currentTaskStatus == "Paused"
            button.text = if (speechPaused) "Resume" else "Pause"
            button.isEnabled = canPause
            button.alpha = if (canPause) 1f else 0.48f
        }
        resizeExpandedIsland()
    }

    private fun closeIslandMenu() {
        val root = islandRoot ?: return
        val params = islandParams ?: return
        val panel = islandMenu
        menuAnimator?.cancel()
        menuExpandedIsland = false
        panel?.let { p ->
            for (i in 0 until p.childCount) p.getChildAt(i).isEnabled = false
        }
        val animator = android.animation.ValueAnimator.ofFloat(root.progress, 0f).apply {
            duration = 230L
            interpolator = android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { animation ->
                val value = animation.animatedValue as Float
                root.progress = value
                panel?.alpha = value
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (cancelled) return
                    panel?.let { root.removeView(it) }
                    if (islandMenu === panel) islandMenu = null
                    taskBriefView = null
                    taskStatusView = null
                    pauseTaskButton = null
                    root.progress = 0f
                    root.setExpandedHeight(dp(56))
                    params.height = dp(56)
                    runCatching { windowManager.updateViewLayout(root, params) }
                    menuAnimator = null
                }
            })
        }
        menuAnimator = animator
        animator.start()
    }

    private fun restoreIslandHeight() = closeIslandMenu()

    private fun hideStatus(keepSession: Boolean = false) {
        if (!keepSession) {
            voiceSessionActive = false
            clearStartTimeout()
        }
        menuAnimator?.cancel()
        menuAnimator = null
        menuExpandedIsland = false
        islandMenu?.let { panel -> islandRoot?.removeView(panel) }
        islandMenu = null
        taskBriefView = null
        taskStatusView = null
        pauseTaskButton = null
        if (!keepSession) kojoButtonState("")
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        hideStatusRunnable = null
        clearPendingSessionFinish()
        islandRoot?.let { root ->
            root.animate().alpha(0f).translationY(-dp(6).toFloat()).scaleX(0.97f).scaleY(0.97f)
                .setDuration(180L)
                .withEndAction { runCatching { windowManager.removeView(root) } }
                .start()
        }
        island = null
        islandRoot = null
        islandParams = null
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("KOJO is active")
            .setContentText("Floating voice button is ready. Tap it to speak.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "KOJO assistant", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        android.util.Log.w("KojoOverlayService", "Overlay service destroyed; removing attached windows.")
        getSharedPreferences(com.kojo.assistant.ui.theme.KojoAppearance.PREFS, MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(buttonTypeListener)
        endVoiceSession()
        statusHandler.removeCallbacksAndMessages(null)
        buttonAttachRetryRunnable = null
        runCatching { unregisterReceiver(screenReceiver) }
        hideFloatingButton()
        hideStatus()
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, false).apply()
        super.onDestroy()
    }


    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STATUS = "com.kojo.assistant.STATUS"
        const val ACTION_HIDE_STATUS = "com.kojo.assistant.HIDE_STATUS"
        const val ACTION_STOP = "com.kojo.assistant.STOP_OVERLAY"
        const val ACTION_END_TASK = "com.kojo.assistant.END_TASK"
        const val ACTION_TOGGLE_LISTENING = "com.kojo.assistant.TOGGLE_LISTENING"
        const val ACTION_TOGGLE_SPEECH_PAUSE = "com.kojo.assistant.TOGGLE_SPEECH_PAUSE"
        const val EXTRA_STATUS = "status"
        const val EXTRA_BRIEF = "brief"
        const val EXTRA_SESSION_ID = "session_id"
        const val PREFS = "kojo_runtime"
        const val KEY_ENABLED = "assistant_enabled"
        private const val CHANNEL_ID = "kojo_active"
        private const val NOTIFICATION_ID = 4101
        private const val START_TIMEOUT_MS = 8_000L
        private const val SESSION_FINISH_GRACE_MS = 3_500L
        private const val MOVE_MS = 480L
    }
}