package com.mmartistry.store

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(this).crossfade(true).build())
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "orders", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequest.Builder(OrderCheckWorker::class.java, 15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        )
        setContent { AppTheme { App() } }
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
    var about by remember { mutableStateOf(AboutConfig()) }
    DisposableEffect(Unit) {
        val r = db.document("config/about").addSnapshotListener { s, _ -> about = s.toAbout() }
        onDispose { r.remove() }
    }
    var banners by remember { mutableStateOf(listOf<Banner>()) }
    DisposableEffect(Unit) {
        val r = db.collection("banners").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) banners = s.documents.map { it.toBanner() }.filter { it.image.isNotBlank() }.sortedBy { it.order }
        }
        onDispose { r.remove() }
    }
    var profile by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(user?.uid) {
        val uid = user?.uid
        val r = if (uid != null) db.collection("users").document(uid).addSnapshotListener { s, _ -> profile = s } else null
        onDispose { r?.remove() }
    }
    var myCoupons by remember { mutableStateOf(listOf<Coupon>()) }
    DisposableEffect(user?.uid) {
        val uid = user?.uid
        val r = if (uid != null) {
            db.collection("users").document(uid).collection("coupons").whereEqualTo("used", false)
                .addSnapshotListener { s, _ -> if (s != null) myCoupons = s.documents.map { it.toCoupon() } }
        } else null
        onDispose { r?.remove() }
    }
    var offers by remember { mutableStateOf(listOf<Offer>()) }
    DisposableEffect(Unit) {
        val r = db.collection("couponOffers").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) offers = s.documents.map { it.toOffer() }.sortedBy { it.order }
        }
        onDispose { r.remove() }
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
    val uiPrefs = remember { ctx.getSharedPreferences("ui", 0) }
    // Saved states survive the app being recreated, for example when the language is switched.
    val catalog = rememberSaveable(saver = CatalogState.saver(uiPrefs)) { CatalogState(uiPrefs) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var couponId by rememberSaveable { mutableStateOf<String?>(null) }
    var screen by rememberSaveable { mutableStateOf("shop") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var orderId by rememberSaveable { mutableStateOf<String?>(null) }
    var orderDone by remember { mutableStateOf(false) }
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(cart.count) {
        bounce.snapTo(1.35f)
        bounce.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    val toTop: () -> Unit = {
        scope.launch {
            val i = if (banners.isNotEmpty()) 1 else 0
            if (catalog.grid) gridState.scrollToItem(i) else listState.scrollToItem(i)
        }
        Unit
    }
    val applyFilter: (String, String) -> Unit = { kind, value ->
        when (kind) {
            "scale" -> catalog.scale = value
            "brand" -> catalog.brand = value
            "category" -> catalog.cat = value
            else -> catalog.tags = catalog.tags + value
        }
        selectedId = null
        screen = "shop"
        toTop()
    }
    val onBanner: (Banner) -> Unit = { b ->
        when (b.action) {
            "points" -> { selectedId = null; screen = "points" }
            "account" -> { selectedId = null; screen = "account" }
            "product" -> { if (b.target.isNotBlank()) selectedId = b.target }
            "category" -> {
                catalog.clearAll()
                catalog.cat = b.target
                selectedId = null
                screen = "shop"
                toTop()
            }
            "whatsapp" -> {
                val n = waDigits(about.whatsapp)
                if (n.isNotBlank()) {
                    openUrl(ctx, "https://wa.me/$n" + if (b.target.isNotBlank()) "?text=" + Uri.encode(b.target) else "")
                }
            }
            "link" -> { if (b.target.isNotBlank()) openUrl(ctx, b.target) }
        }
        Unit
    }
    val goHome: () -> Unit = {
        if (screen == "shop" && selectedId == null) {
            scope.launch { if (catalog.grid) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0) }
        }
        screen = "shop"
        selectedId = null
    }
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    val points = profile?.getLong("points") ?: 0L
    val u0 = user
    val registered = u0 != null && !u0.isAnonymous
    val minCost = offers.minOfOrNull { it.cost }
    var showEligible by remember { mutableStateOf(false) }
    LaunchedEffect(points, minCost) {
        if (minCost != null && points >= minCost && screen != "points" && uiPrefs.getLong("prompted", -1L) != points) {
            uiPrefs.edit().putLong("prompted", points).apply()
            showEligible = true
        }
    }
    val goBack = {
        if (selectedId != null) {
            selectedId = null
        } else {
            screen = when (screen) {
                "checkout" -> "cart"
                "about" -> "account"
                "orderdetail" -> "orders"
                else -> "shop"
            }
        }
    }
    BackHandler(screen != "shop" || selectedId != null) { goBack() }
    val inDetail = selectedId != null
    val contentKey = if (inDetail) "detail:$selectedId" else screen
    if (showEligible) {
        AlertDialog(
            onDismissRequest = { showEligible = false },
            icon = { Text("🎉", fontSize = 40.sp) },
            title = { Text(stringResource(R.string.eligible_title)) },
            text = { Text(stringResource(R.string.eligible_text, points.toInt())) },
            confirmButton = {
                Button({ showEligible = false; selectedId = null; screen = "points" }) { Text(stringResource(R.string.claim_now)) }
            },
            dismissButton = { TextButton({ showEligible = false }) { Text(stringResource(R.string.later)) } }
        )
    }
    if (orderDone) {
        OrderPlacedDialog({ orderDone = false; screen = "orders" }, { orderDone = false; screen = "shop" })
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (screen != "shop" || inDetail) {
                        IconButton({ goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    }
                    Image(
                        painterResource(R.drawable.logo), contentDescription = null,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable { goHome() }
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        {
                            AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(if (ar) "en" else "ar")
                            )
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                    ) { Text(stringResource(R.string.lang_switch)) }
                }
            }
            Surface(shadowElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BarItem(stringResource(R.string.lbl_home), screen == "shop" && !inDetail, { goHome() }) {
                        Icon(Icons.Filled.Home, contentDescription = null)
                    }
                    BarItem(stringResource(R.string.lbl_points), screen == "points" && !inDetail, { screen = "points"; selectedId = null }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("★", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
                            Text(
                                " $points", color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    BarItem(stringResource(R.string.lbl_orders), (screen == "orders" || screen == "orderdetail") && !inDetail, { screen = "orders"; selectedId = null }) { Text("📦") }
                    BarItem(
                        stringResource(R.string.lbl_cart), (screen == "cart" || screen == "checkout") && !inDetail,
                        { screen = "cart"; selectedId = null }
                    ) {
                        BadgedBox(
                            badge = { if (cart.count > 0) Badge { Text("${cart.count}") } },
                            modifier = Modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }
                        ) { Icon(Icons.Filled.ShoppingCart, contentDescription = null) }
                    }
                    BarItem(
                        stringResource(R.string.lbl_account), (screen == "account" || screen == "about") && !inDetail,
                        { screen = "account"; selectedId = null }
                    ) { Icon(Icons.Filled.Person, contentDescription = null) }
                }
            }
            Box(Modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.secondary))
            Column(Modifier.weight(1f).navigationBarsPadding().imePadding().padding(horizontal = 12.dp).padding(top = 8.dp)) {
                AnimatedContent(
                    targetState = contentKey,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 10 }) togetherWith fadeOut(tween(120))
                    },
                    label = "screens"
                ) { key ->
                    when {
                        key.startsWith("detail:") -> {
                            val p = products.firstOrNull { it.id == key.removePrefix("detail:") }
                            if (p != null) {
                                DetailScreen(
                                    p, ar, cart, db, user, profile?.getString("name") ?: "",
                                    { selectedId = null; screen = "cart" }, { selectedId = null }, applyFilter
                                )
                            }
                        }
                        key == "points" -> PointsScreen(points, myCoupons, offers, ar, registered, user?.uid, db, { screen = "account" }, { screen = "shop" })
                        key == "account" -> AccountScreen(auth, db, user, tick, refresh, { screen = "orders" }, { screen = "about" })
                        key == "about" -> AboutScreen(about, ar)
                        key == "cart" -> CartScreen(
                            products, cart, shop, ar, myCoupons, couponId, { couponId = it },
                            { screen = "checkout" }, { screen = "shop" }
                        )
                        key == "checkout" -> CheckoutScreen(
                            products, cart, shop, myCoupons.firstOrNull { it.id == couponId }, user, profile, db,
                            { screen = "cart" }
                        ) {
                            couponId = null
                            orderDone = true
                            if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        key == "orders" -> OrdersScreen(orders, ar, "") { orderId = it; screen = "orderdetail" }
                        key == "orderdetail" -> OrderDetailScreen(orders.firstOrNull { it.id == orderId }, products, ar) { selectedId = it }
                        else -> CatalogScreen(products, ar, catalog, listState, gridState, banners, onBanner) { selectedId = it.id }
                    }
                }
            }
        }
    }
}

@Composable
fun BarItem(label: String, active: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val c = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    CompositionLocalProvider(LocalContentColor provides c) {
        Column(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
            Text(
                label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
