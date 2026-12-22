package com.worldtv.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worldtv.app.WorldTvApp
import com.worldtv.app.data.CatalogRepository
import com.worldtv.app.data.CatalogState
import com.worldtv.app.data.IptvApi
import com.worldtv.app.data.Prefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String) {
    HOME("Home"),
    COUNTRIES("Countries"),
    CATEGORIES("Categories"),
    SEARCH("Search"),
    FAVORITES("Favorites"),
    SETTINGS("Settings"),
}

sealed interface ListKind {
    val key: String

    data object All : ListKind {
        override val key: String = "all"
    }

    data class Country(val code: String) : ListKind {
        override val key: String get() = "country:$code"
    }

    data class Category(val id: String) : ListKind {
        override val key: String get() = "cat:$id"
    }

    data object Favorites : ListKind {
        override val key: String = "favorites"
    }

    data object Recents : ListKind {
        override val key: String = "recents"
    }
}

sealed interface Screen {
    val tab: Tab

    data class TabScreen(override val tab: Tab) : Screen
    data class ChannelList(override val tab: Tab, val title: String, val kind: ListKind) : Screen
    data class Player(
        override val tab: Tab,
        val channelIds: List<String>,
        val startIndex: Int,
        val contextTitle: String,
    ) : Screen
}

