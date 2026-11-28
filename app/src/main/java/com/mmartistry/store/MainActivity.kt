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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

@Composable
fun App() {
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
    var onAccount by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Product?>(null) }
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    BackHandler(onAccount || selected != null) {
        if (selected != null) selected = null else onAccount = false
    }
    val sel = selected
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onAccount || selected != null) {
                    IconButton({ if (selected != null) selected = null else onAccount = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton({
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(if (ar) "en" else "ar")
                    )
                }) { Text(stringResource(R.string.lang_switch)) }
                if (onAccount) {
                    IconButton({ onAccount = false }) { Icon(Icons.Filled.Home, contentDescription = null) }
                } else {
                    TextButton({ onAccount = true; selected = null }) { Text(stringResource(R.string.account)) }
                }
            }
            when {
                onAccount -> AccountScreen(auth, db, user, tick, refresh)
                sel != null -> DetailScreen(sel, ar)
                else -> CatalogScreen(products, ar) { selected = it }
            }
        }
    }
}
