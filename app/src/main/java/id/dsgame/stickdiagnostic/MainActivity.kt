package id.dsgame.stickdiagnostic

import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var controllerStatus by mutableStateOf("Belum ada stik terdeteksi")
    private var lastInput by mutableStateOf("Tekan tombol atau gerakkan analog untuk mulai tes")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9B7BFF), secondary = Color(0xFFFF4568), background = Color(0xFF080D1D), surface = Color(0xFF151D35))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF080D1D)) {
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("DS GAME", color = Color(0xFFBBA7FF), fontSize = 15.sp)
                        Text("STICK DIAGNOSTIC", color = Color.White, fontSize = 27.sp)
                        Text("Developed by DS GAME | Created by RMD", color = Color.LightGray, fontSize = 12.sp)
                        InfoCard("STATUS KONEKSI", controllerStatus)
                        InfoCard("INPUT TERAKHIR", lastInput)
                        Text("MENU PENGUJIAN", color = Color.White, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { lastInput = "Tes tombol aktif. Tekan tombol pada stik." }) { Text("Tes Tombol") }
                            Button(onClick = { lastInput = "Tes analog aktif. Gerakkan kedua analog." }) { Text("Tes Analog") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { lastInput = "Kalibrasi lokal: profil sedang disiapkan." }) { Text("Kalibrasi") }
                            Button(onClick = { lastInput = "Riwayat tes akan tersedia pada tahap berikutnya." }) { Text("Riwayat") }
                        }
                        InfoCard("DONASI DS GAME", "Dukung pengembangan aplikasi secara sukarela. Semua fitur tetap dapat digunakan tanpa donasi.")
                        Text("QRIS Merchant DS GAME akan ditampilkan setelah aset gambar asli dimasukkan dan diuji pindai.", color = Color(0xFFB8C2DD), fontSize = 12.sp)
                        Text("Dukungan input bergantung pada perangkat, Android, dan jenis stik. Hubungkan stik melalui USB OTG atau Bluetooth.", color = Color(0xFF8995B5), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            controllerStatus = "Stik terdeteksi: ${event.device?.name ?: "Gamepad"}"
            lastInput = "Tombol keyCode=$keyCode"
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            controllerStatus = "Stik terdeteksi: ${event.device?.name ?: "Gamepad"}"
            val x = event.getAxisValue(MotionEvent.AXIS_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y)
            val rx = event.getAxisValue(MotionEvent.AXIS_Z)
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
            lastInput = "Analog L: ${"%.2f".format(x)}, ${"%.2f".format(y)} | R: ${"%.2f".format(rx)}, ${"%.2f".format(ry)}"
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF151D35))) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Color(0xFFBBA7FF), fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text(body, color = Color.White, fontSize = 14.sp)
        }
    }
}
