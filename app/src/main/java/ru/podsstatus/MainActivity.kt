package ru.podsstatus

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
    private val appleCandidates = linkedMapOf<String, String>()
    private val requestCode = 501
    private val connectedAddresses = mutableSetOf<String>()
    private val profileProxies = mutableMapOf<Int, BluetoothProfile>()
    private val requestedProfiles = mutableSetOf<Int>()
    private var receiverRegistered = false

    private val connectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED ||
                intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED ||
                intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                refreshPairedDevices()
            }
        }
    }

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
            text = "Мониторинг AirPods по Bluetooth"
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
            text = "СОСТОЯНИЕ AIRPODS"
            textSize = 11f; letterSpacing = .16f; setTextColor(muted); setPadding(2, 0, 0, 10)
        })
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "Публичные BLE-данные Apple дают заряд шагом 10%. Точные проценты (1%) доступны после получения ключа шифрования AirPods."
            textSize = 12f; setTextColor(muted); setPadding(2, 16, 2, 0)
        })
        setContentView(root)
        addCard("Ожидаем AirPods", "Подключи наушники к телефону. Приложение будет проверять сопряжённые устройства.")
        registerConnectionReceiver()
        requestAndRefreshProfiles()
    }

    override fun onResume() {
        super.onResume()
        refreshPairedDevices()
        requestAndRefreshProfiles()
    }

    private fun requestAndRefreshProfiles() {
        try {
            if (Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
            if (!adapter.isEnabled) return
            listOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP).forEach { profileId ->
                if (requestedProfiles.add(profileId)) {
                    val accepted = adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                            profileProxies[profile] = proxy
                            refreshConnectedDevices()
                        }
                        override fun onServiceDisconnected(profile: Int) {
                            profileProxies.remove(profile)
                            refreshConnectedDevices()
                        }
                    }, profileId)
                    if (!accepted) requestedProfiles.remove(profileId)
                }
            }
            refreshConnectedDevices()
            refreshPairedDevices()
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun refreshConnectedDevices() {
        try {
            connectedAddresses.clear()
            profileProxies.values.forEach { proxy ->
                proxy.connectedDevices.forEach { connectedAddresses.add(it.address) }
            }
            refreshPairedDevices()
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun registerConnectionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(connectionReceiver, filter, RECEIVER_NOT_EXPORTED)
            else registerReceiver(connectionReceiver, filter)
            receiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun refreshPairedDevices() {
        try {
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
            if (!adapter.isEnabled) return
            val airpods = adapter.bondedDevices.filter {
                val n = (it.name ?: "").lowercase()
                n.contains("airpods")
            }
            runOnUiThread {
                if (airpods.isNotEmpty()) {
                    results.removeAllViews()
                    airpods.forEach { device ->
                        val connected = device.address in connectedAddresses
                        val batteryText = ""
                        addCard(
                            if (connected) " ${device.name ?: "AirPods"} · ПОДКЛЮЧЕНЫ" else " ${device.name ?: "AirPods"} · СОПРЯЖЕНЫ",
                            (if (connected) "Телефон видит активное Bluetooth-подключение." else "Устройство сохранено в сопряжённых, но сейчас не подключено.") + batteryText + "\\nЗаряд левого/правого наушника и кейса может приходить отдельно через BLE."
                        )
                    }
                    status.text = "Сопряжённые AirPods: ${airpods.size} · обновлено"
                }
            }
        } catch (_: SecurityException) {
            runOnUiThread { status.text = "Разреши доступ к устройствам поблизости." }
        } catch (_: Exception) {}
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
            text = title; textSize = 16f; setTextColor(silver)
        })
        card.addView(TextView(this).apply {
            text = detail; textSize = 13f; setTextColor(muted); setPadding(0, 7, 0, 0)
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
        else status.text = "Нужны разрешения «Устройства поблизости» и местоположение. Разреши их в настройках приложения."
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
        refreshPairedDevices()
        found.clear()
        appleCandidates.clear()
        results.removeAllViews()
        scanning = true
        scanButton.text = "ОСТАНОВИТЬ ПОИСК"
        status.text = "Ищем рекламные пакеты AirPods…"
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
            if (appleCandidates.isEmpty()) {
                addCard("AirPods не обнаружены", "Открой крышку кейса и повтори сканирование рядом с телефоном.")
            }
        }, 30000)
    }

    private fun stopScan() {
        try { scanner?.stopScan(callback) } catch (_: Exception) {}
        scanning = false
        scanButton.text = "СКАНИРОВАТЬ BLE"
        status.text = if (appleCandidates.isEmpty()) {
            "Поиск завершён · AirPods не найдены"
        } else {
            "Поиск завершён · пакетов AirPods: ${appleCandidates.size}"
        }
    }

    private fun batteryLabel(nibble: Int): String =
        if (nibble == 15) "—" else "${if (nibble >= 10) 100 else nibble * 10}%"

    private fun decodeAirPods(data: ByteArray): String? {
        // Manufacturer data begins with Continuity type/length (07 19), followed by the
        // 25-byte Proximity message. Layout cross-checked against CAPod AirPodsGen5 fixtures.
        if (data.size < 27 || (data[0].toInt() and 0xFF) != 0x07 || (data[1].toInt() and 0xFF) != 0x19) return null
        val prefix = data[2].toInt() and 0xFF
        val model = ((data[3].toInt() and 0xFF) shl 8) or (data[4].toInt() and 0xFF)
        if (model != 0x3620 && model != 0x3020) return null
        if (prefix != 0x01) {
            return "AirPods 5 найдены. Служебный пакет; ожидаем пакет состояния."
        }

        val state = data[5].toInt() and 0xFF
        val pods = data[6].toInt() and 0xFF
        val flagsAndCase = data[7].toInt() and 0xFF
        val flags = (flagsAndCase ushr 4) and 0x0F
        val caseNibble = flagsAndCase and 0x0F
        val lidRaw = data[8].toInt() and 0xFF

        // CAPod: left/right nibbles and charging bits swap with the primary microphone bit.
        val flipped = (state and 0x20) == 0
        val leftNibble = if (flipped) (pods ushr 4) and 0x0F else pods and 0x0F
        val rightNibble = if (flipped) pods and 0x0F else (pods ushr 4) and 0x0F
        val leftCharging = (flags and (if (flipped) 0x02 else 0x01)) != 0
        val rightCharging = (flags and (if (flipped) 0x01 else 0x02)) != 0
        val caseCharging = (flags and 0x04) != 0

        val thisPodInCase = (state and 0x40) != 0
        val onePodInCase = (state and 0x10) != 0
        val bothPodsInCase = (state and 0x04) != 0
        val hasCaseContext = thisPodInCase || onePodInCase || bothPodsInCase
        val lidReliable = thisPodInCase || bothPodsInCase
        val lidText = when {
            !hasCaseContext -> "вне кейса"
            !lidReliable -> "неизвестно"
            (lidRaw and 0x08) == 0 -> "открыта"
            else -> "закрыта"
        }

        return buildString {
            append("${if (model == 0x3020) "AirPods 5 Wireless Case" else "AirPods 5 USB-C Case"} · публичные данные (шаг 10%)\\n")
            append("Левый: ${batteryLabel(leftNibble)}${if (leftCharging) " · заряжается" else ""}\\n")
            append("Правый: ${batteryLabel(rightNibble)}${if (rightCharging) " · заряжается" else ""}\\n")
            append("Кейс: ${batteryLabel(caseNibble)}${if (caseCharging) " · заряжается" else ""}\\n")
            append("Крышка: ${lidText}\\n")
            append("Точность 1%: требуется ключ шифрования")
        }
    }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val record = result.scanRecord ?: return
            val manufacturer = record.manufacturerSpecificData ?: return
            val data = manufacturer.get(0x004C) ?: return
            val decoded = decodeAirPods(data) ?: return
            val address = try { result.device.address ?: "unknown" } catch (_: SecurityException) { "unknown" }
            val rssi = result.rssi
            runOnUiThread {
                appleCandidates[address] = decoded
                results.removeAllViews()
                appleCandidates.values.distinct().forEach { addCard(" Apple · AirPods 5", it) }
                status.text = if (decoded.contains("служебный пакет")) {
                    "AirPods 5 обнаружены · ожидаем пакет с зарядом"
                } else {
                    "AirPods 5 обнаружены · сигнал ${rssi} dBm"
                }
            }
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
        try {
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
            profileProxies.forEach { (profile, proxy) -> adapter.closeProfileProxy(profile, proxy) }
            profileProxies.clear()
        } catch (_: Exception) {}
        try { if (receiverRegistered) unregisterReceiver(connectionReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