@Composable
fun WorldTvRoot(prefs: Prefs, repository: CatalogRepository) {
    val state by repository.state.collectAsState()
    val lastReady = remember { mutableStateOf<CatalogState.Ready?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { repository.load() }
    LaunchedEffect(state) {
        if (state is CatalogState.Ready) lastReady.value = state as CatalogState.Ready
    }

    val ready = lastReady.value
    when {
        ready != null -> ReadyApp(
            prefs = prefs,
            repository = repository,
            ready = ready,
            refreshing = state is CatalogState.Loading,
        )

        state is CatalogState.Error -> ErrorScreen(
            message = (state as CatalogState.Error).message,
            onRetry = { scope.launch { repository.load(forceRefresh = true) } },
        )

        else -> LoadingScreen(
            state as? CatalogState.Loading ?: CatalogState.Loading(0, IptvApi.FILES.size, "Loading…")
        )
    }
}

@Composable
private fun ReadyApp(
    prefs: Prefs,
    repository: CatalogRepository,
    ready: CatalogState.Ready,
    refreshing: Boolean,
) {
    val catalog = ready.catalog
    val favorites by prefs.favorites.collectAsState()
    val recents by prefs.recents.collectAsState()
    val hideNsfw by prefs.hideNsfw.collectAsState()
    val includeNsfw = !hideNsfw
    val favoriteIds = remember(favorites) { favorites.toSet() }

    val app = LocalContext.current.applicationContext as WorldTvApp
    val scope = rememberCoroutineScope()

    val stack = remember { mutableStateListOf<Screen>(Screen.TabScreen(Tab.HOME)) }
    val current = stack.last()

    var lastPlayedId by remember { mutableStateOf<String?>(null) }
    var lastCountryCode by remember { mutableStateOf<String?>(null) }
    var lastCategoryKey by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val homeListState = remember { LazyListState() }
    val homeRowStates = remember { mutableMapOf<String, LazyListState>() }
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }

    var toast by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var toastCounter by remember { mutableStateOf(0L) }
    fun showToast(message: String) {
        toastCounter += 1
        toast = toastCounter to message
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2600)
            toast = null
        }
    }

    var lastSeenUpdatedAt by remember { mutableStateOf(ready.updatedAtMillis) }
    LaunchedEffect(ready.updatedAtMillis) {
        if (ready.updatedAtMillis != 0L && ready.updatedAtMillis != lastSeenUpdatedAt) {
            lastSeenUpdatedAt = ready.updatedAtMillis
            showToast("Channel guide updated — ${formatCount(catalog.channels.size)} channels ready")
        }
    }

    fun goTab(tab: Tab) {
        if (current is Screen.TabScreen && current.tab == tab) return
        stack.clear()
        stack.add(Screen.TabScreen(tab))
    }

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun openPlayer(ids: List<String>, startIndex: Int, title: String) {
        if (ids.isEmpty()) return
        val idx = startIndex.coerceIn(0, ids.lastIndex)
        lastPlayedId = ids[idx]
        stack.add(Screen.Player(current.tab, ids, idx, title))
    }

    BackHandler(enabled = stack.size > 1 && current !is Screen.Player) { pop() }

    Box(Modifier.fillMaxSize().background(WorldColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            if (current !is Screen.Player) {
                TopBar(selected = current.tab, onSelect = ::goTab)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (val screen = current) {
                    is Screen.TabScreen -> when (screen.tab) {
                        Tab.HOME -> HomeScreen(
                            catalog = catalog,
                            favorites = favorites,
                            recents = recents,
                            includeNsfw = includeNsfw,
                            lastPlayedId = lastPlayedId,
                            listState = homeListState,
                            rowStates = homeRowStates,
                            onPlay = { ids, index, title -> openPlayer(ids, index, title) },
                            onPushList = { kind, title -> push(Screen.ChannelList(screen.tab, title, kind)) },
                        )

                        Tab.COUNTRIES -> CountriesScreen(
                            catalog = catalog,
                            includeNsfw = includeNsfw,
                            gridState = gridStates.getOrPut("countries") { LazyGridState() },
                            focusCountryCode = lastCountryCode,
                            onOpenCode = { info ->
                                lastCountryCode = info.code
                                push(Screen.ChannelList(screen.tab, "${info.flag} ${info.name}", ListKind.Country(info.code)))
                            },
                        )

                        Tab.CATEGORIES -> CategoriesScreen(
                            catalog = catalog,
                            includeNsfw = includeNsfw,
                            gridState = gridStates.getOrPut("categories") { LazyGridState() },
                            focusKey = lastCategoryKey,
                            onOpen = { kind, title ->
                                lastCategoryKey = kind.key
                                push(Screen.ChannelList(screen.tab, title, kind))
                            },
                        )

                        Tab.SEARCH -> SearchScreen(
                            catalog = catalog,
                            includeNsfw = includeNsfw,
                            favoriteIds = favoriteIds,
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            gridState = gridStates.getOrPut("search") { LazyGridState() },
                            focusChannelId = lastPlayedId,
                            onPlay = { ids, index ->
                                val title = if (searchQuery.isBlank()) "Search" else "Search: ${searchQuery.trim()}"
                                openPlayer(ids, index, title)
                            },
                        )

                        Tab.FAVORITES -> FavoritesScreen(
                            catalog = catalog,
                            favorites = favorites,
                            includeNsfw = includeNsfw,
                            gridState = gridStates.getOrPut("favorites") { LazyGridState() },
                            focusChannelId = lastPlayedId,
                            onPlay = { ids, index -> openPlayer(ids, index, "Favorites") },
                            onBrowseHome = { goTab(Tab.HOME) },
                        )

                        Tab.SETTINGS -> SettingsScreen(
                            catalog = catalog,
                            updatedAtMillis = ready.updatedAtMillis,
                            stale = ready.stale,
                            refreshing = refreshing,
                            hideNsfw = hideNsfw,
                            onToggleHideNsfw = { prefs.setHideNsfw(it) },
                            onRefresh = { scope.launch { repository.load(forceRefresh = true) } },
                            onClearRecents = { prefs.clearRecents() },
                            onToast = ::showToast,
                        )
                    }

                    is Screen.ChannelList -> {
                        val channels = remember(screen.kind, catalog, includeNsfw, favorites, recents) {
                            when (val kind = screen.kind) {
                                ListKind.All -> catalog.allChannels(includeNsfw)
                                is ListKind.Country -> catalog.channelsForCountry(kind.code, includeNsfw)
                                is ListKind.Category -> catalog.channelsForCategory(kind.id, includeNsfw)
                                ListKind.Favorites -> catalog.resolve(favorites, includeNsfw)
                                ListKind.Recents -> catalog.resolve(recents, includeNsfw)
                            }
                        }
                        val ids = remember(channels) { channels.map { it.id } }
                        ChannelGridScreen(
                            title = screen.title,
                            subtitle = "${formatCount(channels.size)} channel${if (channels.size == 1) "" else "s"}",
                            channels = channels,
                            catalog = catalog,
                            favoriteIds = favoriteIds,
                            gridState = gridStates.getOrPut("list:${screen.kind.key}") { LazyGridState() },
                            focusChannelId = lastPlayedId,
                            onBack = { pop() },
                            onPlay = { index -> openPlayer(ids, index, screen.title) },
                        )
                    }

                    is Screen.Player -> PlayerScreen(
                        channelIds = screen.channelIds,
                        startIndex = screen.startIndex,
                        contextTitle = screen.contextTitle,
                        catalog = catalog,
                        prefs = prefs,
                        okHttp = app.okHttp,
                        onChannelChanged = { lastPlayedId = it },
                        onExit = { pop() },
                    )
                }
            }
        }

        val currentToast = toast
        if (currentToast != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xF2111A2E))
                    .border(1.dp, WorldColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 22.dp, vertical = 11.dp),
            ) {
                Text(currentToast.second, color = WorldColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun TopBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .background(WorldColors.Background)
            .padding(horizontal = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(WorldColors.Accent, WorldColors.Accent2))),
                contentAlignment = Alignment.Center,
            ) {
                Text("▶", color = WorldColors.OnAccent, fontSize = 14.sp)
            }
            Spacer(Modifier.width(9.dp))
            Row {
                Text("World", color = WorldColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Black)
                Text("TV", color = WorldColors.Accent2, fontSize = 21.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.width(24.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Tab.entries.forEach { tab ->
                TopTab(label = tab.label, selected = tab == selected, onClick = { onSelect(tab) })
            }
        }
        Clock()
    }
}

