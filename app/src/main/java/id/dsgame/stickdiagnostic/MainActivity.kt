package id.dsgame.stickdiagnostic

import android.os.Bundle
import android.bluetooth.BluetoothAdapter
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.Looper
import android.hardware.usb.UsbManager
import android.hardware.input.InputManager
import android.content.ContentValues
import android.graphics.Paint
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI

private val Navy = Color(0xFF050810)
private val Panel = Color(0xFF0D1425)
private val Purple = Color(0xFF35D9F2)
private val Muted = Color(0xFF8998B5)
private const val DONATION_QRIS_PAYLOAD = "00020101021126570011ID.DANA.WWW011893600915300050343302090005034330303UMI51440014ID.CO.QRIS.WWW0215ID10264732285460303UMI5204581353033605802ID5907DS GAME6004121161056847263043C20"

class MainActivity : ComponentActivity() {
    private val bluetoothPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshBluetoothStatus() }
    private val inputRefreshHandler = Handler(Looper.getMainLooper())
    private val delayedRemovalCheck = Runnable { refreshConnectedControllers() }
    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            recordDiagnosticEvent("DEVICE_ADDED ${deviceDiagnostic(InputDevice.getDevice(deviceId))}")
            inputRefreshHandler.removeCallbacks(delayedRemovalCheck)
            refreshConnectedControllers()
        }
        override fun onInputDeviceChanged(deviceId: Int) {
            recordDiagnosticEvent("DEVICE_CHANGED ${deviceDiagnostic(InputDevice.getDevice(deviceId))}")
            inputRefreshHandler.removeCallbacks(delayedRemovalCheck)
            refreshConnectedControllers()
        }
        override fun onInputDeviceRemoved(deviceId: Int) {
            recordDiagnosticEvent("DEVICE_REMOVED id=$deviceId")
            // Android บางรุ่นรายงาน remove/add ติดกันขณะ USB HID กำลังเริ่มต้น
            // หน่วงการตัดสถานะ agar koneksi singkat tidak menghapus hasil tes.
            inputRefreshHandler.removeCallbacks(delayedRemovalCheck)
            inputRefreshHandler.postDelayed(delayedRemovalCheck, 900L)
        }
    }
    private var controllerStatus by mutableStateOf("Belum ada stik terdeteksi")
    private var controllerName by mutableStateOf("-")
    private var batteryPercent by mutableIntStateOf(-1)
    private var batteryStatus by mutableStateOf("Menunggu data baterai stik")
    private var controllerIdentity by mutableStateOf("Belum dapat diidentifikasi")
    private var controllerIdentityDetail by mutableStateOf("Menunggu identitas perangkat")
    private var controllerHardwareId by mutableStateOf("VID: - | PID: -")
    private var activeInputDevice: InputDevice? = null
    private var touchpadStatus by mutableStateOf("Belum ada input touchpad terdeteksi")
    private var touchpadPosition by mutableStateOf("X: - | Y: -")
    private var vibrationStatus by mutableStateOf("Belum diuji")
    private var usbStatus by mutableStateOf("Belum diperiksa")
    private var bluetoothStatus by mutableStateOf("MEMERIKSA...")
    private var lastInput by mutableStateOf("Hubungkan stik melalui USB OTG atau Bluetooth")
    private var leftX by mutableFloatStateOf(0f)
    private var leftY by mutableFloatStateOf(0f)
    private var rightX by mutableFloatStateOf(0f)
    private var rightY by mutableFloatStateOf(0f)
    private var l2 by mutableFloatStateOf(0f)
    private var r2 by mutableFloatStateOf(0f)
    private var l2Peak by mutableFloatStateOf(0f)
    private var r2Peak by mutableFloatStateOf(0f)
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
    private val rawButtonEvents = mutableStateListOf<String>()
    private val diagnosticEvents = mutableStateListOf<String>()
    // Batasi log gerakan analog agar event berfrekuensi tinggi tidak membebani UI.
    private var lastMotionDiagnosticAt = 0L
    private var lastAnalogUiUpdateAt = 0L
    private var lastKeyDiagnosticAt = 0L
    // Cache hat-switch directions: only mutate Compose state when a direction changes.
    private var hatLeft = false; private var hatRight = false; private var hatUp = false; private var hatDown = false

    private fun recordDiagnosticEvent(message: String) {
        val stamp = java.text.SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        diagnosticEvents.add("$stamp  $message")
        while (diagnosticEvents.size > 80) diagnosticEvents.removeAt(0)
    }
    private fun deviceDiagnostic(device: InputDevice?): String {
        if (device == null) return "device=null"
        val axes = device.motionRanges.joinToString(",") { it.axis.toString() }
        val ranges = device.motionRanges.joinToString(";") { "axis=${it.axis},src=0x${it.source.toString(16)},min=${it.min},max=${it.max},flat=${it.flat},fuzz=${it.fuzz}" }
        return "id=${device.id} name=${device.name} descriptor=${device.descriptor} source=0x${device.sources.toString(16)} vid=0x${device.vendorId.toString(16)} pid=0x${device.productId.toString(16)} external=${device.isExternal} virtual=${device.isVirtual} keyboardType=${device.keyboardType} axes=[$ranges]"
    }
    private val expectedButtons = listOf("CROSS / A", "CIRCLE / B", "SQUARE / X", "TRIANGLE / Y", "L1", "R1", "L2", "R2", "SHARE / SELECT", "OPTIONS / START", "L3", "R3", "DPAD ATAS", "DPAD BAWAH", "DPAD KIRI", "DPAD KANAN", "PS / HOME")
    private var guidedTestActive by mutableStateOf(false)
    private var guidedTestIndex by mutableIntStateOf(0)
    private var calibrationStatus by mutableStateOf("Belum dikalibrasi otomatis")
    private var calibrationSavedStatus by mutableStateOf("Profil kalibrasi belum disimpan")
    private val calibrationHandler = Handler(Looper.getMainLooper())
    private var reportHistory by mutableStateOf("")
    private var controllerCode by mutableStateOf("")
    private var repairNotes by mutableStateOf("")
    private var savedReports by mutableStateOf(listOf<Pair<String, String>>())
    private var selectedReport by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshConnectedControllers()
        refreshUsbStatus()
        reportHistory = getSharedPreferences("ds_game_reports", MODE_PRIVATE).getString("history", "Belum ada laporan tersimpan") ?: "Belum ada laporan tersimpan"
        loadSavedReports()
        val calibrationPrefs = getSharedPreferences("ds_game_calibration", MODE_PRIVATE)
        centerLeftX = calibrationPrefs.getFloat("centerLeftX", 0f)
        centerLeftY = calibrationPrefs.getFloat("centerLeftY", 0f)
        centerRightX = calibrationPrefs.getFloat("centerRightX", 0f)
        centerRightY = calibrationPrefs.getFloat("centerRightY", 0f)
        deadzone = calibrationPrefs.getFloat("deadzone", 0.12f)
        if (calibrationPrefs.getBoolean("saved", false)) calibrationSavedStatus = "Profil kalibrasi tersimpan di aplikasi"
        // Muat ulang profil stik aktif setelah preferensi lama dibaca agar tidak tertimpa saat aplikasi dibuka.
        activeInputDevice?.let { loadControllerCalibration() }
        setContent {
            var page by remember { mutableStateOf("DASHBOARD") }
            var showDonationDialog by remember { mutableStateOf(false) }
            val donationQrBitmap = remember {
                val matrix = MultiFormatWriter().encode(
                    DONATION_QRIS_PAYLOAD,
                    BarcodeFormat.QR_CODE,
                    640,
                    640,
                    mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2)
                )
                val pixels = IntArray(matrix.width * matrix.height) { index ->
                    val x = index % matrix.width
                    val y = index / matrix.width
                    if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                }
                Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
                }.asImageBitmap()
            }
            val pageScrollState = rememberScrollState()
            LaunchedEffect(page) { pageScrollState.scrollTo(0) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Color(0xFF4C8DFF), background = Navy, surface = Panel)) {
                if (showDonationDialog) {
                    AlertDialog(
                        onDismissRequest = { showDonationDialog = false },
                        title = { Text("DONASI DS GAME", color = Color.White) },
                        text = {
                            Column(
                                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Text("Scan QRIS untuk mendukung pengembangan aplikasi", color = Muted, fontSize = 11.sp)
                                Image(
                                    bitmap = donationQrBitmap,
                                    contentDescription = "QRIS pembayaran DS GAME",
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                                )
                                Text("DS GAME", color = Color(0xFF39DFFF), fontSize = 15.sp, letterSpacing = 1.sp)
                                Text("NMID: ID1026473228546", color = Color(0xFFFFD36B), fontSize = 10.sp)
                                Text("Buka aplikasi pembayaran → Scan QRIS → pastikan nama penerima DS GAME sebelum membayar.", color = Muted, fontSize = 10.sp)
                            }
                        },
                        confirmButton = { TextButton(onClick = { showDonationDialog = false }) { Text("TUTUP") } },
                        containerColor = Panel
                    )
                }
                selectedReport?.let { reportText ->
                    AlertDialog(
                        onDismissRequest = { selectedReport = null },
                        title = { Text("LAPORAN PEMERIKSAAN TERSIMPAN") },
                        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { Text(reportText, color = Color.White, fontSize = 11.sp) } },
                        confirmButton = { TextButton(onClick = { selectedReport = null }) { Text("TUTUP") } }
                    )
                }
                Surface(Modifier.fillMaxSize(), color = Navy) {
                    val physicalControllerConnected = activeInputDevice?.let { it.isExternal && !it.isVirtual } == true
                    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF04070F), Color(0xFF080F1D), Color(0xFF0A1425), Color(0xFF050810)))).padding(horizontal = 14.dp, vertical = 12.dp).navigationBarsPadding()) {
                        DSBrandHeader(connected = physicalControllerConnected, deviceName = if (physicalControllerConnected) controllerName else "MENUNGGU STIK")
                        Spacer(Modifier.height(10.dp))
                        DSNavigationBar(selected = page, onSelect = { page = it })
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(pageScrollState), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (page == "DASHBOARD") {
                                // Dashboard baru: ringkas, hierarki visual jelas, warna merah hanya untuk kondisi kritis.
                                Card(
                                    Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1221)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF244A68))
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().background(
                                            Brush.verticalGradient(listOf(Color(0xFF101E32), Color(0xFF09111F)))
                                        ).padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("CONTROLLER MONITOR", color = Color(0xFF5EDDF2), fontSize = 10.sp, letterSpacing = 1.5.sp)
                                                Text("PUSAT DIAGNOSTIK", color = Color.White, fontSize = 19.sp, letterSpacing = 0.6.sp)
                                                Text(if (physicalControllerConnected) controllerName else "Hubungkan stik untuk memulai pemeriksaan", color = Muted, fontSize = 10.sp, maxLines = 1)
                                            }
                                            Surface(shape = RoundedCornerShape(30.dp), color = if (physicalControllerConnected) Color(0xFF123A34) else Color(0xFF292B31), border = androidx.compose.foundation.BorderStroke(1.dp, if (physicalControllerConnected) Color(0xFF277D70) else Color(0xFF555B68))) {
                                                Text(if (physicalControllerConnected) "TERHUBUNG" else "STANDBY", Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = if (physicalControllerConnected) Color(0xFF70D9B7) else Color(0xFFB7C0CE), fontSize = 9.sp)
                                            }
                                        }
                                        GamepadDiagram(pressedButtons, Modifier.fillMaxWidth())
                                        Text("VERSI 1.4.8  •  CREATED BY RMD", color = Color(0xFF6F8BA8), fontSize = 8.sp, letterSpacing = 0.8.sp)
                                    }
                                }
                                Card(
                                    Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(17.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1423)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF22364E))
                                ) {
                                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("KONEKSI PERANGKAT", color = Color(0xFFB9C9DD), fontSize = 9.sp, letterSpacing = 1.sp)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            ConnectionMiniStatus("RADIO BLUETOOTH", bluetoothStatus, bluetoothStatus == "NYALA", Modifier.weight(1f))
                                            ConnectionMiniStatus("USB / HID", when {
                                                usbStatus.startsWith("Perangkat USB host terdeteksi") -> "ADA USB"
                                                usbStatus.startsWith("Input HID eksternal aktif") -> "HID EKSTERNAL"
                                                else -> "KOSONG"
                                            }, usbStatus.startsWith("Perangkat USB host terdeteksi") || usbStatus.startsWith("Input HID eksternal aktif"), Modifier.weight(1f))
                                            ConnectionMiniStatus("STIK FISIK", if (physicalControllerConnected) "AKTIF" else "MENUNGGU", physicalControllerConnected, Modifier.weight(1f))
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Column {
                                                Text("BATERAI STIK", color = Muted, fontSize = 8.sp)
                                                Text(if (batteryPercent >= 0) "$batteryPercent%" else "TIDAK TERSEDIA", color = Color(0xFF71DDF0), fontSize = 13.sp)
                                            }
                                            Text(controllerIdentity, color = Color(0xFFB9C9DD), fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeonCard("ANALOG KIRI", Modifier.weight(1f)) {
                                        AnalogStickPad("KIRI", correctAxis(rawLeftX, centerLeftX), correctAxis(rawLeftY, centerLeftY))
                                        Text("X ${fmt(leftX)}  •  Y ${fmt(leftY)}", color = Color(0xFF70DDF0), fontSize = 9.sp)
                                    }
                                    NeonCard("ANALOG KANAN", Modifier.weight(1f)) {
                                        AnalogStickPad("KANAN", correctAxis(rawRightX, centerRightX), correctAxis(rawRightY, centerRightY))
                                        Text("X ${fmt(rightX)}  •  Y ${fmt(rightY)}", color = Color(0xFF70DDF0), fontSize = 9.sp)
                                    }
                                }
                                NeonCard("TRIGGER / TEKANAN") {
                                    AxisCard("L2", l2, true)
                                    AxisCard("R2", r2, true)
                                    Text("Puncak L2 ${(l2Peak * 100).toInt()}%  •  R2 ${(r2Peak * 100).toInt()}%", color = Muted, fontSize = 9.sp)
                                }
                                NeonCard("IDENTITAS & HASIL INPUT") {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("TOMBOL TERUJI", color = Muted, fontSize = 9.sp)
                                        Text("${observedButtons.size} / ${expectedButtons.size}", color = Color(0xFF70DDF0), fontSize = 12.sp)
                                    }
                                    LinearProgressIndicator(
                                        progress = { observedButtons.size.toFloat() / expectedButtons.size.coerceAtLeast(1) },
                                        Modifier.fillMaxWidth(),
                                        color = Color(0xFF39BFD8),
                                        trackColor = Color(0xFF26364A)
                                    )
                                    Text(controllerIdentityDetail, color = Muted, fontSize = 9.sp)
                                    Text(controllerHardwareId, color = Muted, fontSize = 9.sp)
                                    Text("Input terakhir: $lastInput", color = Color(0xFFB9C9DD), fontSize = 10.sp)
                                    OutlinedButton(onClick = { page = recommendedTestPage(); guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear(); lastInput = "Tes tombol dimulai" }, Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF72DFF2)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF326B85))) {
                                        Text("MULAI TES SEMUA TOMBOL")
                                    }
                                }
                                NeonCard("AKSI CEPAT") {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { testControllerVibration() }, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF72DFF2))) { Text("GETARAN", fontSize = 10.sp) }
                                        OutlinedButton(onClick = { page = recommendedTestPage() }, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF72DFF2))) { Text("TES LANJUTAN", fontSize = 10.sp) }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { if (savedReports.isNotEmpty()) selectedReport = savedReports.first().second else Toast.makeText(this@MainActivity, "Belum ada riwayat pemeriksaan", Toast.LENGTH_SHORT).show() }, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF72DFF2))) { Text("RIWAYAT", fontSize = 10.sp) }
                                        Button(onClick = { saveAndExportReport() }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF17627A), contentColor = Color.White)) { Text("EKSPOR PDF", fontSize = 10.sp) }
                                    }
                                }
                                NeonCard("DUKUNG DS GAME") {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Dukung pengembangan aplikasi secara sukarela.", color = Muted, fontSize = 10.sp)
                                            Text("QRIS • DS GAME", color = Color(0xFF70DDF0), fontSize = 10.sp)
                                        }
                                        OutlinedButton(onClick = { showDonationDialog = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF72DFF2)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF326B85))) { Text("DONASI", fontSize = 10.sp) }
                                    }
                                }
                            } else {
                                Text(when (page) {
                                    "TES PS3" -> "PEMERIKSAAN DUALSHOCK 3 / STIK KW"
                                    "TES PS4" -> "PEMERIKSAAN DUALSHOCK 4 / STIK KW"
                                    else -> "PEMERIKSAAN DUALSENSE PS5"
                                }, color = Color(0xFF5CEBFF), fontSize = 14.sp)
                                if (page == "TES PS5") {
                                    NeonCard("MODE PS5 • DUALSENSE") {
                                        Text("Hubungkan DualSense melalui Bluetooth atau USB. Tes tombol, analog, drift, L2/R2, touchpad, dan getaran standar tersedia mengikuti data yang dikirim perangkat.", color = Color.White, fontSize = 11.sp)
                                        Text("Catatan: adaptive trigger dan haptic feedback khusus PS5 belum dijanjikan terdeteksi oleh Android; hasilnya bergantung dukungan perangkat dan sistem.", color = Color(0xFFFFD36B), fontSize = 10.sp)
                                    }
                                }
                                NeonCard("KONEKSI & TES TOMBOL") {
                                    Text(controllerName, color = Color.White); Text(controllerStatus, color = Muted, fontSize = 11.sp); Text("Baterai stik: ${if (batteryPercent >= 0) "$batteryPercent%" else "--"} • $batteryStatus", color = Color(0xFF5CEBFF), fontSize = 11.sp); Text("Input: $lastInput", color = Color.White, fontSize = 11.sp)
                                    GamepadDiagram(pressedButtons, Modifier.fillMaxWidth())
                                    Text("Teruji: ${observedButtons.size}/${expectedButtons.size}", color = Color.White)
                                    Text("Belum terdeteksi: ${expectedButtons.filterNot { observedButtons.contains(it) }.joinToString(", ")}", color = Color(0xFFFFD34E), fontSize = 10.sp)
                                    Button(onClick = { guidedTestIndex = 0; guidedTestActive = true; observedButtons.clear(); lastInput = "Tes tombol dimulai" }, modifier = Modifier.fillMaxWidth()) { Text("MULAI TES TOMBOL") }
                                    OutlinedButton(onClick = { guidedTestActive = false }, modifier = Modifier.fillMaxWidth()) { Text("HENTIKAN TES") }
                                    Text(if (guidedTestActive) "LANGKAH ${guidedTestIndex + 1}/${expectedButtons.size} • TEKAN: ${expectedButtons.getOrNull(guidedTestIndex) ?: "SELESAI"}" else if (guidedTestIndex >= expectedButtons.size) "TES TOMBOL SELESAI" else "Tekan MULAI TES untuk memulai", color = Purple, fontSize = 12.sp)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeonCard("ANALOG KIRI", Modifier.weight(1f)) { AnalogStickPad("KIRI", correctAxis(rawLeftX, centerLeftX), correctAxis(rawLeftY, centerLeftY)); Text(driftStatus(rawLeftX, rawLeftY, centerLeftX, centerLeftY), color = if (hypot(rawLeftX-centerLeftX, rawLeftY-centerLeftY) >= 0.03f) Color(0xFFFFD34E) else Color(0xFF45F36B), fontSize = 9.sp); AxisCard("X", leftX); AxisCard("Y", leftY); Text("Sapuan 360°: ${leftSectors.size}/36", color = Muted, fontSize = 10.sp) }
                                    NeonCard("ANALOG KANAN", Modifier.weight(1f)) { AnalogStickPad("KANAN", correctAxis(rawRightX, centerRightX), correctAxis(rawRightY, centerRightY)); Text(driftStatus(rawRightX, rawRightY, centerRightX, centerRightY), color = if (hypot(rawRightX-centerRightX, rawRightY-centerRightY) >= 0.03f) Color(0xFFFFD34E) else Color(0xFF45F36B), fontSize = 9.sp); AxisCard("X", rightX); AxisCard("Y", rightY); Text("Sapuan 360°: ${rightSectors.size}/36", color = Muted, fontSize = 10.sp) }
                                }
                                NeonCard("TES TEKANAN L2 / R2, TOUCHPAD & GETARAN") {
                                    AxisCard("L2 • TEKANAN", l2, true)
                                    Text("Puncak L2: ${(l2Peak * 100).toInt()}%", color = Muted, fontSize = 10.sp)
                                    AxisCard("R2 • TEKANAN", r2, true)
                                    Text("Puncak R2: ${(r2Peak * 100).toInt()}%", color = Muted, fontSize = 10.sp)
                                    OutlinedButton(onClick = { l2Peak = 0f; r2Peak = 0f }, modifier = Modifier.fillMaxWidth()) { Text("RESET PUNCAK TEKANAN") }
                                    Text("Angka tekanan tersedia jika stik mengirim data analog. Jika hanya ON/OFF, aplikasi hanya dapat mendeteksi tekan/lepas.", color = Muted, fontSize = 10.sp)
                                    Text("Touchpad: $touchpadStatus • $touchpadPosition", color = Muted, fontSize = 10.sp)
                                    Text("Getaran: $vibrationStatus", color = Color.White, fontSize = 11.sp)
                                    Button(onClick = { testControllerVibration() }, modifier = Modifier.fillMaxWidth()) { Text("UJI GETARAN") }
                                    Text(diagnosisSummary(), color = Color.White, fontSize = 11.sp)
                                }
                                NeonCard("KALIBRASI & LAPORAN") {
                                    Text(calibrationStatus, color = Color.White, fontSize = 11.sp); Text(calibrationSavedStatus, color = Muted, fontSize = 10.sp)
                                    Text("Deadzone aplikasi: ${(deadzone * 100).toInt()}%", color = Muted); Slider(value = deadzone, onValueChange = { deadzone = it }, valueRange = 0f..0.35f)
                                    Button(onClick = { startAutoCalibration() }, modifier = Modifier.fillMaxWidth()) { Text("KALIBRASI OTOMATIS (JANGAN SENTUH ANALOG)") }
                                    OutlinedButton(onClick = { saveCalibrationProfile() }, modifier = Modifier.fillMaxWidth()) { Text("SIMPAN PROFIL STIK") }
                                    OutlinedButton(onClick = { resetAnalogAnalysis() }, modifier = Modifier.fillMaxWidth()) { Text("RESET DATA ANALOG") }
                                    OutlinedTextField(value = controllerCode, onValueChange = { controllerCode = it }, label = { Text("Kode / nama stik") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                    OutlinedTextField(value = repairNotes, onValueChange = { repairNotes = it }, label = { Text("Catatan servis") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                                    Button(onClick = { saveAndExportReport() }, modifier = Modifier.fillMaxWidth()) { Text("SIMPAN HASIL & EKSPOR PDF") }
                                }
                            }
                        }
                        Text("Kalibrasi hanya berlaku di aplikasi. Diagnosis merupakan indikasi awal.", color = Muted, fontSize = 9.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Text("DS GAME - RMD  •  STICK DIAGNOSTIC 1.4.8", color = Color(0xFF65DFFF), fontSize = 9.sp, letterSpacing = 1.1.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 2.dp))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val inputManager = getSystemService(INPUT_SERVICE) as InputManager
        inputManager.registerInputDeviceListener(inputDeviceListener, Handler(Looper.getMainLooper()))
        refreshConnectedControllers()
        refreshUsbStatus()
        refreshBluetoothStatus()
    }

    override fun onPause() {
        val inputManager = getSystemService(INPUT_SERVICE) as InputManager
        inputManager.unregisterInputDeviceListener(inputDeviceListener)
        super.onPause()
    }

    private fun refreshBluetoothStatus() {
        bluetoothStatus = try {
            if (android.os.Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                "IZIN BLUETOOTH DIPERLUKAN"
            } else {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                when {
                    adapter == null -> "TIDAK TERSEDIA"
                    adapter.isEnabled -> "NYALA"
                    else -> "MATI"
                }
            }
        } catch (_: SecurityException) {
            "IZIN BLUETOOTH DIPERLUKAN"
        }
    }

    private fun refreshUsbStatus() {
        val manager = getSystemService(USB_SERVICE) as UsbManager
        val devices = manager.deviceList.values.toList()
        val activeExternalInput = activeInputDevice?.takeIf { it.isExternal && !it.isVirtual }
        usbStatus = when {
            devices.isNotEmpty() ->
                "Perangkat USB host terdeteksi (belum tentu gamepad): " +
                    devices.joinToString("; ") { device -> "${device.deviceName} (VID ${device.vendorId}, PID ${device.productId})" }
            activeExternalInput != null ->
                "Input HID eksternal aktif: ${activeExternalInput.name}. Android menerima input, tetapi jalur USB/Bluetooth tidak dapat dipastikan dari daftar USB."
            else ->
                "Belum ada perangkat USB atau input HID eksternal yang terdeteksi."
        }
    }

    private fun updateControllerBattery(device: InputDevice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            batteryPercent = -1
            batteryStatus = "Perlu Android 12 atau lebih baru"
            return
        }
        val state = device.batteryState
        if (!state.isPresent) {
            batteryPercent = -1
            batteryStatus = "Stik tidak mengirim data baterai"
            return
        }
        val capacity = state.capacity
        batteryPercent = if (capacity.isNaN() || capacity < 0f) -1 else (capacity * 100f).toInt().coerceIn(0, 100)
        batteryStatus = when (state.status) {
            android.hardware.BatteryState.STATUS_CHARGING -> "Sedang mengisi daya"
            android.hardware.BatteryState.STATUS_DISCHARGING -> "Sedang digunakan"
            android.hardware.BatteryState.STATUS_FULL -> "Penuh"
            android.hardware.BatteryState.STATUS_NOT_CHARGING -> "Terhubung daya"
            else -> if (batteryPercent >= 0) "Data baterai tersedia" else "Persentase tidak dilaporkan"
        }
    }

    // Pilih halaman pemeriksaan berdasarkan identitas yang dilaporkan Android.
    // Untuk stik KW tanpa VID/PID/model yang jelas, gunakan halaman umum PS4/KW.
    private fun recommendedTestPage(): String {
        val device = activeInputDevice ?: return "TES PS4"
        val name = (device.name + " " + device.descriptor).lowercase(Locale.US)
        if (device.vendorId == 0x054C) {
            return when (device.productId) {
                0x0268 -> "TES PS3"
                0x0CE6, 0x0DF2 -> "TES PS5"
                0x05C4, 0x09CC -> "TES PS4"
                else -> when {
                    name.contains("ps3") || name.contains("dualshock 3") -> "TES PS3"
                    name.contains("ps5") || name.contains("dualsense") -> "TES PS5"
                    else -> "TES PS4"
                }
            }
        }
        return when {
            name.contains("ps3") || name.contains("dualshock 3") -> "TES PS3"
            name.contains("ps5") || name.contains("dualsense") -> "TES PS5"
            else -> "TES PS4"
        }
    }

    private fun updateControllerIdentity(device: InputDevice) {
        val vendor = device.vendorId
        val product = device.productId
        val vendorHex = "0x%04X".format(Locale.US, vendor)
        val productHex = "0x%04X".format(Locale.US, product)
        controllerHardwareId = "VID: $vendorHex | PID: $productHex"

        // Sony VID/PID yang umum dipakai DualShock 3/4 dan DualSense.
        // VID dapat dipalsukan oleh clone, jadi hasil ini bukan sertifikasi keaslian.
        val knownSonyProducts = setOf(0x0268, 0x05C4, 0x09CC, 0x0CE6, 0x0DF2)
        if (vendor == 0x054C && product in knownSonyProducts) {
            controllerIdentity = "IDENTITAS SONY COCOK"
            controllerIdentityDetail = "Kandidat stik ORI Sony • tetap perlu pemeriksaan fisik; VID/PID bisa ditiru stik KW."
        } else if (vendor == 0x054C) {
            controllerIdentity = "IDENTITAS SONY TERDETEKSI"
            controllerIdentityDetail = "Vendor Sony, tetapi kode model belum dikenali. Keaslian belum dapat dipastikan."
        } else if (vendor == 0 || product == 0) {
            controllerIdentity = "BELUM DAPAT DIPASTIKAN"
            controllerIdentityDetail = "Android tidak memberikan VID/PID lengkap untuk perangkat ini."
        } else {
            controllerIdentity = "PIHAK KETIGA / DIDUGA KW"
            controllerIdentityDetail = "Bukan VID Sony. Bisa stik KW atau merek pihak ketiga; bukan bukti palsu mutlak."
        }
    }

    /**
     * Fallback untuk stik KW yang setelah enumerasi ulang USB dilaporkan Android
     * sebagai perangkat keyboard-like (contoh nama: Xbox 360 Controller).
     * Nama hanya dipakai untuk klasifikasi input, bukan bukti keaslian perangkat.
     */
    // Kenali Xbox 360 dari VID/PID USB, meski nama/source Android tidak konsisten.
    private fun isKnownXbox360Device(device: InputDevice): Boolean =
        device.vendorId == 0x045e && device.productId == 0x028e

    private fun hasStandardGamepadAxes(device: InputDevice): Boolean {
        val axes = device.motionRanges.map { it.axis }.toSet()
        val stickAxes = setOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y,
            MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
        return axes.count { it in stickAxes } >= 2
    }

    private fun isLikelyControllerDevice(device: InputDevice): Boolean {
        val identity = (device.name + " " + device.descriptor).lowercase(Locale.US)
        val hints = listOf(
            "controller", "gamepad", "joystick", "xbox", "wireless",
            "playstation", "dualshock", "dualsense", "ps3", "ps4", "ps5",
            "8bitdo", "gamesir", "ipega", "gulikit", "nintendo", "switch"
        )
        // Dukungan generik untuk controller eksternal yang memakai nama nonstandar.
        return isKnownXbox360Device(device) || hints.any { identity.contains(it) } ||
            (device.isExternal && !device.isVirtual && hasStandardGamepadAxes(device))
    }

    private fun activateInputDevice(device: InputDevice?) {
        val previous = activeInputDevice
        val changed = previous?.id != device?.id || previous?.descriptor != device?.descriptor
        activeInputDevice = device
        if (changed) {
            // Bersihkan tombol tertahan saat Android mengganti enumerasi HID.
            resetHatState()
            pressedButtons.clear()
            rawLeftX = 0f; rawLeftY = 0f; rawRightX = 0f; rawRightY = 0f
            leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
            l2 = 0f; r2 = 0f
            device?.let { loadControllerCalibration() }
            recordDiagnosticEvent("ACTIVE_DEVICE_SWITCH old=${previous?.name ?: "-"} new=${device?.name ?: "-"} vid=${device?.vendorId ?: 0} pid=${device?.productId ?: 0}")
        }
        if (device != null) {
            updateControllerBattery(device)
            updateControllerIdentity(device)
        }
        // UsbManager tidak selalu mencantumkan HID yang sudah diterima Android.
        // Perbarui status berdasarkan input eksternal tanpa mengklaim transport USB.
        refreshUsbStatus()
    }

    private fun refreshConnectedControllers() {
        val devices = mutableListOf<InputDevice>()
        InputDevice.getDeviceIds().forEach { deviceId ->
            val device: InputDevice? = InputDevice.getDevice(deviceId)
            if (device != null) {
                val sourceMask: Int = device.sources
                val isGamepad = (sourceMask and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                val isJoystick = (sourceMask and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                val isDpad = (sourceMask and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
                // Abaikan perangkat virtual/internal Android agar tidak salah ditampilkan sebagai stik fisik.
                if (device.isExternal && !device.isVirtual &&
                    (isGamepad || isJoystick || isDpad || isLikelyControllerDevice(device))) devices.add(device)
            }
        }
        if (devices.isNotEmpty()) {
            // Pertahankan perangkat aktif bila masih terdaftar. Setelah USB reconnect,
            // Android dapat membuat ulang objek InputDevice dengan ID yang sama.
            val selectedDevice = devices.firstOrNull { it.id == activeInputDevice?.id } ?: devices.first()
            // Selalu perbarui referensi objek; jangan menyimpan InputDevice lama.
            activateInputDevice(selectedDevice)
            controllerName = devices.joinToString(", ") { device -> device.name }
            controllerStatus = "Perangkat input terdeteksi: ${devices.size}"
        } else {
            activateInputDevice(null)
            batteryPercent = -1
            batteryStatus = "Tidak ada stik terhubung"
            controllerIdentity = "Belum dapat diidentifikasi"
            controllerIdentityDetail = "Menunggu identitas perangkat"
            controllerHardwareId = "VID: - | PID: -"
            controllerName = "-"
            controllerStatus = "Belum ada stik terdeteksi"
            pressedButtons.clear()
            observedButtons.clear()
            rawButtonEvents.clear()
            leftSectors.clear(); rightSectors.clear()
            leftMaxRadius = 0f; rightMaxRadius = 0f
            rawLeftX = 0f; rawLeftY = 0f; rawRightX = 0f; rawRightY = 0f
            leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
            l2 = 0f; r2 = 0f; l2Peak = 0f; r2Peak = 0f
            guidedTestActive = false; guidedTestIndex = 0
            touchpadStatus = "Belum ada input touchpad terdeteksi"
            touchpadPosition = "X: - | Y: -"
            lastInput = "Hubungkan stik melalui USB OTG atau Bluetooth"
        }
    }

    private fun loadSavedReports() {
        val prefs = getSharedPreferences("ds_game_reports", MODE_PRIVATE)
        savedReports = prefs.all.keys.filter { it.startsWith("report_") }.sortedDescending().mapNotNull { key ->
            prefs.getString(key, null)?.let { report -> key to report }
        }.take(20)
    }

    private fun saveAndExportReport() {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = "DS GAME STICK DIAGNOSTIC\nInput tombol mentah/generik: ${if (rawButtonEvents.isEmpty()) "Tidak ada" else rawButtonEvents.joinToString(", ")}\nTanggal: $stamp\nKode stik: ${controllerCode.ifBlank { "Belum diisi" }}\nPerangkat: $controllerName\nIdentifikasi: $controllerIdentity - $controllerIdentityDetail ($controllerHardwareId)\nStatus: $controllerStatus\nInput terakhir: $lastInput\nTombol aktif: ${if (pressedButtons.isEmpty()) "Tidak ada" else pressedButtons.joinToString(", ")}\nTombol yang pernah terdeteksi: ${if (observedButtons.isEmpty()) "Belum ada" else observedButtons.joinToString(", ")}\nTombol belum terdeteksi: ${expectedButtons.filterNot { observedButtons.contains(it) }.joinToString(", ")}\nBaterai stik: ${if (batteryPercent >= 0) "$batteryPercent%" else "Tidak tersedia"} ($batteryStatus)\nPemeriksaan USB: $usbStatus\nStatus touchpad: $touchpadStatus ($touchpadPosition)\nStatus getaran: $vibrationStatus\nStatus kalibrasi: $calibrationStatus\nProfil kalibrasi: $calibrationSavedStatus\nAnalog kiri X/Y mentah: ${fmt(rawLeftX)} / ${fmt(rawLeftY)} | terkoreksi: ${fmt(leftX)} / ${fmt(leftY)} | drift: ${fmt(hypot(rawLeftX-centerLeftX, rawLeftY-centerLeftY))} | radius maks ${fmt(leftMaxRadius)} | sektor 360: ${leftSectors.size}/36\nAnalog kanan X/Y mentah: ${fmt(rawRightX)} / ${fmt(rawRightY)} | terkoreksi: ${fmt(rightX)} / ${fmt(rightY)} | drift: ${fmt(hypot(rawRightX-centerRightX, rawRightY-centerRightY))} | radius maks ${fmt(rightMaxRadius)} | sektor 360: ${rightSectors.size}/36\nDeadzone aplikasi: ${fmt(deadzone)}\nTrigger L2/R2: ${fmt(l2)} / ${fmt(r2)} | puncak: ${fmt(l2Peak)} / ${fmt(r2Peak)}\nCatatan servis: ${repairNotes.ifBlank { "Belum ada" }}\n\nCatatan: Hasil ini adalah pembacaan input perangkat, bukan kepastian kerusakan komponen.\nDeveloped by DS GAME | Created by RMD"
        val prefs = getSharedPreferences("ds_game_reports", MODE_PRIVATE)
        val reportKey = "report_" + stamp.replace(Regex("[^0-9]"), "")
        val old = prefs.getString("history", "") ?: ""
        val history = (listOf("$stamp | $controllerName | $controllerStatus") + old.lines().filter { it.isNotBlank() }).take(20).joinToString("\n")
        val editor = prefs.edit().putString("history", history).putString(reportKey, report)
        prefs.all.keys.filter { it.startsWith("report_") }.sorted().dropLast(19).forEach { editor.remove(it) }
        editor.apply()
        reportHistory = history
        loadSavedReports()
        val pdf = PdfDocument()
        val paint = Paint().apply { textSize = 12f; color = android.graphics.Color.BLACK; isAntiAlias = true }
        var pageNumber = 0
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        var y = 48f
        fun nextPage() {
            pdf.finishPage(page)
            page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
            y = 48f
        }
        report.lines().forEach { line ->
            val words = line.split(" ")
            var current = ""
            val wrapped = mutableListOf<String>()
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) > 510f && current.isNotEmpty()) {
                    wrapped.add(current)
                    current = word
                } else current = candidate
            }
            if (current.isNotEmpty()) wrapped.add(current)
            if (wrapped.isEmpty()) wrapped.add("")
            wrapped.forEach { textLine ->
                if (y > 790f) nextPage()
                page.canvas.drawText(textLine, 40f, y, paint)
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
        if (leftOffset >= 0.03f) notes.add("Analog kiri menunjukkan pergeseran mentah " + fmt(leftOffset) + " (ambang pemeriksaan 0,03). Pastikan stik dilepas dan ulangi pengukuran untuk membedakan drift dari noise.")
        if (rightOffset >= 0.03f) notes.add("Analog kanan menunjukkan pergeseran mentah " + fmt(rightOffset) + " (ambang pemeriksaan 0,03). Pastikan stik dilepas dan ulangi pengukuran untuk membedakan drift dari noise.")
        if (leftSectors.size >= 18 && leftMaxRadius < 0.75f) notes.add("Jangkauan analog kiri tampak terbatas. Periksa mekanisme, potensiometer, dan jalur PCB.")
        if (rightSectors.size >= 18 && rightMaxRadius < 0.75f) notes.add("Jangkauan analog kanan tampak terbatas. Periksa mekanisme, potensiometer, dan jalur PCB.")
        if (notes.isEmpty()) notes.add("Belum terlihat indikasi kuat dari data yang terkumpul. Selesaikan sapuan 360° dan uji semua tombol untuk hasil lebih baik.")
        notes.add("Saran ini indikasi awal, bukan vonis kerusakan komponen.")
        return notes.joinToString("\n")
    }

    private fun driftStatus(x: Float, y: Float, centerX: Float, centerY: Float): String {
        val offset = hypot(x - centerX, y - centerY)
        return "Drift mentah: ${fmt(offset)} • " + if (offset >= 0.03f) "pergeseran terdeteksi" else "stabil pada ambang 0,03"
    }

    private fun updateDpadDirection(label: String, active: Boolean) {
        if (active) {
            if (!pressedButtons.contains(label)) pressedButtons.add(label)
            markButtonObserved(label)
        } else {
            pressedButtons.remove(label)
        }
    }

    private fun updateDpadFromHat(x: Float, y: Float) {
        val nextLeft = x < -0.5f; val nextRight = x > 0.5f
        val nextUp = y < -0.5f; val nextDown = y > 0.5f
        if (nextLeft != hatLeft) { hatLeft = nextLeft; updateDpadDirection("DPAD KIRI", nextLeft) }
        if (nextRight != hatRight) { hatRight = nextRight; updateDpadDirection("DPAD KANAN", nextRight) }
        if (nextUp != hatUp) { hatUp = nextUp; updateDpadDirection("DPAD ATAS", nextUp) }
        if (nextDown != hatDown) { hatDown = nextDown; updateDpadDirection("DPAD BAWAH", nextDown) }
    }

    private fun resetHatState() {
        if (hatLeft) updateDpadDirection("DPAD KIRI", false)
        if (hatRight) updateDpadDirection("DPAD KANAN", false)
        if (hatUp) updateDpadDirection("DPAD ATAS", false)
        if (hatDown) updateDpadDirection("DPAD BAWAH", false)
        hatLeft = false; hatRight = false; hatUp = false; hatDown = false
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
        val hasDeviceProfile = prefs.getBoolean("${key}_saved", false)
        if (hasDeviceProfile) {
            centerLeftX = prefs.getFloat("${key}_lx", 0f); centerLeftY = prefs.getFloat("${key}_ly", 0f)
            centerRightX = prefs.getFloat("${key}_rx", 0f); centerRightY = prefs.getFloat("${key}_ry", 0f)
            deadzone = prefs.getFloat("${key}_dz", 0.12f)
            calibrationSavedStatus = "Profil kalibrasi stik ini tersimpan"
        } else {
            // Kompatibilitas dengan profil global dari versi aplikasi sebelumnya.
            centerLeftX = prefs.getFloat("centerLeftX", 0f); centerLeftY = prefs.getFloat("centerLeftY", 0f)
            centerRightX = prefs.getFloat("centerRightX", 0f); centerRightY = prefs.getFloat("centerRightY", 0f)
            deadzone = prefs.getFloat("deadzone", 0.12f)
            calibrationSavedStatus = if (prefs.getBoolean("saved", false)) "Profil lama dipakai (belum khusus untuk stik ini)" else "Belum ada profil untuk stik ini"
        }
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
        val sources = event.source or (event.device?.sources ?: 0)
        val sourceMatch =
            (sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) ||
            (sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) ||
            (sources and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD)
        // Sebagian stik KW melaporkan tombol sebagai keyboard-like key event.
        val knownPadKey = event.keyCode in setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_MODE,
            KeyEvent.KEYCODE_BUTTON_1, KeyEvent.KEYCODE_BUTTON_2,
            KeyEvent.KEYCODE_BUTTON_3, KeyEvent.KEYCODE_BUTTON_4,
            KeyEvent.KEYCODE_BUTTON_5, KeyEvent.KEYCODE_BUTTON_6,
            KeyEvent.KEYCODE_BUTTON_7, KeyEvent.KEYCODE_BUTTON_8,
            KeyEvent.KEYCODE_BUTTON_9, KeyEvent.KEYCODE_BUTTON_10,
            KeyEvent.KEYCODE_BUTTON_11, KeyEvent.KEYCODE_BUTTON_12,
            KeyEvent.KEYCODE_BUTTON_13, KeyEvent.KEYCODE_BUTTON_14,
            KeyEvent.KEYCODE_BUTTON_15, KeyEvent.KEYCODE_BUTTON_16
        )
        val device = event.device
        // Some clone controllers/receivers are exposed as external HID keyboards.
        // This dedicated controller tester accepts external non-virtual keyboard input too.
        val externalHid = device != null && device.isExternal && !device.isVirtual &&
            ((sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD ||
             (sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD)
        return device != null && (sourceMatch || knownPadKey || isLikelyControllerDevice(device) || isKnownXbox360Device(device) || externalHid)
    }

    // Tangkap input gamepad di level Activity sebelum Compose menerima D-pad
    // sebagai navigasi fokus. Semua menu tetap dikendalikan dengan sentuhan layar.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val device = event.device
        if (isControllerEvent(event)) {
            // Ignore Android auto-repeat while a key is held. This prevents
            // event floods and unnecessary Compose state updates on clone pads.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount > 0) return true
            if (device != null && (isLikelyControllerDevice(device) || (device.isExternal && !device.isVirtual))) {
                if (android.os.SystemClock.elapsedRealtime() - lastKeyDiagnosticAt >= 500L) { lastKeyDiagnosticAt = android.os.SystemClock.elapsedRealtime(); recordDiagnosticEvent("KEY input aktif: id=${device.id} name=${device.name}") }
            }
            controllerStatus = "STIK TERHUBUNG"
            controllerName = device?.name ?: "Gamepad"
            if (activeInputDevice?.id != device?.id || activeInputDevice?.descriptor != device?.descriptor) {
                activateInputDevice(device)
            }
            val label = buttonName(event.keyCode)
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (!pressedButtons.contains(label)) pressedButtons.add(label)
                    markButtonObserved(label)
                    val rawEvent = "$label (kode ${event.keyCode}, sumber ${event.source}, perangkat ${device?.id ?: "-"})"
                    if (!expectedButtons.contains(label) && !rawButtonEvents.contains(rawEvent)) {
                        rawButtonEvents.add(rawEvent)
                        while (rawButtonEvents.size > 20) rawButtonEvents.removeAt(0)
                    }
                    lastInput = "Tombol ditekan: $label • keyCode ${event.keyCode}"
                }
                KeyEvent.ACTION_UP -> {
                    pressedButtons.remove(label)
                    lastInput = "Tombol dilepas: $label"
                }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isControllerEvent(event)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            event.device?.let { activateInputDevice(it) }
            val label = buttonName(keyCode); if (!pressedButtons.contains(label)) pressedButtons.add(label); markButtonObserved(label)
            val rawEvent = "$label (kode $keyCode, sumber ${event.source}, perangkat ${event.device?.id ?: "-"})"
            if (!expectedButtons.contains(label) && !rawButtonEvents.contains(rawEvent)) { rawButtonEvents.add(rawEvent); while (rawButtonEvents.size > 20) rawButtonEvents.removeAt(0) }
            lastInput = "Tombol ditekan: $label • keyCode $keyCode"; return true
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

    /**
     * Fallback untuk controller KW yang mengirim MotionEvent dengan source mask
     * tidak konsisten. Motion range perangkat juga dipakai untuk mengenali
     * joystick/gamepad, tanpa menganggap mouse atau touchpad sebagai stik.
     */
    private fun isControllerMotionEvent(event: MotionEvent): Boolean {
        val device = event.device ?: return false
        val source = event.source or device.sources
        val sourceMatch =
            (source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) ||
            (source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) ||
            (source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD)
        if (sourceMatch) return true

        val controllerAxes = setOf(
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y,
            MotionEvent.AXIS_RX, MotionEvent.AXIS_RY,
            MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
            MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
            MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS
        )
        return device.motionRanges.any { it.axis in controllerAxes } &&
            !event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            !event.isFromSource(InputDevice.SOURCE_TOUCHPAD)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.device != null && isLikelyControllerDevice(event.device)) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastMotionDiagnosticAt >= 750L) {
                lastMotionDiagnosticAt = now
                // Jangan menulis log Compose dari jalur MotionEvent berfrekuensi tinggi.
            }
        }
        if (event.isFromSource(InputDevice.SOURCE_TOUCHPAD) || event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            touchpadStatus = if (event.action == MotionEvent.ACTION_HOVER_MOVE || event.action == MotionEvent.ACTION_MOVE) "Gerakan terdeteksi" else "Input pointer terdeteksi"
            touchpadPosition = "X: ${event.x.toInt()} | Y: ${event.y.toInt()}"
            lastInput = "Aktivitas touchpad/pointer"
            return true
        }
        if (isControllerMotionEvent(event)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            if (activeInputDevice?.id != event.device?.id || activeInputDevice?.descriptor != event.device?.descriptor) {
                activateInputDevice(event.device)
            }
            // Beberapa stik KW mengirim D-pad sebagai hat axis, bukan KeyEvent.
            updateDpadFromHat(
                axis(event, MotionEvent.AXIS_HAT_X),
                axis(event, MotionEvent.AXIS_HAT_Y)
            )
            // Simpan input mentah tiap event, batasi Compose state ke sekitar 60 FPS agar event rate tinggi tidak membebani UI.
            rawLeftX = axis(event, MotionEvent.AXIS_X); rawLeftY = axis(event, MotionEvent.AXIS_Y)
            rawRightX = axisAny(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_Z, MotionEvent.AXIS_RUDDER, MotionEvent.AXIS_WHEEL); rawRightY = axisAny(event, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ)
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastAnalogUiUpdateAt >= 16L) {
                lastAnalogUiUpdateAt = now
                leftX = applyDeadzone(correctAxis(rawLeftX, centerLeftX), deadzone)
                leftY = applyDeadzone(correctAxis(rawLeftY, centerLeftY), deadzone)
                rightX = applyDeadzone(correctAxis(rawRightX, centerRightX), deadzone)
                rightY = applyDeadzone(correctAxis(rawRightY, centerRightY), deadzone)
                recordAnalog(leftX, leftY, leftSectors, true)
                recordAnalog(rightX, rightY, rightSectors, false)
                l2 = trigger(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE); r2 = trigger(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)
                l2Peak = maxOf(l2Peak, l2); r2Peak = maxOf(r2Peak, r2)
                if (l2 > 0.2f) { markButtonObserved("L2"); if (!pressedButtons.contains("L2")) pressedButtons.add("L2") } else pressedButtons.remove("L2")
                if (r2 > 0.2f) { markButtonObserved("R2"); if (!pressedButtons.contains("R2")) pressedButtons.add("R2") } else pressedButtons.remove("R2")
                lastInput = "Input analog diperbarui dari " + (event.device?.name ?: "Gamepad")
            }
            return true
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
        val ranges = event.device?.motionRanges?.map { it.axis }?.toSet().orEmpty()
        if (primary in ranges) return event.getAxisValue(primary).coerceIn(-1f, 1f)
        if (fallback != null && fallback in ranges) return event.getAxisValue(fallback).coerceIn(-1f, 1f)
        return 0f
    }

    private fun axisAny(event: MotionEvent, vararg candidates: Int): Float {
        val ranges = event.device?.motionRanges?.map { it.axis }?.toSet().orEmpty()
        val selected = candidates.firstOrNull { it in ranges } ?: return 0f
        return event.getAxisValue(selected).coerceIn(-1f, 1f)
    }

    private fun trigger(event: MotionEvent, primary: Int, fallback: Int): Float {
        // DualSense dan beberapa gamepad Android dapat melaporkan trigger
        // dengan rentang 0..1 atau -1..1. Normalisasi memakai rentang asli
        // perangkat agar pembacaan tekanan selalu konsisten dari 0% sampai 100%.
        val motionRanges = event.device?.motionRanges.orEmpty()
        val selectedRange = motionRanges.firstOrNull { it.axis == primary }
            ?: motionRanges.firstOrNull { it.axis == fallback }
            ?: return 0f
        val min = selectedRange.min
        val max = selectedRange.max
        val raw = event.getAxisValue(selectedRange.axis)
        if (max <= min) return raw.coerceIn(0f, 1f)
        return ((raw - min) / (max - min)).coerceIn(0f, 1f)
    }
}

