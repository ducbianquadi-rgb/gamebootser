package com.example.gameboost

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class UiState {
    var sessionStart by mutableStateOf<Long?>(null)
    var fingers by mutableStateOf(Fingers.THREE)
    var style by mutableStateOf(Style.BALANCED)
    var host by mutableStateOf("1.1.1.1")
    var ping by mutableStateOf<PingResult?>(null)
    var pingMsg by mutableStateOf("")
    var pinging by mutableStateOf(false)
    var animScale by mutableStateOf(1f)
    var animMsg by mutableStateOf("")
    var touchMs by mutableStateOf(400)
    var touchMsg by mutableStateOf("")
    var maxTouches by mutableStateOf(0)
    var ramMsg by mutableStateOf("")
    var cleaning by mutableStateOf(false)
    var apps by mutableStateOf<List<AppItem>?>(null)
    var appsLoading by mutableStateOf(false)
    var files by mutableStateOf<List<BigFile>?>(null)
    var filesLoading by mutableStateOf(false)
    var filesMsg by mutableStateOf("")
    var refreshMsg by mutableStateOf("")
    var prepMsg by mutableStateOf("")
    val tempHistory = mutableStateListOf<Float>()
    var optBusy by mutableStateOf(false)
    var optReport by mutableStateOf<List<String>>(emptyList())
    var scoreBefore by mutableStateOf(0)
    var scoreAfter by mutableStateOf(0)
    val checks = mutableStateListOf(false, false, false, false, false, false, false)
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatTile(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Btn(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text(text) }
}

@Composable
fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val m = Modifier.weight(1f)
            val pad = PaddingValues(horizontal = 4.dp)
            if (o == selected) {
                Button({ onSelect(o) }, m, contentPadding = pad) { Text(label(o), maxLines = 1) }
            } else {
                OutlinedButton({ onSelect(o) }, m, contentPadding = pad) { Text(label(o), maxLines = 1) }
            }
        }
    }
}
