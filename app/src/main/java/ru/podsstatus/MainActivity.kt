package ru.podsstatus

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.*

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
            text = "Расширенная диагностика Bluetooth"
            textSize = 14f; setTextColor(muted); setPadding(0, 0, 0, 22)
        })
        status = TextView(this).apply {
            text = "Готов к поиску"
            textSize = 15f; setTextColor(silver); setPadding(16, 16, 16, 16)
            background = rounded(panel, 18f)
        }
        root.addView(status)
        scanButton = Button(this).apply {
            text = "СКАНИРОВАТЬ BLE"
            setOnClickListener { if (scanning) stopScan() else requestAndStart() }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14; bottomMargin = 18 })
        root.addView(TextView(this).apply {
            text = "ВСЕ ОБНАРУЖЕННЫЕ УСТРОЙСТВА"
            textSize = 11f; letterSpacing = .16f; setTextColor(muted); setPadding(2, 0, 0, 10)
        })
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Эта версия показывает все BLE-устройства поблизости, а не только Apple. Так мы проверим, работает ли сканирование на телефоне и передают ли AirPods рекламные пакеты."
            textSize = 12f; setTextColor(muted); setPadding(2, 16, 2, 0)
        })
        setContentView(root)
        addCard("Ожидание", "Нажми «Сканировать BLE». Для проверки открой кейс рядом с телефоном.")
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
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), requestCode) else startScan()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startScan()
        else status.text = "Нужны разрешения: Устройства поблизости и точное местоположение. Разреши их в настройках приложения."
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
        found.clear()
        results.removeAllViews()
        scanning = true
        scanButton.text = "ОСТАНОВИТЬ ПОИСК"
        status.text = "Сканируем все BLE-устройства…"
        try {
            scanner?.startScan(null, ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0)
                .build(), callback)
        } catch (e: SecurityException) {
            status.text = "Нет разрешения Bluetooth: ${e.message}"
            scanning = false
            scanButton.text = "СКАНИРОВАТЬ BLE"
            return
        } catch (e: Exception) {
            status.text = "Не удалось запустить сканер: ${e.message}"
            scanning = false
            scanButton.text = "СКАНИРОВАТЬ BLE"
            return
        }
        status.postDelayed({
            if (scanning) stopScan()
            if (found.isEmpty()) addCard("BLE-устройства не найдены", "Проверь, что Bluetooth включён и приложению разрешены «Устройства поблизости». Если список пуст, пришли мне скриншот этого экрана.")
        }, 25000)
    }

    private fun stopScan() {
        try { scanner?.stopScan(callback) } catch (_: Exception) {}
        scanning = false
        scanButton.text = "СКАНИРОВАТЬ BLE"
        status.text = "Поиск завершён · устройств: ${found.size}"
    }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val address = try { result.device.address ?: "unknown-${System.identityHashCode(result)}" }
                catch (_: SecurityException) { "unknown-${System.identityHashCode(result)}" }
            if (found.containsKey(address)) return
            val record = result.scanRecord
            val name = try {
                result.device.name ?: record?.deviceName ?: "BLE-устройство"
            } catch (_: SecurityException) { record?.deviceName ?: "BLE-устройство" }
            val manufacturer = record?.manufacturerSpecificData
            val details = StringBuilder()
            details.append("Адрес: ").append(address)
            details.append("\\nСигнал: ").append(result.rssi).append(" dBm")
            var isApple = false
            if (manufacturer != null && manufacturer.size() > 0) {
                for (i in 0 until manufacturer.size()) {
                    val id = manufacturer.keyAt(i)
                    val data = manufacturer.valueAt(i)
                    if (id == 0x004C) isApple = true
                    val hex = data.joinToString(" ") { "%02X".format(it) }
                    details.append("\\nManufacturer ID 0x").append("%04X".format(id)).append(": ").append(hex)
                }
            } else {
                details.append("\\nManufacturer data: нет")
            }
            val title = if (isApple) " Apple · $name" else name
            val detail = details.toString()
            runOnUiThread {
                if (!found.containsKey(address)) {
                    found[address] = detail
                    addCard(title, detail)
                    status.text = "Найдено BLE-устройств: ${found.size}"
                }
            }
        }

        override fun onBatchScanResults(resultsBatch: MutableList<ScanResult>) {
            for (item in resultsBatch) onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, item)
        }

        override fun onScanFailed(errorCode: Int) {
            runOnUiThread {
                scanning = false
                scanButton.text = "СКАНИРОВАТЬ BLE"
                status.text = "Ошибка BLE-сканирования: код $errorCode"
            }
        }
    }

    override fun onDestroy() {
        stopScan()
        super.onDestroy()
    }
}
