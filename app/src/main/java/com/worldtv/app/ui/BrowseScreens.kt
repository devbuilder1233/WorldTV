package com.worldtv.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.SingletonImageLoader
import com.worldtv.app.data.Catalog
import com.worldtv.app.data.CategoryInfo
import com.worldtv.app.data.CountryInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun categoryEmoji(id: String): String = when (id) {
    "news" -> "📰"
    "sports" -> "⚽"
    "movies" -> "🎬"
    "entertainment" -> "🎭"
    "kids" -> "🧸"
    "music" -> "🎵"
    "documentary" -> "🎥"
    "series" -> "📺"
    "comedy" -> "😂"
    "animation" -> "🧚"
    "culture" -> "🎨"
    "lifestyle" -> "🛋️"
    "science" -> "🔬"
    "travel" -> "✈️"
    "cooking" -> "🍳"
    "education" -> "🎓"
    "business" -> "💼"
    "weather" -> "⛅"
    "auto" -> "🚗"
    "family" -> "👨‍👩‍👧"
    "outdoor" -> "🏕️"
    "relax" -> "🧘"
    "legislative" -> "⚖️"
    "shop" -> "🛒"
    "public" -> "📢"
    "classic" -> "🎞️"
    "religious" -> "🕊️"
    "interactive" -> "🎮"
    "woman" -> "🌷"
    "xxx" -> "🔞"
    else -> "📡"
}

// ---------------------------------------------------------------- Countries