@Composable
private fun Clock() {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(10_000)
            value = System.currentTimeMillis()
        }
    }
    val fmt = remember { SimpleDateFormat("EEE · HH:mm", Locale.getDefault()) }
    Text(
        text = fmt.format(Date(now)),
        color = WorldColors.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

@Composable
private fun LoadingScreen(state: CatalogState.Loading) {
    val progress = if (state.total > 0) state.done.toFloat() / state.total else 0f
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1730), WorldColors.Background, Color(0xFF04070F)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(540.dp)) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(WorldColors.Accent, WorldColors.Accent2))),
                contentAlignment = Alignment.Center,
            ) {
                Text("▶", color = WorldColors.OnAccent, fontSize = 36.sp)
            }
            Spacer(Modifier.height(22.dp))
            Row {
                Text("World", color = WorldColors.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text("TV", color = WorldColors.Accent2, fontSize = 40.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(6.dp))
            Text("Live TV from every corner of the world", color = WorldColors.TextSecondary, fontSize = 16.sp)
            Spacer(Modifier.height(30.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = WorldColors.Accent,
                trackColor = WorldColors.SurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(state.label, color = WorldColors.TextSecondary, fontSize = 14.sp)
                Text("${state.done}/${state.total}", color = WorldColors.TextSecondary, fontSize = 14.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "First launch downloads the public channel guide (about 20 MB of text). " +
                    "After that it stays cached on the device and refreshes itself once a day.",
                color = WorldColors.TextSecondary.copy(alpha = 0.7f),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ErrorScreen(message: String, onRetry: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusWhenReady(retryFocus, tries = 12) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1730), WorldColors.Background))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(600.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(WorldColors.Surface)
                .border(1.dp, WorldColors.Outline, RoundedCornerShape(24.dp))
                .padding(horizontal = 36.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("⚠️", fontSize = 42.sp)
            Spacer(Modifier.height(10.dp))
            Text("Can't load channels", style = MaterialTheme.typography.headlineLarge, color = WorldColors.TextPrimary)
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                color = WorldColors.TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(24.dp))
            TvButton(text = "↻ Try again", onClick = onRetry, focusRequester = retryFocus)
        }
    }
}
