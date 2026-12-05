package id.dsgame.stickdiagnostic

import android.os.Bundle
import android.os.Handler
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.Looper
import android.hardware.usb.UsbManager
import android.content.ContentValues
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI

private val Navy = Color(0xFF080D1D)
private val Panel = Color(0xFF151D35)
private val Purple = Color(0xFFBBA7FF)
private val Muted = Color(0xFF9AA7C5)

class MainActivity : ComponentActivity() {
    private var controllerStatus by mutableStateOf("Belum ada stik terdeteksi")
    private var controllerName by mutableStateOf("-")
    private var activeInputDevice: InputDevice? = null
    private var touchpadStatus by mutableStateOf("Belum ada input touchpad terdeteksi")
    private var touchpadPosition by mutableStateOf("X: - | Y: -")
    private var vibrationStatus by mutableStateOf("Belum diuji")
    private var usbStatus by mutableStateOf("Belum diperiksa")
    private var lastInput by mutableStateOf("Hubungkan stik melalui USB OTG atau Bluetooth")
    private var leftX by mutableFloatStateOf(0f)
    private var leftY by mutableFloatStateOf(0f)
    private var rightX by mutableFloatStateOf(0f)
    private var rightY by mutableFloatStateOf(0f)
    private var l2 by mutableFloatStateOf(0f)
    private var r2 by mutableFloatStateOf(0f)
    private var rawLeftX = 0f
    private var rawLeftY = 0f
    private var rawRightX = 0f
    private var rawRightY = 0f
    private var centerLeftX = 0f
    private var centerLeftY = 0f
    private var centerRightX = 0f
    private var centerRightY = 0f
    private var deadzone by mutableFloatStateOf(0.12f)
    private var leftMaxRadius by mutableFloatStateOf(0f)
    private var rightMaxRadius by mutableFloatStateOf(0f)
    private val leftSectors = mutableStateListOf<Int>()
    private val rightSectors = mutableStateListOf<Int>()
    private val pressedButtons = mutableStateListOf<String>()
    private val observedButtons = mutableStateListOf<String>()
    private val expectedButtons = listOf("CROSS / A", "CIRCLE / B", "SQUARE / X", "TRIANGLE / Y", "L1", "R1", "L2", "R2", "SHARE / SELECT", "OPTIONS / START", "L3", "R3", "DPAD ATAS", "DPAD BAWAH", "DPAD KIRI", "DPAD KANAN", "PS / HOME")
    private var guidedTestActive by mutableStateOf(false)
    private var guidedTestIndex by mutableIntStateOf(0)
    private var calibrationStatus by mutableStateOf("Belum dikalibrasi otomatis")
    private var calibrationSavedStatus by mutableStateOf("Profil kalibrasi belum disimpan")
    private val calibrationHandler = Handler(Looper.getMainLooper())
    private var reportHistory by mutableStateOf("")
    private var controllerCode by mutableStateOf("")
    private var repairNotes by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshConnectedControllers()
        refreshUsbStatus()
        reportHistory = getSharedPreferences("ds_game_reports", MODE_PRIVATE).getString("history", "Belum ada laporan tersimpan") ?: "Belum ada laporan tersimpan"
        val calibrationPrefs = getSharedPreferences("ds_game_calibration", MODE_PRIVATE)
        centerLeftX = calibrationPrefs.getFloat("centerLeftX", 0f)
        centerLeftY = calibrationPrefs.getFloat("centerLeftY", 0f)
        centerRightX = calibrationPrefs.getFloat("centerRightX", 0f)
        centerRightY = calibrationPrefs.getFloat("centerRightY", 0f)
        deadzone = calibrationPrefs.getFloat("deadzone", 0.12f)
        if (calibrationPrefs.getBoolean("saved", false)) calibrationSavedStatus = "Profil kalibrasi tersimpan di aplikasi"
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Color(0xFFFF4568), background = Navy, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Navy) {
                    BoxWithConstraints {
                        val wide = maxWidth >= 760.dp
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (wide) 18.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("🎮  DS GAME", color = Color(0xFFB8C8FF), fontSize = if (wide) 20.sp else 16.sp)
                                    Text("STICK TESTER", color = Color.White, fontSize = if (wide) 34.sp else 25.sp)
                                    Text("DIAGNOSTIC  •  CALIBRATION  •  REPORT", color = Purple, fontSize = 11.sp)
                                    Text("Pastikan stik Anda dalam kondisi terbaik!", color = Color(0xFFFFE45C), fontSize = 12.sp)
                                }
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                    Text("PS4 HEN", color = Color.White, fontSize = 15.sp)
                                    Text("9.00 / 11.00 / 13.02 / 13.52", color = Muted, fontSize = 10.sp)
                                    Text("● Android build tersedia", color = Color(0xFF48F56A), fontSize = 10.sp)
                                }
                            }
                            if (wide) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (1..4).forEach { slot -> SlotCard(slot, slot == 1 && controllerStatus != "Belum ada stik terdeteksi", if (slot == 1) controllerName else "Belum terhubung", Modifier.weight(1f)) }
                                }
                            } else {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (1..2).forEach { slot -> SlotCard(slot, slot == 1 && controllerStatus != "Belum ada stik terdeteksi", if (slot == 1) controllerName else "Belum terhubung", Modifier.weight(1f)) }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (3..4).forEach { slot -> SlotCard(slot, false, "Belum terhubung", Modifier.weight(1f)) }
                                }
                            }
                            if (wide) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.Top) {
                                    Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        NeonCard("🎮  DETAIL PEMERIKSAAN - STIK 1") {
                                            Text(controllerName, color = Color.White, fontSize = 16.sp)
                                            Text(controllerStatus, color = if (controllerStatus == "Belum ada stik terdeteksi") Color(0xFFFFD34E) else Color(0xFF45F36B))
                                            Text("USB: $usbStatus", color = Muted, fontSize = 11.sp)
                                            Text("Input: $lastInput", color = Color.White, fontSize = 12.sp)
                                            Text("Tombol: ${observedButtons.size}/${expectedButtons.size} terdeteksi", color = Color.White)
                                            Text("Sedang ditekan: ${pressedButtons.joinToString(" • ").ifBlank { "Tidak ada" }}", color = Muted, fontSize = 11.sp)
                                            GamepadDiagram(pressedButtons, Modifier.fillMaxWidth())
                                            Text("Belum diuji: ${expectedButtons.filterNot { observedButtons.contains(it) }.joinToString(", ")}", color = Color(0xFFFFD34E), fontSize = 11.sp)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear(); lastInput = "Tes tombol terpandu dimulai" }) { Text("MULAI TES") }
                                                OutlinedButton(onClick = { guidedTestActive = false; guidedTestIndex = 0 }) { Text("HENTIKAN") }
                                            }
                                            Text(if (guidedTestActive) "Tekan: ${expectedButtons.getOrNull(guidedTestIndex)}  •  langkah ${guidedTestIndex + 1}/${expectedButtons.size}" else if (guidedTestIndex >= expectedButtons.size) "Tes terpandu selesai" else "Panduan tes tombol belum dimulai", color = Purple, fontSize = 12.sp)
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            NeonCard("ANALOG KIRI") { AnalogStickPad("KIRI", leftX, leftY); AxisCard("X", leftX); AxisCard("Y", leftY); Text("Drift: ${fmt(hypot(leftX, leftY))}  •  360°: ${leftSectors.size}/36", color = Color.White, fontSize = 11.sp) }
                                            NeonCard("ANALOG KANAN") { AnalogStickPad("KANAN", rightX, rightY); AxisCard("X", rightX); AxisCard("Y", rightY); Text("Drift: ${fmt(hypot(rightX, rightY))}  •  360°: ${rightSectors.size}/36", color = Color.White, fontSize = 11.sp) }
                                        }
                                    }
                                    Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        NeonCard("⚙ MENU UTAMA") {
                                            Button(onClick = { guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear() }, modifier = Modifier.fillMaxWidth()) { Text("▶  Tes Stik") }
                                            OutlinedButton(onClick = { startAutoCalibration() }, modifier = Modifier.fillMaxWidth()) { Text("⊕  Kalibrasi Analog") }
                                            OutlinedButton(onClick = { saveAndExportReport() }, modifier = Modifier.fillMaxWidth()) { Text("▤  Riwayat / Ekspor PDF") }
                                            Text("▥  Pengaturan", color = Purple)
                                            Text("ⓘ  Tentang DS GAME", color = Muted)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeonCard("HASIL PEMERIKSAAN") {
                                        Text(if (controllerStatus == "Belum ada stik terdeteksi") "MENUNGGU STIK" else "INPUT TERDETEKSI", color = if (controllerStatus == "Belum ada stik terdeteksi") Color(0xFFFFD34E) else Color(0xFF45F36B), fontSize = 20.sp)
                                        Text("Tombol teruji: ${observedButtons.size}/${expectedButtons.size}", color = Color.White)
                                    }
                                    NeonCard("KALIBRASI ANALOG") {
                                        Text(calibrationStatus, color = Color.White, fontSize = 12.sp)
                                        Text(calibrationSavedStatus, color = Color(0xFF5CEBFF), fontSize = 11.sp)
                                        Button(onClick = { startAutoCalibration() }) { Text("Kalibrasi Sekarang") }
                                        OutlinedButton(onClick = { saveCalibrationProfile() }, modifier = Modifier.fillMaxWidth()) { Text("SIMPAN PROFIL KALIBRASI") }
                                        Text("Deadzone: ${(deadzone * 100).toInt()}%", color = Muted)
                                        Slider(value = deadzone, onValueChange = { deadzone = it }, valueRange = 0f..0.35f)
                                    }
                                    NeonCard("RIWAYAT SERVIS") { Text(reportHistory, color = Color.White, fontSize = 11.sp, maxLines = 5) }
                                }
                            } else {
                                NeonCard("DETAIL PEMERIKSAAN - STIK 1") {
                                    Text(controllerName, color = Color.White)
                                    GamepadDiagram(pressedButtons, Modifier.fillMaxWidth())
                                    Text(controllerStatus, color = Purple)
                                    Text("USB: $usbStatus", color = Muted, fontSize = 11.sp)
                                    Text(lastInput, color = Color.White, fontSize = 12.sp)
                                    Text("Tombol terdeteksi: ${observedButtons.size}/${expectedButtons.size}", color = Color.White)
                                    Text("Belum diuji: ${expectedButtons.filterNot { observedButtons.contains(it) }.joinToString(", ")}", color = Color(0xFFFFD34E), fontSize = 11.sp)
                                    Button(onClick = { guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear() }, modifier = Modifier.fillMaxWidth()) { Text("MULAI TES TOMBOL") }
                                    Text(if (guidedTestActive) "Tekan: ${expectedButtons.getOrNull(guidedTestIndex)}" else "Tes terpandu siap", color = Purple)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeonCard("ANALOG KIRI") { AxisCard("X", leftX); AxisCard("Y", leftY); Text("${leftSectors.size}/36 sektor", color = Muted, fontSize = 10.sp) }
                                    NeonCard("ANALOG KANAN") { AxisCard("X", rightX); AxisCard("Y", rightY); Text("${rightSectors.size}/36 sektor", color = Muted, fontSize = 10.sp) }
                                }
                                NeonCard("MENU UTAMA") {
                                    Button(onClick = { guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear() }, modifier = Modifier.fillMaxWidth()) { Text("▶ Tes Stik") }
                                    OutlinedButton(onClick = { startAutoCalibration() }, modifier = Modifier.fillMaxWidth()) { Text("⊕ Kalibrasi Analog") }
                                    OutlinedButton(onClick = { saveAndExportReport() }, modifier = Modifier.fillMaxWidth()) { Text("▤ Simpan Hasil & Ekspor PDF") }
                                }
                                NeonCard("HASIL PEMERIKSAAN & KALIBRASI") {
                                    Text(if (controllerStatus == "Belum ada stik terdeteksi") "MENUNGGU STIK" else "INPUT TERDETEKSI", color = Color(0xFF45F36B))
                                    Text(calibrationStatus, color = Color.White, fontSize = 12.sp)
                                    Text("Deadzone aplikasi: ${(deadzone * 100).toInt()}%", color = Muted)
                                    Slider(value = deadzone, onValueChange = { deadzone = it }, valueRange = 0f..0.35f)
                                    OutlinedButton(onClick = { calibrateCenter() }, modifier = Modifier.fillMaxWidth()) { Text("KALIBRASI MANUAL") }
                                    Button(onClick = { saveCalibrationProfile() }, modifier = Modifier.fillMaxWidth()) { Text("SIMPAN PROFIL KALIBRASI") }
                                    Text(calibrationSavedStatus, color = Color(0xFF5CEBFF), fontSize = 11.sp)
                                    OutlinedButton(onClick = { resetAnalogAnalysis() }, modifier = Modifier.fillMaxWidth()) { Text("RESET KALIBRASI") }
                                }
                            }
                            NeonCard("TES TRIGGER, TOUCHPAD & GETARAN") {
                                AxisCard("L2 / LT", l2, true)
                                AxisCard("R2 / RT", r2, true)
                                Text("Touchpad: $touchpadStatus", color = Color.White, fontSize = 12.sp)
                                Text(touchpadPosition, color = Muted, fontSize = 11.sp)
                                Text("Motor getar: $vibrationStatus", color = Color.White, fontSize = 12.sp)
                                Button(onClick = { testControllerVibration() }, modifier = Modifier.fillMaxWidth()) { Text("UJI GETARAN STIK") }
                                Text("Jika fitur tidak didukung oleh stik atau Android, aplikasi akan menampilkan statusnya.", color = Muted, fontSize = 10.sp)
                                Text(diagnosisSummary(), color = Color.White, fontSize = 12.sp)
                            }
                            NeonCard("DATA SERVIS") {
                                OutlinedTextField(value = controllerCode, onValueChange = { controllerCode = it }, label = { Text("Kode / nama stik") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                OutlinedTextField(value = repairNotes, onValueChange = { repairNotes = it }, label = { Text("Catatan pemeriksaan / perbaikan") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                                Button(onClick = { saveAndExportReport() }, modifier = Modifier.fillMaxWidth()) { Text("SIMPAN HASIL & EKSPOR PDF") }
                                Text("Riwayat: $reportHistory", color = Muted, fontSize = 11.sp)
                            }
                            NeonCard("DONASI DS GAME") { Text("Donasi sukarela. Fitur tetap terbuka tanpa donasi. QRIS akan ditampilkan setelah gambar asli dimasukkan dan diuji pindai.", color = Muted, fontSize = 11.sp) }
                            Text("Developed by DS GAME  |  Created by RMD  •  Gaming Better Together!", color = Purple, fontSize = 11.sp)
                            Text("Catatan: hasil diagnosis adalah indikasi awal, bukan kepastian kerusakan komponen. Kalibrasi hanya berlaku di aplikasi ini.", color = Muted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); refreshConnectedControllers(); refreshUsbStatus() }

    private fun refreshUsbStatus() {
        val manager = getSystemService(USB_SERVICE) as UsbManager
        val devices = manager.deviceList.values.toList()
        usbStatus = if (devices.isEmpty()) "Tidak ada perangkat USB host yang terdeteksi. Jika stik tetap terbaca saat Bluetooth aktif, gunakan mode Bluetooth." else devices.joinToString("\n") { device -> "${device.deviceName} (VID ${device.vendorId}, PID ${device.productId})" }
    }

    private fun refreshConnectedControllers() {
        val devices = mutableListOf<InputDevice>()
        InputDevice.getDeviceIds().forEach { deviceId ->
            val device: InputDevice? = InputDevice.getDevice(deviceId)
            if (device != null) {
                val sourceMask: Int = device.sources
                val isGamepad = (sourceMask and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                val isJoystick = (sourceMask and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                if (isGamepad || isJoystick) devices.add(device)
            }
        }
        if (devices.isNotEmpty()) {
            controllerName = devices.joinToString(", ") { device -> device.name }
            controllerStatus = "Perangkat input terdeteksi: ${devices.size}"
        } else {
            controllerName = "-"
            controllerStatus = "Belum ada stik terdeteksi"
        }
    }

    private fun saveAndExportReport() {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = "DS GAME STICK DIAGNOSTIC\nTanggal: $stamp\nKode stik: ${controllerCode.ifBlank { "Belum diisi" }}\nPerangkat: $controllerName\nStatus: $controllerStatus\nInput terakhir: $lastInput\nTombol aktif: ${if (pressedButtons.isEmpty()) "Tidak ada" else pressedButtons.joinToString(", ")}\nTombol yang pernah terdeteksi: ${if (observedButtons.isEmpty()) "Belum ada" else observedButtons.joinToString(", ")}\nTombol belum terdeteksi: ${expectedButtons.filterNot { observedButtons.contains(it) }.joinToString(", ")}\nPemeriksaan USB: $usbStatus\nStatus kalibrasi: $calibrationStatus\nAnalog kiri X/Y: ${fmt(leftX)} / ${fmt(leftY)} | radius maks ${fmt(leftMaxRadius)} | sektor 360: ${leftSectors.size}/36\nAnalog kanan X/Y: ${fmt(rightX)} / ${fmt(rightY)} | radius maks ${fmt(rightMaxRadius)} | sektor 360: ${rightSectors.size}/36\nDeadzone aplikasi: ${fmt(deadzone)} | kalibrasi titik tengah: aktif bila offset tidak nol\nTrigger L2/R2: ${fmt(l2)} / ${fmt(r2)}\nCatatan servis: ${repairNotes.ifBlank { "Belum ada" }}\n\nCatatan: Hasil ini adalah pembacaan input perangkat, bukan kepastian kerusakan komponen.\nDeveloped by DS GAME | Created by RMD"
        val prefs = getSharedPreferences("ds_game_reports", MODE_PRIVATE)
        val old = prefs.getString("history", "") ?: ""
        val history = (listOf("$stamp | $controllerName | $controllerStatus") + old.lines().filter { it.isNotBlank() }).take(20).joinToString("\n")
        prefs.edit().putString("history", history).apply()
        reportHistory = history
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val paint = Paint().apply { textSize = 12f; color = android.graphics.Color.BLACK; isAntiAlias = true }
        var y = 48f
        report.lines().forEach { line ->
            val words = line.split(" ")
            var current = ""
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) > 510f && current.isNotEmpty()) {
                    if (y <= 800f) page.canvas.drawText(current, 40f, y, paint)
                    y += 18f
                    current = word
                } else current = candidate
            }
            if (current.isNotEmpty() && y <= 800f) {
                page.canvas.drawText(current, 40f, y, paint)
                y += 18f
            }
        }
        pdf.finishPage(page)
        try {
            val fileName = "DS-GAME-Report-${stamp.replace(":", "-").replace(" ", "_")}.pdf"
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, fileName); put(MediaStore.Downloads.MIME_TYPE, "application/pdf"); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DS GAME") }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Tidak dapat membuat file PDF")
                contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) } ?: throw IllegalStateException("Tidak dapat menulis PDF")
                Toast.makeText(this, "Laporan PDF tersimpan di Download/DS GAME", Toast.LENGTH_LONG).show()
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                val file = java.io.File(dir, fileName); file.outputStream().use { pdf.writeTo(it) }
                Toast.makeText(this, "PDF tersimpan di folder dokumen aplikasi", Toast.LENGTH_LONG).show()
            }
        } catch (error: Exception) { Toast.makeText(this, "Gagal membuat PDF: ${error.message}", Toast.LENGTH_LONG).show() } finally { pdf.close() }
    }
    private fun correctAxis(value: Float, center: Float): Float {
        val corrected = (value - center) / (1f - abs(center)).coerceAtLeast(0.5f)
        return corrected.coerceIn(-1f, 1f)
    }

    private fun applyDeadzone(value: Float, zone: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= zone) return 0f
        return (value.signValue() * ((magnitude - zone) / (1f - zone).coerceAtLeast(0.01f))).coerceIn(-1f, 1f)
    }

    private fun Float.signValue(): Float = if (this < 0f) -1f else 1f

    private fun recordAnalog(x: Float, y: Float, sectors: MutableList<Int>, left: Boolean) {
        val radius = hypot(x, y).coerceAtMost(1.4142f)
        if (left && radius > leftMaxRadius) leftMaxRadius = radius
        if (!left && radius > rightMaxRadius) rightMaxRadius = radius
        if (radius > 0.55f) {
            val angle = atan2(y, x)
            val sector = (((angle + PI) / (2.0 * PI)) * 36.0).toInt().coerceIn(0, 35)
            if (!sectors.contains(sector)) sectors.add(sector)
        }
    }

    private fun analogSummary(x: Float, y: Float, maxRadius: Float, sectorCount: Int): String {
        val radius = hypot(x, y)
        val drift = if (radius < deadzone) "Dalam deadzone" else "Ada pergeseran ${fmt(radius)}"
        val coverage = (sectorCount * 100 / 36)
        return "Posisi X/Y: ${fmt(x)} / ${fmt(y)}\nJarak dari tengah: ${fmt(radius)}\nStatus titik tengah: $drift\nJangkauan maksimum: ${fmt(maxRadius)}\nCakupan putaran: $sectorCount/36 sektor ($coverage%)"
    }

    private fun diagnosisSummary(): String {
        val leftOffset = hypot(rawLeftX - centerLeftX, rawLeftY - centerLeftY)
        val rightOffset = hypot(rawRightX - centerRightX, rawRightY - centerRightY)
        val notes = mutableListOf<String>()
        if (leftOffset > 0.12f) notes.add("Analog kiri menunjukkan offset " + fmt(leftOffset) + ". Periksa titik tengah, kebersihan potensiometer, dan keausan.")
        if (rightOffset > 0.12f) notes.add("Analog kanan menunjukkan offset " + fmt(rightOffset) + ". Periksa titik tengah, kebersihan potensiometer, dan keausan.")
        if (leftSectors.size >= 18 && leftMaxRadius < 0.75f) notes.add("Jangkauan analog kiri tampak terbatas. Periksa mekanisme, potensiometer, dan jalur PCB.")
        if (rightSectors.size >= 18 && rightMaxRadius < 0.75f) notes.add("Jangkauan analog kanan tampak terbatas. Periksa mekanisme, potensiometer, dan jalur PCB.")
        if (notes.isEmpty()) notes.add("Belum terlihat indikasi kuat dari data yang terkumpul. Selesaikan sapuan 360° dan uji semua tombol untuk hasil lebih baik.")
        notes.add("Saran ini indikasi awal, bukan vonis kerusakan komponen.")
        return notes.joinToString("\n")
    }

    private fun markButtonObserved(label: String) {
        if (!expectedButtons.contains(label)) return
        if (!observedButtons.contains(label)) observedButtons.add(label)
        if (guidedTestActive && expectedButtons.getOrNull(guidedTestIndex) == label) {
            guidedTestIndex += 1
            if (guidedTestIndex >= expectedButtons.size) { guidedTestActive = false; lastInput = "Tes tombol terpandu selesai" }
            else lastInput = "Berhasil: $label. Berikutnya tekan ${expectedButtons[guidedTestIndex]}"
        }
    }

    private fun startAutoCalibration() {
        if (controllerStatus == "Belum ada stik terdeteksi") { calibrationStatus = "Hubungkan stik terlebih dahulu."; return }
        calibrationStatus = "Mengambil 30 sampel titik tengah. Jangan sentuh stik..."
        var count = 0
        var sumLX = 0f; var sumLY = 0f; var sumRX = 0f; var sumRY = 0f
        val sampler = object : Runnable {
            override fun run() {
                sumLX += rawLeftX; sumLY += rawLeftY; sumRX += rawRightX; sumRY += rawRightY
                count += 1
                if (count < 30) calibrationHandler.postDelayed(this, 60)
                else {
                    centerLeftX = sumLX / count; centerLeftY = sumLY / count
                    centerRightX = sumRX / count; centerRightY = sumRY / count
                    leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
                    calibrationStatus = "Selesai. Offset tengah tersimpan dari 30 sampel."
                    Toast.makeText(this@MainActivity, "Kalibrasi otomatis selesai", Toast.LENGTH_SHORT).show()
                }
            }
        }
        calibrationHandler.removeCallbacksAndMessages(null)
        calibrationHandler.post(sampler)
    }
    private fun calibrateCenter() {
        centerLeftX = rawLeftX; centerLeftY = rawLeftY
        centerRightX = rawRightX; centerRightY = rawRightY
        leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
        Toast.makeText(this, "Titik tengah disimpan untuk pemeriksaan aplikasi", Toast.LENGTH_SHORT).show()
    }

    private fun calibrationPrefs() = getSharedPreferences("ds_game_calibration", MODE_PRIVATE)
    private fun controllerProfileKey(): String = "profile_" + (activeInputDevice?.descriptor ?: controllerName).hashCode().toString()

    private fun loadControllerCalibration() {
        val prefs = calibrationPrefs()
        val key = controllerProfileKey()
        centerLeftX = prefs.getFloat("${key}_lx", 0f); centerLeftY = prefs.getFloat("${key}_ly", 0f)
        centerRightX = prefs.getFloat("${key}_rx", 0f); centerRightY = prefs.getFloat("${key}_ry", 0f)
        deadzone = prefs.getFloat("${key}_dz", 0.12f)
        calibrationSavedStatus = if (prefs.getBoolean("${key}_saved", false)) "Profil stik ini tersimpan di aplikasi" else "Belum ada profil untuk stik ini"
    }

    private fun saveCalibrationProfile() {
        val key = controllerProfileKey()
        calibrationPrefs().edit().putFloat("${key}_lx", centerLeftX).putFloat("${key}_ly", centerLeftY)
            .putFloat("${key}_rx", centerRightX).putFloat("${key}_ry", centerRightY)
            .putFloat("${key}_dz", deadzone).putBoolean("${key}_saved", true).apply()
        calibrationSavedStatus = "Profil stik ini tersimpan di aplikasi"
        Toast.makeText(this, "Profil kalibrasi stik tersimpan di aplikasi", Toast.LENGTH_LONG).show()
    }

    private fun testControllerVibration() {
        val device = activeInputDevice
        if (device == null) { vibrationStatus = "Hubungkan stik terlebih dahulu"; return }
        try {
            val vibrator: Vibrator = device.vibrator
            if (!vibrator.hasVibrator()) {
                vibrationStatus = "Stik tidak mengekspos motor getar ke Android"
                return
            }
            vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
            vibrationStatus = "Perintah getar dikirim ke stik"
        } catch (error: Exception) {
            vibrationStatus = "Tidak didukung: ${error.message ?: "akses getar gagal"}"
        }
    }

    private fun resetAnalogAnalysis() {
        leftMaxRadius = 0f; rightMaxRadius = 0f
        leftSectors.clear(); rightSectors.clear()
        centerLeftX = 0f; centerLeftY = 0f; centerRightX = 0f; centerRightY = 0f
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)
    private fun isControllerEvent(event: KeyEvent): Boolean {
        val sources = event.device?.sources ?: event.source
        return (sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) || (sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isControllerEvent(event)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            if (activeInputDevice?.id != event.device?.id) { activeInputDevice = event.device; loadControllerCalibration() }
            val label = buttonName(keyCode); if (!pressedButtons.contains(label)) pressedButtons.add(label); markButtonObserved(label)
            lastInput = "Tombol ditekan: " + label; return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isControllerEvent(event)) {
            val label = buttonName(keyCode); pressedButtons.remove(label); lastInput = "Tombol dilepas: " + label; return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun buttonName(code: Int): String = when (code) {
        KeyEvent.KEYCODE_BUTTON_A -> "CROSS / A"; KeyEvent.KEYCODE_BUTTON_B -> "CIRCLE / B";
        KeyEvent.KEYCODE_BUTTON_X -> "SQUARE / X"; KeyEvent.KEYCODE_BUTTON_Y -> "TRIANGLE / Y";
        KeyEvent.KEYCODE_BUTTON_L1 -> "L1"; KeyEvent.KEYCODE_BUTTON_R1 -> "R1";
        KeyEvent.KEYCODE_BUTTON_L2 -> "L2"; KeyEvent.KEYCODE_BUTTON_R2 -> "R2";
        KeyEvent.KEYCODE_BUTTON_SELECT -> "SHARE / SELECT"; KeyEvent.KEYCODE_BUTTON_START -> "OPTIONS / START";
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"; KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3";
        KeyEvent.KEYCODE_DPAD_UP -> "DPAD ATAS"; KeyEvent.KEYCODE_DPAD_DOWN -> "DPAD BAWAH";
        KeyEvent.KEYCODE_DPAD_LEFT -> "DPAD KIRI"; KeyEvent.KEYCODE_DPAD_RIGHT -> "DPAD KANAN";
        KeyEvent.KEYCODE_BUTTON_MODE -> "PS / HOME";
        KeyEvent.KEYCODE_BUTTON_1 -> "BUTTON 1"; KeyEvent.KEYCODE_BUTTON_2 -> "BUTTON 2";
        KeyEvent.KEYCODE_BUTTON_3 -> "BUTTON 3"; KeyEvent.KEYCODE_BUTTON_4 -> "BUTTON 4";
        KeyEvent.KEYCODE_BUTTON_5 -> "BUTTON 5"; KeyEvent.KEYCODE_BUTTON_6 -> "BUTTON 6";
        KeyEvent.KEYCODE_BUTTON_7 -> "BUTTON 7"; KeyEvent.KEYCODE_BUTTON_8 -> "BUTTON 8";
        KeyEvent.KEYCODE_BUTTON_9 -> "BUTTON 9"; KeyEvent.KEYCODE_BUTTON_10 -> "BUTTON 10";
        KeyEvent.KEYCODE_BUTTON_11 -> "BUTTON 11"; KeyEvent.KEYCODE_BUTTON_12 -> "BUTTON 12";
        KeyEvent.KEYCODE_BUTTON_13 -> "BUTTON 13"; KeyEvent.KEYCODE_BUTTON_14 -> "BUTTON 14";
        KeyEvent.KEYCODE_BUTTON_15 -> "BUTTON 15"; KeyEvent.KEYCODE_BUTTON_16 -> "BUTTON 16";
        else -> "KEY " + code
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_TOUCHPAD) || event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            touchpadStatus = if (event.action == MotionEvent.ACTION_HOVER_MOVE || event.action == MotionEvent.ACTION_MOVE) "Gerakan terdeteksi" else "Input pointer terdeteksi"
            touchpadPosition = "X: ${event.x.toInt()} | Y: ${event.y.toInt()}"
            lastInput = "Aktivitas touchpad/pointer"
            return true
        }
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            if (activeInputDevice?.id != event.device?.id) { activeInputDevice = event.device; loadControllerCalibration() }
            rawLeftX = axis(event, MotionEvent.AXIS_X); rawLeftY = axis(event, MotionEvent.AXIS_Y)
            rawRightX = axis(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_Z); rawRightY = axis(event, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ)
            leftX = applyDeadzone(correctAxis(rawLeftX, centerLeftX), deadzone)
            leftY = applyDeadzone(correctAxis(rawLeftY, centerLeftY), deadzone)
            rightX = applyDeadzone(correctAxis(rawRightX, centerRightX), deadzone)
            rightY = applyDeadzone(correctAxis(rawRightY, centerRightY), deadzone)
            recordAnalog(leftX, leftY, leftSectors, true)
            recordAnalog(rightX, rightY, rightSectors, false)
            l2 = trigger(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE); r2 = trigger(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)
            if (l2 > 0.2f) { markButtonObserved("L2"); if (!pressedButtons.contains("L2")) pressedButtons.add("L2") } else pressedButtons.remove("L2")
            if (r2 > 0.2f) { markButtonObserved("R2"); if (!pressedButtons.contains("R2")) pressedButtons.add("R2") } else pressedButtons.remove("R2")
            lastInput = "Input analog diperbarui dari " + (event.device?.name ?: "Gamepad"); return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_TOUCHPAD == InputDevice.SOURCE_TOUCHPAD) {
            touchpadStatus = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> "Sentuhan dimulai"
                MotionEvent.ACTION_MOVE -> "Sentuhan bergerak"
                MotionEvent.ACTION_UP -> "Sentuhan dilepas"
                else -> "Input touchpad terdeteksi"
            }
            touchpadPosition = "X: ${event.x.toInt()} | Y: ${event.y.toInt()}"
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun axis(event: MotionEvent, primary: Int, fallback: Int? = null): Float {
        val range = event.device?.getMotionRange(primary, event.source)
        if (range != null) return event.getAxisValue(primary).coerceIn(-1f, 1f)
        return fallback?.let { event.getAxisValue(it).coerceIn(-1f, 1f) } ?: 0f
    }

    private fun trigger(event: MotionEvent, primary: Int, fallback: Int): Float {
        val range = event.device?.getMotionRange(primary, event.source)
        val value = if (range != null) event.getAxisValue(primary) else event.getAxisValue(fallback)
        return value.coerceIn(0f, 1f)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(15.dp)) { Text(title, color = Purple, fontSize = 11.sp); Spacer(Modifier.height(6.dp)); Text(body, color = Color.White, fontSize = 14.sp) }
    }
}

