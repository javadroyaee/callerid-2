package com.jrweb.callerpopup.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jrweb.callerpopup.MainActivity
import com.jrweb.callerpopup.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        val prefs = context.getSharedPreferences("jrweb_call_prefs", Context.MODE_PRIVATE)

        if (state == TelephonyManager.EXTRA_STATE_RINGING) {
            @Suppress("DEPRECATION")
            val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            if (!incomingNumber.isNullOrBlank()) {
                val normalized = AppDatabase.normalizePhone(incomingNumber)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getDatabase(context)
                        val details = db.dao().getCustomerByPhone(normalized)
                        if (details != null) {
                            // Known caller -> clear pending unknown flag & show popup
                            prefs.edit().remove("pending_unknown_number").apply()

                            val keys = ArrayList(details.fields.map { it.fieldKey })
                            val values = ArrayList(details.fields.map { it.fieldValue })

                            val serviceIntent = Intent(context, FloatingPopupService::class.java).apply {
                                putExtra("CUSTOMER_NAME", details.customer.name)
                                putExtra("CUSTOMER_PHONE", details.customer.rawPhone)
                                putExtra("TAG_NAME", details.tag?.name ?: "مشتری")
                                putExtra("BG_HEX", details.tag?.bgHex ?: "#F3E5F5")
                                putExtra("BORDER_HEX", details.tag?.borderHex ?: "#BA68C8")
                                putStringArrayListExtra("FIELD_KEYS", keys)
                                putStringArrayListExtra("FIELD_VALUES", values)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(serviceIntent)
                            } else {
                                context.startService(serviceIntent)
                            }
                        } else {
                            // Unknown caller -> store number to prompt after call ends
                            prefs.edit()
                                .putString("pending_unknown_number", incomingNumber.trim())
                                .putString("last_unknown_number", incomingNumber.trim())
                                .apply()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        } else if (state == TelephonyManager.EXTRA_STATE_IDLE) {
            context.stopService(Intent(context, FloatingPopupService::class.java))

            val unknownNumber = prefs.getString("pending_unknown_number", null)
            if (!unknownNumber.isNullOrBlank()) {
                prefs.edit().remove("pending_unknown_number").apply()
                showQuickSaveNotification(context, unknownNumber)
            }
        }
    }

    private fun showQuickSaveNotification(context: Context, phoneNumber: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }

        val channelId = "jrweb_unknown_caller"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ثبت سریع شماره ناشناس",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "نمایش اعلان ثبت اطلاعات پس از پایان تماس ناشناس"
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("QUICK_ADD_PHONE", phoneNumber)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            phoneNumber.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_input_add)
            .setContentTitle("تماس ناشناس پایان یافت: ")
            .setContentText("برای ثبت نام، برچسب رنگی و توضیحات این شماره لمس کنید")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_input_add, "ثبت سریع شماره", pendingIntent)
            .build()

        manager.notify(2026, notification)
    }
}
