package com.juanjose.alertabateria

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val backgroundColor = Color.rgb(10, 14, 22)
    private val cardColor = Color.rgb(22, 29, 41)
    private val cardAltColor = Color.rgb(27, 35, 48)
    private val primaryText = Color.rgb(245, 247, 250)
    private val secondaryText = Color.rgb(151, 163, 180)
    private val amber = Color.rgb(255, 177, 46)
    private val green = Color.rgb(48, 211, 157)
    private val blue = Color.rgb(93, 164, 255)

    private lateinit var batteryNumber: TextView
    private lateinit var percentSign: TextView
    private lateinit var batteryState: TextView
    private lateinit var serviceBadge: TextView
    private lateinit var lastAlertText: TextView
    private lateinit var lastAlertDate: TextView
    private lateinit var actionButton: TextView
    private lateinit var protectionButton: TextView
    private lateinit var segmentsContainer: LinearLayout

    private var receiverRegistered = false
    private var currentPercent = 0
    private var isCharging = false
    private var isMonitoring = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            renderBattery(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.systemUiVisibility = 0

        requestNotificationPermission()
        buildInterface()
        refreshSavedState()
        refreshLastAlert()
    }

    override fun onResume() {
        super.onResume()
        refreshSavedState()
        refreshProtectionState()

        if (!receiverRegistered) {
            val stickyIntent = ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
            renderBattery(stickyIntent)
        }
    }

    override fun onPause() {
        super.onPause()
        if (receiverRegistered) {
            unregisterReceiver(batteryReceiver)
            receiverRegistered = false
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                101
            )
        }
    }

    private fun buildInterface() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(backgroundColor)
            isFillViewport = true
            clipToPadding = false
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(28))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(this).apply {
            text = "ϟ"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(amber)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            background = rounded(Color.rgb(55, 43, 25), dp(15).toFloat())
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(48), dp(48)))

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brand.addView(label("ALERTA", 11f, secondaryText, true).apply { letterSpacing = 0.18f })
        brand.addView(label("Batería", 21f, primaryText, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))

        serviceBadge = label("●  VIGILANCIA DETENIDA", 9f, secondaryText, true).apply {
            letterSpacing = 0.04f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(cardAltColor, dp(30).toFloat())
        }
        header.addView(serviceBadge)
        content.addView(header)
        addGap(content, 24)

        // Battery card
        val batteryCard = verticalCard(cardColor, 22)
        batteryCard.addView(label("NIVEL DE BATERÍA", 10f, secondaryText, true).apply {
            letterSpacing = 0.15f
        })
        addGap(batteryCard, 8)

        val numberRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        batteryNumber = label("—", 76f, primaryText, true).apply {
            letterSpacing = -0.06f
            includeFontPadding = false
        }
        percentSign = label("%", 27f, amber, true).apply {
            setPadding(dp(5), 0, 0, dp(11))
        }
        numberRow.addView(batteryNumber)
        numberRow.addView(percentSign)
        batteryCard.addView(numberRow)

        segmentsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val segmentParams = LinearLayout.LayoutParams(0, dp(18), 1f).apply {
            marginEnd = dp(3)
        }
        repeat(10) {
            val segment = View(this).apply {
                background = rounded(Color.rgb(52, 62, 77), dp(5).toFloat())
            }
            segmentsContainer.addView(segment, segmentParams)
        }
        batteryCard.addView(segmentsContainer)
        addGap(batteryCard, 7)

        val scaleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scaleRow.addView(label("0", 10f, secondaryText, true), LinearLayout.LayoutParams(0, -2, 1f))
        scaleRow.addView(label("100", 10f, secondaryText, true).apply { gravity = Gravity.END })
        batteryCard.addView(scaleRow)
        addGap(batteryCard, 14)

        batteryState = label("●  Consultando estado de carga…", 12f, green, true)
        batteryCard.addView(batteryState)
        content.addView(batteryCard)
        addGap(content, 22)

        // Last alert
        content.addView(sectionLabel("ÚLTIMA ALERTA"))
        addGap(content, 9)
        val alertCard = verticalCard(cardColor, 17)
        lastAlertText = label("Aún no se ha generado ninguna alerta.", 14f, primaryText, true)
        lastAlertDate = label("Cuando ocurra una alerta, aparecerá aquí.", 11f, secondaryText, false)
        alertCard.addView(lastAlertText)
        addGap(alertCard, 6)
        alertCard.addView(lastAlertDate)
        content.addView(alertCard)
        addGap(content, 22)

        // Alert rules
        content.addView(sectionLabel("AVISOS AUTOMÁTICOS"))
        addGap(content, 9)
        val rulesCard = verticalCard(cardColor, 17)
        rulesCard.addView(ruleRow(amber, "Batería baja", "Al 20 % o menos, sin cargador"))
        addGap(rulesCard, 14)
        rulesCard.addView(ruleRow(green, "Carga completa", "Al 100 %, conectado al cargador"))
        content.addView(rulesCard)
        addGap(content, 22)

        // Alert delivery
        content.addView(sectionLabel("TIPO DE ALERTA"))
        addGap(content, 9)
        val soundCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(cardColor, dp(17).toFloat())
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        val soundIcon = TextView(this).apply {
            text = "♫"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(amber)
            background = rounded(Color.rgb(55, 43, 25), dp(12).toFloat())
        }
        soundCard.addView(soundIcon, LinearLayout.LayoutParams(dp(42), dp(42)))
        val soundText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        soundText.addView(label("Sonido, vibración y voz", 13f, primaryText, true))
        soundText.addView(label("Avisos hablados en español", 11f, secondaryText, false))
        soundCard.addView(soundText)
        content.addView(soundCard)
        addGap(content, 22)

        // Main action
        actionButton = actionText("ACTIVAR VIGILANCIA", amber, Color.rgb(24, 24, 24))
        actionButton.setOnClickListener {
            if (isMonitoring) {
                stopService(Intent(this, BatteryService::class.java))
                getSharedPreferences("battery_alerts", MODE_PRIVATE)
                    .edit().putBoolean("service_active", false).apply()
                isMonitoring = false
                Toast.makeText(this, "Vigilancia detenida", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    ContextCompat.startForegroundService(
                        this,
                        Intent(this, BatteryService::class.java)
                    )
                    getSharedPreferences("battery_alerts", MODE_PRIVATE)
                        .edit().putBoolean("service_active", true).apply()
                    isMonitoring = true
                    Toast.makeText(this, "Vigilancia activada", Toast.LENGTH_SHORT).show()
                } catch (error: Exception) {
                    Toast.makeText(this, "No se pudo iniciar la vigilancia: ${error.message}", Toast.LENGTH_LONG).show()
                }
            }
            updateMonitoringUi()
        }
        content.addView(actionButton, LinearLayout.LayoutParams(-1, dp(54)))
        addGap(content, 10)

        protectionButton = actionText("CONFIGURAR PROTECCIÓN DE BATERÍA", cardAltColor, primaryText)
        protectionButton.textSize = 10f
        protectionButton.setOnClickListener { openBatteryProtectionSettings() }
        content.addView(protectionButton, LinearLayout.LayoutParams(-1, dp(48)))
        addGap(content, 17)

        content.addView(label(
            "Alerta Batería monitorea el nivel de carga mientras la vigilancia está activa.",
            10f,
            secondaryText,
            false
        ).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
        })

        scroll.addView(content)
        setContentView(scroll)
    }

    private fun renderBattery(intent: Intent?) {
        if (intent == null || !::batteryNumber.isInitialized) return

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return

        currentPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0

        batteryNumber.text = currentPercent.toString()
        batteryState.text = if (isCharging) {
            "●  Conectado al cargador"
        } else {
            "●  Funcionando con batería"
        }
        batteryState.setTextColor(if (isCharging) green else secondaryText)

        val filledSegments = (currentPercent / 10).coerceIn(0, 10)
        for (index in 0 until segmentsContainer.childCount) {
            val color = if (index < filledSegments) {
                if (currentPercent <= 20) amber else green
            } else {
                Color.rgb(52, 62, 77)
            }
            segmentsContainer.getChildAt(index).background = rounded(color, dp(5).toFloat())
        }
    }

    private fun refreshSavedState() {
        val prefs = getSharedPreferences("battery_alerts", MODE_PRIVATE)
        isMonitoring = prefs.getBoolean("service_active", false)
        updateMonitoringUi()
    }

    private fun updateMonitoringUi() {
        if (!::serviceBadge.isInitialized || !::actionButton.isInitialized) return
        if (isMonitoring) {
            serviceBadge.text = "●  VIGILANCIA ACTIVA"
            serviceBadge.setTextColor(green)
            actionButton.text = "DETENER VIGILANCIA"
            actionButton.background = rounded(Color.rgb(54, 62, 75), dp(16).toFloat())
            actionButton.setTextColor(primaryText)
        } else {
            serviceBadge.text = "●  VIGILANCIA DETENIDA"
            serviceBadge.setTextColor(secondaryText)
            actionButton.text = "ACTIVAR VIGILANCIA"
            actionButton.background = rounded(amber, dp(16).toFloat())
            actionButton.setTextColor(Color.rgb(24, 24, 24))
        }
    }

    private fun refreshLastAlert() {
        if (!::lastAlertText.isInitialized) return
        val prefs = getSharedPreferences("battery_alerts", MODE_PRIVATE)
        val alert = prefs.getString("last_alert", null)
        val time = prefs.getLong("last_alert_time", 0L)
        if (alert.isNullOrBlank()) {
            lastAlertText.text = "Aún no se ha generado ninguna alerta."
            lastAlertDate.text = "Cuando ocurra una alerta, aparecerá aquí."
        } else {
            lastAlertText.text = alert
            lastAlertDate.text = if (time > 0L) {
                SimpleDateFormat("d 'de' MMMM · h:mm a", Locale("es", "CO")).format(Date(time))
            } else {
                "Alerta registrada"
            }
        }
    }

    private fun refreshProtectionState() {
        if (!::protectionButton.isInitialized) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        protectionButton.text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            powerManager.isIgnoringBatteryOptimizations(packageName)
        ) {
            "PROTECCIÓN DE BATERÍA CONFIGURADA ✓"
        } else {
            "CONFIGURAR PROTECCIÓN DE BATERÍA"
        }
    }

    private fun openBatteryProtectionSettings() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !powerManager.isIgnoringBatteryOptimizations(packageName)
        ) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (error: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        } else {
            Toast.makeText(this, "La protección de batería ya está configurada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun ruleRow(dotColor: Int, title: String, description: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(this).apply {
            background = rounded(dotColor, dp(20).toFloat())
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        texts.addView(label(title, 13f, primaryText, true))
        addGap(texts, 2)
        texts.addView(label(description, 11f, secondaryText, false))
        row.addView(texts)
        return row
    }

    private fun sectionLabel(value: String): TextView =
        label(value, 10f, secondaryText, true).apply { letterSpacing = 0.16f }

    private fun verticalCard(color: Int, radius: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(color, dp(radius).toFloat())
            setPadding(dp(18), dp(17), dp(18), dp(17))
        }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = Typeface.create(
                "sans-serif",
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
        }

    private fun actionText(value: String, backgroundColor: Int, textColor: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = 12f
            gravity = Gravity.CENTER
            letterSpacing = 0.07f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(textColor)
            background = rounded(backgroundColor, dp(16).toFloat())
            isClickable = true
            isFocusable = true
        }

    private fun rounded(color: Int, radius: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }

    private fun addGap(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