@Composable
private fun AxisCard(title: String, value: Float, isTrigger: Boolean = false) {
    val shown = String.format(Locale.US, "%.2f", value)
    val progress = if (isTrigger) value.coerceIn(0f, 1f) else ((value + 1f) / 2f).coerceIn(0f, 1f)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(title, color = Muted, fontSize = 11.sp); Text(shown, color = Color.White, fontSize = 13.sp) }
            Spacer(Modifier.height(7.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Purple, trackColor = Color(0xFF303B59))
        }
    }
}

 
@Composable
private fun NeonCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111B3A))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = Color(0xFFBDA7FF), fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun SlotCard(slot: Int, connected: Boolean, device: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF10275C))) {
        Column(Modifier.padding(10.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("STIK $slot", color = Color.White, fontSize = 15.sp)
            Text(if (connected) "● BT / USB" else "○ SIAPKAN STIK", color = if (connected) Color(0xFF5CEBFF) else Muted, fontSize = 10.sp)
            Text(if (connected) device else "Belum terhubung", color = Color.White, fontSize = 10.sp, maxLines = 1)
            Text(if (connected) "● TERDETEKSI" else "MENUNGGU", color = if (connected) Color(0xFF42F36B) else Color(0xFFFFD45A), fontSize = 11.sp)
        }
    }
}

