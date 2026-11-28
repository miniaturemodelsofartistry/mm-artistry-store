package com.mmartistry.store

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun Chips(title: String, options: List<String>, chosen: Set<String>, ar: Boolean, onToggle: (String) -> Unit) {
    if (options.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelMedium)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(options) { o ->
            FilterChip(selected = o in chosen, onClick = { onToggle(o) }, label = { Text(label(o, ar)) })
        }
    }
}

@Composable
fun CatalogScreen(products: List<Product>, ar: Boolean, onOpen: (Product) -> Unit) {
    var scale by remember { mutableStateOf<String?>(null) }
    var brand by remember { mutableStateOf<String?>(null) }
    var cat by remember { mutableStateOf<String?>(null) }
    var tags by remember { mutableStateOf(setOf<String>()) }
    val shown = products.filter {
        (scale == null || it.scale == scale) && (brand == null || it.brand == brand) &&
            (cat == null || it.category == cat) && it.tags.containsAll(tags)
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Chips(stringResource(R.string.scale), products.map { it.scale }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(scale), ar) { scale = if (scale == it) null else it }
                Chips(stringResource(R.string.brand), products.map { it.brand }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(brand), ar) { brand = if (brand == it) null else it }
                Chips(stringResource(R.string.category), products.map { it.category }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(cat), ar) { cat = if (cat == it) null else it }
                Chips(stringResource(R.string.tags), products.flatMap { it.tags }.distinct().sorted(), tags, ar) { tags = if (it in tags) tags - it else tags + it }
            }
        }
        if (shown.isEmpty()) item { Text(stringResource(R.string.empty)) }
        items(shown, key = { it.id }) { p -> ProductCard(p, ar) { onOpen(p) } }
    }
}

@Composable
fun ProductCard(p: Product, ar: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(8.dp)) {
            AsyncImage(
                model = p.images.firstOrNull(), contentDescription = null,
                modifier = Modifier.size(96.dp), contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(p.name(ar), style = MaterialTheme.typography.titleMedium)
                Text("${p.scale} · ${label(p.brand, ar)}")
                Text(stringResource(R.string.price, p.price))
                if (!p.available) Text(stringResource(R.string.out_of_stock), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun DetailScreen(
    p: Product, ar: Boolean, cart: Cart, db: FirebaseFirestore, user: FirebaseUser?, displayName: String,
    onCart: () -> Unit, onContinue: () -> Unit
) {
    val ctx = LocalContext.current
    var viewer by remember { mutableStateOf<Int?>(null) }
    var showAdded by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(p.images) { i, url ->
                AsyncImage(
                    model = url, contentDescription = null,
                    modifier = Modifier.height(260.dp).clickable { viewer = i }
                )
            }
        }
        viewer?.let { PhotoViewer(p.images, it) { viewer = null } }
        Text(p.name(ar), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.price, p.price), style = MaterialTheme.typography.titleMedium)
        if (!p.available) Text(stringResource(R.string.out_of_stock), color = MaterialTheme.colorScheme.error)
        Text(p.desc(ar))
        Text(
            "${stringResource(R.string.scale)}: ${p.scale}\n" +
                "${stringResource(R.string.brand)}: ${label(p.brand, ar)}\n" +
                "${stringResource(R.string.category)}: ${label(p.category, ar)}"
        )
        if (p.tags.isNotEmpty()) Text(p.tags.joinToString(" · ") { label(it, ar) })
        if (p.video.isNotBlank()) {
            Button({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.video))) }) {
                Text(stringResource(R.string.video))
            }
        }
        if (p.available) {
            var q by remember { mutableStateOf(1) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ q = maxOf(1, q - 1) }) { Text("−") }
                Text("$q", style = MaterialTheme.typography.titleMedium)
                OutlinedButton({ q = minOf(p.maxQty, q + 1) }) { Text("+") }
                Button({
                    cart.set(p.id, minOf(p.maxQty, (cart.items[p.id] ?: 0) + q))
                    showAdded = true
                }) { Text(stringResource(R.string.add_to_cart)) }
            }
        }
        ReviewsSection(db, user, p.id, displayName)
    }
    if (showAdded) {
        AddedDialog(p.name(ar), { showAdded = false; onCart() }, { showAdded = false; onContinue() })
    }
}

@Composable
fun Field(text: String, value: String, password: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(text) }, singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth()
    )
}