@Composable
private fun DashboardHeroCard(connected: Boolean, deviceName: String, status: String, lastInput: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1424)), 
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C5A86)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("DS GAME • PUSAT DIAGNOSTIK", color = Color(0xFF6CEBFF), fontSize = 9.sp, letterSpacing = 1.1.sp)
                    Text("STICK DIAGNOSTIC", color = Color.White, fontSize = 20.sp, letterSpacing = 0.6.sp)
                    Text("Pemeriksaan controller PlayStation", color = Muted, fontSize = 10.sp)
                }
                Image(
                    painter = painterResource(id = R.drawable.ic_ds_game),
                    contentDescription = "Logo DS GAME",
                    modifier = Modifier.size(62.dp)
                )
            }
            Divider(color = Color(0xFF294363))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).background(if (connected) Color(0xFF4CF0A0) else Color(0xFFFFC857), RoundedCornerShape(50)))
                Text(
                    if (connected) "CONTROLLER TERHUBUNG" else "MENUNGGU KONEKSI",
                    color = if (connected) Color(0xFF62F2B1) else Color(0xFFFFD36B),
                    fontSize = 10.sp,
                    letterSpacing = 0.7.sp
                )
            }
            Text(if (connected) deviceName else status, color = Color.White, fontSize = 13.sp, maxLines = 2)
            Text("INPUT TERAKHIR  •  $lastInput", color = Muted, fontSize = 9.sp, maxLines = 2)
        }
    }
}