@Composable
private fun GamepadDiagram(pressed: List<String>, modifier: Modifier = Modifier) {
    val lit = Color(0xFF21E8FF)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("PANEL TOMBOL — menyala saat ditekan", color = lit, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ButtonLight("L1", pressed.contains("L1")); ButtonLight("L2", pressed.contains("L2")); ButtonLight("SHARE", pressed.contains("SHARE / SELECT")); ButtonLight("OPTIONS", pressed.contains("OPTIONS / START")); ButtonLight("R2", pressed.contains("R2")); ButtonLight("R1", pressed.contains("R1"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ButtonLight("▲", pressed.contains("DPAD ATAS"))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { ButtonLight("◀", pressed.contains("DPAD KIRI")); ButtonLight("▶", pressed.contains("DPAD KANAN")) }
                ButtonLight("▼", pressed.contains("DPAD BAWAH"))
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { ButtonLight("△", pressed.contains("TRIANGLE / Y")); ButtonLight("○", pressed.contains("CIRCLE / B")) }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { ButtonLight("□", pressed.contains("SQUARE / X")); ButtonLight("✕", pressed.contains("CROSS / A")) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            ButtonLight("L3", pressed.contains("L3")); Spacer(Modifier.width(10.dp)); ButtonLight("PS", pressed.contains("PS / HOME")); Spacer(Modifier.width(10.dp)); ButtonLight("R3", pressed.contains("R3"))
        }
    }
}

@Composable
private fun ButtonLight(label: String, active: Boolean) {
    Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = if (active) Color(0xFF00A9E8) else Color(0xFF25365E))) {
        Box(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(label, color = if (active) Color.White else Color(0xFFB9C8E8), fontSize = 10.sp)
        }
    }
}

