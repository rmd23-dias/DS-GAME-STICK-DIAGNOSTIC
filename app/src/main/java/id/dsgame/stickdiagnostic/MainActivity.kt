package id.dsgame.stickdiagnostic

import android.os.Bundle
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

private val Navy = Color(0xFF080D1D)
private val Panel = Color(0xFF151D35)
private val Purple = Color(0xFFBBA7FF)
private val Muted = Color(0xFF9AA7C5)

class MainActivity : ComponentActivity() {
    private var controllerStatus by mutableStateOf("Belum ada stik terdeteksi")
    private var controllerName by mutableStateOf("-")
    private var lastInput by mutableStateOf("Hubungkan stik melalui USB OTG atau Bluetooth")
    private var leftX by mutableFloatStateOf(0f)
    private var leftY by mutableFloatStateOf(0f)
    private var rightX by mutableFloatStateOf(0f)
    private var rightY by mutableFloatStateOf(0f)
    private var l2 by mutableFloatStateOf(0f)
    private var r2 by mutableFloatStateOf(0f)
    private val pressedButtons = mutableStateListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshConnectedControllers()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Color(0xFFFF4568), background = Navy, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Navy) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Text("DS GAME", color = Purple, fontSize = 15.sp)
                        Text("STICK DIAGNOSTIC", color = Color.White, fontSize = 26.sp)
                        Text("Developed by DS GAME | Created by RMD", color = Muted, fontSize = 11.sp)
                        InfoCard("STATUS KONEKSI", controllerStatus)
                        InfoCard("NAMA PERANGKAT", controllerName)
                        InfoCard("INPUT TERAKHIR", lastInput)
                        Text("TES TOMBOL", color = Color.White, fontSize = 16.sp)
                        InfoCard("TOMBOL YANG SEDANG DITEKAN", if (pressedButtons.isEmpty()) "Belum ada tombol ditekan" else pressedButtons.joinToString("  •  "))
                        Text("TES ANALOG", color = Color.White, fontSize = 16.sp)
                        AxisCard("ANALOG KIRI X", leftX)
                        AxisCard("ANALOG KIRI Y", leftY)
                        AxisCard("ANALOG KANAN X", rightX)
                        AxisCard("ANALOG KANAN Y", rightY)
                        Text("TES TRIGGER", color = Color.White, fontSize = 16.sp)
                        AxisCard("L2 / LT", l2, true)
                        AxisCard("R2 / RT", r2, true)
                        OutlinedButton(onClick = { leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f; l2 = 0f; r2 = 0f; pressedButtons.clear(); lastInput = "Nilai tes direset. Gerakkan stik untuk mulai lagi." }, modifier = Modifier.fillMaxWidth()) { Text("RESET NILAI TES") }
                        InfoCard("DONASI DS GAME", "Donasi bersifat sukarela. Semua fitur tetap dapat digunakan tanpa donasi. QRIS akan dimasukkan setelah gambar asli tersedia dan diuji pindai.")
                        Text("Catatan: pembacaan sumbu bergantung pada jenis stik, Android, dan pemetaan tombol perangkat. Nilai ini bukan bukti pasti kerusakan komponen.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); refreshConnectedControllers() }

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
        }
    }

    private fun isControllerEvent(event: KeyEvent): Boolean {
        val sources = event.device?.sources ?: event.source
        return (sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) || (sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isControllerEvent(event)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            val label = buttonName(keyCode); if (!pressedButtons.contains(label)) pressedButtons.add(label)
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
        KeyEvent.KEYCODE_BUTTON_MODE -> "PS / HOME"; else -> "KEY " + code
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            controllerStatus = "STIK TERHUBUNG"; controllerName = event.device?.name ?: "Gamepad"
            leftX = axis(event, MotionEvent.AXIS_X); leftY = axis(event, MotionEvent.AXIS_Y)
            rightX = axis(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RX); rightY = axis(event, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY)
            l2 = trigger(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE); r2 = trigger(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)
            lastInput = "Input analog diperbarui dari " + (event.device?.name ?: "Gamepad"); return true
        }
        return super.onGenericMotionEvent(event)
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