@Composable
private fun DashboardModeCard(title: String, subtitle: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 126.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1424)), 
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(34.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(11.dp)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(when { title.contains("3") -> "03"; title.contains("4") -> "04"; else -> "05" }, color = accent, fontSize = 14.sp)
            }
            Text(title, color = Color.White, fontSize = 11.sp, letterSpacing = 0.5.sp, maxLines = 1)
            Text(subtitle, color = Muted, fontSize = 10.sp, maxLines = 2)
            Text("BUKA PEMERIKSAAN  →", color = accent, fontSize = 9.sp, letterSpacing = 0.5.sp)
        }
    }
}

@Composable
private fun DSBrandHeader(connected: Boolean, deviceName: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF090F1C)), 
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C5A87)),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF0A172A), Color(0xFF10182B), Color(0xFF111A2B))))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Image(painter = painterResource(id = R.drawable.ic_ds_game), contentDescription = "Logo DS GAME", modifier = Modifier.size(52.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DS GAME", color = Color.White, fontSize = 20.sp, letterSpacing = 1.2.sp)
                    Text("STICK DIAGNOSTIC", color = Color(0xFF72DFFF), fontSize = 9.sp, letterSpacing = 1.3.sp)
                    Text("CREATOR • RMD", color = Color(0xFF8FA9D8), fontSize = 9.sp, letterSpacing = 0.7.sp)
                }
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = if (connected) Color(0xFF123E38) else Color(0xFF382B22),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (connected) Color(0xFF35DDA5) else Color(0xFFFFB85C))
                ) {
                    Text(
                        if (connected) "● STIK AKTIF" else "● STANDBY",
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        color = if (connected) Color(0xFF5CF2B2) else Color(0xFFFFC56B),
                        fontSize = 9.sp
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(if (connected) deviceName.take(16) else "MENUNGGU STIK", color = Muted, fontSize = 8.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun DSNavigationBar(selected: String, onSelect: (String) -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D152A)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF263858))) {
        Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("DASHBOARD", "TES PS3", "TES PS4", "TES PS5").forEachIndexed { index, item ->
                val active = selected == item
                Surface(onClick = { onSelect(item) }, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp), color = if (active) Color(0xFF194B78) else Color.Transparent,
                    border = if (active) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF37DFFF)) else null) {
                    Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(listOf("⌂", "Ⅲ", "Ⅳ", "Ⅴ")[index], color = if (active) Color(0xFF67E8FF) else Muted, fontSize = 14.sp)
                        Text(item, color = if (active) Color.White else Muted, fontSize = 8.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionMiniStatus(label: String, value: String, active: Boolean, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1428)),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) Color(0xFF245E75) else Color(0xFF34415D))) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = Muted, fontSize = 8.sp, maxLines = 1)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(6.dp).background(if (active) Color(0xFF42D6A0) else Color(0xFF9A7B4C), RoundedCornerShape(50)))
                Text(value, color = if (active) Color(0xFF66DDB5) else Color(0xFFCFB17D), fontSize = 9.sp, maxLines = 2)
            }
        }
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
    val shown = if (isTrigger) "${(value.coerceIn(0f, 1f) * 100).toInt()}%" else String.format(Locale.US, "%.2f", value)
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
private fun NeonCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111B32)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C5685)), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(18.dp).background(Brush.verticalGradient(listOf(Color(0xFF27DFFF), Color(0xFF557BFF))), RoundedCornerShape(4.dp)))
                Spacer(Modifier.width(9.dp))
                Text(title, color = Color(0xFFE0E8FF), fontSize = 12.sp, letterSpacing = 1.sp)
            }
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
    @Composable fun key(label: String, active: Boolean, wide: Boolean = false) {
        Card(
            // Ukuran tombol dibuat tetap agar perubahan status tekan L2/R2
            // hanya mengubah warna, bukan tinggi/lebar diagram.
            modifier = Modifier.width(if (wide) 66.dp else 48.dp).height(42.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = if (active) Color(0xFF00A9E8) else Color(0xFF10182D)),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) lit else Color(0xFF9D8BFF))
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(label, color = if (active) Color.White else Color(0xFFD8D5FF), fontSize = 10.sp)
            }
        }
    }
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("LAYOUT TOMBOL STIK", color = lit, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { key("L2", pressed.contains("L2")); key("L1", pressed.contains("L1")) }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { key("R1", pressed.contains("R1")); key("R2", pressed.contains("R2")) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                key("▲", pressed.contains("DPAD ATAS"))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { key("◀", pressed.contains("DPAD KIRI")); key("▶", pressed.contains("DPAD KANAN")) }
                key("▼", pressed.contains("DPAD BAWAH"))
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { key("△", pressed.contains("TRIANGLE / Y")); key("○", pressed.contains("CIRCLE / B")) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { key("□", pressed.contains("SQUARE / X")); key("✕", pressed.contains("CROSS / A")) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            key("L3", pressed.contains("L3")); Spacer(Modifier.width(12.dp)); key("SHARE", pressed.contains("SHARE / SELECT"), true)
            Spacer(Modifier.width(12.dp)); key("OPTIONS", pressed.contains("OPTIONS / START"), true); Spacer(Modifier.width(12.dp)); key("R3", pressed.contains("R3"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { key("PS", pressed.contains("PS / HOME")) }
        Text("Tombol menyala saat input terdeteksi", color = Muted, fontSize = 9.sp)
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