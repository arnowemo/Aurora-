package com.aurora.app

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aurora.app.alarm.AlarmScheduler
import com.aurora.app.alarm.AlarmStore
import com.aurora.app.alarm.AlarmPlaybackService
import com.aurora.app.lighting.BledomController
import com.aurora.app.lighting.BledomDevice
import com.aurora.app.scene.ScenePreviewPlayer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        val store = AlarmStore(this)
        if (store.enabled) {
            val scheduler = AlarmScheduler(this)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                (getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() == true)) {
                scheduler.schedule(store.hour, store.minute, store.repeatDaysMask)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AuroraApp() }
    }
}

private data class AuroraScene(
    val title: String, val subtitle: String, val duration: String,
    val icon: String, val colors: List<Color>
)

private val scenes = listOf(
    AuroraScene("Océan", "L'écume rencontre le soleil", "30 min", "🌊", listOf(Color(0xFF123C56), Color(0xFFDB986D))),
    AuroraScene("Forêt brumeuse", "Le chant du premier matin", "25 min", "🌲", listOf(Color(0xFF173C35), Color(0xFFC49A69))),
    AuroraScene("Au-dessus des nuages", "L'aube sur les sommets", "35 min", "🏔️", listOf(Color(0xFF344A68), Color(0xFFE7AE83))),
    AuroraScene("Jardin zen", "Une respiration après l'autre", "20 min", "🪷", listOf(Color(0xFF51405C), Color(0xFFE4B58B))),
    AuroraScene("Aurores boréales", "Le silence du grand nord", "40 min", "🌌", listOf(Color(0xFF123E46), Color(0xFF79659B))),
    AuroraScene("Pluie lointaine", "Le refuge avant le jour", "30 min", "🌧️", listOf(Color(0xFF303B50), Color(0xFFB38D85)))
)

@Composable
private fun AuroraApp() {
    val context = LocalContext.current
    val scheduler = remember { AlarmScheduler(context) }
    val store = remember { AlarmStore(context) }
    val bledomController = remember { BledomController(context) }
    val scenePreview = remember { ScenePreviewPlayer(context) }
    var previewing by remember { mutableStateOf(false) }
    var previewMessage by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            scenePreview.release()
            bledomController.disconnect()
        }
    }
    var tab by remember { mutableIntStateOf(0) }
    var selectedScene by remember { mutableIntStateOf(store.sceneIndex.coerceIn(scenes.indices)) }
    var alarmTime by remember { mutableStateOf(String.format(Locale.FRANCE, "%02d:%02d", store.hour, store.minute)) }
    var alarmEnabled by remember { mutableStateOf(store.enabled) }
    var brightness by remember { mutableFloatStateOf(store.brightness.coerceIn(0f, 1f)) }
    var sunriseDuration by remember { mutableIntStateOf(store.sunriseDurationMinutes) }
    var maxVolume by remember { mutableFloatStateOf(store.alarmMaxVolume) }
    var repeatDaysMask by remember { mutableIntStateOf(store.repeatDaysMask) }
    var showAlarmDialog by remember { mutableStateOf(false) }
    var exactAlarmMessage by remember { mutableStateOf<String?>(null) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val picked = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        store.alarmSoundUri = picked?.toString()
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(showAlarmDialog) {
        if (showAlarmDialog) {
            val parts = alarmTime.split(":")
            TimePickerDialog(
                context,
                { _, h, m ->
                    alarmTime = String.format(Locale.FRANCE, "%02d:%02d", h, m)
                    store.hour = h
                    store.minute = m
                    store.enabled = true
                    alarmEnabled = true
                    val exact = scheduler.schedule(h, m, repeatDaysMask)
                    exactAlarmMessage = if (exact) null else "L'alarme est programmée, mais Android peut la déclencher avec un léger retard. Autorisez les alarmes exactes dans les réglages pour une précision maximale."
                    showAlarmDialog = false
                },
                parts.getOrNull(0)?.toIntOrNull() ?: 7,
                parts.getOrNull(1)?.toIntOrNull() ?: 0,
                true
            ).apply { setOnDismissListener { showAlarmDialog = false } }.show()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFE9B887), secondary = Color(0xFFB9C9C4),
        background = Color(0xFF090D14), surface = Color(0xFF151C27),
        onBackground = Color(0xFFF4F0EA), onSurface = Color(0xFFF4F0EA)
    )) {
        Scaffold(
            containerColor = Color(0xFF090D14),
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF101722), contentColor = Color(0xFFE9B887)) {
                    NavigationBarItem(tab == 0, { tab = 0 }, icon = { Icon(Icons.Rounded.Home, null) }, label = { Text("Accueil") })
                    NavigationBarItem(tab == 1, { tab = 1 }, icon = { Icon(Icons.Rounded.Waves, null) }, label = { Text("Scènes") })
                    NavigationBarItem(tab == 2, { tab = 2 }, icon = { Icon(Icons.Rounded.LightMode, null) }, label = { Text("Lumière") })
                    NavigationBarItem(tab == 3, { tab = 3 }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Réglages") })
                }
            }
        ) { padding ->
            when (tab) {
                0 -> HomeScreen(padding, alarmTime, alarmEnabled, scenes[selectedScene], sunriseDuration, { showAlarmDialog = true }, { tab = 1 }, {
                    scheduler.cancel()
                    store.enabled = false
                    alarmEnabled = false
                    exactAlarmMessage = "Réveil désactivé."
                })
                1 -> ScenesScreen(
                    padding, selectedScene, previewing, previewMessage,
                    onSelect = {
                        selectedScene = it
                        store.sceneIndex = it
                        if (previewing) {
                            scenePreview.start(it, bledomController, brightness) { previewMessage = it }
                        }
                    },
                    onPreview = {
                        if (previewing) {
                            scenePreview.stop()
                            previewing = false
                            previewMessage = "Aperçu arrêté."
                        } else {
                            scenePreview.start(selectedScene, bledomController, brightness) { previewMessage = it }
                            previewing = true
                        }
                    }
                )
                2 -> LightingScreen(padding, brightness, bledomController, onBrightness = {
                    brightness = it
                    store.brightness = it
                })
                else -> SettingsScreen(padding, exactAlarmMessage, sunriseDuration, maxVolume, repeatDaysMask,
                    { value -> sunriseDuration = value; store.sunriseDurationMinutes = value },
                    { value -> maxVolume = value; store.alarmMaxVolume = value },
                    { value ->
                        repeatDaysMask = value
                        store.repeatDaysMask = value
                        if (alarmEnabled) scheduler.schedule(store.hour, store.minute, value)
                    }, {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                }, {
                    val pickIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choisir le son du réveil")
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        store.alarmSoundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                    }
                    ringtonePicker.launch(pickIntent)
                }, {
                    AlarmPlaybackService.test(context)
                })
            }
        }
    }
}

