package com.mmartistry.store

import com.google.firebase.firestore.DocumentSnapshot

data class Product(
    val id: String, val nameEn: String, val nameAr: String,
    val descEn: String, val descAr: String, val price: Long,
    val scale: String, val brand: String, val category: String,
    val tags: List<String>, val images: List<String>,
    val video: String, val inStock: Boolean
) {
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
    getBoolean("inStock") ?: true
)

// Arabic names for categories/tags; anything not listed is shown as typed.
private val arLabels = mapOf(
    "diecast car" to "سيارة معدنية",
    "truck" to "شاحنة",
    "diorama" to "ديوراما"
)

fun label(s: String, ar: Boolean) = if (ar) arLabels[s.lowercase()] ?: s else s
