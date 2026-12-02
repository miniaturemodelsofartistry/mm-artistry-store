package com.mmartistry.store

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun couponDesc(c: Coupon): String = when (c.type) {
    "amountOff" -> stringResource(R.string.coupon_amount, c.value)
    "percentOff" -> stringResource(R.string.coupon_percent, c.value.toInt())
    else -> stringResource(R.string.coupon_free_ship)
}

@Composable
fun CouponTicket(c: Coupon, ar: Boolean) {
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (c.type) { "amountOff" -> "💰"; "percentOff" -> "%"; else -> "🚚" },
                    style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSecondary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(c.name(ar).ifBlank { couponDesc(c) }, style = MaterialTheme.typography.titleSmall)
                Text(couponDesc(c), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun Bullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("•", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(18.dp))
        Text(text, Modifier.weight(1f))
    }
}

@Composable
fun PointsScreen(points: Long, coupons: List<Coupon>, ar: Boolean, registered: Boolean, onRegister: () -> Unit) {
    val frac by animateFloatAsState((points % 100) / 100f, tween(700), label = "points")
    val left = 100 - (points % 100)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { frac }, modifier = Modifier.size(160.dp), strokeWidth = 14.dp,
                        color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.primaryContainer,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("★", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            "${points % 100}", style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                        )
                        Text("/ 100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    stringResource(R.string.points_to_next, left.toInt()),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center
                )
            }
        }
        if (!registered) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.points_register))
                    Button(onRegister, Modifier.fillMaxWidth()) { Text(stringResource(R.string.register)) }
                }
            }
        }
        Text(stringResource(R.string.my_coupons) + " (${coupons.size})", style = MaterialTheme.typography.titleMedium)
        if (coupons.isEmpty()) {
            Text(stringResource(R.string.no_coupons), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            coupons.forEach { CouponTicket(it, ar) }
        }
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.earn_title), style = MaterialTheme.typography.titleMedium)
                Bullet(stringResource(R.string.earn_register))
                Bullet(stringResource(R.string.earn_order))
                Bullet(stringResource(R.string.earn_review))
                Bullet(stringResource(R.string.earn_coupon))
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
