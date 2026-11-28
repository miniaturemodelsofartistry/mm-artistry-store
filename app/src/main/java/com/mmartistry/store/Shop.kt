package com.mmartistry.store

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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

fun totals(products: List<Product>, cart: Cart, shop: ShopConfig, useCoupon: Boolean, coupons: Long): Totals {
    val lines = cart.items.entries.mapNotNull { e ->
        products.firstOrNull { it.id == e.key }?.takeIf { it.available }?.let { it to minOf(e.value, it.maxQty) }
    }
    val sub = lines.sumOf { it.first.price * it.second }
    val ship = if (lines.isEmpty()) 0L else shop.shippingFee
    val disc = if (useCoupon && coupons > 0 && lines.isNotEmpty()) minOf(shop.discount(sub), sub + ship) else 0L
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
    products: List<Product>, cart: Cart, shop: ShopConfig, ar: Boolean, coupons: Long,
    useCoupon: Boolean, onCoupon: (Boolean) -> Unit, onCheckout: () -> Unit
) {
    val t = totals(products, cart, shop, useCoupon, coupons)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (t.lines.isEmpty()) item { Text(stringResource(R.string.cart_empty)) }
        items(t.lines, key = { it.first.id }) { (p, q) ->
            Card(Modifier.fillMaxWidth()) {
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
                            TextButton({ cart.set(p.id, q - 1) }) { Text("−") }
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
                if (coupons > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(useCoupon, onCoupon)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.use_coupon, coupons.toInt()) + " - " + shop.couponName(ar))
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
    products: List<Product>, cart: Cart, shop: ShopConfig, coupons: Long, useCoupon: Boolean,
    user: FirebaseUser?, profile: DocumentSnapshot?, db: FirebaseFirestore, onDone: () -> Unit
) {
    val t = totals(products, cart, shop, useCoupon, coupons)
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
                        "coupon" to (useCoupon && coupons > 0), "total" to t.total,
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
fun statusText(s: String) = stringResource(
    when (s) {
        "confirmed" -> R.string.st_confirmed
        "delivered" -> R.string.st_delivered
        "cancelled" -> R.string.st_cancelled
        else -> R.string.st_new
    }
)

fun statusFrac(s: String) = when (s) {
    "confirmed" -> 0.6f
    "delivered" -> 1f
    "cancelled" -> 0f
    else -> 0.25f
}

@Composable
fun OrdersScreen(db: FirebaseFirestore, user: FirebaseUser?, ar: Boolean, notice: String) {
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(user?.uid) {
        val uid = user?.uid
        val r = if (uid != null) {
            db.collection("orders").whereEqualTo("uid", uid).addSnapshotListener { s, _ ->
                if (s != null) orders = s.documents.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE }
            }
        } else null
        onDispose { r?.remove() }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (notice.isNotBlank()) item { Text(notice, color = MaterialTheme.colorScheme.primary) }
        if (orders.isEmpty()) item { Text(stringResource(R.string.no_orders)) }
        items(orders, key = { it.id }) { o ->
            val status = o.getString("status") ?: "new"
            val date = o.getTimestamp("createdAt")?.toDate()?.let { java.text.DateFormat.getDateTimeInstance().format(it) } ?: ""
            val its = (o.get("items") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("#${o.id.takeLast(5).uppercase()}  $date", style = MaterialTheme.typography.titleSmall)
                    Text(statusText(status), style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { statusFrac(status) }, modifier = Modifier.fillMaxWidth())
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
