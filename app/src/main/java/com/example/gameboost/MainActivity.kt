package com.example.gameboost

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = GameColors) {
                Surface(color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }
}

private val TABS = listOf(
    "⚡" to "Tối ưu", "📊" to "Máy", "🎮" to "Game", "🧹" to "Dọn", "🎯" to "Nhạy", "📡" to "Mạng",
)

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui = remember { UiState().also { it.animScale = AnimationTuner.current(ctx) } }
    val info = remember { SystemMonitor.deviceInfo(ctx) }
    var stats by remember { mutableStateOf(SystemMonitor.read(ctx)) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (tick % 3 == 0) {
                stats = SystemMonitor.read(ctx)
                ui.tempHistory.add(stats.batteryTempC)
                if (ui.tempHistory.size > 40) ui.tempHistory.removeAt(0)
            }
            tick++
            delay(1000)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                TABS.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon) },
                        label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "⚡ Game Boost",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            when (tab) {
                0 -> HomeScreen(ui, stats, info, scope)
                1 -> DeviceScreen(ui, stats, info)
                2 -> {
                    GameScreen(ui, stats, info, now)
                    TipsScreen()
                }
                3 -> CleanScreen(ui, scope, now)
                4 -> SensScreen(ui, info)
                else -> NetScreen(ui, scope)
            }
        }
    }
}
