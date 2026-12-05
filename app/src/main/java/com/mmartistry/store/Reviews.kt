package com.mmartistry.store

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun Stars(n: Int) {
    val k = n.coerceIn(0, 5)
    Text("★".repeat(k) + "☆".repeat(5 - k), color = MaterialTheme.colorScheme.primary)
}

@Composable
fun ReviewsSection(db: FirebaseFirestore, user: FirebaseUser?, productId: String, displayName: String) {
    var reviews by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var mine by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var bought by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(5) }
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var anonymous by remember { mutableStateOf(false) }
    val anon = stringResource(R.string.customer)
    DisposableEffect(productId) {
        val r = db.collection("reviews").whereEqualTo("productId", productId).whereEqualTo("approved", true)
            .addSnapshotListener { s, _ -> if (s != null) reviews = s.documents }
        onDispose { r.remove() }
    }
    DisposableEffect(productId, user?.uid) {
        val uid = user?.uid
        val a = if (uid != null) {
            db.collection("reviews").document("${productId}_$uid").addSnapshotListener { s, _ -> mine = s }
        } else null
        val b = if (uid != null) {
            db.collection("users").document(uid).collection("purchased").document(productId)
                .addSnapshotListener { s, _ -> bought = s?.exists() == true }
        } else null
        onDispose { a?.remove(); b?.remove() }
    }
    HorizontalDivider()
    Text(stringResource(R.string.reviews), style = MaterialTheme.typography.titleMedium)
    if (reviews.isNotEmpty()) {
        val avg = reviews.map { it.getLong("rating") ?: 0L }.average()
        Text("★ ${"%.1f".format(avg)} (${reviews.size})")
    } else {
        Text(stringResource(R.string.no_reviews))
    }
    reviews.forEach { r ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Stars((r.getLong("rating") ?: 0L).toInt())
            val nm = (r.getString("name") ?: "").trim()
            val shownName = if (nm.isBlank() || nm == "Customer" || nm == "عميل") anon else nm
            Text("$shownName: ${r.getString("text") ?: ""}")
        }
    }
    when {
        mine?.exists() == true -> {
            if (mine?.getBoolean("approved") != true) Text(stringResource(R.string.review_pending))
        }
        bought && user != null -> {
            Text(stringResource(R.string.review_hint))
            Row { (1..5).forEach { i -> TextButton({ rating = i }) { Text(if (i <= rating) "★" else "☆") } } }
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(500) },
                label = { Text(stringResource(R.string.write_review)) },
                minLines = 3, modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(anonymous, { anonymous = it })
                Text(stringResource(R.string.post_anonymously))
            }
            if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            Button({
                val n = if (anonymous) "" else (displayName.trim().split(" ").firstOrNull { it.isNotBlank() } ?: "")
                db.collection("reviews").document("${productId}_${user.uid}").set(
                    mapOf(
                        "productId" to productId, "uid" to user.uid, "name" to n.take(60),
                        "rating" to rating.toLong(), "text" to text.trim(), "approved" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).addOnFailureListener { err = it.localizedMessage ?: "" }
            }) { Text(stringResource(R.string.submit_review)) }
        }
        else -> Text(stringResource(R.string.review_hint))
    }
}
