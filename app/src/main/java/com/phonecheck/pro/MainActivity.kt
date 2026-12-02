package com.phonecheck.pro

import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.*
import android.view.View
import android.widget.*
import java.io.File
import java.util.Locale

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private val sensorViews = mutableMapOf<Int, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        showHome()
    }

    private fun showHome() {
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF2F4F7.toInt()) }
        page.addView(TextView(this).apply {
            text = "PhoneCheck Pro\nДиагностика телефона перед покупкой"
            textSize = 22f; setTextColor(Color.WHITE); setPadding(20, 24, 20, 24)
            setBackgroundColor(0xFF101C33.toInt())
        })
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14, 10, 14, 20) }
        scroll.addView(body); page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        section(body, "Информация об устройстве")
        listOf(
            "Модель" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Устройство" to Build.DEVICE,
            "ABI процессора" to Build.SUPPORTED_ABIS.joinToString(),
            "Доступные ядра CPU" to Runtime.getRuntime().availableProcessors().toString(),
            "Разрешение экрана" to "${resources.displayMetrics.widthPixels} × ${resources.displayMetrics.heightPixels}"
        ).forEach { item(body, it.first, it.second) }

        section(body, "Аккумулятор")
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
            val health = when (battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Хорошее"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Перегрев"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Неисправность"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Перенапряжение"
                else -> "Неизвестно"
            }
            item(body, "Уровень заряда", if (level >= 0) "${level * 100 / scale}%" else "Нет данных")
            item(body, "Температура", if (temp >= 0) String.format(Locale.US, "%.1f °C", temp / 10f) else "Нет данных")
            item(body, "Состояние от Android", health)
        }
        item(body, "Износ аккумулятора", "Точный процент износа не предоставляется универсально. Проверяйте скорость разряда, нагрев и вздутие.")

        section(body, "Память и накопитель")
        val fs = android.os.StatFs(filesDir.path)
        item(body, "Объём раздела данных", "${fs.totalBytes / 1073741824} GB")
        item(body, "Свободно в разделе данных", "${fs.availableBytes / 1073741824} GB")
        item(body, "Ограничение", "Это доступное приложению пространство, а не SMART-диагностика флеш-памяти.")

        section(body, "Датчики")
        sensorManager.getSensorList(Sensor.TYPE_ALL).forEach { sensor ->
            val line = TextView(this).apply {
                text = "${sensor.name}: ожидаю данные"; textSize = 13f
                setPadding(10, 9, 10, 9); setBackgroundColor(Color.WHITE)
            }
            body.addView(line, lp()); sensorViews[sensor.type] = line
        }
        if (sensorViews.isEmpty()) item(body, "Датчики", "Не обнаружены")
        section(body, "Экран и сенсор")
        button(body, "Запустить тест цветов экрана") { screenTest() }
        button(body, "Запустить тест сенсорной поверхности") { touchTest() }
        item(body, "Проверка", "Ищите пятна, полосы, выгорание, битые пиксели и пропуски касаний.")

        section(body, "Звук и вибрация")
        button(body, "Проверить динамик") {
            android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 90)
                .startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 1000)
        }
        button(body, "Проверить вибрацию") {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
                else @Suppress("DEPRECATION") v.vibrate(450)
            } else toast("Вибромотор не обнаружен")
        }

        section(body, "Связь и безопасность")
        val pm = packageManager
        item(body, "Wi-Fi", if (pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) "Оборудование обнаружено" else "Не обнаружено")
        item(body, "Bluetooth", if (pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) "Оборудование обнаружено" else "Не обнаружено")
        item(body, "GPS", if (pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)) "Оборудование обнаружено" else "Не обнаружено")
        item(body, "NFC", if (pm.hasSystemFeature(PackageManager.FEATURE_NFC)) "Оборудование обнаружено" else "Не обнаружено")
        item(body, "Телефония", if (pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) "Поддерживается" else "Не обнаружена")
        val su = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }
        item(body, "Базовые признаки root", if (su || (Build.TAGS ?: "").contains("test-keys")) "Есть подозрительные признаки — нужна проверка" else "Известные признаки не найдены")
        item(body, "IMEI", "Наберите *#06# вручную. Android ограничивает чтение IMEI обычными приложениями.")

        section(body, "Обязательная ручная проверка перед покупкой")
        item(body, "Чек-лист", "SIM и звонки; мобильный интернет; камеры; микрофон; USB и зарядка; кнопки; отпечаток; GPS; NFC; аккаунты Google/Samsung/Xiaomi; блокировка активации; IMEI на коробке и в телефоне; следы вскрытия и влаги.")

        button(body, "Обновить диагностику") { showHome() }
        button(body, "Поделиться отчётом") { shareReport() }
        setContentView(page)
    }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title; textSize = 17f; setTextColor(0xFF101C33.toInt())
            setPadding(2, 18, 2, 8); setTypeface(null, android.graphics.Typeface.BOLD)
        })
    }
    private fun item(parent: LinearLayout, title: String, value: String) {
        parent.addView(TextView(this).apply {
            text = "$title\n$value"; textSize = 14f; setTextColor(0xFF243247.toInt())
            setPadding(12, 10, 12, 10); setBackgroundColor(Color.WHITE)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 5 })
    }
    private fun button(parent: LinearLayout, title: String, action: () -> Unit) {
        parent.addView(Button(this).apply { text = title; isAllCaps = false; setOnClickListener { action() } }, lp())
    }
    private fun lp() = LinearLayout.LayoutParams(-1, -2)
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun screenTest() {
        val colors = intArrayOf(Color.WHITE, Color.BLACK, Color.RED, Color.GREEN, Color.BLUE, Color.GRAY)
        var index = 0
        val view = View(this).apply { setBackgroundColor(colors[0]) }
        val dialog = android.app.Dialog(this)
        view.setOnClickListener { index++; if (index >= colors.size) dialog.dismiss() else view.setBackgroundColor(colors[index]) }
        dialog.setContentView(view); dialog.show(); dialog.window?.setLayout(-1, -1)
    }
    private fun touchTest() {
        val draw = object : View(this) {
            private val paint = android.graphics.Paint().apply { color = Color.RED; strokeWidth = 7f; style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
            private val path = android.graphics.Path()
            override fun onDraw(canvas: android.graphics.Canvas) { canvas.drawColor(Color.WHITE); canvas.drawPath(path, paint) }
            override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                if (event.action == android.view.MotionEvent.ACTION_DOWN) path.moveTo(event.x, event.y)
                if (event.action == android.view.MotionEvent.ACTION_MOVE) path.lineTo(event.x, event.y)
                invalidate(); return true
            }
        }
        android.app.AlertDialog.Builder(this).setTitle("Проведите пальцем по всей площади").setView(draw).setPositiveButton("Готово", null).show()
    }
    private fun shareReport() {
        val text = "PhoneCheck Pro\n${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE}\nПроверьте камеры, микрофон, SIM, мобильную сеть, USB, кнопки, биометрию, GPS, NFC и аккаунты вручную."
        val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
        startActivity(Intent.createChooser(intent, "Отправить отчёт"))
    }
    override fun onSensorChanged(event: SensorEvent) {
        sensorViews[event.sensor.type]?.text = "${event.sensor.name}: " + event.values.joinToString { String.format(Locale.US, "%.2f", it) }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onResume() {
        super.onResume()
        if (::sensorManager.isInitialized) sensorManager.getSensorList(Sensor.TYPE_ALL).forEach { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }
    override fun onPause() { super.onPause(); sensorManager.unregisterListener(this) }
}
