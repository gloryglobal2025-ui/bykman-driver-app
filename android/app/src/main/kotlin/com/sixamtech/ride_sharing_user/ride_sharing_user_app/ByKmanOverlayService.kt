package com.bykmandriver.glorytech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import kotlin.math.abs

class ByKmanOverlayService : Service() {
    companion object {
        @Volatile var running = false
            private set
        @Volatile var lastError: String? = null
        const val CHANNEL = "bykman_overlay"
        private const val NOTIFICATION = 64021
        private const val STOP = "com.bykmandriver.glorytech.STOP_OVERLAY"
    }

    private lateinit var windows: WindowManager
    private var overlay: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())
    private val permissionCheck = object : Runnable {
        override fun run() {
            if (!Settings.canDrawOverlays(this@ByKmanOverlayService) || !notificationsAvailable()) {
                lastError = "Floating button stopped because overlay or notification permission was removed."
                stopSelf()
            } else {
                handler.postDelayed(this, 1500)
            }
        }
    }

    private fun notificationsAvailable(): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 26 ||
                manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        lastError = null
        try {
            val manager = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(NotificationChannel(
                    CHANNEL, "ByKman floating button", NotificationManager.IMPORTANCE_LOW))
            }
            if (!notificationsAvailable()) throw SecurityException("Overlay notification disabled")
            val open = Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val stop = PendingIntent.getService(this, 64022,
                Intent(this, ByKmanOverlayService::class.java).setAction(STOP), immutable)
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
            val notification = builder.setSmallIcon(R.drawable.notification_icon)
                .setContentTitle("ByKman floating button is on")
                .setContentText("Tap the logo to return. Close the button or tap Stop to turn it off.")
                .setContentIntent(PendingIntent.getActivity(this, 64023, open, immutable))
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION, notification)
            }
            if (!Settings.canDrawOverlays(this)) throw SecurityException("Overlay permission missing")
            windows = getSystemService(WINDOW_SERVICE) as WindowManager
            val size = (56 * resources.displayMetrics.density).toInt()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val logo = ImageButton(this).apply {
                setImageResource(R.mipmap.ic_launcher)
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                contentDescription = "Return to ByKman Driver; drag to move"
                val padding = (4 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(android.graphics.Color.WHITE)
                }
                setOnClickListener {
                    try { startActivity(open) } catch (_: RuntimeException) {
                        lastError = "Could not return to ByKman. Use the notification to open it."
                    }
                }
            }
            val close = ImageButton(this).apply {
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                contentDescription = "Turn off ByKman floating button"
                setOnClickListener { stopSelf() }
            }
            row.addView(logo, LinearLayout.LayoutParams(size, size))
            row.addView(close, LinearLayout.LayoutParams((48 * resources.displayMetrics.density).toInt(), size))
            params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = 0; y = size * 2 }
            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var dragged = false
            val slop = ViewConfiguration.get(this).scaledTouchSlop
            logo.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY
                        startX = params.x; startY = params.y; dragged = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downX; val dy = event.rawY - downY
                        if (abs(dx) > slop || abs(dy) > slop) dragged = true
                        if (dragged) {
                            params.x = startX + dx.toInt(); params.y = startY + dy.toInt()
                            clampPosition()
                            try { windows.updateViewLayout(row, params) } catch (_: RuntimeException) { stopSelf() }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> { if (!dragged) view.performClick(); true }
                    MotionEvent.ACTION_CANCEL -> { dragged = false; true }
                    else -> false
                }
            }
            overlay = row
            windows.addView(row, params)
            row.post {
                if (overlay === row) {
                    clampPosition()
                    try { windows.updateViewLayout(row, params) } catch (_: RuntimeException) { stopSelf() }
                }
            }
            running = true
            handler.post(permissionCheck)
        } catch (_: RuntimeException) {
            lastError = "Floating button could not start. Check display-over-apps and notification permissions."
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun clampPosition() {
        val metrics = resources.displayMetrics
        val width = overlay?.width?.takeIf { it > 0 } ?: (104 * metrics.density).toInt()
        val height = overlay?.height?.takeIf { it > 0 } ?: (56 * metrics.density).toInt()
        params.x = params.x.coerceIn(0, (metrics.widthPixels - width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (metrics.heightPixels - height).coerceAtLeast(0))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (running) {
            clampPosition()
            try { overlay?.let { windows.updateViewLayout(it, params) } } catch (_: RuntimeException) { stopSelf() }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        overlay?.let { if (::windows.isInitialized) try { windows.removeViewImmediate(it) } catch (_: RuntimeException) { } }
        overlay = null
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
