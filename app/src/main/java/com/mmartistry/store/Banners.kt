package com.mmartistry.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

// Rolling banner strip at the top of the home page. Each banner can open a screen, a product, a category, WhatsApp or a link.
@Composable
fun BannerCarousel(banners: List<Banner>, onClick: (Banner) -> Unit) {
    val pager = rememberPagerState { banners.size }
    LaunchedEffect(banners.size) {
        while (banners.size > 1) {
            delay(4000)
            if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % banners.size)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            pager,
            Modifier.fillMaxWidth().aspectRatio(2f).shadow(4.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            pageSpacing = 8.dp
        ) { i ->
            AsyncImage(
                model = banners[i].image, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clickable { onClick(banners[i]) }
            )
        }
        if (banners.size > 1) {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(banners.size) { i ->
                    val on = i == pager.currentPage
                    Box(
                        Modifier.size(if (on) 8.dp else 6.dp).clip(CircleShape).background(
                            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }
        }
    }
}
