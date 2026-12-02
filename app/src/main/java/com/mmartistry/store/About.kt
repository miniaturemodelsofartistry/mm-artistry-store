package com.mmartistry.store

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot

// Managed from the admin app (config/about), so changes need no app update.
data class AboutConfig(
    val nameEn: String = "Miniature Models of Artistry", val nameAr: String = "مصغرات ابداعية",
    val taglineEn: String = "", val taglineAr: String = "", val textEn: String = "", val textAr: String = "",
    val phone: String = "", val whatsapp: String = "", val facebook: String = "", val email: String = "",
    val phoneText: String = "", val whatsappText: String = "", val facebookText: String = "", val emailText: String = ""
) {
    fun name(ar: Boolean) = if (ar && nameAr.isNotBlank()) nameAr else nameEn
    fun tagline(ar: Boolean) = if (ar && taglineAr.isNotBlank()) taglineAr else taglineEn
    fun text(ar: Boolean) = if (ar && textAr.isNotBlank()) textAr else textEn
}

fun DocumentSnapshot?.toAbout(): AboutConfig {
    if (this == null || !this.exists()) return AboutConfig()
    val d = AboutConfig()
    fun s(k: String, def: String) = (getString(k) ?: "").trim().ifBlank { def }
    return AboutConfig(
        s("nameEn", d.nameEn), s("nameAr", d.nameAr), s("taglineEn", ""), s("taglineAr", ""),
        s("textEn", ""), s("textAr", ""), s("phone", ""), s("whatsapp", ""), s("facebook", ""), s("email", ""),
        s("phoneText", ""), s("whatsappText", ""), s("facebookText", ""), s("emailText", "")
    )
}

fun waDigits(s: String): String {
    var d = normPhone(s)
    if (d.startsWith("00")) d = d.drop(2)
    if (d.startsWith("07") && d.length == 11) d = "964" + d.drop(1)
    return d
}

fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
    }
}

@Composable
fun ContactRow(title: String, value: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) { icon() }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun AboutScreen(a: AboutConfig, ar: Boolean) {
    val ctx = LocalContext.current
    val tint = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painterResource(R.drawable.logo), contentDescription = null,
            modifier = Modifier.size(104.dp).clip(RoundedCornerShape(22.dp))
        )
        Text(a.name(ar), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        val tag = a.tagline(ar)
        if (tag.isNotBlank()) Text(tag, style = MaterialTheme.typography.titleSmall, color = tint, textAlign = TextAlign.Center)
        val txt = a.text(ar)
        if (txt.isNotBlank()) Text(txt, textAlign = TextAlign.Center)
        if (a.phone.isNotBlank() || a.whatsapp.isNotBlank() || a.email.isNotBlank()) {
            Text(stringResource(R.string.contact_us), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            if (a.phone.isNotBlank()) {
                ContactRow(
                    stringResource(R.string.call_us), a.phoneText.ifBlank { a.phone },
                    { openUrl(ctx, "tel:" + a.phone.filter { it.isDigit() || it == '+' }) }
                ) { Icon(Icons.Filled.Phone, contentDescription = null, tint = tint) }
            }
            if (a.whatsapp.isNotBlank()) {
                ContactRow(
                    stringResource(R.string.whatsapp), a.whatsappText.ifBlank { a.whatsapp },
                    { openUrl(ctx, "https://wa.me/" + waDigits(a.whatsapp)) }
                ) { Image(painterResource(R.drawable.ic_whatsapp), contentDescription = null, modifier = Modifier.size(28.dp)) }
            }
            if (a.email.isNotBlank()) {
                ContactRow(
                    stringResource(R.string.email), a.emailText.ifBlank { a.email },
                    { openUrl(ctx, "mailto:" + a.email) }
                ) { Icon(Icons.Filled.Email, contentDescription = null, tint = tint) }
            }
        }
        if (a.facebook.isNotBlank()) {
            Text(stringResource(R.string.follow_us), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            ContactRow(
                stringResource(R.string.facebook), a.facebookText.ifBlank { a.facebook },
                { openUrl(ctx, if (a.facebook.startsWith("http")) a.facebook else "https://" + a.facebook) }
            ) { Image(painterResource(R.drawable.ic_facebook), contentDescription = null, modifier = Modifier.size(28.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.designed_by), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
    }
}
