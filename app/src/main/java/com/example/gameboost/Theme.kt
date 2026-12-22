package com.example.gameboost

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

val Neon = Color(0xFF00E5A8)
val Cyan = Color(0xFF00B4D8)
val Amber = Color(0xFFFFC857)
val Danger = Color(0xFFFF6B6B)

val GameColors = darkColorScheme(
    primary = Neon,
    onPrimary = Color(0xFF00281E),
    secondary = Color(0xFFFF9F43),
    background = Color(0xFF0B0F1A),
    onBackground = Color(0xFFE8ECF4),
    surface = Color(0xFF131A2B),
    onSurface = Color(0xFFE8ECF4),
    surfaceVariant = Color(0xFF1C2540),
    onSurfaceVariant = Color(0xFFA9B4CF),
    error = Danger,
    outline = Color(0xFF2A3558),
)
