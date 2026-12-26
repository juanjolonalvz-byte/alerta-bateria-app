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

    private val CHANNEL_ID = "alerta_bateria_channel"
    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var alertedLow = false
    private var alertedFull = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return

            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = (level * 100) / scale

            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            // Alerta de batería baja (<= 20% y no está cargando)
            if (pct <= 20 && !isCharging && !alertedLow) {
                alertedLow = true
                alertedFull = false
                triggerAlert(
                    "¡Batería al $pct%!",
                    "Pon a cargar el celular ahora mismo.",
                    "Atención, tu batería está al $pct por ciento. Pon a cargar el celular."
                )
            } else if (pct > 25) {
                alertedLow = false
            }

            // Alerta de carga completa (100% y conectado)
            if (pct >= 100 && isCharging && !alertedFull) {
                alertedFull = true
                alertedLow = false
                triggerAlert(
                    "¡Carga completa (100%)!",
                    "Ya puedes desconectar el cargador.",
                    "Tu celular ya cargó al cien por ciento. Puedes desconectarlo."
                )
            } else if (pct < 95) {
                alertedFull = false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        createNotificationChannel()
        val notification = buildNotification("Vigilando batería (20% y 100%)...")
        startForeground(1, notification)
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("es", "CO")
        }
    }

    private fun triggerAlert(title: String, message: String, speech: String) {
        // 1. Notificación llamativa
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(2, buildNotification("$title - $message"))

        // 2. Sonido de alarma del celular
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(applicationContext, alarmUri)
            ringtone?.play()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 3. Vibración fuerte
        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 300, 700), -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(1500)
        }

        // 4. Voz en español
        tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "bateria_alerta")
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Alerta de Batería")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alertas de Batería",
                NotificationManager.IMPORTANCE_HIGH
            )
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(batteryReceiver)
        ringtone?.stop()
        tts?.stop()
        tts?.shutdown()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
