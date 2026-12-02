package com.phonecheck.pro

import android.app.Activity
import android.app.Dialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.*
import android.view.*
import android.widget.*
import java.io.File
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private val sensorViews = mutableMapOf<Int, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        showHome()
    }

    private fun showHome() {
        sensorViews.clear()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF2F4F7.toInt()) }
        page.addView(TextView(this).apply {
            text = "PhoneCheck Pro\nДиагностика телефона перед покупкой"
            textSize = 21f; setTextColor(Color.WHITE); setPadding(20, 22, 20, 22); setBackgroundColor(0xFF101C33.toInt())
        })
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14, 8, 14, 22) }
        scroll.addView(body); page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        section(body, "Информация об устройстве")
        listOf(
            "Производитель" to Build.MANUFACTURER,
            "Модель" to Build.MODEL,
            "Устройство" to Build.DEVICE,
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "ABI процессора" to Build.SUPPORTED_ABIS.joinToString(),
            "Доступные ядра CPU" to Runtime.getRuntime().availableProcessors().toString(),
            "Разрешение экрана" to "${resources.displayMetrics.widthPixels} × ${resources.displayMetrics.heightPixels} px",
            "Плотность экрана" to "${resources.displayMetrics.densityDpi} dpi"
        ).forEach { item(body, it.first, it.second) }

        section(body, "Аккумулятор")
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
            val voltage = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            val health = when (battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Android сообщает: хорошее"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Перегрев"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Неисправность"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Перенапряжение"
                BatteryManager.BATTERY_HEALTH_COLD -> "Слишком низкая температура"
                else -> "Нет точных данных"
            }
            item(body, "Уровень заряда", if (level >= 0) "${level * 100 / scale}%" else "Нет данных")
            item(body, "Температура", if (temp >= 0) String.format(Locale.US, "%.1f °C", temp / 10f) else "Нет данных")
            item(body, "Напряжение", if (voltage > 0) "${voltage} mV" else "Нет данных")
            item(body, "Состояние Android", health)
        }
        item(body, "Износ батареи", "Точный процент износа и остаточную ёмкость обычное приложение определить не может. Проверьте нагрев, вздутие и скорость разряда.")

        section(body, "Память")
        val fs = android.os.StatFs(filesDir.path)
        item(body, "Объём раздела данных", "${fs.totalBytes / 1073741824} GB")
        item(body, "Свободно", "${fs.availableBytes / 1073741824} GB")
        item(body, "Примечание", "Это доступное приложению пространство, не SMART-диагностика флеш-памяти.")

        section(body, "Датчики")
        val sensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        item(body, "Найдено датчиков", sensors.size.toString())
        sensors.forEach { sensor ->
            val line = TextView(this).apply { text = "${sensor.name}: ожидаю данные"; textSize = 13f; setPadding(10, 9, 10, 9); setBackgroundColor(Color.WHITE) }
            body.addView(line, lp()); sensorViews[sensor.type] = line
        }
        if (sensors.isEmpty()) item(body, "Датчики", "Не обнаружены")

        section(body, "Экран и сенсорная панель")
        button(body, "Полноэкранный тест экрана") { screenTest() }
        button(body, "Полноэкранный тест сенсора") { touchTest() }
        item(body, "Как проверять", "Экран: нажимайте для смены цветов и ищите точки, пятна и полосы. Сенсор: проведите пальцем по всей сетке, включая углы и края. Все клетки должны быть отмечены.")

        section(body, "Звук и вибрация")
        button(body, "Проверить динамик") { speakerTest() }
        button(body, "Проверить вибрацию") { vibrationTest() }
        item(body, "Микрофон и разговорный динамик", "Проверьте запись голоса и обычный звонок вручную.")

        section(body, "Аппаратные функции")
        val pm = packageManager
        featureItem(body, "Камера", pm, PackageManager.FEATURE_CAMERA_ANY)
        featureItem(body, "Фронтальная камера", pm, PackageManager.FEATURE_CAMERA_FRONT)
        featureItem(body, "Wi-Fi", pm, PackageManager.FEATURE_WIFI)
        featureItem(body, "Bluetooth", pm, PackageManager.FEATURE_BLUETOOTH)
        featureItem(body, "GPS", pm, PackageManager.FEATURE_LOCATION_GPS)
        featureItem(body, "NFC", pm, PackageManager.FEATURE_NFC)
        featureItem(body, "Телефония", pm, PackageManager.FEATURE_TELEPHONY)
        featureItem(body, "Отпечаток пальца", pm, PackageManager.FEATURE_FINGERPRINT)
        val su = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }
        item(body, "Базовые признаки root", if (su || (Build.TAGS ?: "").contains("test-keys")) "Есть подозрительные признаки — нужна дополнительная проверка" else "Известные признаки не найдены")
        item(body, "IMEI", "Введите *#06# в приложении телефона и сверьте IMEI с коробкой/документами. Android ограничивает чтение IMEI обычными приложениями.")

        section(body, "Ручной чек-лист перед покупкой")
        listOf(
            "SIM-карта определяется, звонки проходят", "Мобильный интернет работает",
            "Основная и фронтальная камеры снимают", "Видео со звуком записывается — микрофоны работают",
            "Разговорный динамик и громкая связь работают", "Кнопки питания и громкости нажимаются",
            "USB-разъём передаёт данные и заряжает", "Wi-Fi и Bluetooth подключаются",
            "GPS определяет местоположение", "NFC работает (если предусмотрен моделью)",
            "Отпечаток пальца и разблокировка работают", "Нет аккаунта прежнего владельца и блокировки активации",
            "IMEI совпадает с коробкой/лотком SIM", "Нет трещин, следов влаги, вскрытия и вздутия корпуса"
        ).forEach { label -> body.addView(CheckBox(this).apply { text = label; textSize = 14f; setPadding(8, 7, 8, 7) }, lp()) }

        button(body, "Обновить диагностику") { showHome() }
        button(body, "Поделиться отчётом") { shareReport() }
        setContentView(page)
    }

    private fun featureItem(parent: LinearLayout, title: String, pm: PackageManager, feature: String) {
        item(parent, title, if (pm.hasSystemFeature(feature)) "Оборудование заявлено системой" else "Не обнаружено / не поддерживается")
    }
    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply { text = title; textSize = 17f; setTextColor(0xFF101C33.toInt()); setPadding(2, 18, 2, 8); setTypeface(null, android.graphics.Typeface.BOLD) })
    }
    private fun item(parent: LinearLayout, title: String, value: String) {
        parent.addView(TextView(this).apply { text = "$title\n$value"; textSize = 14f; setTextColor(0xFF243247.toInt()); setPadding(12, 10, 12, 10); setBackgroundColor(Color.WHITE) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 5 })
    }
    private fun button(parent: LinearLayout, title: String, action: () -> Unit) {
        parent.addView(Button(this).apply { text = title; isAllCaps = false; setOnClickListener { action() } }, lp().apply { bottomMargin = 5 })
    }
    private fun lp() = LinearLayout.LayoutParams(-1, -2)
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun makeImmersive(dialog: Dialog) {
        dialog.window?.apply {
            setLayout(-1, -1)
            setBackgroundDrawableResource(android.R.color.black)
            decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        }
    }

    private fun screenTest() {
        val colors = intArrayOf(Color.WHITE, Color.BLACK, Color.RED, Color.GREEN, Color.BLUE, Color.GRAY)
        val names = arrayOf("БЕЛЫЙ", "ЧЁРНЫЙ", "КРАСНЫЙ", "ЗЕЛЁНЫЙ", "СИНИЙ", "СЕРЫЙ")
        var index = 0
        val dialog = Dialog(this)
        val test = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(colors[index])
                p.color = if (index == 0 || index == 3 || index == 5) Color.BLACK else Color.WHITE
                p.textSize = 16f * resources.displayMetrics.density
                p.textAlign = Paint.Align.CENTER
                canvas.drawText("${names[index]}  •  ${index + 1}/${colors.size}", width / 2f, 42f * resources.displayMetrics.density, p)
                p.textSize = 12f * resources.displayMetrics.density
                canvas.drawText("Коснитесь экрана для следующего цвета • Назад — выход", width / 2f, height - 24f * resources.displayMetrics.density, p)
            }
        }
        test.setOnClickListener { index++; if (index >= colors.size) dialog.dismiss() else test.invalidate() }
        dialog.setContentView(test)
        dialog.setOnShowListener { makeImmersive(dialog) }
        dialog.show()
        makeImmersive(dialog)
    }

    private fun touchTest() {
        val dialog = Dialog(this)
        val test = object : View(this) {
            private val path = Path()
            private val density = resources.displayMetrics.density
            private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; strokeWidth = 5f * density; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66808080; style = Paint.Style.STROKE; strokeWidth = 1f }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5534A853; style = Paint.Style.FILL }
            private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 14f * density }
            private val rows = 14
            private val cols = 8
            private val visited = mutableSetOf<Int>()
            private var lastX = 0f
            private var lastY = 0f
            private fun mark(x: Float, y: Float) {
                val top = 62f * density
                if (y < top || width == 0 || height <= top) return
                val c = (x / width * cols).toInt().coerceIn(0, cols - 1)
                val r = ((y - top) / (height - top) * rows).toInt().coerceIn(0, rows - 1)
                visited.add(r * cols + c)
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.WHITE)
                val top = 62f * density
                val cellW = width.toFloat() / cols
                val cellH = (height - top) / rows
                for (r in 0 until rows) for (c in 0 until cols) {
                    val n = r * cols + c
                    val x = c * cellW; val y = top + r * cellH
                    if (n in visited) canvas.drawRect(x, y, x + cellW, y + cellH, fill)
                    canvas.drawRect(x, y, x + cellW, y + cellH, grid)
                }
                canvas.drawPath(path, line)
                canvas.drawRect(0f, 0f, width.toFloat(), top, Paint().apply { color = 0xFFE8EEF7.toInt() })
                label.textAlign = Paint.Align.LEFT
                canvas.drawText("Проведите пальцем по всей сетке", 12f * density, 23f * density, label)
                canvas.drawText("Покрытие: ${visited.size * 100 / (rows * cols)}% • ${visited.size}/${rows * cols}", 12f * density, 47f * density, label)
                label.textAlign = Paint.Align.RIGHT
                canvas.drawText("НАЗАД", width - 12f * density, 23f * density, label)
            }
            override fun onTouchEvent(e: MotionEvent): Boolean {
                val x = e.x; val y = e.y
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (y < 62f * density && x > width * 0.72f) { dialog.dismiss(); return true }
                        path.moveTo(x, y); mark(x, y); lastX = x; lastY = y
                    }
                    MotionEvent.ACTION_MOVE -> {
                        for (pointer in 0 until e.pointerCount) {
                            val nx = e.getX(pointer); val ny = e.getY(pointer)
                            val distance = hypot((nx - lastX).toDouble(), (ny - lastY).toDouble())
                            val stepSize = max(1.0, minOf(width / cols, max(1, height / rows)) / 3.0)
                            val steps = max(1, (distance / stepSize).toInt())
                            for (i in 1..steps) {
                                val t = i.toFloat() / steps
                                val px = lastX + (nx - lastX) * t
                                val py = lastY + (ny - lastY) * t
                                path.lineTo(px, py); mark(px, py)
                            }
                            lastX = nx; lastY = ny
                        }
                    }
                }
                invalidate()
                return true
            }
        }
        dialog.setContentView(test)
        dialog.setOnShowListener { makeImmersive(dialog) }
        dialog.show()
        makeImmersive(dialog)
    }

    private fun speakerTest() {
        try {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 90)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 1200)
            Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 1400)
        } catch (_: Exception) { toast("Не удалось запустить звуковой тест") }
    }
    private fun vibrationTest() {
        val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
        if (!v.hasVibrator()) { toast("Вибромотор не обнаружен"); return }
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180, 100, 350), -1))
        else @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 180, 100, 180, 100, 350), -1)
    }
    private fun shareReport() {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val text = "PhoneCheck Pro — отчёт\nУстройство: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE}\nЗаряд: ${if (level >= 0) "$level%" else "нет данных"}\n\nПроверьте вручную: экран/сенсор, камеры, микрофон, динамики, SIM/звонки, интернет, USB, кнопки, биометрию, GPS, NFC, аккаунты и IMEI.\nПриложение не является сертифицированным диагностическим оборудованием."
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
    override fun onPause() { super.onPause(); if (::sensorManager.isInitialized) sensorManager.unregisterListener(this) }
}
