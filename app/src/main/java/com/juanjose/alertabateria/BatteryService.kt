package com.juanjose.alertabateria

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class BatteryService : Service(), TextToSpeech.OnInitListener {

    private val channelId = "alerta_bateria_channel"
    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var receiverRegistered = false
    private var alertedLow = false
    private var alertedFull = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return

            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return
            val percentage = (level * 100) / scale

            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0

            // Alerta de batería baja: 20 % o menos y sin cargador.
            if (percentage <= 20 && !isCharging && !alertedLow) {
                alertedLow = true
                alertedFull = false
                triggerAlert(
                    "Batería baja al $percentage %",
                    "Conecta el cargador para evitar que se apague.",
                    "Atención, tu batería está al $percentage por ciento. Conecta el cargador."
                )
            } else if (percentage > 25) {
                alertedLow = false
            }

            // Alerta de carga completa: 100 % y conectado al cargador.
            if (percentage >= 100 && isCharging && !alertedFull) {
                alertedFull = true
                alertedLow = false
                triggerAlert(
                    "Carga completa al 100 %",
                    "Ya puedes desconectar el cargador.",
                    "Tu celular ya cargó al cien por ciento. Puedes desconectarlo."
                )
            } else if (percentage < 95) {
                alertedFull = false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("battery_alerts", MODE_PRIVATE)
            .edit().putBoolean("service_active", true).apply()

        tts = TextToSpeech(this, this)
        createNotificationChannel()
        startForeground(1, buildNotification("Vigilando batería: alerta al 20 % y al 100 %."))

        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("es", "CO")
        }
    }

    private fun triggerAlert(title: String, message: String, speech: String) {
        getSharedPreferences("battery_alerts", MODE_PRIVATE)
            .edit()
            .putString("last_alert", title)
            .putLong("last_alert_time", System.currentTimeMillis())
            .apply()

        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(2, buildNotification("$title. $message"))

        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone?.stop()
            ringtone = RingtoneManager.getRingtone(applicationContext, alarmUri)
            ringtone?.play()
        } catch (error: Exception) {
            error.printStackTrace()
        }

        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 500, 300, 500, 300, 700),
                    -1
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(1500)
        }

        tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "bateria_alerta")
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, channelId)
            .setContentTitle("Alerta de Batería")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Alertas de Batería",
                NotificationManager.IMPORTANCE_HIGH
            )
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver)
            } catch (error: IllegalArgumentException) {
                error.printStackTrace()
            }
            receiverRegistered = false
        }

        getSharedPreferences("battery_alerts", MODE_PRIVATE)
            .edit().putBoolean("service_active", false).apply()

        ringtone?.stop()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
