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
import android.widget.Button
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kojo.assistant.CommandActivity
import kotlin.math.abs

class KojoOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var button: KojoParticleOrbView? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    /** Window position of the collapsed orb; restored after every collapse. */
    private var anchorX = 0
    private var anchorY = 0
    /** Set after a cancel so a recognizer host that starts late is stopped too. */
    private var sessionCancelled = false
    private var startTimeout: Runnable? = null
    private var phase = OrbPhase.COLLAPSED
    private var moveAnimator: android.animation.ValueAnimator? = null
    private var island: KojoIslandView? = null
    private var islandParams: WindowManager.LayoutParams? = null
    private var islandMenu: LinearLayout? = null
    private var currentTaskBrief: String = "No task details available yet."
    // Tracks the active voice/task session independently from whether the island is visible.
    private var voiceSessionActive: Boolean = false
    private var menuExpandedIsland: Boolean = false
    private var screenLocked = false
    private val statusHandler = Handler(Looper.getMainLooper())
    private var hideStatusRunnable: Runnable? = null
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
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        screenLocked = (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STATUS -> {
                currentTaskBrief = intent.getStringExtra(EXTRA_BRIEF).orEmpty().ifBlank { currentTaskBrief }
                handleSessionStatus(intent.getStringExtra(EXTRA_STATUS).orEmpty())
            }
            ACTION_HIDE_STATUS -> {
                // An earlier host closing must not interrupt a new expansion.
                if (phase == OrbPhase.EXPANDING) return START_STICKY
                voiceSessionActive = false
                hideStatus()
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun handleSessionStatus(message: String) {
        val kind = OverlayStatus.from(message)
        if (message.isBlank() || kind == OverlayStatus.PLACEHOLDER) return
        if (sessionCancelled && (kind.isActive || kind == OverlayStatus.AWAITING_PERMISSION)) {
            sendEndTask()
            return
        }
        // Until the host is launched, any report is left over from an earlier session.
        if (phase == OrbPhase.EXPANDING) return
        if (kind != OverlayStatus.AWAITING_PERMISSION) clearStartTimeout()
        voiceSessionActive = kind.isActive || kind == OverlayStatus.AWAITING_PERMISSION
        showStatus(message)
    }

    private fun beginVoiceSession() {
        val view = button ?: return
        if (phase != OrbPhase.COLLAPSED) return
        sessionCancelled = false
        voiceSessionActive = true
        phase = OrbPhase.EXPANDING
        hideStatus(keepSession = true)
        resizeButton(expanded = true)
        view.expand {
            if (phase != OrbPhase.EXPANDING || !voiceSessionActive || screenLocked) return@expand
            dock()
            showStatus("Listening…")
            launchVoiceHost()
        }
    }

    private fun dock() {
        phase = OrbPhase.MOVING_TO_DOCK
        positionIsland()
        moveButton(dockRect()) { phase = OrbPhase.DOCKED_ACTIVE }
    }

    /** Back to the original spot first, and only then shrink. */
    private fun returnAndShrink() {
        val view = button ?: return
        if (phase == OrbPhase.COLLAPSED || phase == OrbPhase.MOVING_BACK || phase == OrbPhase.SHRINKING) return
        phase = OrbPhase.MOVING_BACK
        val target = expandedRect()
        val half = (target.width() - dp(KojoParticleOrbView.COLLAPSED_DP)) / 2
        // Where the collapsed orb sits relative to the expanded window's centre.
        view.setOrigin(
            (target.left - (anchorX - half)).toFloat(),
            ((anchorY - half) - target.top).toFloat(),
        )
        moveButton(target) {
            phase = OrbPhase.SHRINKING
            positionIsland()
            view.collapse {
                resizeButton(expanded = false)
                phase = OrbPhase.COLLAPSED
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

    private fun isDocking() =
        phase == OrbPhase.MOVING_TO_DOCK || phase == OrbPhase.DOCKED_ACTIVE || phase == OrbPhase.MOVING_BACK

    /** Makes room for the docked orb; the island is centred again once it leaves. */
    private fun positionIsland() {
        val width = screenWidthDp()
        val docked = isDocking()
        val shift = if (docked) dp(OrbDock.islandShift(width)) else 0
        val islandWidth = dp(if (docked) OrbDock.islandWidth(width) else OrbDock.ISLAND_WIDTH)
        islandParams?.let { params ->
            params.x = shift
            params.width = islandWidth
            island?.let { runCatching { windowManager.updateViewLayout(it, params) } }
        }
        islandMenu?.let { menu ->
            (menu.layoutParams as? WindowManager.LayoutParams)?.let { params ->
                params.x = shift
                params.width = islandWidth
                runCatching { windowManager.updateViewLayout(menu, params) }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (button == null) return
        // Settle any movement immediately in the new screen geometry.
        stopMoving()
        when (phase) {
            OrbPhase.MOVING_TO_DOCK, OrbPhase.DOCKED_ACTIVE -> {
                phase = OrbPhase.DOCKED_ACTIVE
                applyRect(dockRect())
                positionIsland()
            }
            OrbPhase.MOVING_BACK, OrbPhase.SHRINKING -> {
                button?.reset()
                phase = OrbPhase.COLLAPSED
                resizeButton(expanded = false)
                positionIsland()
            }
            OrbPhase.EXPANDING -> applyRect(expandedRect())
            OrbPhase.COLLAPSED -> resizeButton(expanded = false)
        }
    }

    private fun launchVoiceHost() {
        val launched = runCatching {
            startActivity(
                Intent(this, CommandActivity::class.java)
                    .putExtra(CommandActivity.EXTRA_START_VOICE, true)
                    .putExtra(CommandActivity.EXTRA_TOGGLE_LISTENING, true)
                    .putExtra(CommandActivity.EXTRA_OVERLAY_SESSION, true)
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
            returnAndShrink()
            return
        }
        clearStartTimeout()
        startTimeout = Runnable {
            cancelVoiceSession("Voice didn't start.")
            returnAndShrink()
        }
            .also { statusHandler.postDelayed(it, START_TIMEOUT_MS) }
    }

    private fun clearStartTimeout() {
        startTimeout?.let(statusHandler::removeCallbacks)
        startTimeout = null
    }

    private fun sendEndTask() = sendBroadcast(Intent(ACTION_END_TASK).setPackage(packageName))

    private fun endVoiceSession() {
        if (voiceSessionActive) {
            sessionCancelled = true
            sendEndTask()
        }
        voiceSessionActive = false
        clearStartTimeout()
    }

    private fun cancelVoiceSession(message: String = "Task cancelled.") {
        endVoiceSession()
        // Also covers a recognizer host that outlived the session flag.
        sessionCancelled = true
        sendEndTask()
        showStatus(message)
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
            view.setOrigin((params.x - (anchorX - half)).toFloat(), ((anchorY - half) - params.y).toFloat())
        } else {
            params.x = anchorX
            params.y = anchorY
            view.setOrigin(0f, 0f)
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun hideFloatingButton() {
        stopMoving()
        phase = OrbPhase.COLLAPSED
        button?.let { view ->
            view.reset()
            runCatching { windowManager.removeView(view) }
        }
        button = null
        buttonParams = null
    }

    private fun showFloatingButton() {
        if (screenLocked || button != null) return
        if (!android.provider.Settings.canDrawOverlays(this)) {
            android.util.Log.w("KojoOverlayService", "Overlay permission is not granted; floating button not attached.")
            return
        }
        val view = KojoParticleOrbView(this).apply {
            contentDescription = "Activate KOJO voice assistant"
        }
        val params = WindowManager.LayoutParams(
            dp(58), dp(58),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
                    statusHandler.removeCallbacks(longPress)
                    if (!dragged && !longPressed) {
                        // Taps during a transition are ignored, so animations never overlap.
                        when (phase) {
                            OrbPhase.COLLAPSED -> beginVoiceSession()
                            OrbPhase.DOCKED_ACTIVE -> {
                                if (voiceSessionActive) cancelVoiceSession()
                                returnAndShrink()
                            }
                            else -> Unit
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    statusHandler.removeCallbacks(longPress)
                    true
                }
                else -> true
            }
        }
        try {
            windowManager.addView(view, params)
            button = view
            buttonParams = params
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, true).apply()
            android.util.Log.i("KojoOverlayService", "Floating KOJO button attached.")
        } catch (error: Exception) {
            button = null
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, false).apply()
            android.util.Log.e("KojoOverlayService", "Unable to attach floating KOJO button.", error)
            android.widget.Toast.makeText(
                this,
                "KOJO floating button couldn't appear: ${error.message ?: "overlay error"}",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun kojoButtonState(message: String) {
        val view = button ?: return
        val kind = OverlayStatus.from(message)
        view.setState(kind)
    }

    private fun showStatus(message: String) {
        // Status changes only restyle the orb; it stays docked until tapped.
        kojoButtonState(message)
        if (screenLocked || message.isBlank() || !android.provider.Settings.canDrawOverlays(this)) return
        var view = island
        if (view == null) {
            view = KojoIslandView(this)
            view.isClickable = true
            view.isFocusable = true
            view.contentDescription = "KOJO command status. Tap to open task controls."
            view.setOnClickListener { toggleIslandMenu() }
            val params = WindowManager.LayoutParams(
                dp(250), dp(48),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(28) }
            try {
                windowManager.addView(view, params)
                island = view
                islandParams = params
                positionIsland()
                view.alpha = 0f
                view.translationY = -dp(8).toFloat()
                view.scaleX = 0.94f
                view.scaleY = 0.94f
                view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(260L).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            } catch (_: RuntimeException) {
                island = null
                islandParams = null
                return
            }
        }
        val activeState = listOf("listening", "processing", "starting", "loading", "speaking").any {
            message.contains(it, ignoreCase = true)
        }
        val label = when {
            message.contains("listening", ignoreCase = true) -> "Listening…"
            message.contains("processing", ignoreCase = true) ||
                message.contains("starting", ignoreCase = true) ||
                message.contains("loading", ignoreCase = true) -> "Processing…"
            message.contains("speaking", ignoreCase = true) -> "Speaking…"
            message.startsWith("Command completed", ignoreCase = true) -> "Done"
            else -> message.lineSequence().first().take(22)
        }
        val state = when {
            label.startsWith("Listening") -> "listening"
            label.startsWith("Processing") -> "processing"
            label.startsWith("Speaking") -> "speaking"
            else -> "idle"
        }
        view.setStatus(label, activeState, state)
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        val remainsActive = listOf("listening", "processing", "starting", "loading", "speaking").any {
            message.contains(it, ignoreCase = true)
        }
        if (!remainsActive) {
            hideStatusRunnable = Runnable { hideStatus() }
            statusHandler.postDelayed(hideStatusRunnable!!, 4000L)
        }
    }
    private fun toggleIslandMenu() {
        if (islandMenu != null) {
            closeIslandMenu()
            return
        }
        if (!android.provider.Settings.canDrawOverlays(this) || screenLocked) return
        island?.let { view ->
            islandParams?.let { params ->
                params.height = dp(56)
                runCatching { windowManager.updateViewLayout(view, params) }
                menuExpandedIsland = true
            }
        }

        // Tighter top corners join the island; round bottom corners echo its pill shape.
        fun corners(top: Int, bottom: Int) = floatArrayOf(
            dp(top).toFloat(), dp(top).toFloat(), dp(top).toFloat(), dp(top).toFloat(),
            dp(bottom).toFloat(), dp(bottom).toFloat(), dp(bottom).toFloat(), dp(bottom).toFloat(),
        )
        val glow = GradientDrawable().apply {
            cornerRadii = corners(16, 28)
            setStroke(dp(3), Color.argb(38, 168, 85, 247))
        }
        val surface = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.rgb(10, 7, 18), Color.rgb(22, 13, 40)),
        ).apply {
            cornerRadii = corners(14, 26)
            setStroke(dp(1), Color.argb(170, 139, 92, 246))
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = android.graphics.drawable.LayerDrawable(arrayOf(glow, surface)).apply {
                setLayerInset(1, dp(2), dp(2), dp(2), dp(2))
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        fun actionButton(icon: String, title: String, action: () -> Unit) = TextView(this).apply {
            text = "$icon  $title"
            contentDescription = title
            textSize = 13f
            maxLines = 1
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            isClickable = true
            isFocusable = true
            val fill = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(112, 70, 204), Color.rgb(68, 36, 138)),
            ).apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.argb(110, 221, 214, 254))
            }
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), fill, null,
            )
            val view = this
            stateListAnimator = android.animation.StateListAnimator().apply {
                fun scaleTo(value: Float) = android.animation.ObjectAnimator.ofPropertyValuesHolder(
                    view,
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, value),
                    android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, value),
                ).setDuration(100L)
                addState(intArrayOf(android.R.attr.state_pressed), scaleTo(0.96f))
                addState(intArrayOf(), scaleTo(1f))
            }
            setOnClickListener { action(); closeIslandMenu() }
        }

        val openButton = actionButton("↗", "Open KOJO") {
            startActivity(Intent(this, com.kojo.assistant.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        val cancelButton = actionButton("✕", "Cancel task") {
            cancelVoiceSession()
            returnAndShrink()
        }
        panel.addView(openButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(4) })
        panel.addView(cancelButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(4) })

        val params = WindowManager.LayoutParams(
            dp(250), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(80)
        }
        runCatching {
            windowManager.addView(panel, params)
            islandMenu = panel
            positionIsland()
            panel.alpha = 0f
            panel.scaleX = 0.94f
            panel.scaleY = 0.82f
            panel.pivotX = dp(125).toFloat()
            panel.pivotY = 0f
            panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
    }

    private fun restoreIslandHeight() {
        if (!menuExpandedIsland) return
        islandParams?.let { params ->
            params.height = dp(48)
            island?.let { view -> runCatching { windowManager.updateViewLayout(view, params) } }
        }
        menuExpandedIsland = false
    }

    private fun closeIslandMenu() {
        islandMenu?.let { panel ->
            for (i in 0 until panel.childCount) panel.getChildAt(i).isEnabled = false
            panel.animate().alpha(0f).scaleX(0.96f).scaleY(0.86f).setDuration(140L)
                .withEndAction { runCatching { windowManager.removeView(panel) } }
                .start()
        }
        islandMenu = null
        restoreIslandHeight()
    }

    private fun hideStatus(keepSession: Boolean = false) {
        if (!keepSession) {
            voiceSessionActive = false
            clearStartTimeout()
        }
        closeIslandMenu()
        if (!keepSession) kojoButtonState("")
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        hideStatusRunnable = null
        island?.let { view ->
            view.animate().alpha(0f).translationY(-dp(6).toFloat()).scaleX(0.96f).scaleY(0.96f)
                .setDuration(180L)
                .withEndAction { runCatching { windowManager.removeView(view) } }
                .start()
        }
        island = null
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
        endVoiceSession()
        statusHandler.removeCallbacksAndMessages(null)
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
        const val EXTRA_STATUS = "status"
        const val EXTRA_BRIEF = "brief"
        const val PREFS = "kojo_runtime"
        const val KEY_ENABLED = "assistant_enabled"
        private const val CHANNEL_ID = "kojo_active"
        private const val NOTIFICATION_ID = 4101
        private const val START_TIMEOUT_MS = 8_000L
        private const val MOVE_MS = 480L
    }
}
