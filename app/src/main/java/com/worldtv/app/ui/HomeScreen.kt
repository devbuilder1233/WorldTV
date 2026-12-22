package com.worldtv.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worldtv.app.data.Catalog
import com.worldtv.app.data.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private data class HomeRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val channels: List<Channel>,
    val kind: ListKind,
)

private val HOME_CATEGORY_ORDER = listOf(
    "news", "sports", "movies", "entertainment", "documentary", "kids", "music", "series",
    "comedy", "animation", "culture", "lifestyle", "science", "travel", "cooking", "education",
    "business", "weather", "auto", "family", "outdoor",
)

private const val ROW_SIZE = 24
private const val MAX_CATEGORY_ROWS = 12
private const val MAX_COUNTRY_ROWS = 6

private fun buildHomeRows(
    catalog: Catalog,
    favorites: List<String>,
    recents: List<String>,
    includeNsfw: Boolean,
): List<HomeRow> {
    val rows = ArrayList<HomeRow>()

    val recentChannels = catalog.resolve(recents, includeNsfw).take(ROW_SIZE)
    if (recentChannels.isNotEmpty()) {
        rows.add(
            HomeRow(
                key = "recents",
                title = "Continue watching",
                subtitle = "Jump back into channels you watched recently",
                channels = recentChannels,
                kind = ListKind.Recents,
            )
        )
    }

    val favoriteChannels = catalog.resolve(favorites, includeNsfw).take(ROW_SIZE)
    if (favoriteChannels.isNotEmpty()) {
        rows.add(
            HomeRow(
                key = "favorites",
                title = "★ Your favorites",
                subtitle = "Channels you starred while watching",
                channels = favoriteChannels,
                kind = ListKind.Favorites,
            )
        )
    }

    val visibleCategories = catalog.visibleCategories(includeNsfw).associateBy { it.id }
    var categoryRows = 0
    for (catId in HOME_CATEGORY_ORDER) {
        if (categoryRows >= MAX_CATEGORY_ROWS) break
        val info = visibleCategories[catId] ?: continue
        if (info.count < 20) continue
        val list = catalog.channelsForCategory(catId, includeNsfw).take(ROW_SIZE)
        if (list.size < 12) continue
        rows.add(
            HomeRow(
                key = "cat:$catId",
                title = "${categoryEmoji(catId)} ${info.name}",
                subtitle = "${formatCount(info.count)} live channels in ${info.name.lowercase()}",
                channels = list,
                kind = ListKind.Category(catId),
            )
        )
        categoryRows++
    }

    var countryRows = 0
    for (ci in catalog.visibleCountries(includeNsfw)) {
        if (countryRows >= MAX_COUNTRY_ROWS) break
        if (ci.channelCount < 12) break
        val list = catalog.channelsForCountry(ci.code, includeNsfw).take(ROW_SIZE)
        if (list.size < 8) continue
        rows.add(
            HomeRow(
                key = "country:${ci.code}",
                title = "${ci.flag} ${ci.name}",
                subtitle = "${formatCount(ci.channelCount)} channels from ${ci.name}",
                channels = list,
                kind = ListKind.Country(ci.code),
            )
        )
        countryRows++
    }
    return rows
}

