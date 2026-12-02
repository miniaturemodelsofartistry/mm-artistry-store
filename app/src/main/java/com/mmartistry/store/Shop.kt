package com.mmartistry.store

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

data class Totals(val lines: List<Pair<Product, Int>>, val subtotal: Long, val shipping: Long, val discount: Long) {
    val total get() = subtotal + shipping - discount
}

fun totals(products: List<Product>, cart: Cart, shop: ShopConfig, coupon: Coupon?): Totals {
    val lines = cart.items.entries.mapNotNull { e ->
        products.firstOrNull { it.id == e.key }?.takeIf { it.available }?.let { it to minOf(e.value, it.maxQty) }
    }
    val sub = lines.sumOf { it.first.price * it.second }
    val ship = if (lines.isEmpty()) 0L else shop.shippingFee
    val disc = if (coupon != null && lines.isNotEmpty()) minOf(coupon.discount(sub, ship), sub + ship) else 0L
    return Totals(lines, sub, ship, disc)
}

@Composable
fun money(v: Long) = stringResource(R.string.price, v)

@Composable
fun Line(label: String, value: String, bold: Boolean = false) {
    val style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = style)
        Text(value, style = style)
    }
}

@Composable
fun CartScreen(
    products: List<Product>, cart: Cart, shop: ShopConfig, ar: Boolean, myCoupons: List<Coupon>,
    selectedCouponId: String?, onCoupon: (String?) -> Unit, onCheckout: () -> Unit, onShop: () -> Unit
) {
    val coupon = myCoupons.firstOrNull { it.id == selectedCouponId }
    val t = totals(products, cart, shop, coupon)
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_cart_q)) },
            text = { Text(stringResource(R.string.clear_cart_msg)) },
            confirmButton = { Button({ cart.clear(); confirmClear = false }) { Text(stringResource(R.string.clear)) } },
            dismissButton = { TextButton({ confirmClear = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (t.lines.isEmpty()) item {
            Column(
                Modifier.fillParentMaxSize(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.ShoppingCart, contentDescription = null,
                    modifier = Modifier.size(96.dp), tint = MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.cart_empty), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Button(onShop) { Text(stringResource(R.string.continue_shopping)) }
            }
        }
        if (t.lines.isNotEmpty()) item {
            TextButton({ confirmClear = true }) { Text(stringResource(R.string.clear_cart)) }
        }
        items(t.lines, key = { it.first.id }) { (p, q) ->
            AppCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = p.images.firstOrNull(), contentDescription = null,
                        modifier = Modifier.size(72.dp), contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name(ar), style = MaterialTheme.typography.titleSmall)
                        Text(money(p.price))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ cart.set(p.id, maxOf(1, q - 1)) }) { Text("−") }
                            Text("$q")
                            TextButton({ cart.set(p.id, minOf(p.maxQty, q + 1)) }) { Text("+") }
                        }
                    }
                    IconButton({ cart.set(p.id, 0) }) { Icon(Icons.Filled.Delete, contentDescription = null) }
                }
            }
        }
        if (t.lines.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (myCoupons.isNotEmpty()) {
                    Text(stringResource(R.string.choose_coupon), style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(myCoupons, key = { it.id }) { c ->
                            FilterChip(
                                c.id == selectedCouponId,
                                { onCoupon(if (c.id == selectedCouponId) null else c.id) },
                                { Text(c.name(ar).ifBlank { couponDesc(c) } + " · " + couponDesc(c)) }
                            )
                        }
                    }
                }
                Line(stringResource(R.string.subtotal), money(t.subtotal))
                Line(stringResource(R.string.shipping), money(t.shipping))
                if (t.discount > 0) Line(stringResource(R.string.discount), "-" + money(t.discount))
                Line(stringResource(R.string.total), money(t.total), true)
                Text(stringResource(R.string.contact_note))
                Button(onCheckout, Modifier.fillMaxWidth()) { Text(stringResource(R.string.checkout)) }
            }
        }
    }
}

