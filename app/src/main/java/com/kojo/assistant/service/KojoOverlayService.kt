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
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kojo.assistant.CommandActivity
import com.kojo.assistant.MainActivity
import kotlin.math.abs

class KojoOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var button: TextView? = null
    private var island: TextView? = null
    private var islandParams: WindowManager.LayoutParams? = null
    private var screenLocked = false
    private var screenReceiverRegistered = false
    private var startupFailed = false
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
                        if (!screenLocked && !showFloatingButton()) stopSelf()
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

        // Register before adding the overlay so a lock event cannot race startup.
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
        screenReceiverRegistered = true

        if (!showFloatingButton()) {
            // Do not leave KOJO marked active when Android rejects the overlay.
            startupFailed = true
            stopSelf()
            return
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, true).apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (startupFailed) return START_NOT_STICKY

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

    /**
     * Returns false only when an unlocked device cannot create the overlay.
     * A locked device intentionally has no visible button but remains enabled.
     */
    private fun showFloatingButton(): Boolean {
        if (screenLocked || button != null) return true
        if (!android.provider.Settings.canDrawOverlays(this)) return false

        val buttonSize = dp(58)
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val view = TextView(this).apply {
            text = "K"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(80, 92, 190), 100f)
            elevation = 12f
            contentDescription = "Activate KOJO voice assistant"
            isClickable = true
        }
        val params = WindowManager.LayoutParams(
            buttonSize, buttonSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14)
            y = dp(150)
        }
        clampToDisplay(params, buttonSize, buttonSize)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        var longPressed = false
        val longPress = Runnable {
            if (!dragged) {
                longPressed = true
                val launch = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(launch)
            }
        }

        view.setOnClickListener {
            val launch = Intent(this, CommandActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(CommandActivity.EXTRA_START_VOICE, true)
                .putExtra(CommandActivity.EXTRA_TOGGLE_LISTENING, true)
            startActivity(launch)
        }

        view.setOnTouchListener { touchedView, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    longPressed = false
                    statusHandler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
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
                        // END gravity reverses the horizontal offset: positive x moves left.
                        params.x = startX - dx
                        params.y = startY + dy
                        clampToDisplay(params, buttonSize, buttonSize)
                        runCatching { windowManager.updateViewLayout(touchedView, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    statusHandler.removeCallbacks(longPress)
                    if (!dragged && !longPressed) touchedView.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    statusHandler.removeCallbacks(longPress)
                    dragged = true
                    true
                }
                else -> true
            }
        }

        return try {
            windowManager.addView(view, params)
            button = view
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * WindowManager uses an offset from the selected gravity edge. Keep both
     * offsets within the current display so the full activation button remains reachable.
     */
    private fun clampToDisplay(
        params: WindowManager.LayoutParams,
        viewWidth: Int,
        viewHeight: Int,
    ) {
        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - viewWidth).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - viewHeight).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(0, maxY)
    }

    private fun showStatus(message: String) {
        if (screenLocked || message.isBlank() || !android.provider.Settings.canDrawOverlays(this)) return
        var view = island
        if (view == null) {
            view = TextView(this).apply {
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(12), dp(20), dp(12))
                background = rounded(Color.rgb(30, 32, 42), 40f)
                elevation = 16f
                isClickable = true
                isFocusable = true
                contentDescription = "KOJO status. Tap to end the current task."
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
        view.text = message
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
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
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
