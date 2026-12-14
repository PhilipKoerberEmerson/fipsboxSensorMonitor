package com.example.myapplication

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.TextUtils
import java.util.Locale
import android.os.Build
import android.graphics.Canvas
import android.graphics.Paint
import android.content.Context
import kotlin.math.abs
import kotlin.math.max

class MainActivity : Activity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var sensors: List<Sensor>
    private lateinit var container: LinearLayout
    private lateinit var scrollView: ScrollView

    private val sensorValues = mutableMapOf<Sensor, FloatArray>()
    private val valueViews = mutableMapOf<Sensor, TextView>()

    private var selectedSensor: Sensor? = null
    private var showAllDetails = false

    // Balkendiagramm für den ausgewählten Sensor
    private var sensorBarView: SensorBarView? = null

    private val bgColor = Color.rgb(45, 45, 45)
    private val buttonColor = 0xFF90CAF9.toInt()

    // Hintergrundfarben der Sensoren
    private val colors = listOf(
        0xFFC8E6C9.toInt(),
        0xFFFFE0B2.toInt(),
        0xFFE1BEE7.toInt(),
        0xFFFFCDD2.toInt(),
        0xFFB2DFDB.toInt(),
        0xFFFFF9C4.toInt(),
        0xFFD1C4E9.toInt(),
        0xFFF8BBD0.toInt(),
        0xFFCFD8DC.toInt(),
        0xFFBBDEFB.toInt()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Systemleisten dunkelgrau
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor
        window.isNavigationBarContrastEnforced = false

        // Helle Symbole in Status- und Navigationsleiste


        sensorManager =
            getSystemService(SENSOR_SERVICE) as SensorManager

        sensors = sensorManager.getSensorList(Sensor.TYPE_ALL)

        // Äußeres Layout
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
        }

        // -----------------------------------
        // STATISCHER KOPFBEREICH
        // -----------------------------------

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), 0)
            setBackgroundColor(bgColor)
        }

        val appTitle = createText(
            "fipsboxSensorMonitor",
            24f,
            true
        ).apply {
            setTextColor(Color.WHITE)
        }

        header.addView(appTitle)

        val sensorCount = createText(
            "${Build.MANUFACTURER} ${Build.MODEL} " +
                    "Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}\n" +
                    "${sensors.size} Sensoren gefunden",
            13f
        ).apply {
            setTextColor(Color.LTGRAY)
        }

        header.addView(sensorCount)

        // Abstand von 20 dp
        header.addView(
            View(this),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(20)
            )
        )

        rootLayout.addView(header)

        // -----------------------------------
        // SCROLLBARER INHALT
        // -----------------------------------

        scrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bgColor)
        }

        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(16))
            setBackgroundColor(bgColor)
        }

        scrollView.addView(container)

        rootLayout.addView(
            scrollView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(rootLayout)

        // Weiße Symbole für Uhrzeit, WLAN und Akku
        window.insetsController?.setSystemBarsAppearance(
            0,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        )

        // Systemleisten berücksichtigen
        rootLayout.setOnApplyWindowInsetsListener { view, insets ->

            val bars = insets.getInsets(
                WindowInsets.Type.systemBars()
            )

            view.setPadding(
                0,
                bars.top,
                0,
                bars.bottom
            )

            insets
        }

        showSensorList()
    }

    // -----------------------------------
    // HILFSFUNKTIONEN
    // -----------------------------------

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun background(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(8).toFloat()
        }
    }

    private fun createText(
        textValue: String,
        size: Float,
        bold: Boolean = false
    ): TextView {

        return TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(Color.BLACK)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }

            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun addWithMargin(
        view: View,
        margin: Int
    ) {

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        params.bottomMargin = dp(margin)

        container.addView(view, params)
    }

    private fun resetView() {
        container.removeAllViews()
        valueViews.clear()
        sensorBarView = null
        scrollView.scrollTo(0, 0)
    }

    private fun sensorColor(sensor: Sensor): Int {
        val index = sensors.indexOf(sensor)
        return colors[index.coerceAtLeast(0) % colors.size]
    }

    // -----------------------------------
    // HAUPTÜBERSICHT
    // -----------------------------------

    private fun showSensorList() {

        selectedSensor = null
        showAllDetails = false

        resetView()

        val allButton = createText(
            "☰  Alle Sensoren  ›",
            18f,
            true
        ).apply {

            setPadding(
                dp(16),
                dp(12),
                dp(16),
                dp(12)
            )

            background = background(buttonColor)

            setOnClickListener {
                showAllSensors()
            }
        }

        addWithMargin(allButton, 12)

        sensors.forEach { sensor ->

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL

                setPadding(
                    dp(8),
                    dp(7),
                    dp(8),
                    dp(7)
                )

                background = background(sensorColor(sensor))
            }

            val name = createText(
                sensor.name,
                12f,
                true
            ).apply {

                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            row.addView(
                name,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            val value = createText(
                "...",
                12f
            ).apply {

                gravity =
                    Gravity.END or Gravity.CENTER_VERTICAL

                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            row.addView(
                value,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            valueViews[sensor] = value

            row.setOnClickListener {
                showSingleSensor(sensor)
            }

            addWithMargin(row, 4)
        }

        refreshValues()
    }

    // -----------------------------------
    // EINZELNER SENSOR
    // -----------------------------------

    private fun showSingleSensor(sensor: Sensor) {

        selectedSensor = sensor
        showAllDetails = false

        resetView()
        addBackButton()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(16),
                dp(16),
                dp(16),
                dp(16)
            )

            background = background(sensorColor(sensor))
        }

        val title = createText(
            sensor.name,
            22f,
            true
        )

        card.addView(title)

        val details = createText(
            sensorDetails(sensor),
            14f
        ).apply {
            setPadding(0, dp(12), 0, dp(12))
        }

        card.addView(details)

        val values = createText(
            "Warte auf Messwerte...",
            18f,
            true
        )

        card.addView(values)

        valueViews[sensor] = values

        // Balkendiagramm hinzufügen
        val bars = SensorBarView(this)

        // Messbereich festlegen
        bars.scale = when (sensor.type) {

            Sensor.TYPE_ACCELEROMETER -> 20f

            Sensor.TYPE_GRAVITY -> 20f

            Sensor.TYPE_LINEAR_ACCELERATION -> 20f

            Sensor.TYPE_GYROSCOPE -> 10f

            Sensor.TYPE_MAGNETIC_FIELD -> 100f

            else -> maxOf(sensor.maximumRange, 1f)
        }

        card.addView(bars)

        sensorBarView = bars


        addWithMargin(card, 12)

        refreshValues()
    }

    // -----------------------------------
    // ALLE SENSOREN
    // -----------------------------------

    private fun showAllSensors() {

        selectedSensor = null
        showAllDetails = true

        resetView()
        addBackButton()

        val title = createText(
            "Alle Sensoren",
            22f,
            true
        ).apply {
            setTextColor(Color.WHITE)
        }

        addWithMargin(title, 12)

        sensors.forEach { sensor ->

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL

                setPadding(
                    dp(12),
                    dp(12),
                    dp(12),
                    dp(12)
                )

                background = background(sensorColor(sensor))
            }

            val name = createText(
                sensor.name,
                17f,
                true
            )

            card.addView(name)

            val details = createText(
                sensorDetails(sensor),
                13f
            ).apply {
                setPadding(0, dp(8), 0, dp(8))
            }

            card.addView(details)

            val values = createText(
                "...",
                15f
            )

            card.addView(values)

            valueViews[sensor] = values

            addWithMargin(card, 6)
        }

        refreshValues()
    }

    // -----------------------------------
    // SENSORDETAILS
    // -----------------------------------

    private fun sensorDetails(sensor: Sensor): String {

        return """
            Hersteller: ${sensor.vendor}
            Typ: ${sensor.type}
            Version: ${sensor.version}
            Auflösung: ${sensor.resolution}
            Max. Bereich: ${sensor.maximumRange}
            Stromverbrauch: ${sensor.power} mA
            Minimales Intervall: ${sensor.minDelay} µs
        """.trimIndent()
    }

    // -----------------------------------
    // ZURÜCK-BUTTON
    // -----------------------------------

    private fun addBackButton() {

        val back = createText(
            "‹  Zurück zur Übersicht",
            18f,
            true
        ).apply {

            setPadding(
                dp(16),
                dp(12),
                dp(16),
                dp(12)
            )

            background = background(buttonColor)

            setOnClickListener {
                showSensorList()
            }
        }

        addWithMargin(back, 12)
    }

    // -----------------------------------
    // MESSWERTE FORMATIEREN
    // -----------------------------------

    private fun formatValues(
        sensor: Sensor,
        detailed: Boolean
    ): String {

        val values = sensorValues[sensor]
            ?: return "Warte..."

        if (!detailed) {

            return values.joinToString(" | ") {
                String.format(
                    Locale.US,
                    "%.2f",
                    it
                )
            }
        }

        return values.mapIndexed { index, value ->

            String.format(
                Locale.US,
                "Wert %d: %.3f",
                index,
                value
            )

        }.joinToString("\n")
    }

    private fun refreshValues() {

        val detailed =
            showAllDetails || selectedSensor != null

        for ((sensor, view) in valueViews) {

            view.text = formatValues(
                sensor,
                detailed
            )
        }
    }

    // -----------------------------------
    // SENSOR-LIFECYCLE
    // -----------------------------------

    override fun onResume() {
        super.onResume()

        for (sensor in sensors) {

            sensorManager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_UI
            )
        }
    }

    override fun onPause() {
        super.onPause()

        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {

        sensorValues[event.sensor] =
            event.values.clone()

        val view = valueViews[event.sensor]

        if (view != null) {

            val detailed =
                showAllDetails || selectedSensor != null

            view.text = formatValues(
                event.sensor,
                detailed
            )
        }
        if (selectedSensor == event.sensor) {
            sensorBarView?.updateValues(event.values)
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int
    ) {
        // Keine Aktion erforderlich
    }

    // -----------------------------------
    // ANDROID-ZURÜCKTASTE
    // -----------------------------------

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {

        if (selectedSensor != null || showAllDetails) {
            showSensorList()
        } else {
            super.onBackPressed()
        }
    }
}

// Neue Klasse für die Balken-Diagramme
class SensorBarView(context: Context) : View(context) {

    private var values = floatArrayOf()

    var scale = 20f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val colors = intArrayOf(
        Color.RED,
        Color.rgb(0, 170, 0),
        Color.BLUE
    )

    fun updateValues(newValues: FloatArray) {
        values = newValues.clone()
        invalidate()
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int
    ) {
        val height = (values.size.coerceAtLeast(1) * 38 *
                resources.displayMetrics.density).toInt()

        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            height
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val centerX = width / 2f
        val rowHeight = 38f * resources.displayMetrics.density
        val barHeight = 16f * resources.displayMetrics.density

        values.forEachIndexed { index, value ->

            val y = index * rowHeight + rowHeight / 2f

            // Hintergrund
            paint.color = Color.LTGRAY

            canvas.drawRect(
                0f,
                y - barHeight / 2,
                width.toFloat(),
                y + barHeight / 2,
                paint
            )

            // Nullpunkt
            paint.color = Color.DKGRAY
            paint.strokeWidth = 2f

            canvas.drawLine(
                centerX,
                y - barHeight,
                centerX,
                y + barHeight,
                paint
            )

            // Balkenlänge
            val normalized =
                (value / max(scale, 0.001f)).coerceIn(-1f, 1f)

            val barWidth = normalized * centerX

            paint.color = colors[index % colors.size]

            canvas.drawRect(
                minOf(centerX, centerX + barWidth),
                y - barHeight / 2,
                maxOf(centerX, centerX + barWidth),
                y + barHeight / 2,
                paint
            )
        }
    }
}
