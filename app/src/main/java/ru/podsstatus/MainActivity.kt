package ru.podsstatus

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 11, 14)
    private val panel = Color.rgb(25, 27, 33)
    private val silver = Color.rgb(220, 224, 232)
    private val muted = Color.rgb(143, 151, 165)
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private lateinit var scanButton: Button
    private var scanner: BluetoothLeScanner? = null
    private var scanning = false
    private val found = linkedMapOf<String, String>()
    private val requestCode = 501

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 20)
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "PODS  /  STATUS"
            textSize = 12f; letterSpacing = .24f; setTextColor(muted)
        })
        root.addView(TextView(this).apply {
            text = "AirPods monitor"
            textSize = 28f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(silver); setPadding(0, 12, 0, 4)
        })
        root.addView(TextView(this).apply {
            text = "Диагностика Bluetooth-сигнала"
            textSize = 14f; setTextColor(muted); setPadding(0, 0, 0, 22)
        })
        status = TextView(this).apply {
            text = "Готов к поиску"
            textSize = 15f; setTextColor(silver); setPadding(16, 16, 16, 16)
            background = rounded(panel, 18f)
        }
        root.addView(status)
        scanButton = Button(this).apply {
            text = "НАЙТИ AIRPODS"
            setOnClickListener { if (scanning) stopScan() else requestAndStart() }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14; bottomMargin = 18 })
        root.addView(TextView(this).apply {
            text = "НАЙДЕННЫЕ УСТРОЙСТВА"
            textSize = 11f; letterSpacing = .16f; setTextColor(muted); setPadding(2, 0, 0, 10)
        })
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Важно: пока это диагностическая сборка. Она проверяет, видит ли телефон рекламные BLE-пакеты Apple. Заряд не показывается, пока не подтверждён формат пакетов именно твоей модели."
            textSize = 12f; setTextColor(muted); setPadding(2, 16, 2, 0)
        })
        setContentView(root)
        addCard("Ожидание", "Нажми «Найти AirPods», оставив наушники рядом с телефоном.")
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
    }

    private fun addCard(title: String, detail: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16, 14, 16, 14)
            background = rounded(panel, 16f)
        }
        card.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(silver)
        })
        card.addView(TextView(this).apply {
            text = detail; textSize = 12f; setTextColor(muted); setPadding(0, 7, 0, 0)
        })
        results.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
    }

    private fun requestAndStart() {
        val permissions = if (Build.VERSION.SDK_INT >= 31) arrayOf(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT
        ) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), requestCode) else startScan()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startScan()
        else status.text = "Нужны разрешения Bluetooth для поиска."
    }

    private fun startScan() {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter
        if (adapter == null || !adapter.isEnabled) {
            status.text = "Включи Bluetooth и повтори поиск."
            return
        }
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) { status.text = "BLE-сканер недоступен."; return }
        found.clear(); results.removeAllViews()
        scanning = true
        scanButton.text = "ОСТАНОВИТЬ ПОИСК"
        status.text = "Ищем BLE-устройства рядом… Оставь кейс открытым."
        try {
            scanner?.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        } catch (e: SecurityException) {
            status.text = "Нет разрешения на Bluetooth: ${e.message}"
            scanning = false
        }
        status.postDelayed({
            if (scanning) {
                stopScan()
                if (found.isEmpty()) addCard("Ничего не обнаружено", "Открой кейс рядом с телефоном, вынь один наушник и повтори. Проверь разрешение «Устройства поблизости».")
            }
        }, 18000)
    }

    private fun stopScan() {
        try { scanner?.stopScan(callback) } catch (_: Exception) {}
        scanning = false
        scanButton.text = "НАЙТИ AIRPODS"
        status.text = "Поиск завершён · устройств: ${found.size}"
    }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val record = result.scanRecord ?: return
            val apple = record.manufacturerSpecificData.get(0x004C)
            if (apple == null) return
            val address = result.device.address ?: "unknown"
            val bytes = apple.joinToString(" ") { "%02X".format(it) }
            val name = try { result.device.name ?: record.deviceName ?: "Apple BLE device" } catch (_: SecurityException) { "Apple BLE device" }
            val line = "RSSI ${result.rssi} dBm · Apple ID 0x004C\nManufacturer data: $bytes\nВремя: ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}"
            val key = "$address/$bytes"
            if (!found.containsKey(key)) {
                found[key] = line
                runOnUiThread {
                    if (found.size == 1) results.removeAllViews()
                    addCard(name, line)
                    status.text = "Обнаружен Apple BLE-пакет · всего ${found.size}"
                }
            }
        }
        override fun onScanFailed(errorCode: Int) {
            runOnUiThread { status.text = "Ошибка BLE-сканирования: $errorCode"; stopScan() }
        }
    }

    override fun onDestroy() {
        stopScan()
        super.onDestroy()
    }
}
