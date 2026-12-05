package com.mmartistry.store

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.launch

// One-time 10-point registration bonus (the database rules allow it only once per account).
fun claimBonus(db: FirebaseFirestore, uid: String) {
    val ref = db.collection("users").document(uid)
    db.runTransaction(Transaction.Function<Boolean> { t ->
        val d = t.get(ref)
        if (!d.exists()) {
            t.set(
                ref,
                mapOf("name" to "", "phone" to "", "address" to "", "points" to 10, "registered" to true, "coupons" to 0)
            )
        } else if (d.getBoolean("registered") != true) {
            t.update(ref, mapOf("points" to (d.getLong("points") ?: 0L) + 10L, "registered" to true))
        }
        true
    })
}

@Composable
fun AccountScreen(auth: FirebaseAuth, db: FirebaseFirestore, user: FirebaseUser?, tick: Int, refresh: () -> Unit, onOrders: () -> Unit, onAbout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var good by remember { mutableStateOf(false) }
    val guest = user == null || user.isAnonymous
    val taken = stringResource(R.string.email_taken)
    val resetSent = stringResource(R.string.reset_sent)

    fun fail(e: Exception) { good = false; msg = e.localizedMessage ?: "" }

    fun withCredential(cred: AuthCredential, isEmail: Boolean) {
        val u = auth.currentUser
        if (u != null && u.isAnonymous) {
            u.linkWithCredential(cred)
                .addOnSuccessListener { refresh() }
                .addOnFailureListener { e ->
                    if (e is FirebaseAuthUserCollisionException) {
                        if (isEmail) {
                            good = false
                            msg = taken
                        } else {
                            auth.signInWithCredential(cred)
                                .addOnSuccessListener { refresh() }
                                .addOnFailureListener { fail(it) }
                        }
                    } else fail(e)
                }
        } else {
            auth.signInWithCredential(cred)
                .addOnSuccessListener { refresh() }
                .addOnFailureListener { fail(it) }
        }
    }

    fun google() {
        val opt = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(ctx.getString(R.string.default_web_client_id))
            .build()
        val req = GetCredentialRequest.Builder().addCredentialOption(opt).build()
        scope.launch {
            try {
                val c = CredentialManager.create(ctx).getCredential(ctx, req).credential
                if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(c.data).idToken
                    withCredential(GoogleAuthProvider.getCredential(token, null), false)
                }
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (guest) {
            Text(stringResource(R.string.guest_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.guest_note))
            OutlinedButton(
                { google() }, Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1F1F1F))
            ) {
                Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.google))
            }
            Field(stringResource(R.string.email), email) { email = it }
            Field(stringResource(R.string.password), pass, true) { pass = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    if (email.isNotBlank() && pass.isNotBlank())
                        withCredential(EmailAuthProvider.getCredential(email.trim(), pass), true)
                }) { Text(stringResource(R.string.register)) }
                OutlinedButton({
                    if (email.isNotBlank() && pass.isNotBlank())
                        auth.signInWithEmailAndPassword(email.trim(), pass)
                            .addOnSuccessListener { refresh() }
                            .addOnFailureListener { fail(it) }
                }) { Text(stringResource(R.string.login)) }
            }
            TextButton({
                if (email.isNotBlank())
                    auth.sendPasswordResetEmail(email.trim())
                        .addOnSuccessListener { good = true; msg = resetSent }
                        .addOnFailureListener { fail(it) }
            }) { Text(stringResource(R.string.forgot)) }
            if (msg.isNotBlank()) {
                Text(msg, color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
            HorizontalDivider()
        } else {
            Text(user?.email ?: "")
        }
        if (user != null) Profile(db, user)
        if (!guest) OutlinedButton({ auth.signOut() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.logout)) }
        OutlinedButton(onAbout, Modifier.fillMaxWidth()) { Text(stringResource(R.string.about_title)) }
    }
}

@Composable
fun Profile(db: FirebaseFirestore, user: FirebaseUser) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var points by remember { mutableStateOf(0L) }
    var coupons by remember { mutableStateOf(0L) }
    var saved by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    val ref = remember(user.uid) { db.collection("users").document(user.uid) }
    DisposableEffect(ref) {
        val r = ref.addSnapshotListener { d, _ ->
            if (d != null && d.exists()) {
                if (!loaded) {
                    name = d.getString("name") ?: ""
                    phone = d.getString("phone") ?: ""
                    address = d.getString("address") ?: ""
                    loaded = true
                }
                points = d.getLong("points") ?: 0L
                coupons = d.getLong("coupons") ?: 0L
            }
        }
        onDispose { r.remove() }
    }
    Text(stringResource(R.string.delivery_info), style = MaterialTheme.typography.titleMedium)
    Field(stringResource(R.string.name), name) { name = it; saved = false }
    Field(stringResource(R.string.phone), phone) { phone = it; saved = false }
    Field(stringResource(R.string.address), address) { address = it; saved = false }
    Text("${stringResource(R.string.points)}: $points")
    Button(onClick = {
        ref.get().addOnSuccessListener { d ->
            val task = if (d.exists()) {
                ref.update(mapOf("name" to name, "phone" to phone, "address" to address))
            } else {
                ref.set(
                    mapOf(
                        "name" to name, "phone" to phone, "address" to address,
                        "points" to 0, "registered" to false, "coupons" to 0
                    )
                )
            }
            task.addOnSuccessListener { saved = true }
        }
    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_delivery)) }
    if (saved) Text(stringResource(R.string.saved))
}

fun saveProfile(db: FirebaseFirestore, uid: String, name: String, phone: String, address: String) {
    val ref = db.collection("users").document(uid)
    ref.get().addOnSuccessListener { d ->
        if (d.exists()) {
            ref.update(mapOf("name" to name, "phone" to phone, "address" to address))
        } else {
            ref.set(
                mapOf(
                    "name" to name, "phone" to phone, "address" to address,
                    "points" to 0, "registered" to false, "coupons" to 0
                )
            )
        }
    }
}
