package com.universaldownloader.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import com.universaldownloader.app.MainActivity
import kotlin.math.abs

/**
 * Optional, user-enabled movable floating download shortcut.
 * Uses only SYSTEM_ALERT_WINDOW (NO Accessibility Service, NO browser spying).
 * Tapping it launches Universal Downloader's Home/Quick Analyze screen.
 */
class FloatingButtonService : Service() {

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null

    companion object {
        const val CHANNEL_ID = "ud_floating_channel"
        const val EXTRA_SIZE_DP = "size_dp"
        const val EXTRA_ALPHA = "alpha"
        const val EXTRA_X = "pos_x"
        const val EXTRA_Y = "pos_y"

        fun start(context: Context, sizeDp: Int, alpha: Float, x: Int, y: Int) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingButtonService::class.java).apply {
                putExtra(EXTRA_SIZE_DP, sizeDp)
                putExtra(EXTRA_ALPHA, alpha)
                putExtra(EXTRA_X, x)
                putExtra(EXTRA_Y, y)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingButtonService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val sizeDp = intent?.getIntExtra(EXTRA_SIZE_DP, 54) ?: 54
        val alpha = intent?.getFloatExtra(EXTRA_ALPHA, 0.90f) ?: 0.90f
        val posX = intent?.getIntExtra(EXTRA_X, 24) ?: 24
        val posY = intent?.getIntExtra(EXTRA_Y, 260) ?: 260

        removeFloatingView()
        showFloatingView(sizeDp, alpha, posX, posY)
        return START_STICKY
    }

    private fun showFloatingView(sizeDp: Int, alphaVal: Float, posX: Int, posY: Int) {
        val density = resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceIn(96, 220)

        val btn = ImageView(this).apply {
            setImageResource(android.R.drawable.stat_sys_download_done)
            setColorFilter(Color.WHITE)
            val pad = (sizePx * 0.24f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2563EB"))
                setStroke((2 * density).toInt(), Color.parseColor("#93C5FD"))
            }
            alpha = alphaVal.coerceIn(0.35f, 1.0f)
            contentDescription = "Universal Downloader quick shortcut"
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX
            y = posY
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(btn, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("open_quick_analyze", true)
                        }
                        startActivity(openIntent)
                    }
                    true
                }
                else -> false
            }
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        floatingView = btn
        runCatching { windowManager?.addView(btn, params) }
    }

    private fun removeFloatingView() {
        floatingView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        floatingView = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Floating Download Shortcut",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Universal Downloader shortcut active")
            .setContentText("Tap floating icon to analyze a link quickly")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        removeFloatingView()
        super.onDestroy()
    }
}