@Composable
private fun HomeScreen(
    padding: PaddingValues, alarmTime: String, alarmEnabled: Boolean, scene: AuroraScene, sunriseDuration: Int,
    onSetAlarm: () -> Unit, onOpenScenes: () -> Unit, onDisableAlarm: () -> Unit
) {
    val today = remember { SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Calendar.getInstance().time) }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Text("A U R O R A", color = Color(0xFFE9B887), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
            Spacer(Modifier.height(9.dp))
            Text("L'aube, à votre rythme.", fontSize = 27.sp, fontWeight = FontWeight.Light)
            Text(today.replaceFirstChar { it.uppercase() }, color = Color(0xFF929EAA), fontSize = 13.sp)
        }
        item {
            Box(
                Modifier.fillMaxWidth().height(270.dp).clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(scene.colors)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(112.dp).clip(CircleShape).background(
                        Brush.radialGradient(listOf(Color(0xFFFFE6B8), Color(0x55FFD6A0), Color.Transparent))
                    ), contentAlignment = Alignment.Center) { Text(scene.icon, fontSize = 43.sp) }
                    Spacer(Modifier.height(12.dp))
                    Text("VOTRE PROCHAIN MATIN", color = Color.White.copy(alpha = .72f), fontSize = 10.sp, letterSpacing = 2.sp)
                    Text(if (alarmEnabled) alarmTime else "07:00", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light)
                    Text(scene.title, color = Color.White.copy(alpha = .86f), fontSize = 14.sp)
                    if (alarmEnabled) Text("RÉPÉTITION PROGRAMMÉE", color = Color.White.copy(alpha = .62f), fontSize = 9.sp, letterSpacing = 1.4.sp)
                }
                Text("APERÇU", Modifier.align(Alignment.TopEnd).padding(18.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .18f)).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = Color.White, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onSetAlarm, Modifier.weight(1f).height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE9B887), contentColor = Color(0xFF17202A)),
                    shape = RoundedCornerShape(17.dp)) {
                    Icon(Icons.Rounded.Alarm, null); Spacer(Modifier.width(8.dp))
                    Text(if (alarmEnabled) "Modifier le réveil" else "Programmer", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = onOpenScenes, Modifier.height(54.dp), shape = RoundedCornerShape(17.dp),
                    border = BorderStroke(1.dp, Color(0xFF3B4654))) { Text("Explorer") }
            }
            if (alarmEnabled) {
                TextButton(onClick = onDisableAlarm) { Text("Désactiver le réveil", color = Color(0xFFE9B887)) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Votre rituel", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text("Une montée en douceur sur $sunriseDuration minutes", color = Color(0xFF929EAA), fontSize = 12.sp)
                }
                Text("$sunriseDuration MIN", color = Color(0xFFE9B887), fontSize = 11.sp, letterSpacing = 1.sp)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(Color(0xFF20263A), Color(0xFF59465B), Color(0xFFB16E5C), Color(0xFFE8AD7D), Color(0xFFFFDDB0)).forEach { color ->
                    Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(color))
                }
            }
            Text("Nuit  →  Aube  →  Lumière du matin", color = Color(0xFF929EAA), fontSize = 11.sp)
        }
    }
}