@Composable
fun CheckoutScreen(
    products: List<Product>, cart: Cart, shop: ShopConfig, coupon: Coupon?,
    user: FirebaseUser?, profile: DocumentSnapshot?, db: FirebaseFirestore, onDone: () -> Unit
) {
    val t = totals(products, cart, shop, coupon)
    var name by remember { mutableStateOf(profile?.getString("name") ?: "") }
    var phone by remember { mutableStateOf(profile?.getString("phone") ?: "") }
    var address by remember { mutableStateOf(profile?.getString("address") ?: "") }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val fillAll = stringResource(R.string.fill_all)
    val phoneErr = stringResource(R.string.phone_error)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.checkout), style = MaterialTheme.typography.titleMedium)
        Field(stringResource(R.string.name), name) { name = it }
        Field(stringResource(R.string.phone), phone) { phone = it }
        Field(stringResource(R.string.address), address) { address = it }
        Field(stringResource(R.string.note), note) { note = it }
        Line(stringResource(R.string.subtotal), money(t.subtotal))
        Line(stringResource(R.string.shipping), money(t.shipping))
        if (t.discount > 0) Line(stringResource(R.string.discount), "-" + money(t.discount))
        Line(stringResource(R.string.total), money(t.total), true)
        Text(stringResource(R.string.contact_note))
        if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
        Button({
            val ph = normPhone(phone)
            when {
                user == null -> err = fillAll
                name.isBlank() || address.isBlank() -> err = fillAll
                !validPhone(ph) -> err = phoneErr
                else -> {
                    busy = true
                    val items = t.lines.map { (p, q) ->
                        mapOf(
                            "id" to p.id, "nameEn" to p.nameEn, "nameAr" to p.nameAr,
                            "price" to p.price, "qty" to q.toLong()
                        )
                    }
                    val order = hashMapOf<String, Any>(
                        "uid" to user.uid, "name" to name.trim(), "phone" to ph, "address" to address.trim(),
                        "note" to note.trim(), "items" to items, "subtotal" to t.subtotal,
                        "shipping" to t.shipping, "discount" to t.discount,
                        "couponId" to (coupon?.id ?: ""), "couponName" to (coupon?.nameEn ?: ""), "total" to t.total,
                        "status" to "new", "createdAt" to FieldValue.serverTimestamp()
                    )
                    db.collection("orders").add(order)
                        .addOnSuccessListener {
                            saveProfile(db, user.uid, name.trim(), ph, address.trim())
                            cart.clear()
                            busy = false
                            onDone()
                        }
                        .addOnFailureListener { busy = false; err = it.localizedMessage ?: "" }
                }
            }
        }, Modifier.fillMaxWidth(), enabled = !busy && t.lines.isNotEmpty()) {
            Text(stringResource(R.string.place_order))
        }
    }
}

@Composable
fun AddedDialog(name: String, onCart: () -> Unit, onContinue: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val s by animateFloatAsState(
        if (shown) 1f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "check"
    )
    AlertDialog(
        onDismissRequest = onContinue,
        icon = {
            Icon(
                Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp).graphicsLayer { scaleX = s; scaleY = s }
            )
        },
        title = { Text(stringResource(R.string.added)) },
        text = { Text(name) },
        confirmButton = { Button(onCart) { Text(stringResource(R.string.go_to_cart)) } },
        dismissButton = { TextButton(onContinue) { Text(stringResource(R.string.continue_shopping)) } }
    )
}

@Composable
fun OrderSteps(status: String) {
    val idx = listOf("new", "confirmed", "ontheway", "delivered").indexOf(status)
    val prog by animateFloatAsState(if (idx < 0) 0f else (idx + 1) / 4f, label = "orderProgress")
    if (idx < 0) {
        Text(stringResource(R.string.st_cancelled), color = MaterialTheme.colorScheme.error)
    } else {
        LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth()) {
            listOf(R.string.st_new, R.string.st_confirmed, R.string.st_ontheway, R.string.st_delivered)
                .forEachIndexed { i, r ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (i <= idx) "●" else "○",
                            color = if (i <= idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                        Text(stringResource(r), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
        }
    }
}

@Composable
fun OrderPlacedDialog(onOrders: () -> Unit, onHome: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val s by animateFloatAsState(
        if (shown) 1f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "placed"
    )
    AlertDialog(
        onDismissRequest = onHome,
        icon = {
            Icon(
                Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp).graphicsLayer { scaleX = s; scaleY = s }
            )
        },
        title = { Text(stringResource(R.string.order_placed_title)) },
        text = { Text(stringResource(R.string.order_placed)) },
        confirmButton = { Button(onOrders) { Text(stringResource(R.string.my_orders)) } },
        dismissButton = { TextButton(onHome) { Text(stringResource(R.string.go_home)) } }
    )
}

@Composable
fun OrdersScreen(orders: List<DocumentSnapshot>, ar: Boolean, notice: String) {
    var tab by remember { mutableStateOf(0) }
    fun st(o: DocumentSnapshot) = o.getString("status") ?: "new"
    fun inTab(o: DocumentSnapshot, t: Int) = when (t) {
        0 -> st(o) == "new" || st(o) == "confirmed" || st(o) == "ontheway"
        1 -> st(o) == "delivered"
        else -> st(o) == "cancelled"
    }
    val sorted = orders.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE }
        .filter { inTab(it, tab) }
    val tabNames = listOf(R.string.tab_progress, R.string.tab_done, R.string.tab_cancelled)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(tabNames) { i, r ->
                    FilterChip(tab == i, { tab = i }, { Text("${stringResource(r)} (${orders.count { inTab(it, i) }})") })
                }
            }
        }
        if (notice.isNotBlank()) item { Text(notice, color = MaterialTheme.colorScheme.primary) }
        if (sorted.isEmpty()) item { Text(stringResource(R.string.no_orders)) }
        items(sorted, key = { it.id }) { o ->
            val status = st(o)
            val date = o.getTimestamp("createdAt")?.toDate()?.let { java.text.DateFormat.getDateTimeInstance().format(it) } ?: ""
            val its = (o.get("items") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("#${o.id.takeLast(5).uppercase()}  $date", style = MaterialTheme.typography.titleSmall)
                    OrderSteps(status)
                    its.forEach { m ->
                        val n = (if (ar) m["nameAr"] as? String else null)?.ifBlank { null } ?: (m["nameEn"] as? String ?: "")
                        Text("$n × ${m["qty"]}")
                    }
                    Line(stringResource(R.string.total), money(o.getLong("total") ?: 0L), true)
                }
            }
        }
    }
}
