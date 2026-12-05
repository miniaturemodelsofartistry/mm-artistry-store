package com.mmartistry.store

import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

// Search, sort, view mode and filters live here so they survive opening a product and coming back.
class CatalogState(private val prefs: SharedPreferences) {
    var query by mutableStateOf("")
    var sort by mutableStateOf("default")
    var grid by mutableStateOf(prefs.getBoolean("grid", false))
    var scale by mutableStateOf<String?>(null)
    var brand by mutableStateOf<String?>(null)
    var cat by mutableStateOf<String?>(null)
    var tags by mutableStateOf(setOf<String>())
    val hasFilters get() = query.isNotBlank() || scale != null || brand != null || cat != null || tags.isNotEmpty()
    fun clearAll() {
        query = ""
        scale = null
        brand = null
        cat = null
        tags = emptySet()
    }
    companion object {
        // Keeps search, sort and filters when the app is recreated (for example after a language change).
        fun saver(prefs: SharedPreferences): Saver<CatalogState, Any> = listSaver(
            save = { listOf(it.query, it.sort, it.scale ?: "", it.brand ?: "", it.cat ?: "", it.tags.joinToString("\u0001")) },
            restore = { v ->
                CatalogState(prefs).also { s ->
                    s.query = v[0] as String
                    s.sort = v[1] as String
                    s.scale = (v[2] as String).ifEmpty { null }
                    s.brand = (v[3] as String).ifEmpty { null }
                    s.cat = (v[4] as String).ifEmpty { null }
                    s.tags = (v[5] as String).split("\u0001").filter { it.isNotEmpty() }.toSet()
                }
            }
        )
    }
    fun chooseGrid(v: Boolean) {
        grid = v
        prefs.edit().putBoolean("grid", v).apply()
    }
}

@Composable
fun SortMenu(st: CatalogState) {
    var open by remember { mutableStateOf(false) }
    val opts = listOf("default" to R.string.sort_default, "asc" to R.string.sort_asc, "desc" to R.string.sort_desc)
    Box {
        OutlinedButton({ open = true }) { Text(stringResource(opts.first { it.first == st.sort }.second)) }
        DropdownMenu(open, { open = false }) {
            opts.forEach { (k, r) -> DropdownMenuItem({ Text(stringResource(r)) }, { st.sort = k; open = false }) }
        }
    }
}

@Composable
fun CatalogHeader(products: List<Product>, ar: Boolean, st: CatalogState, onFocusSearch: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = st.query, onValueChange = { st.query = it }, singleLine = true,
            label = { Text(stringResource(R.string.search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (st.query.isNotEmpty()) {
                    IconButton({ st.query = "" }) { Icon(Icons.Filled.Close, contentDescription = null) }
                }
            },
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocusSearch() }
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortMenu(st)
            OutlinedButton({ st.chooseGrid(!st.grid) }) { Text(if (st.grid) "☰" else "▦") }
        }
        Chips(stringResource(R.string.scale), products.map { it.scale }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(st.scale), ar) {
            st.scale = if (st.scale == it) null else it
        }
        Chips(stringResource(R.string.brand), products.map { it.brand }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(st.brand), ar) {
            st.brand = if (st.brand == it) null else it
        }
        Chips(stringResource(R.string.category), products.map { it.category }.filter { it.isNotBlank() }.distinct().sorted(), setOfNotNull(st.cat), ar) {
            st.cat = if (st.cat == it) null else it
        }
        if (st.tags.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(st.tags.toList()) { t ->
                    FilterChip(true, { st.tags = st.tags - t }, { Text("${label(t, ar)}  ✕") })
                }
            }
        }
    }
}

@Composable
fun GridCard(p: Product, ar: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppCard(modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            AsyncImage(
                model = p.images.firstOrNull(), contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Crop
            )
            Column(Modifier.padding(8.dp)) {
                Text(p.name(ar), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.price, p.price), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                if (!p.available) {
                    Text(stringResource(R.string.out_of_stock), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun CatalogScreen(
    products: List<Product>, ar: Boolean, st: CatalogState,
    listState: LazyListState, gridState: LazyGridState, banners: List<Banner>, onBanner: (Banner) -> Unit,
    onOpen: (Product) -> Unit
) {
    val words = norm(st.query).split(" ").filter { it.isNotBlank() }
    var shown = products.filter { p ->
        (st.scale == null || p.scale == st.scale) && (st.brand == null || p.brand == st.brand) &&
            (st.cat == null || p.category == st.cat) && (p.tags + p.hiddenTags).containsAll(st.tags) &&
            (words.isEmpty() || p.searchText().let { h -> words.all { h.contains(it) } })
    }
    shown = when (st.sort) {
        "asc" -> shown.sortedBy { it.price }
        "desc" -> shown.sortedByDescending { it.price }
        else -> shown.sortedBy { it.order }
    }
    val scope = rememberCoroutineScope()
    val searchIdx = if (banners.isNotEmpty()) 1 else 0
    val focusSearch: () -> Unit = {
        scope.launch { if (st.grid) gridState.animateScrollToItem(searchIdx) else listState.animateScrollToItem(searchIdx) }
        Unit
    }
    val farDown = if (st.grid) gridState.firstVisibleItemIndex > 4 else listState.firstVisibleItemIndex > 4
    Box(Modifier.fillMaxSize()) {
        if (st.grid) {
            LazyVerticalGrid(
                GridCells.Fixed(2), Modifier.fillMaxSize(), state = gridState,
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (banners.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { BannerCarousel(banners, onBanner) }
                item(span = { GridItemSpan(maxLineSpan) }) { CatalogHeader(products, ar, st) { focusSearch() } }
                if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { EmptyResults(st) }
                items(shown, key = { it.id }) { p -> GridCard(p, ar, Modifier.animateItem()) { onOpen(p) } }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (banners.isNotEmpty()) item { BannerCarousel(banners, onBanner) }
                item { CatalogHeader(products, ar, st) { focusSearch() } }
                if (shown.isEmpty()) item { EmptyResults(st) }
                items(shown, key = { it.id }) { p -> ProductCard(p, ar, Modifier.animateItem()) { onOpen(p) } }
            }
        }
        if (farDown) {
            SmallFloatingActionButton(
                onClick = {
                    scope.launch { if (st.grid) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0) }
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ) { Text("↑") }
        }
    }
}

@Composable
fun EmptyResults(st: CatalogState) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            Icons.Filled.Search, contentDescription = null,
            modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.empty), style = MaterialTheme.typography.titleMedium)
        if (st.hasFilters) {
            TextButton({ st.clearAll() }) { Text(stringResource(R.string.clear_filters)) }
        }
    }
}
