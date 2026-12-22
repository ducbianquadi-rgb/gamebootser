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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shell.start(this)
        setContent {
            MaterialTheme(colorScheme = GameColors) {
                Surface(color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }
}

private val TABS = listOf("⚡" to "Trang chủ", "🚀" to "Shizuku", "🎮" to "Game", "🧰" to "Công cụ")
private val TOOLS = listOf("Máy", "Dọn", "Nhạy", "Mạng")

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui = remember { UiState().also { it.animScale = AnimationTuner.current(ctx) } }
    val info = remember { SystemMonitor.deviceInfo(ctx) }
    var stats by remember { mutableStateOf(SystemMonitor.read(ctx)) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var tool by rememberSaveable { mutableStateOf(TOOLS.first()) }

    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (tick % 3 == 0) {
                stats = SystemMonitor.read(ctx)
                ui.animScale = AnimationTuner.current(ctx)
                ui.tempHistory.add(stats.batteryTempC)
                if (ui.tempHistory.size > 40) ui.tempHistory.removeAt(0)
                if (Shell.state != ShizukuState.READY) Shell.refresh()
            }
            tick++
            delay(1000)
        }
    }

    Scaffold(
        topBar = { Header { tab = 1 } },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TABS.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon) },
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        // mỗi tab có vị trí cuộn riêng
        key(tab, tool) {
            Column(
                Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> HomeScreen(ui, stats, info, scope)
                    1 -> ShizukuScreen()
                    2 -> {
                        GameScreen(ui, stats, info, now)
                        TipsScreen()
                    }
                    else -> {
                        Choice(TOOLS, tool, { it }) { tool = it }
                        when (tool) {
                            "Máy" -> DeviceScreen(ui, stats, info)
                            "Dọn" -> CleanScreen(ui, scope, now)
                            "Nhạy" -> SensScreen(ui, info)
                            else -> NetScreen(ui, scope)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(onShizuku: () -> Unit) {
    val ready = Shell.state == ShizukuState.READY
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "⚡ Game Boost",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        AssistChip(
            onClick = onShizuku,
            label = { Text(if (ready) "● Shizuku" else "○ Shizuku", color = if (ready) Neon else Amber) },
        )
    }
}
