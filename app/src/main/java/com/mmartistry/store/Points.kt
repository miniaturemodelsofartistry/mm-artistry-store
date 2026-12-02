package com.mmartistry.store

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun couponDesc(c: Coupon): String = when (c.type) {
    "amountOff" -> stringResource(R.string.coupon_amount, c.value)
    "percentOff" -> stringResource(R.string.coupon_percent, c.value.toInt())
    else -> stringResource(R.string.coupon_free_ship)
}

fun couponIcon(type: String) = when (type) {
    "amountOff" -> "💰"
    "percentOff" -> "%"
    else -> "🚚"
}

@Composable
fun CouponTicket(c: Coupon, ar: Boolean, onClick: (() -> Unit)? = null) {
    AppCard(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Text(couponIcon(c.type), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSecondary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name(ar).ifBlank { couponDesc(c) }, style = MaterialTheme.typography.titleSmall)
                Text(couponDesc(c), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                "#" + c.id.takeLast(6).uppercase(), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

// One batch: points go down by the offer's cost and one coupon is created. The database rules check both together.
fun claimCoupon(db: FirebaseFirestore, uid: String, offer: Offer, onResult: (String?) -> Unit) {
    val userRef = db.collection("users").document(uid)
    val cRef = userRef.collection("coupons").document()
    userRef.get().addOnSuccessListener { u ->
        val pts = u.getLong("points") ?: 0L
        if (pts < offer.cost) {
            onResult("Not enough points")
            return@addOnSuccessListener
        }
        val b = db.batch()
        b.update(userRef, mapOf("points" to pts - offer.cost, "lastCouponId" to cRef.id))
        b.set(
            cRef,
            mapOf(
                "offerId" to offer.id, "type" to offer.type, "value" to offer.value,
                "nameEn" to offer.nameEn, "nameAr" to offer.nameAr, "cost" to offer.cost,
                "used" to false, "createdAt" to FieldValue.serverTimestamp()
            )
        )
        b.commit().addOnSuccessListener { onResult(null) }.addOnFailureListener { onResult(it.localizedMessage ?: "Failed") }
    }.addOnFailureListener { onResult(it.localizedMessage ?: "Failed") }
}

@Composable
fun ClaimDialog(offer: Offer, startPts: Long, done: Boolean, ar: Boolean, onShop: () -> Unit, onClose: () -> Unit) {
    val shown = remember { Animatable(startPts.toFloat()) }
    var animDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        shown.animateTo((startPts - offer.cost).toFloat(), tween(1500))
        animDone = true
    }
    if (done && animDone) {
        val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 1f, targetValue = 1.18f,
            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "p"
        )
        AlertDialog(
            onDismissRequest = onClose,
            icon = {
                Text("🎉", fontSize = 52.sp, modifier = Modifier.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value })
            },
            title = { Text(stringResource(R.string.congrats_title), textAlign = TextAlign.Center) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.congrats_text, offer.asCoupon().name(ar).ifBlank { offer.nameEn }),
                        textAlign = TextAlign.Center
                    )
                    CouponTicket(offer.asCoupon(), ar)
                    Text(
                        stringResource(R.string.congrats_hint), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall
                    )
                }
            },
            confirmButton = { Button(onShop) { Text(stringResource(R.string.go_shopping)) } },
            dismissButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } }
        )
    } else {
        val f = ((shown.value - (startPts - offer.cost)) / offer.cost).coerceIn(0f, 1f)
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.using_points, offer.cost.toInt()), textAlign = TextAlign.Center) },
            text = {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { f }, modifier = Modifier.size(140.dp), strokeWidth = 12.dp,
                        color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.primaryContainer,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("★", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(
                            "${shown.value.toInt()}", style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
fun PointsScreen(
    points: Long, coupons: List<Coupon>, offers: List<Offer>, ar: Boolean, registered: Boolean,
    uid: String?, db: FirebaseFirestore, onRegister: () -> Unit, onShop: () -> Unit
) {
    val minCost = offers.minOfOrNull { it.cost } ?: 100L
    val frac by animateFloatAsState(minOf(points.toFloat() / minCost, 1f), tween(700), label = "points")
    var viewCoupon by remember { mutableStateOf<Coupon?>(null) }
    var claiming by remember { mutableStateOf<Offer?>(null) }
    var startPts by remember { mutableStateOf(0L) }
    var claimDone by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val cl = claiming
    if (cl != null) {
        ClaimDialog(cl, startPts, claimDone, ar, { claiming = null; onShop() }, { claiming = null })
    }
    val vc = viewCoupon
    if (vc != null) {
        AlertDialog(
            onDismissRequest = { viewCoupon = null },
            title = { Text(vc.name(ar).ifBlank { couponDesc(vc) }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(couponDesc(vc), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.coupon_usage))
                    Text(
                        stringResource(R.string.coupon_code) + ": #" + vc.id.takeLast(6).uppercase(),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton({ viewCoupon = null }) { Text(stringResource(R.string.close)) } }
        )
    }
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
                            "$points", style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                        )
                        Text(stringResource(R.string.pts_unit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    if (points >= minCost && offers.isNotEmpty()) stringResource(R.string.claim_ready)
                    else stringResource(R.string.points_to_next, (minCost - points).toInt()),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    color = if (points >= minCost && offers.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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
        if (offers.isNotEmpty()) {
            Text(stringResource(R.string.claim_title), style = MaterialTheme.typography.titleMedium)
            if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            offers.forEach { o ->
                val c = o.asCoupon()
                AppCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary),
                            contentAlignment = Alignment.Center
                        ) { Text(couponIcon(o.type), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSecondary) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name(ar).ifBlank { couponDesc(c) }, style = MaterialTheme.typography.titleSmall)
                            Text(couponDesc(c), color = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(R.string.cost_points, o.cost.toInt()), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (points >= o.cost) {
                            Button({
                                if (uid != null) {
                                    err = ""
                                    startPts = points
                                    claimDone = false
                                    claiming = o
                                    claimCoupon(db, uid, o) { e ->
                                        if (e == null) {
                                            claimDone = true
                                        } else {
                                            err = e
                                            claiming = null
                                        }
                                    }
                                }
                            }, enabled = claiming == null) { Text(stringResource(R.string.claim_button)) }
                        } else {
                            Text(
                                stringResource(R.string.need_more, (o.cost - points).toInt()),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.my_coupons) + " (${coupons.size})", style = MaterialTheme.typography.titleMedium)
        if (coupons.isEmpty()) {
            Text(stringResource(R.string.no_coupons), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            coupons.forEach { c -> CouponTicket(c, ar) { viewCoupon = c } }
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