@Composable
fun HomeScreen(
    catalog: Catalog,
    favorites: List<String>,
    recents: List<String>,
    includeNsfw: Boolean,
    lastPlayedId: String?,
    listState: LazyListState,
    rowStates: MutableMap<String, LazyListState>,
    onPlay: (List<String>, Int, String) -> Unit,
    onPushList: (ListKind, String) -> Unit,
) {
    val featured = remember(catalog, includeNsfw) { catalog.featured(includeNsfw) }
    val rows = remember(catalog, favorites, recents, includeNsfw) {
        buildHomeRows(catalog, favorites, recents, includeNsfw)
    }
    val favoriteIds = remember(favorites) { favorites.toSet() }

    var heroIndex by remember { mutableStateOf(0) }
    val safeHeroIndex = if (featured.isEmpty()) 0 else heroIndex % featured.size
    LaunchedEffect(featured) {
        heroIndex = 0
        if (featured.size > 1) {
            while (true) {
                delay(9000)
                heroIndex = (heroIndex + 1) % featured.size
            }
        }
    }

    val heroFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val firstRowFocus = remember { FocusRequester() }

    val restoreRowIndex = remember(rows, lastPlayedId) {
        if (lastPlayedId == null) -1 else rows.indexOfFirst { row -> row.channels.any { it.id == lastPlayedId } }
    }
    val restoreCardIndex = if (restoreRowIndex >= 0) {
        rows[restoreRowIndex].channels.indexOfFirst { it.id == lastPlayedId }
    } else -1
    val heroOffset = if (featured.isNotEmpty()) 1 else 0

    // Entering the screen: jump back to the card of the last watched channel, otherwise to the hero.
    LaunchedEffect(rows, lastPlayedId, featured) {
        if (restoreRowIndex >= 0 && restoreCardIndex >= 0) {
            runCatching { listState.scrollToItem(restoreRowIndex + heroOffset) }
            val row = rows[restoreRowIndex]
            val rowState = rowStates.getOrPut(row.key) { LazyListState() }
            withTimeoutOrNull(700) { runCatching { rowState.scrollToItem((restoreCardIndex - 1).coerceAtLeast(0)) } }
            if (focusWhenReady(restoreFocus, tries = 15)) return@LaunchedEffect
        }
        if (featured.isNotEmpty()) {
            focusWhenReady(heroFocus, tries = 15)
        } else if (rows.isNotEmpty()) {
            focusWhenReady(firstRowFocus, tries = 15)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 30.dp),
    ) {
        if (featured.isNotEmpty()) {
            item(key = "hero") {
                HeroBanner(
                    channels = featured,
                    index = safeHeroIndex,
                    catalog = catalog,
                    focusRequester = heroFocus,
                    onWatch = { onPlay(featured.map { it.id }, safeHeroIndex, "Featured") },
                    modifier = Modifier.padding(start = 40.dp, end = 40.dp, bottom = 12.dp),
                )
            }
        }
        itemsIndexed(rows, key = { _, row -> row.key }) { rowIndex, row ->
            ChannelRowSection(
                row = row,
                rowIndex = rowIndex,
                catalog = catalog,
                favoriteIds = favoriteIds,
                rowState = rowStates.getOrPut(row.key) { LazyListState() },
                lastPlayedId = lastPlayedId,
                restoreRowIndex = restoreRowIndex,
                restoreFocus = restoreFocus,
                firstFocus = firstRowFocus,
                onPlay = { index -> onPlay(row.channels.map { it.id }, index, row.title) },
                onSeeAll = { onPushList(row.kind, row.title) },
            )
        }
        if (featured.isEmpty() && rows.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No channels available right now", color = WorldColors.TextSecondary, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    channels: List<Channel>,
    index: Int,
    catalog: Catalog,
    focusRequester: FocusRequester,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (channels.isEmpty()) return
    val channel = channels[index % channels.size]
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.015f else 1f, label = "heroScale")
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(268.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onWatch() }
            .clip(shape)
            .background(Brush.horizontalGradient(channelHeroColors(channel.id)))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline.copy(alpha = 0.5f),
                shape = shape,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 34.dp, vertical = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveBadge()
                    if (channel.countryCode.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Pill("${catalog.countryFlag(channel.countryCode)} ${catalog.countryName(channel.countryCode)}")
                    }
                    channel.categories.firstOrNull()?.let { cat ->
                        Spacer(Modifier.width(8.dp))
                        Pill(catalog.categoryName(cat))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    lineHeight = 42.sp,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                val meta = buildString {
                    append("Live now")
                    channel.bestQuality?.let { append(" · $it") }
                    append(" · ${channel.streams.size} source${if (channel.streams.size > 1) "s" else ""}")
                }
                Text(meta, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (focused) WorldColors.Accent else Color.White.copy(alpha = 0.16f))
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "▶ Watch now",
                            color = if (focused) WorldColors.OnAccent else Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (channels.size > 1) {
                        Spacer(Modifier.width(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            channels.indices.forEach { i ->
                                Box(
                                    Modifier
                                        .size(if (i == index) 9.dp else 7.dp)
                                        .clip(CircleShape)
                                        .background(if (i == index) Color.White else Color.White.copy(alpha = 0.35f))
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(24.dp))
            ChannelArt(
                channel = channel,
                modifier = Modifier
                    .width(250.dp)
                    .height(156.dp),
                corner = 18.dp,
                logoPadding = 14.dp,
                monogramSize = 40.sp,
            )
        }
    }
}

@Composable
private fun ChannelRowSection(
    row: HomeRow,
    rowIndex: Int,
    catalog: Catalog,
    favoriteIds: Set<String>,
    rowState: LazyListState,
    lastPlayedId: String?,
    restoreRowIndex: Int,
    restoreFocus: FocusRequester,
    firstFocus: FocusRequester,
    onPlay: (Int) -> Unit,
    onSeeAll: () -> Unit,
) {
    var seeAllFocused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp, end = 40.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = WorldColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = row.subtitle,
                    color = WorldColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .onFocusChanged { seeAllFocused = it.isFocused }
                    .focusable()
                    .clickable { onSeeAll() }
                    .clip(RoundedCornerShape(50))
                    .background(if (seeAllFocused) WorldColors.SurfaceHigh else Color.Transparent)
                    .border(if (seeAllFocused) 2.dp else 0.dp, WorldColors.Accent, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "See all →",
                    color = if (seeAllFocused) WorldColors.TextPrimary else WorldColors.Accent2,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(row.channels, key = { _, c -> c.id }) { cardIndex, ch ->
                ChannelCard(
                    channel = ch,
                    catalog = catalog,
                    onClick = { onPlay(cardIndex) },
                    modifier = Modifier.width(188.dp),
                    focusRequester = when {
                        restoreRowIndex == rowIndex && ch.id == lastPlayedId -> restoreFocus
                        restoreRowIndex < 0 && rowIndex == 0 && cardIndex == 0 -> firstFocus
                        else -> null
                    },
                    isFavorite = ch.id in favoriteIds,
                )
            }
        }
    }
}
