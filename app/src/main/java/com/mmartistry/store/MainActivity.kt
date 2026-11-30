package com.mmartistry.store

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "orders", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequest.Builder(OrderCheckWorker::class.java, 15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        )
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
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(user?.uid) {
        val uid = user?.uid
        val r = if (uid != null) {
            db.collection("orders").whereEqualTo("uid", uid).addSnapshotListener { s, _ ->
                if (s != null) {
                    orders = s.documents
                    if (!s.metadata.isFromCache) syncOrderStatuses(ctx, s.documents)
                }
            }
        } else null
        onDispose { r?.remove() }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val cart = remember { Cart(ctx.getSharedPreferences("cart", 0)) }
    var useCoupon by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf("shop") }
    var selected by remember { mutableStateOf<Product?>(null) }
    var showPoints by remember { mutableStateOf(false) }
    var orderDone by remember { mutableStateOf(false) }
    val catalog = remember { CatalogState(ctx.getSharedPreferences("ui", 0)) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val applyFilter: (String, String) -> Unit = { kind, value ->
        when (kind) {
            "scale" -> catalog.scale = value
            "brand" -> catalog.brand = value
            "category" -> catalog.cat = value
            else -> catalog.tags = catalog.tags + value
        }
        selected = null
        screen = "shop"
        scope.launch { if (catalog.grid) gridState.scrollToItem(0) else listState.scrollToItem(0) }
    }
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    val coupons = profile?.getLong("coupons") ?: 0L
    val points = profile?.getLong("points") ?: 0L
    val u0 = user
    val registered = u0 != null && !u0.isAnonymous
    val goBack = {
        if (selected != null) {
            selected = null
        } else {
            screen = if (screen == "checkout") "cart" else "shop"
        }
    }
    BackHandler(screen != "shop" || selected != null) { goBack() }
    val sel = selected
    if (showPoints) {
        AlertDialog(
            onDismissRequest = { showPoints = false },
            title = { Text(stringResource(R.string.your_points)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("★ ${points % 100} / 100")
                    LinearProgressIndicator(progress = { (points % 100) / 100f }, modifier = Modifier.fillMaxWidth())
                    Text("${stringResource(R.string.coupons)}: $coupons")
                    Text(stringResource(R.string.points_how, shop.couponName(ar)))
                    if (!registered) Text(stringResource(R.string.points_register), color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = { TextButton({ showPoints = false }) { Text(stringResource(R.string.close)) } },
            dismissButton = {
                if (!registered) {
                    Button({ showPoints = false; selected = null; screen = "account" }) { Text(stringResource(R.string.register)) }
                }
            }
        )
    }
    if (orderDone) {
        OrderPlacedDialog({ orderDone = false; screen = "orders" }, { orderDone = false; screen = "shop" })
    }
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
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BarItem(
                    stringResource(R.string.lbl_home),
                    {
                        if (screen == "shop" && selected == null) {
                            scope.launch { if (catalog.grid) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0) }
                        }
                        screen = "shop"
                        selected = null
                    }
                ) { Icon(Icons.Filled.Home, contentDescription = null) }
                BarItem(stringResource(R.string.lbl_points), { showPoints = true }) {
                    Text("★ $points", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                BarItem(stringResource(R.string.lbl_orders), { screen = "orders"; selected = null }) { Text("📦") }
                BarItem(stringResource(R.string.lbl_cart), { screen = "cart"; selected = null }) {
                    BadgedBox(badge = { if (cart.count > 0) Badge { Text("${cart.count}") } }) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                    }
                }
                BarItem(stringResource(R.string.lbl_account), { screen = "account"; selected = null }) {
                    Icon(Icons.Filled.Person, contentDescription = null)
                }
            }
            HorizontalDivider()
            when {
                sel != null -> DetailScreen(
                    sel, ar, cart, db, user, profile?.getString("name") ?: "",
                    { selected = null; screen = "cart" }, { selected = null }, applyFilter
                )
                screen == "account" -> AccountScreen(auth, db, user, tick, refresh) { screen = "orders" }
                screen == "cart" -> CartScreen(products, cart, shop, ar, coupons, useCoupon, { useCoupon = it }, { screen = "checkout" }, { screen = "shop" })
                screen == "checkout" -> CheckoutScreen(products, cart, shop, coupons, useCoupon, user, profile, db) {
                    useCoupon = false
                    orderDone = true
                    if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                screen == "orders" -> OrdersScreen(orders, ar, "")
                else -> CatalogScreen(products, ar, catalog, listState, gridState) { selected = it }
            }
        }
    }
}

@Composable
fun BarItem(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
