package com.mmartistry.store

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { a ->
            user = a.currentUser
            if (a.currentUser == null) a.signInAnonymously()
        }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    var tick by remember { mutableStateOf(0) }
    val refresh: () -> Unit = { user = auth.currentUser; tick++ }
    LaunchedEffect(tick, user?.uid) {
        val u = auth.currentUser
        if (u != null && !u.isAnonymous) u.getIdToken(true).addOnSuccessListener { claimBonus(db, u.uid) }
    }
    var products by remember { mutableStateOf(listOf<Product>()) }
    DisposableEffect(Unit) {
        val r = db.collection("products").addSnapshotListener { s, _ ->
            if (s != null) products = s.documents.map { it.toProduct() }
        }
        onDispose { r.remove() }
    }
    DisposableEffect(Unit) {
        val r = db.document("labels/ar").addSnapshotListener { s, _ ->
            val m = (s?.get("t") as? Map<*, *>)?.entries
                ?.associate { it.key.toString().lowercase() to it.value.toString() } ?: emptyMap()
            arLabels = builtInAr + m
        }
        onDispose { r.remove() }
    }
    var shop by remember { mutableStateOf(ShopConfig()) }
    DisposableEffect(Unit) {
        val r = db.document("config/shop").addSnapshotListener { s, _ -> shop = s.toShop() }
        onDispose { r.remove() }
    }
    var profile by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(user?.uid) {
        val uid = user?.uid
        val r = if (uid != null) db.collection("users").document(uid).addSnapshotListener { s, _ -> profile = s } else null
        onDispose { r?.remove() }
    }
    val cart = remember { Cart(ctx.getSharedPreferences("cart", 0)) }
    var useCoupon by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf("shop") }
    var selected by remember { mutableStateOf<Product?>(null) }
    var notice by remember { mutableStateOf("") }
    val placed = stringResource(R.string.order_placed)
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    val coupons = profile?.getLong("coupons") ?: 0L
    val goBack = {
        if (selected != null) {
            selected = null
        } else {
            screen = if (screen == "checkout") "cart" else "shop"
        }
    }
    BackHandler(screen != "shop" || selected != null) { goBack() }
    val sel = selected
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (screen != "shop" || sel != null) {
                    IconButton({ goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                }
                Text(
                    stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                TextButton({
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(if (ar) "en" else "ar")
                    )
                }) { Text(stringResource(R.string.lang_switch)) }
                IconButton({ screen = "cart"; selected = null }) {
                    BadgedBox(badge = { if (cart.count > 0) Badge { Text("${cart.count}") } }) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                    }
                }
                IconButton({ screen = if (screen == "account") "shop" else "account"; selected = null }) {
                    Icon(if (screen == "account") Icons.Filled.Home else Icons.Filled.Person, contentDescription = null)
                }
            }
            when {
                sel != null -> DetailScreen(sel, ar, cart)
                screen == "account" -> AccountScreen(auth, db, user, tick, refresh) { notice = ""; screen = "orders" }
                screen == "cart" -> CartScreen(products, cart, shop, ar, coupons, useCoupon, { useCoupon = it }) { screen = "checkout" }
                screen == "checkout" -> CheckoutScreen(products, cart, shop, coupons, useCoupon, user, profile, db) {
                    useCoupon = false
                    notice = placed
                    screen = "orders"
                }
                screen == "orders" -> OrdersScreen(db, user, ar, notice)
                else -> CatalogScreen(products, ar) { selected = it }
            }
        }
    }
}
