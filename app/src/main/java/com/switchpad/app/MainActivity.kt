package com.switchpad.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import java.util.concurrent.Executors

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF202020)
private val White = Color(0xFFF4F4F4)
private val Muted = Color(0xFF999999)

class MainActivity : ComponentActivity() {
    private var hid by mutableStateOf<BluetoothHidDevice?>(null)
    private var host by mutableStateOf<BluetoothDevice?>(null)
    private var buttonMask: Int = 0
    private var axisLX = 0f
    private var axisLY = 0f
    private var axisRX = 0f
    private var axisRY = 0f
    private var hidStatus by mutableStateOf("Bluetooth not connected")
    private val executor = Executors.newSingleThreadExecutor()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hid = proxy as BluetoothHidDevice
                registerHid()
            }
        }
        override fun onServiceDisconnected(profile: Int) {
            hid = null
            host = null
            hidStatus = "Bluetooth service disconnected"
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            hidStatus = if (registered) "Gamepad ready · pair from your other device" else "HID registration unavailable"
        }
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                host = device
                hidStatus = "Connected to ${safeName(device)}"
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                host = null
                hidStatus = "Disconnected"
            }
        }
    }

    private fun safeName(device: BluetoothDevice): String =
        try { device.name ?: "device" } catch (_: SecurityException) { "device" }

    private fun registerHid() {
        val service = hid ?: return
        try {
            val sdp = BluetoothHidDeviceAppSdpSettings(
                "SWITCHPAD Gamepad", "Custom Bluetooth game controller", "SWITCHPAD",
                BluetoothHidDevice.SUBCLASS2_GAMEPAD, HID_DESCRIPTOR
            )
            service.registerApp(sdp, null, null, executor, callback)
        } catch (_: SecurityException) {
            hidStatus = "Bluetooth permission needed"
        } catch (_: Exception) {
            hidStatus = "This phone did not allow HID registration"
        }
    }

    private fun startBluetooth() {
        val needed = if (Build.VERSION.SDK_INT >= 31) arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE
        ) else emptyArray()
        if (needed.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            permissions.launch(needed)
            return
        }
        try {
            val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = manager.adapter
            if (adapter == null || !adapter.isEnabled) {
                hidStatus = "Turn on Bluetooth first"
                return
            }
            adapter.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
            hidStatus = "Starting Bluetooth gamepad…"
        } catch (_: Exception) {
            hidStatus = "Bluetooth HID is unavailable on this device"
        }
    }

    private fun sendCurrentReport() {
        val device = host ?: return
        val service = hid ?: return
        try {
            fun axis(v: Float) = (128 + (v.coerceIn(-1f, 1f) * 127)).roundToInt().toByte()
            val report = byteArrayOf(
                (buttonMask and 0xFF).toByte(),
                ((buttonMask shr 8) and 0xFF).toByte(),
                8, axis(axisLX), axis(axisLY), axis(axisRX), axis(axisRY)
            )
            service.sendReport(device, 1, report)
        } catch (_: Exception) { }
    }

    fun sendButton(index: Int, pressed: Boolean) {
        if (index !in 0..11) return
        if (pressed) buttonMask = buttonMask or (1 shl index)
        else buttonMask = buttonMask and (1 shl index).inv()
        sendCurrentReport()
    }

    fun sendAxes(lx: Float, ly: Float, rx: Float, ry: Float) {
        axisLX = lx; axisLY = ly; axisRX = rx; axisRY = ry
        sendCurrentReport()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Black, surface = Panel, primary = White,
                onBackground = White, onSurface = White, onPrimary = Black
            )) {
                SwitchPadApp(
                    status = hidStatus,
                    connected = host != null,
                    onConnect = { startBluetooth() },
                    onButton = { i, down -> sendButton(i, down) },
                    onAxes = { a,b,c,d -> sendAxes(a,b,c,d) }
                )
            }
        }
    }

    override fun onDestroy() {
        try { hid?.unregisterApp() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        // Generic HID gamepad: 12 buttons, four 8-bit axes and a 4-bit hat switch.
        private val HID_DESCRIPTOR = byteArrayOf(
            0x05,0x01,0x09,0x05,0xA1.toByte(),0x01,0x85.toByte(),0x01,
            0x05,0x09,0x19,0x01,0x29,0x0C,0x15,0x00,0x25,0x01,0x95.toByte(),0x0C,0x75,0x01,0x81.toByte(),0x02,
            0x05,0x01,0x09,0x39,0x15,0x00,0x25,0x07,0x35,0x00,0x46,0x3B,0x01,0x65,0x14,0x75,0x04,0x95.toByte(),0x01,0x81.toByte(),0x42,
            0x05,0x01,0x09,0x30,0x09,0x31,0x09,0x33,0x09,0x34,0x15,0x00,0x26,0xFF.toByte(),0x00,0x75,0x08,0x95.toByte(),0x04,0x81.toByte(),0x02,
            0xC0.toByte()
        )
    }
}