@Composable
private fun AnalogStickPad(label: String, x: Float, y: Float) {
    val px = x.coerceIn(-1f, 1f) * 42f
    val py = y.coerceIn(-1f, 1f) * 42f
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        Text("GERAKKAN ANALOG " + label, color = Color(0xFF5CEBFF), fontSize = 10.sp)
        androidx.compose.foundation.Canvas(Modifier.size(112.dp)) {
            val c = center
            val radius = size.minDimension * 0.43f
            drawCircle(Color(0xFF26385F), radius, c)
            drawCircle(Color(0xFF53658B), radius, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            drawLine(Color(0xFF53658B), androidx.compose.ui.geometry.Offset(c.x-radius,c.y), androidx.compose.ui.geometry.Offset(c.x+radius,c.y), 1.dp.toPx())
            drawLine(Color(0xFF53658B), androidx.compose.ui.geometry.Offset(c.x,c.y-radius), androidx.compose.ui.geometry.Offset(c.x,c.y+radius), 1.dp.toPx())
            drawCircle(Color(0xFF21E8FF), 9.dp.toPx(), androidx.compose.ui.geometry.Offset(c.x+px.dp.toPx(),c.y+py.dp.toPx()))
        }
        Text("X=" + String.format(Locale.US, "%.2f", x) + "  Y=" + String.format(Locale.US, "%.2f", y), color = Color.White, fontSize = 10.sp)
    }
}