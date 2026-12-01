package com.mmartistry.store

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Brand: green #008000 (from the logo), golden yellow accent, red only for errors.
private val AppColors = lightColorScheme(
    primary = Color(0xFF008000), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EED6), onPrimaryContainer = Color(0xFF003A00),
    secondary = Color(0xFFF5B921), onSecondary = Color(0xFF1B1400),
    secondaryContainer = Color(0xFFD6EED6), onSecondaryContainer = Color(0xFF003A00),
    tertiary = Color(0xFF005C00), onTertiary = Color.White,
    error = Color(0xFFC62828), onError = Color.White,
    background = Color(0xFFF4F8F3), onBackground = Color(0xFF151A17),
    surface = Color.White, onSurface = Color(0xFF151A17),
    surfaceVariant = Color(0xFFE3EAE4), onSurfaceVariant = Color(0xFF4B554E),
    outline = Color(0xFF8A948D), outlineVariant = Color(0xFFD0D8D1),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F5EF), surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE9EFE8)
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, content = content)
}

// White card with a soft shadow.
@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier, elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp), content = content)
}