private data class Control(val id: String, val label: String, val x: Float, val y: Float, val size: Float, val kind: String)
private val initialControls = listOf(
    Control("leftStick","L-STICK",0.12f,0.56f,100f,"stick"),
    Control("rightStick","R-STICK",0.82f,0.56f,100f,"stick"),
    Control("A","A",0.91f,0.57f,48f,"button"),
    Control("B","B",0.85f,0.43f,48f,"button"),
    Control("X","X",0.85f,0.71f,48f,"button"),
    Control("Y","Y",0.79f,0.57f,48f,"button"),
    Control("L1","L1",0.16f,0.12f,48f,"button"),
    Control("R1","R1",0.84f,0.12f,48f,"button"),
    Control("START","START",0.56f,0.12f,44f,"button"),
    Control("SELECT","SELECT",0.44f,0.12f,44f,"button")
)

@Composable
private fun SwitchPadApp(
    status: String, connected: Boolean, onConnect: () -> Unit,
    onButton: (Int, Boolean) -> Unit, onAxes: (Float,Float,Float,Float) -> Unit
) {
    var game by remember { mutableStateOf("PPSSPP") }
    var edit by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("leftStick") }
    var controls by remember { mutableStateOf(initialControls) }
    var showSettings by remember { mutableStateOf(false) }
    var sensitivity by remember { mutableFloatStateOf(1f) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("switchpad", Context.MODE_PRIVATE) }

    LaunchedEffect(Unit) {
        val saved = prefs.getString("profile", null)
        if (saved != null) game = saved
    }
    LaunchedEffect(game) { prefs.edit().putString("profile", game).apply() }

    Column(Modifier.fillMaxSize().background(Black).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("SWITCHPAD", fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("CUSTOM BLUETOOTH GAMEPAD", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (connected) "CONNECTED" else status, color = if (connected) White else Muted, fontSize = 10.sp, maxLines = 1)
                OutlinedButton(onClick = onConnect, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("CONNECT", fontSize = 10.sp) }
                OutlinedButton(onClick = { edit = !edit }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text(if(edit) "DONE" else "EDIT", fontSize = 10.sp) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("PPSSPP","SWITCH","STARDEW","MLBB","ROBLOX").forEach { name ->
                val label = when(name) { "STARDEW" -> "STARDEW VALLEY"; else -> name }
                FilterChip(selected = game == name, onClick = { game = name }, label = { Text(label, fontSize = 9.sp) })
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if(edit) "EDIT MODE · DRAG CONTROLS TO POSITION" else "GAMEPAD · $game", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            TextButton(onClick = { showSettings = true }) { Text("SETTINGS", fontSize = 10.sp) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF181818)).border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(16.dp))) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            controls.forEach { control ->
                val isSelected = selected == control.id
                val d = control.size.dp
                Box(
                    Modifier.offset { IntOffset((control.x * w - d.toPxSafe() / 2).roundToInt(), (control.y * h - d.toPxSafe() / 2).roundToInt()) }
                        .size(d)
                        .pointerInput(edit, control.id) {
                            if (edit) detectDragGestures { change, drag ->
                                change.consume()
                                controls = controls.map { c -> if(c.id == control.id) c.copy(
                                    x = (c.x + drag.x / w).coerceIn(0.03f,0.97f),
                                    y = (c.y + drag.y / h).coerceIn(0.08f,0.92f)
                                ) else c }
                                selected = control.id
                            }
                        }
                        .then(if(isSelected && edit) Modifier.border(1.dp, White, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (control.kind == "stick") {
                        var dx by remember(control.id) { mutableFloatStateOf(0f) }
                        var dy by remember(control.id) { mutableFloatStateOf(0f) }
                        Box(Modifier.fillMaxSize().clip(CircleShape)
                            .background(Color(0xFF252525)).border(2.dp, Color(0xFF777777), CircleShape)
                            .pointerInput(edit, control.id) {
                                if (!edit) detectDragGestures(
                                    onDragEnd = { dx=0f; dy=0f; onAxes(if(control.id=="leftStick") 0f else 0f,0f,0f,0f) }
                                ) { change, drag ->
                                    change.consume()
                                    dx = (dx + drag.x / (size.width/2f)).coerceIn(-1f,1f)
                                    dy = (dy + drag.y / (size.height/2f)).coerceIn(-1f,1f)
                                    if(control.id=="leftStick") onAxes(dx,dy,0f,0f) else onAxes(0f,0f,dx,dy)
                                }
                            }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawCircle(Color(0xFF555555), radius=size.minDimension*0.29f, center=Offset(size.width/2,size.height/2))
                                drawCircle(White, radius=size.minDimension*0.19f, center=Offset(size.width/2 + dx*size.width*0.25f,size.height/2 + dy*size.height*0.25f))
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(White).pointerInput(edit, control.id) {
                            if (!edit) detectDragGestures(onDragStart = { onButton(buttonIndex(control.id),true) }, onDragEnd = { onButton(buttonIndex(control.id),false) }, onDragCancel = { onButton(buttonIndex(control.id),false) }) { change, _ -> change.consume() }
                        }, contentAlignment = Alignment.Center) {
                            Text(control.label, color=Black, fontWeight=FontWeight.Bold, fontSize=if(control.size<45) 9.sp else 12.sp)
                        }
                    }
                    if(edit) {
                        Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(Color(0xFF888888)))
                    }
                }
            }
        }
        if(edit) {
            val c = controls.firstOrNull { it.id == selected }
            Row(Modifier.fillMaxWidth().padding(top=6.dp), verticalAlignment=Alignment.CenterVertically) {
                Text("SIZE", color=Muted, fontSize=10.sp)
                Slider(value=c?.size ?: 60f, onValueChange={ v -> controls=controls.map { if(it.id==selected) it.copy(size=v) else it } }, valueRange=32f..150f, modifier=Modifier.weight(1f))
                Text("${(c?.size ?: 60f).toInt()}dp", color=White, fontSize=10.sp)
                TextButton(onClick={ controls=initialControls }) { Text("RESET", fontSize=10.sp) }
            }
        }
    }
    if(showSettings) {
        AlertDialog(onDismissRequest={showSettings=false}, title={Text("Controller settings")}, text={
            Column {
                Text("Joystick sensitivity")
                Slider(value=sensitivity,onValueChange={sensitivity=it},valueRange=0.3f..2f)
                Text("Layout positions and sizes are editable in EDIT mode.")
                Text("Profiles are saved locally as you switch games.", color=Muted)
            }
        }, confirmButton={ TextButton(onClick={showSettings=false}) { Text("DONE") } }, containerColor=Panel, titleContentColor=White, textContentColor=White)
    }
}

private fun buttonIndex(id: String): Int = when(id) {
    "A" -> 0; "B" -> 1; "X" -> 2; "Y" -> 3; "L1" -> 4; "R1" -> 5; "START" -> 6; "SELECT" -> 7; else -> 0
}
private fun androidx.compose.ui.unit.Dp.toPxSafe(): Float = value * 1.5f
