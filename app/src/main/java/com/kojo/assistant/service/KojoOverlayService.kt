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
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kojo.assistant.CommandActivity
import kotlin.math.abs

class KojoOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var button: TextView? = null
    private var island: TextView? = null
    private var islandParams: WindowManager.LayoutParams? = null
    private var screenLocked = false
    private val statusHandler = Handler(Looper.getMainLooper())
    private var hideStatusRunnable: Runnable? = null
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenLocked = true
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
            ACTION_STATUS -> showStatus(intent.getStringExtra(EXTRA_STATUS).orEmpty())
            ACTION_HIDE_STATUS -> hideStatus()
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun hideFloatingButton() {
        button?.let { runCatching { windowManager.removeView(it) } }
        button = null
    }

    private fun showFloatingButton() {
        if (screenLocked || button != null) return
        if (!android.provider.Settings.canDrawOverlays(this)) {
            android.util.Log.w("KojoOverlayService", "Overlay permission is not granted; floating button not attached.")
            return
        }
        val view = TextView(this).apply {
            text = "K"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(80, 92, 190), 100f)
            elevation = 12f
            contentDescription = "Activate KOJO voice assistant"
        }
        view.text = ""
        view.background = kojoOrbDrawable(0xFF2E2350.toInt())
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
                    startX = params.x
                    startY = params.y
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
                    if (dragged) {
                        params.x = (startX - dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(v, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    statusHandler.removeCallbacks(longPress)
                    if (!dragged && !longPressed) {
                        val launch = Intent(this, CommandActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra(CommandActivity.EXTRA_START_VOICE, true)
                            .putExtra(CommandActivity.EXTRA_TOGGLE_LISTENING, true)
                        startActivity(launch)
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

    private var kojoPulse: android.animation.ObjectAnimator? = null

    private fun kojoButtonState(message: String) {
        val view = button ?: return
        val listening = message.contains("listening", ignoreCase = true)
        val processing = listOf("processing", "loading", "starting").any { message.contains(it, ignoreCase = true) }
        val ring = when {
            listening -> 0xFFA855F7
            processing -> 0xFF6366F1
            else -> 0xFF2E2350
        }.toInt()
        kojoPulse?.cancel()
        kojoPulse = null
        view.alpha = 1f
        view.background = kojoOrbDrawable(ring)
        if (listening || processing) {
            kojoPulse = android.animation.ObjectAnimator.ofFloat(view, android.view.View.ALPHA, 1f, 0.65f).apply {
                duration = 800
                repeatCount = android.animation.ValueAnimator.INFINITE
                repeatMode = android.animation.ValueAnimator.REVERSE
                start()
            }
        }
    }

    private fun showStatus(message: String) {
        kojoButtonState(message)
        if (screenLocked || message.isBlank() || !android.provider.Settings.canDrawOverlays(this)) return
        var view = island
        if (view == null) {
            view = TextView(this).apply {
                textSize = 14f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                letterSpacing = 0.015f
                gravity = Gravity.CENTER
                maxWidth = dp(330)
                minWidth = dp(250)
                setPadding(dp(24), dp(16), dp(24), dp(16))
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xFF170D2C.toInt(), 0xFF25134A.toInt(), 0xFF100D20.toInt()),
                ).apply {
                    cornerRadius = dp(34).toFloat()
                    setStroke(dp(1), 0xFF9B6BFF.toInt())
                }
                elevation = dp(18).toFloat()
                isClickable = true
                isFocusable = true
                contentDescription = "KOJO command status. Tap to cancel the current task."
                setOnClickListener { sendBroadcast(Intent(ACTION_END_TASK).setPackage(packageName)) }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(28) }
            try {
                windowManager.addView(view, params)
                island = view
                islandParams = params
            } catch (_: RuntimeException) {
                island = null
                islandParams = null
                return
            }
        } else {
            view.text = message
            runCatching { windowManager.updateViewLayout(view, islandParams) }
        }
        val activeState = listOf("listening", "processing", "starting", "loading").any {
            message.contains(it, ignoreCase = true)
        }
        view.text = when {
            message.contains("processing", ignoreCase = true) -> "✦   KOJO  ·  PROCESSING\n$message"
            message.contains("listening", ignoreCase = true) -> "◉   KOJO  ·  LISTENING\n$message"
            message.startsWith("Command completed", ignoreCase = true) -> "✧   KOJO  ·  COMPLETE\n$message"
            else -> "✦   KOJO\n$message"
        }
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        if (activeState) {
            view.animate().scaleX(1.025f).scaleY(1.025f).setDuration(650L)
                .withEndAction {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(650L).start()
                }.start()
        }
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        val remainsActive = listOf("listening", "processing", "starting", "loading").any {
            message.contains(it, ignoreCase = true)
        }
        if (!remainsActive) {
            hideStatusRunnable = Runnable { hideStatus() }
            statusHandler.postDelayed(hideStatusRunnable!!, 4000L)
        }
    }
    private fun hideStatus() {
        kojoButtonState("")
        hideStatusRunnable?.let(statusHandler::removeCallbacks)
        hideStatusRunnable = null
        island?.let { runCatching { windowManager.removeView(it) } }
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
        statusHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        button?.let { runCatching { windowManager.removeView(it) } }
        button = null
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
        const val PREFS = "kojo_runtime"
        const val KEY_ENABLED = "assistant_enabled"
        private const val CHANNEL_ID = "kojo_active"
        private const val NOTIFICATION_ID = 4101
    }
}