@Composable
fun CountriesScreen(
    catalog: Catalog,
    includeNsfw: Boolean,
    gridState: LazyGridState,
    focusCountryCode: String?,
    onOpenCode: (CountryInfo) -> Unit,
) {
    val countries = remember(catalog, includeNsfw) { catalog.visibleCountries(includeNsfw) }
    val restoreIndex = remember(countries, focusCountryCode) {
        if (focusCountryCode == null) -1 else countries.indexOfFirst { it.code == focusCountryCode }
    }
    val restoreFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "Browse by country",
            subtitle = "${formatCount(countries.size)} countries with live channels · pick one to see everything airing there",
        )
        if (countries.isEmpty()) {
            EmptyState(
                icon = "🌍",
                title = "No countries to show",
                message = "Turn off “Hide adult content” in Settings to include every channel.",
            )
        } else {
            GridFocusRestore(
                gridState = gridState,
                restoreIndex = restoreIndex,
                restoreRequester = restoreFocus,
                firstRequester = firstFocus,
                columns = 4,
                keyA = countries,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 40.dp, end = 40.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(countries, key = { _, c -> c.code }) { index, info ->
                    CountryCard(
                        info = info,
                        onClick = { onOpenCode(info) },
                        modifier = Modifier.fillMaxWidth(),
                        focusRequester = when {
                            index == restoreIndex -> restoreFocus
                            index == 0 -> firstFocus
                            else -> null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CountryCard(
    info: CountryInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "countryScale")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(if (focused) WorldColors.SurfaceVariant else WorldColors.Surface)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline.copy(alpha = 0.7f),
                shape = shape,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(info.flag.ifEmpty { "🏳️" }, fontSize = 28.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = info.name,
                color = WorldColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatCount(info.channelCount)} channel${if (info.channelCount == 1) "" else "s"}",
                color = WorldColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
        Text(
            text = "›",
            color = if (focused) WorldColors.Accent else WorldColors.TextSecondary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ---------------------------------------------------------------- Categories

private data class CategoryEntry(
    val key: String,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val kind: ListKind,
)

@Composable
fun CategoriesScreen(
    catalog: Catalog,
    includeNsfw: Boolean,
    gridState: LazyGridState,
    focusKey: String?,
    onOpen: (ListKind, String) -> Unit,
) {
    val entries = remember(catalog, includeNsfw) {
        val list = ArrayList<CategoryEntry>()
        val total = catalog.allChannels(includeNsfw).size
        list.add(CategoryEntry("all", "🌐", "All channels", "${formatCount(total)} live channels", ListKind.All))
        for (cat: CategoryInfo in catalog.visibleCategories(includeNsfw)) {
            list.add(
                CategoryEntry(
                    key = cat.id,
                    emoji = categoryEmoji(cat.id),
                    title = cat.name,
                    subtitle = "${formatCount(cat.count)} channels",
                    kind = ListKind.Category(cat.id),
                )
            )
        }
        list
    }
    val restoreIndex = remember(entries, focusKey) {
        if (focusKey == null) -1 else entries.indexOfFirst { it.key == focusKey }
    }
    val restoreFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "Browse by category",
            subtitle = "${formatCount(entries.size)} categories · news, sport, movies, kids, music and more",
        )
        GridFocusRestore(
            gridState = gridState,
            restoreIndex = restoreIndex,
            restoreRequester = restoreFocus,
            firstRequester = firstFocus,
            columns = 4,
            keyA = entries,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 40.dp, end = 40.dp, bottom = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                CategoryCard(
                    entry = entry,
                    onClick = { onOpen(entry.kind, "${entry.emoji} ${entry.title}") },
                    modifier = Modifier.fillMaxWidth(),
                    focusRequester = when {
                        index == restoreIndex -> restoreFocus
                        index == 0 -> firstFocus
                        else -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    entry: CategoryEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "categoryScale")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(if (focused) WorldColors.SurfaceVariant else WorldColors.Surface)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline.copy(alpha = 0.7f),
                shape = shape,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(entry.emoji, fontSize = 26.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = WorldColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.subtitle,
                color = WorldColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
        Text(
            text = "›",
            color = if (focused) WorldColors.Accent else WorldColors.TextSecondary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ---------------------------------------------------------------- Search

private val SEARCH_SUGGESTIONS = listOf(
    "News", "Sports", "Movies", "Kids", "Music", "Documentary",
    "BBC", "CNN", "India", "France", "Arabic", "Spanish",
)

@Composable
fun SearchScreen(
    catalog: Catalog,
    includeNsfw: Boolean,
    favoriteIds: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    gridState: LazyGridState,
    focusChannelId: String?,
    onPlay: (List<String>, Int) -> Unit,
) {
    val results = remember(catalog, includeNsfw, query) { catalog.search(query, includeNsfw) }
    val resultIds = remember(results) { results.map { it.id } }

    var keyboardOpen by remember { mutableStateOf(false) }
    var focusNonce by remember { mutableStateOf(0) }
    val searchBoxFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (query.isBlank() || results.isEmpty()) focusWhenReady(searchBoxFocus, tries = 15)
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = "Search",
            subtitle = "Find channels by name, country or category",
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp)) {
            SearchBox(
                query = query,
                focusRequester = searchBoxFocus,
                onClick = { keyboardOpen = true },
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SEARCH_SUGGESTIONS.forEach { suggestion ->
                    SuggestionChip(suggestion) {
                        onQueryChange(suggestion)
                        focusNonce++
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val label = when {
                query.isBlank() ->
                    "Search across ${formatCount(catalog.channels.size)} live channels. " +
                        "Pick a suggestion above, or press OK on the search box to type with the remote."
                results.isEmpty() ->
                    "No channels match “${query.trim()}”. Check the spelling, or try a broader word like “news”."
                else ->
                    "${formatCount(results.size)}${if (results.size >= 400) "+" else ""} result" +
                        "${if (results.size == 1) "" else "s"} for “${query.trim()}”"
            }
            Text(
                text = label,
                color = WorldColors.TextSecondary,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (results.isNotEmpty()) {
            ChannelGrid(
                channels = results,
                catalog = catalog,
                favoriteIds = favoriteIds,
                gridState = gridState,
                restoreChannelId = focusChannelId,
                onPlay = { index -> onPlay(resultIds, index) },
                focusNonce = focusNonce,
            )
        }
    }

    if (keyboardOpen) {
        Dialog(
            onDismissRequest = { keyboardOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xCC03060D)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .width(770.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(WorldColors.Surface)
                        .border(1.dp, WorldColors.Outline, RoundedCornerShape(24.dp))
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Search channels",
                            color = WorldColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text("Type with the remote, then DONE", color = WorldColors.TextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    TvKeyboard(
                        initial = query,
                        hint = "Channel, country or category…",
                        onDone = { typed ->
                            onQueryChange(typed)
                            keyboardOpen = false
                            focusNonce++
                        },
                        onCancel = { keyboardOpen = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBox(
    query: String,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(WorldColors.Surface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline,
                shape = shape,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🔍", fontSize = 18.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = query.ifEmpty { "Search channels, countries or categories…" },
            color = if (query.isEmpty()) WorldColors.TextSecondary else WorldColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = if (query.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (query.isEmpty()) "Press OK" else "OK to edit",
            color = if (focused) WorldColors.Accent2 else WorldColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SuggestionChip(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "chipScale")
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(if (focused) WorldColors.Accent else WorldColors.SurfaceVariant)
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.6f) else WorldColors.Outline, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) WorldColors.OnAccent else WorldColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------- Favorites

@Composable
fun FavoritesScreen(
    catalog: Catalog,
    favorites: List<String>,
    includeNsfw: Boolean,
    gridState: LazyGridState,
    focusChannelId: String?,
    onPlay: (List<String>, Int) -> Unit,
    onBrowseHome: () -> Unit,
) {
    val channels = remember(catalog, favorites, includeNsfw) { catalog.resolve(favorites, includeNsfw) }
    val favoriteIds = remember(favorites) { favorites.toSet() }
    if (channels.isEmpty()) {
        val actionFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusWhenReady(actionFocus, tries = 15) }
        EmptyState(
            icon = "★",
            title = "No favorites yet",
            message = "While watching any channel, press OK to open the channel menu and choose ☆ Favorite. " +
                "Your starred channels will show up here for quick access.",
            actionText = "Browse channels",
            onAction = onBrowseHome,
            actionFocus = actionFocus,
        )
    } else {
        val ids = remember(channels) { channels.map { it.id } }
        ChannelGridScreen(
            title = "★ Favorites",
            subtitle = "${formatCount(channels.size)} channel${if (channels.size == 1) "" else "s"} you starred",
            channels = channels,
            catalog = catalog,
            favoriteIds = favoriteIds,
            gridState = gridState,
            focusChannelId = focusChannelId,
            onBack = null,
            onPlay = { index -> onPlay(ids, index) },
        )
    }
}

// ---------------------------------------------------------------- Settings

@Composable
fun SettingsScreen(
    catalog: Catalog,
    updatedAtMillis: Long,
    stale: Boolean,
    refreshing: Boolean,
    hideNsfw: Boolean,
    onToggleHideNsfw: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onClearRecents: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusWhenReady(firstFocus, tries = 15) }

    val updatedText = remember(updatedAtMillis) {
        if (updatedAtMillis <= 0L) "unknown"
        else SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(updatedAtMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        PageHeader(
            title = "Settings",
            subtitle = "Guide, content filters and app data",
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingRow(
                title = "Hide adult content",
                description = "Hides channels flagged as NSFW in the public guide, including the XXX category. " +
                    "Applies everywhere in the app immediately.",
                trailing = if (hideNsfw) "ON" else "OFF",
                trailingHighlighted = hideNsfw,
                trailingAccentColor = WorldColors.Success,
                focusRequester = firstFocus,
                onClick = {
                    onToggleHideNsfw(!hideNsfw)
                    onToast(if (!hideNsfw) "Adult content hidden" else "Adult content visible")
                },
            )
            SettingRow(
                title = "Refresh channel guide",
                description = buildString {
                    append("Downloads the latest channels, streams, countries, categories and logos from iptv-org. ")
                    append("The guide also refreshes automatically once a day. ")
                    if (stale) {
                        append("You appear to be offline — showing the saved copy from $updatedText.")
                    } else {
                        append("Last updated: $updatedText.")
                    }
                },
                trailing = if (refreshing) "↻ Refreshing…" else "↻ Refresh",
                enabled = !refreshing,
                onClick = onRefresh,
            )
            SettingRow(
                title = "Clear logo cache",
                description = "Frees the cached channel logos stored on the device. " +
                    "Logos quietly re-download the next time they are shown.",
                trailing = "Clear",
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                SingletonImageLoader.get(context).apply {
                                    memoryCache?.clear()
                                    diskCache?.clear()
                                }
                            }
                        }
                        onToast("Logo cache cleared")
                    }
                },
            )
            SettingRow(
                title = "Clear recently watched",
                description = "Empties the “Continue watching” row on the home screen.",
                trailing = "Clear",
                onClick = {
                    onClearRecents()
                    onToast("Recently watched cleared")
                },
            )
            InfoCard(
                title = "About WorldTV",
                lines = listOf(
                    "WorldTV 1.0.2 — live television from around the world, made for Android TV remotes.",
                    "Channels and streams come from the free, open community database iptv-org (github.com/iptv-org). WorldTV hosts no video itself.",
                    "Every channel is a public broadcaster or free web stream. Some only work in their own country, go offline, or change address at any time. WorldTV always starts with the highest-quality source, automatically tries backup sources when a stream fails or stalls, and lets you keep surfing with ▲ / ▼.",
                ),
            )
            InfoCard(
                title = "Library",
                lines = listOf(
                    "${formatCount(catalog.channels.size)} channels · ${formatCount(catalog.totalStreams())} live sources · " +
                        "${formatCount(catalog.countries.size)} countries · ${formatCount(catalog.categories.size)} categories",
                    "Remote: ▲▼◀▶ move · OK select · Back return. In the player: ▲▼ change channel, OK opens the channel menu with favorite and backup-source controls.",
                ),
            )
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    description: String,
    trailing: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    trailingHighlighted: Boolean = false,
    trailingAccentColor: Color = WorldColors.Accent,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(enabled = enabled) { onClick() }
            .clip(shape)
            .background(if (focused) WorldColors.SurfaceVariant else WorldColors.Surface)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline.copy(alpha = 0.7f),
                shape = shape,
            )
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = WorldColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(description, color = WorldColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(20.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    when {
                        trailingHighlighted && focused -> WorldColors.Accent
                        trailingHighlighted -> trailingAccentColor.copy(alpha = 0.2f)
                        focused -> WorldColors.Accent
                        else -> WorldColors.SurfaceVariant
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        trailingHighlighted -> trailingAccentColor
                        focused -> WorldColors.Accent
                        else -> WorldColors.Outline
                    },
                    shape = RoundedCornerShape(50),
                )
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(
                text = trailing,
                color = when {
                    trailingHighlighted && focused -> WorldColors.OnAccent
                    trailingHighlighted -> trailingAccentColor
                    focused -> WorldColors.OnAccent
                    else -> WorldColors.TextPrimary
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WorldColors.Surface.copy(alpha = 0.6f))
            .border(1.dp, WorldColors.Outline.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        Text(title, color = WorldColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        lines.forEachIndexed { i, line ->
            if (i > 0) Spacer(Modifier.height(8.dp))
            Text(line, color = WorldColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}
