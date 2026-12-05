package com.mmartistry.store

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.DocumentSnapshot

data class Product(
    val id: String, val nameEn: String, val nameAr: String,
    val descEn: String, val descAr: String, val price: Long,
    val scale: String, val brand: String, val category: String,
    val tags: List<String>, val images: List<String>,
    val video: String, val inStock: Boolean, val stock: Long, val unlimited: Boolean,
    val hiddenTags: List<String>, val order: Long
) {
    val available get() = inStock && (unlimited || stock > 0)
    val maxQty get() = if (unlimited) 24 else minOf(stock, 99L).toInt()
    fun name(ar: Boolean) = if (ar && nameAr.isNotBlank()) nameAr else nameEn
    fun desc(ar: Boolean) = if (ar && descAr.isNotBlank()) descAr else descEn
}

fun DocumentSnapshot.toProduct() = Product(
    id,
    getString("nameEn") ?: "", getString("nameAr") ?: "",
    getString("descEn") ?: "", getString("descAr") ?: "",
    getLong("price") ?: 0L,
    getString("scale") ?: "", getString("brand") ?: "", getString("category") ?: "",
    (get("tags") as? List<*>)?.map { it.toString() } ?: emptyList(),
    (get("images") as? List<*>)?.map { it.toString() } ?: emptyList(),
    getString("video") ?: "",
    getBoolean("inStock") ?: true,
    getLong("stock") ?: 0L,
    getBoolean("unlimited") ?: (getLong("stock") == null),
    (get("hiddenTags") as? List<*>)?.map { it.toString() } ?: emptyList(),
    getLong("order") ?: Long.MAX_VALUE
)

// Arabic names for categories/tags/brands. Built-in ones plus the ones the admin
// app saves in Firestore (labels/ar). Anything not listed is shown as typed.
val builtInAr = mapOf(
    "diecast car" to "سيارة معدنية",
    "truck" to "شاحنة",
    "diorama" to "ديوراما"
)
var arLabels by mutableStateOf(builtInAr)

fun label(s: String, ar: Boolean) = if (ar) arLabels[s.lowercase()] ?: s else s

data class ShopConfig(
    val shippingFee: Long = 5000L, val couponType: String = "freeShipping", val couponValue: Long = 0L,
    val couponEn: String = "Free shipping", val couponAr: String = "شحن مجاني"
) {
    fun couponName(ar: Boolean) = if (ar) couponAr else couponEn
    fun discount(subtotal: Long): Long = when (couponType) {
        "amountOff" -> minOf(couponValue, subtotal)
        "percentOff" -> subtotal * couponValue / 100
        else -> shippingFee
    }
}

fun DocumentSnapshot?.toShop(): ShopConfig {
    if (this == null || !this.exists()) return ShopConfig()
    return ShopConfig(
        getLong("shippingFee") ?: 5000L, getString("couponType") ?: "freeShipping", getLong("couponValue") ?: 0L,
        getString("couponNameEn") ?: "Free shipping", getString("couponNameAr") ?: "شحن مجاني"
    )
}

// Cart kept on the phone (id:quantity pairs).
class Cart(private val prefs: SharedPreferences) {
    val items = mutableStateMapOf<String, Int>()
    init {
        prefs.getString("cart", "")!!.split(",").forEach {
            val a = it.split(":")
            if (a.size == 2) items[a[0]] = a[1].toIntOrNull() ?: 1
        }
    }
    private fun save() {
        prefs.edit().putString("cart", items.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }
    fun set(id: String, q: Int) {
        if (q <= 0) {
            items.remove(id)
        } else {
            items[id] = q
        }
        save()
    }
    fun clear() {
        items.clear()
        save()
    }
    val count get() = items.values.sum()
}

fun normPhone(s: String): String =
    s.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.filter { it.isDigit() }.joinToString("")

fun validPhone(s: String) = Regex("^07[0-9]{9}$").matches(s)

// Lower-cases and unifies Arabic spelling variants so searches match either way.
fun norm(s: String): String {
    val sb = StringBuilder()
    for (c0 in s.lowercase()) {
        val c = when (c0) {
            'أ', 'إ', 'آ' -> 'ا'
            'ة' -> 'ه'
            'ى' -> 'ي'
            in '٠'..'٩' -> '0' + (c0 - '٠')
            else -> c0
        }
        if (c == 'ـ' || c in '\u064B'..'\u065F' || c == '\u0670') continue
        sb.append(c)
    }
    return sb.toString()
}

// Everything a customer may search for, including hidden tags and Arabic names.
fun Product.searchText(): String = norm(
    (listOf(nameEn, nameAr, brand, category, label(category, true), scale) +
        tags + hiddenTags + tags.map { label(it, true) } + hiddenTags.map { label(it, true) })
        .joinToString(" ")
)

// A coupon earned by the customer (users/{uid}/coupons). Each one can have its own purpose.
data class Coupon(val id: String, val type: String, val value: Long, val nameEn: String, val nameAr: String) {
    fun name(ar: Boolean) = if (ar && nameAr.isNotBlank()) nameAr else nameEn
    fun discount(subtotal: Long, shipping: Long): Long = when (type) {
        "amountOff" -> minOf(value, subtotal)
        "percentOff" -> subtotal * value / 100
        else -> shipping
    }
}

fun DocumentSnapshot.toCoupon() = Coupon(
    id, getString("type") ?: "freeShipping", getLong("value") ?: 0L,
    getString("nameEn") ?: "", getString("nameAr") ?: ""
)

data class Banner(val id: String, val image: String, val action: String, val target: String, val order: Long)

fun DocumentSnapshot.toBanner() = Banner(
    id, getString("image") ?: "", getString("action") ?: "none", getString("target") ?: "", getLong("order") ?: 0L
)

// A coupon the customer can claim with points (couponOffers, managed in the admin app).
data class Offer(
    val id: String, val type: String, val value: Long, val cost: Long,
    val nameEn: String, val nameAr: String, val order: Long
) {
    fun asCoupon() = Coupon(id, type, value, nameEn, nameAr)
}

fun DocumentSnapshot.toOffer() = Offer(
    id, getString("type") ?: "freeShipping", getLong("value") ?: 0L, getLong("cost") ?: 100L,
    getString("nameEn") ?: "", getString("nameAr") ?: "", getLong("order") ?: 0L
)
