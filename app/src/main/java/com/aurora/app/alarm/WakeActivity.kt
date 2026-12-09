package com.aurora.app.alarm

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WakeActivity : ComponentActivity() {
    private var ringtone: Ringtone? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        startAlarmSound(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE9B887), background = Color(0xFF090D14), surface = Color(0xFF151C27), onBackground = Color.White, onSurface = Color.White)) {
                WakeScreen(
                    onStop = { ringtone?.stop(); AlarmStore(this).enabled = false; AlarmScheduler(this).cancel(); finish() },
                    onSnooze = { ringtone?.stop(); AlarmScheduler(this).scheduleInMinutes(9); finish() }
                )
            }
        }
    }
    private fun startAlarmSound(context: Context) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = RingtoneManager.getRingtone(context, uri)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ringtone?.isLooping = true
        ringtone?.play()
    }
    override fun onDestroy() { ringtone?.stop(); super.onDestroy() }
}

@Composable
private fun WakeScreen(onStop: () -> Unit, onSnooze: () -> Unit) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    val glow = remember { Animatable(0.015f) }
    var now by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())) }
    LaunchedEffect(Unit) { glow.animateTo(store.brightness.coerceIn(0.08f, 1f), tween(30 * 60 * 1000)) }
    LaunchedEffect(Unit) { while (true) { now = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date()); delay(15_000) } }
    SideEffect {
        val window = (context as? ComponentActivity)?.window
        if (window != null) { val attrs = window.attributes; attrs.screenBrightness = glow.value; window.attributes = attrs }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF10172A), Color(0xFF4A3C58), Color(0xFFDA986F).copy(alpha = glow.value)))), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("A U R O R A", color = Color(0xFFFFDDB0), fontSize = 12.sp, letterSpacing = 5.sp)
            Spacer(Modifier.height(36.dp))
            Text(now, color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Light)
            Text("Le jour se lève doucement.", color = Color.White.copy(alpha = .8f), fontSize = 16.sp)
            Spacer(Modifier.height(54.dp))
            Text("LUMIÈRE PROGRESSIVE", color = Color.White.copy(alpha = .65f), fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = .18f), RoundedCornerShape(8.dp))) {
                Box(Modifier.fillMaxWidth(glow.value).height(5.dp).background(Color(0xFFFFDDB0), RoundedCornerShape(8.dp)))
            }
            Spacer(Modifier.height(56.dp))
            Button(onClick = onStop, modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE9B887), contentColor = Color(0xFF17202A))) { Text("Éteindre le réveil", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp)) { Text("Répéter dans 9 minutes", color = Color.White) }
        }
    }
}