@Composable
private fun ScenesScreen(
    padding: PaddingValues, selected: Int, previewing: Boolean, previewMessage: String?,
    onSelect: (Int) -> Unit, onPreview: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("COLLECTION", color = Color(0xFFE9B887), fontSize = 11.sp, letterSpacing = 3.sp)
            Spacer(Modifier.height(7.dp))
            Text("Choisissez votre horizon", fontSize = 25.sp, fontWeight = FontWeight.Light)
            Text("Chaque scène associe une lumière, une atmosphère et un paysage sonore.", color = Color(0xFF929EAA), fontSize = 13.sp)
            Button(onClick = onPreview, modifier = Modifier.fillMaxWidth()) {
                Text(if (previewing) "Arrêter l'aperçu" else "Écouter et voir la scène")
            }
            if (previewMessage != null) {
                Text(previewMessage, color = Color(0xFFE9B887), fontSize = 12.sp)
            }
        }
        items(scenes.indices.toList()) { index ->
            val scene = scenes[index]
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(scene.colors)).clickable { onSelect(index) }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(scene.icon, fontSize = 34.sp); Spacer(Modifier.width(15.dp))
                Column(Modifier.weight(1f)) {
                    Text(scene.title, fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 17.sp)
                    Text(scene.subtitle, color = Color.White.copy(alpha = .76f), fontSize = 12.sp)
                    Text(scene.duration, color = Color.White.copy(alpha = .65f), fontSize = 10.sp)
                }
                if (selected == index) Icon(Icons.Rounded.Check, null, tint = Color.White)
            }
        }
    }
}

