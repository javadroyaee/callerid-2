package com.jrweb.callerpopup.service

import android.app.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat

class FloatingPopupService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
    }

    private fun startForegroundNotification() {
        val channelId = "jrweb_caller_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "نمایش اطلاعات تماس JRweb",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("یادداشت تماس JRweb فعال است")
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .build()
        startForeground(101, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        removeOverlay()

        val name = intent.getStringExtra("CUSTOMER_NAME")?.takeIf { it.isNotBlank() } ?: "مشتری ثبت‌شده"
        val phone = intent.getStringExtra("CUSTOMER_PHONE") ?: ""
        val tagName = intent.getStringExtra("TAG_NAME") ?: "عمومی"
        val bgHex = intent.getStringExtra("BG_HEX") ?: "#F3E5F5"
        val borderHex = intent.getStringExtra("BORDER_HEX") ?: "#BA68C8"
        val keys = intent.getStringArrayListExtra("FIELD_KEYS") ?: arrayListOf()
        val values = intent.getStringArrayListExtra("FIELD_VALUES") ?: arrayListOf()

        showCenteredPastelOverlay(name, phone, tagName, bgHex, borderHex, keys, values)
        return START_NOT_STICKY
    }

    private fun showCenteredPastelOverlay(
        name: String,
        phone: String,
        tagName: String,
        bgHex: String,
        borderHex: String,
        keys: List<String>,
        values: List<String>
    ) {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val pastelBg = try { Color.parseColor(bgHex) } catch (_: Exception) { Color.parseColor("#F3E5F5") }
        val pastelBorder = try { Color.parseColor(borderHex) } catch (_: Exception) { Color.parseColor("#BA68C8") }

        val mainCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 44, 48, 44)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(pastelBg)
                cornerRadius = 42f
                setStroke(8, pastelBorder)
            }
            elevation = 28f
        }

        val tagBadge = TextView(this).apply {
            text = "    "
            setTextColor(Color.parseColor("#1A0D36"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(28, 12, 28, 12)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 24f
                setStroke(3, pastelBorder)
            }
        }
        mainCard.addView(tagBadge)

        val nameView = TextView(this).apply {
            text = name
            setTextColor(Color.parseColor("#1A0D36"))
            textSize = 23f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 24, 0, 6)
        }
        mainCard.addView(nameView)

        val phoneView = TextView(this).apply {
            text = "شماره تماس: "
            setTextColor(Color.parseColor("#3E2723"))
            textSize = 15f
            setPadding(0, 0, 0, 20)
        }
        mainCard.addView(phoneView)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val maxH = (resources.displayMetrics.heightPixels * 0.45).toInt()
                height = if (keys.size > 3) maxH else LinearLayout.LayoutParams.WRAP_CONTENT
            }
        }

        val fieldsListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (keys.isEmpty()) {
            val emptyInfo = TextView(this).apply {
                text = "توضیحاتی ثبت نشده است."
                setTextColor(Color.parseColor("#424242"))
                textSize = 15f
                setPadding(16, 16, 16, 16)
            }
            fieldsListLayout.addView(emptyInfo)
        } else {
            for (i in keys.indices) {
                val k = keys.getOrNull(i) ?: ""
                val v = values.getOrNull(i) ?: ""

                val itemBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(28, 20, 28, 20)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#E6FFFFFF"))
                        cornerRadius = 24f
                        setStroke(2, pastelBorder)
                    }
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.setMargins(0, 0, 0, 16)
                    layoutParams = lp
                    setOnClickListener {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(k, v))
                        Toast.makeText(this@FloatingPopupService, "کپی شد: ", Toast.LENGTH_SHORT).show()
                    }
                }

                val keyText = TextView(this).apply {
                    text = k
                    setTextColor(Color.parseColor("#5E2B97"))
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                }

                val valText = TextView(this).apply {
                    text = v
                    setTextColor(Color.parseColor("#111111"))
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, 6, 0, 0)
                }

                itemBox.addView(keyText)
                itemBox.addView(valText)
                fieldsListLayout.addView(itemBox)
            }
        }

        scrollView.addView(fieldsListLayout)
        mainCard.addView(scrollView)

        val closeBtn = Button(this).apply {
            text = "بستن پنجره"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 24, 0, 0)
            layoutParams = lp
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1454"))
                cornerRadius = 26f
            }
            setOnClickListener {
                removeOverlay()
                stopSelf()
            }
        }
        mainCard.addView(closeBtn)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        overlayView = mainCard
        windowManager?.addView(overlayView, params)
    }

    private fun removeOverlay() {
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {}
            overlayView = null
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }
}