@Composable
private fun LightingScreen(padding: PaddingValues, brightness: Float, controller: BledomController, onBrightness: (Float) -> Unit) {
    val context = LocalContext.current
    var devices by remember { mutableStateOf<List<BledomDevice>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var connectedAddresses by remember { mutableStateOf<Set<String>>(emptySet()) }
    var status by remember { mutableStateOf("Aucun ruban connecté.") }
    var selectedAddress by remember { mutableStateOf<String?>(null) }
    var stripOn by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allowed = if (Build.VERSION.SDK_INT >= 31) {
            grants[Manifest.permission.BLUETOOTH_SCAN] == true && grants[Manifest.permission.BLUETOOTH_CONNECT] == true
        } else grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (allowed) {
            scanning = true
            controller.scan({ devices = it }, { scanning = false })
        } else status = "Autorise le Bluetooth à proximité pour rechercher ton ruban."
    }
    fun startScan() {
        val permissions = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            devices = emptyList()
            scanning = true
            status = "Recherche des contrôleurs BLEDOM…"
            controller.scan({ devices = it }, { scanning = false })
        } else permissionLauncher.launch(missing.toTypedArray())
    }

    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("LUMIÈRE", color = Color(0xFFE9B887), fontSize = 11.sp, letterSpacing = 3.sp)
        Text("Réveillez la pièce.", fontSize = 27.sp, fontWeight = FontWeight.Light)
        Text("AURORA peut maintenant rechercher les contrôleurs BLEDOM compatibles avec DuoCo Strip.", color = Color(0xFF929EAA), fontSize = 14.sp)
        Box(Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF332B43), Color(0xFFB77D63), Color(0xFFFFD9A3))),
                ), contentAlignment = Alignment.Center) {
            Text("☀", fontSize = 64.sp, color = Color(0xFFFFE6B8))
        }
        Text("Intensité maximale · " + (brightness * 100).toInt() + " %", fontWeight = FontWeight.Medium)
        Slider(value = brightness, onValueChange = {
            onBrightness(it)
            if (connectedAddresses.isNotEmpty()) controller.setBrightness((it * 100).toInt())
        }, colors = SliderDefaults.colors(thumbColor = Color(0xFFE9B887), activeTrackColor = Color(0xFFE9B887)))
        HorizontalDivider(color = Color(0xFF293342))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bluetooth, null, tint = Color(0xFFE9B887))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Ruban LED Bluetooth", fontWeight = FontWeight.SemiBold)
                Text(if (connectedAddresses.isNotEmpty()) "${connectedAddresses.size} ruban(s) connecté(s)" else "DuoCo Strip · BLEDOM détectable", color = Color(0xFF929EAA), fontSize = 11.sp)
            }
            if (connectedAddresses.isNotEmpty()) {
                Switch(checked = stripOn, onCheckedChange = {
                    stripOn = it
                    controller.setPower(it)
                    if (it) {
                        controller.setColor(255, 170, 105)
                        controller.setBrightness((brightness * 100).toInt())
                    }
                })
            }
        }
        Button(onClick = { startScan() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Bluetooth, null)
            Spacer(Modifier.width(8.dp))
            Text(if (scanning) "Recherche en cours…" else "Rechercher mon ruban")
        }
        Text(status, color = Color(0xFFE9B887), fontSize = 12.sp)
        if (devices.isNotEmpty()) {
            Text("CONTRÔLEURS DÉTECTÉS", color = Color(0xFF929EAA), fontSize = 10.sp, letterSpacing = 2.sp)
            devices.forEach { device ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF151C27))
                        .clickable {
                            selectedAddress = device.address
                            status = "Connexion à ${device.name}…"
                            controller.connect(device.device) { success, message ->
                                connectedAddresses = if (success) connectedAddresses + device.address else connectedAddresses - device.address
                                status = message
                                if (success) {
                                    stripOn = true
                                    controller.setPower(true)
                                    controller.setColor(255, 170, 105)
                                    controller.setBrightness((brightness * 100).toInt())
                                }
                            }
                        }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(device.name, fontWeight = FontWeight.SemiBold)
                        Text(device.address, color = Color(0xFF929EAA), fontSize = 11.sp)
                    }
                    Text(if (device.address in connectedAddresses) "Connecté" else "Connecter",
                        color = Color(0xFFE9B887), fontSize = 12.sp)
                }
            }
        } else if (!scanning) {
            Text("Deux appareils BLEDOM apparaissaient sur ta capture. Lance une recherche et sélectionne celui qui pilote ton ruban.", color = Color(0xFF929EAA), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SettingsScreen(padding: PaddingValues, message: String?, sunriseDuration: Int, maxVolume: Float, repeatDaysMask: Int, onDurationChange: (Int) -> Unit, onVolumeChange: (Float) -> Unit, onDaysChange: (Int) -> Unit, onExactAlarmSettings: () -> Unit, onChooseAlarmSound: () -> Unit, onTestAlarm: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("AURORA", color = Color(0xFFE9B887), fontSize = 11.sp, letterSpacing = 3.sp)
        Text("Préférences", fontSize = 27.sp, fontWeight = FontWeight.Light)
        Text("Jours de réveil", fontWeight = FontWeight.Medium)
        val dayLabels = listOf("L", "M", "M", "J", "V", "S", "D")
        val calendarDays = listOf(2, 3, 4, 5, 6, 7, 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            dayLabels.forEachIndexed { index, label ->
                val bit = 1 shl (calendarDays[index] - 1)
                FilterChip(
                    selected = (repeatDaysMask and bit) != 0,
                    onClick = {
                        val updated = repeatDaysMask xor bit
                        if (updated != 0) onDaysChange(updated)
                    },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text("Choisissez au moins un jour. La sélection est conservée après redémarrage.", color = Color(0xFF929EAA), fontSize = 11.sp)
        Text("Durée du lever de soleil · $sunriseDuration min", fontWeight = FontWeight.Medium)
        Slider(value = sunriseDuration.toFloat(), onValueChange = { onDurationChange(it.toInt()) },
            valueRange = 5f..60f, steps = 10,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFE9B887), activeTrackColor = Color(0xFFE9B887)))
        Text("Volume maximal · ${(maxVolume * 100).toInt()} %", fontWeight = FontWeight.Medium)
        Slider(value = maxVolume, onValueChange = onVolumeChange, valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFE9B887), activeTrackColor = Color(0xFFE9B887)))
        Text("Le son et la luminosité augmentent progressivement pendant cette durée.", color = Color(0xFF929EAA), fontSize = 12.sp)
        OutlinedButton(onClick = onChooseAlarmSound, modifier = Modifier.fillMaxWidth()) {
            Text("Choisir le son du réveil")
        }
        OutlinedButton(onClick = onTestAlarm, modifier = Modifier.fillMaxWidth()) {
            Text("Tester le réveil (15 secondes)")
        }
        SettingLine("Sonnerie", "Son système ou son personnalisé")
        SettingLine("Éclairage connecté", "DuoCo Strip · configuration matérielle requise")
        OutlinedButton(onClick = onExactAlarmSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Autoriser les alarmes précises")
        }
        if (message != null) Text(message, color = Color(0xFFE9B887), fontSize = 12.sp)
        SettingLine("Version", "0.8.0 · Ambiances immersives")
    }
}

@Composable
private fun SettingLine(title: String, value: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF151C27)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(value, color = Color(0xFF929EAA), fontSize = 12.sp)
        }
        Text("›", color = Color(0xFFE9B887), fontSize = 24.sp)
    }
}
