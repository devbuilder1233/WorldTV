package com.worldtv.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.worldtv.app.data.Catalog
import com.worldtv.app.data.Channel
import com.worldtv.app.data.IptvApi
import com.worldtv.app.data.Prefs
import com.worldtv.app.data.StreamFormat
import com.worldtv.app.data.StreamSource
import com.worldtv.app.data.detectStreamFormat
import com.worldtv.app.data.streamFormats
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

/**
 * Full-screen live player.
 *
 * Remote map:
 *  - ▲ / ▼ (or CH+ / CH−)  zap next / previous channel in the current list
 *  - OK / ◀                open the channel menu (channel list + favorite / source buttons)
 *  - ▶ / ◀ inside the menu move between the list and the action buttons, OK selects
 *  - Back                  close the menu, or leave the player
 *  - Play / Pause keys     pause or resume
 *
 * Dead streams fail over automatically: extension-less URLs are retried as HLS when the
 * progressive attempt fails, a source that stalls without becoming ready is skipped after
 * a timeout, and channels fall through their quality-ranked backup sources before the
 * error card with Retry / Next channel appears.
 */
@Composable
fun PlayerScreen(
    channelIds: List<String>,
    startIndex: Int,
    contextTitle: String,
    catalog: Catalog,
    prefs: Prefs,
    okHttp: OkHttpClient,
    onChannelChanged: (String) -> Unit = {},
    onExit: () -> Unit,
) {
    val channels = remember(channelIds, catalog) { channelIds.mapNotNull { catalog.byId[it] } }
    if (channels.isEmpty()) {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var currentIndex by remember { mutableStateOf(startIndex.coerceIn(0, channels.lastIndex)) }
    var sourceIndex by remember { mutableStateOf(0) }
    var variantIndex by remember { mutableStateOf(0) }
    var attempt by remember { mutableStateOf(0) }
    var buffering by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }
    var fatalError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var overlayVisible by remember { mutableStateOf(false) }
    var selectedSidebarIndex by remember { mutableStateOf(currentIndex) }
    var toast by remember {
        val i = startIndex.coerceIn(0, channels.lastIndex)
        mutableStateOf<Pair<Int, Channel>?>(i to channels[i])
    }
    // Source + format variant that actually reached READY this session, so zapping back skips dead feeds.
    val workingSource = remember { mutableMapOf<String, Pair<Int, Int>>() }

    val favorites by prefs.favorites.collectAsState()
    val channel = channels[currentIndex]
    val isFav = channel.id in favorites

    val rootFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val sidebarState = rememberLazyListState()
    val sidebarRequesters = remember { mutableMapOf<Int, FocusRequester>() }

    val exo = remember {
        ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()
    }

    val handleStreamFailed: (Boolean) -> Unit = { timedOut ->
        val ch = channels[currentIndex]
        val stream = ch.streams.getOrNull(sourceIndex)
        val formats = stream?.let { streamFormats(it.url) }.orEmpty()
        if (variantIndex + 1 < formats.size) {
            variantIndex += 1
            notice = "Trying ${formats[variantIndex].label} for ${ch.name}…"
        } else if (sourceIndex + 1 < ch.streams.size) {
            sourceIndex += 1
            variantIndex = 0
            notice = if (timedOut) {
                "Source timed out — trying backup ${sourceIndex + 1} of ${ch.streams.size}"
            } else {
                "Source unavailable — trying backup ${sourceIndex + 1} of ${ch.streams.size}"
            }
        } else {
            val n = ch.streams.size
            val status = if (timedOut) "responded in time" else "are responding right now"
            fatalError = "None of the $n source${if (n > 1) "s" else ""} for ${ch.name} $status. " +
                "The channel may be offline, geo-restricted, or have moved to a new address."
            buffering = false
            paused = false
        }
    }

    val listener = remember {
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> buffering = true
                    Player.STATE_READY -> {
                        buffering = false
                        fatalError = null
                        workingSource[channels[currentIndex].id] = sourceIndex to variantIndex
                    }
                    Player.STATE_ENDED -> handleStreamFailed(false)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handleStreamFailed(false)
            }
        }
    }

    DisposableEffect(Unit) {
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> exo.playWhenReady = false
                Lifecycle.Event.ON_START -> if (!paused && fatalError == null) exo.playWhenReady = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun goTo(target: Int) {
        val next = target.coerceIn(0, channels.lastIndex)
        if (next == currentIndex) return
        val nextChannel = channels[next]
        currentIndex = next
        val remembered = workingSource[nextChannel.id]
        sourceIndex = (remembered?.first ?: 0)
            .coerceIn(0, (nextChannel.streams.size - 1).coerceAtLeast(0))
        variantIndex = remembered?.second ?: 0
        attempt++
        fatalError = null
        notice = null
        paused = false
        buffering = true
        overlayVisible = false
        toast = next to channels[next]
    }

    fun retry() {
        fatalError = null
        sourceIndex = 0
        variantIndex = 0
        attempt++
        buffering = true
        paused = false
    }

    fun switchSourceManually() {
        val ch = channels[currentIndex]
        if (ch.streams.size <= 1) return
        sourceIndex = (sourceIndex + 1) % ch.streams.size
        variantIndex = 0
        attempt++
        fatalError = null
        buffering = true
        val quality = ch.streams[sourceIndex].quality
        notice = "Trying source ${sourceIndex + 1} of ${ch.streams.size}" + (quality?.let { " · $it" } ?: "")
        overlayVisible = false
    }

    fun openOverlay() {
        if (fatalError != null) return
        selectedSidebarIndex = currentIndex
        overlayVisible = true
    }

    fun handleBack() {
        if (overlayVisible) overlayVisible = false else onExit()
    }

    BackHandler(enabled = true) { handleBack() }

    LaunchedEffect(currentIndex) {
        prefs.addRecent(channels[currentIndex].id)
        onChannelChanged(channels[currentIndex].id)
    }

    // (Re)prepare whenever the channel, the source, the format variant or the retry counter changes.
    LaunchedEffect(currentIndex, sourceIndex, variantIndex, attempt) {
        val ch = channels[currentIndex]
        val stream = ch.streams.getOrNull(sourceIndex)
        if (stream == null) {
            fatalError = "This channel has no playable sources."
            buffering = false
            return@LaunchedEffect
        }
        val formats = streamFormats(stream.url)
        val format = formats.getOrElse(variantIndex) { formats.last() }
        buffering = true
        paused = false
        try {
            exo.setMediaSource(buildMediaSource(stream, format, okHttp))
            exo.playWhenReady = true
            exo.prepare()
        } catch (e: Exception) {
            handleStreamFailed(false)
        }
    }

    // A source that never becomes ready (or stalls mid-playback) must not hang the player.
    LaunchedEffect(buffering, paused, fatalError, currentIndex, sourceIndex, variantIndex, attempt) {
        if (!buffering || paused || fatalError != null) return@LaunchedEffect
        val ch = channels[currentIndex]
        val stream = ch.streams.getOrNull(sourceIndex) ?: return@LaunchedEffect
        val hasFallback = variantIndex + 1 < streamFormats(stream.url).size || sourceIndex + 1 < ch.streams.size
        delay(if (hasFallback) SOURCE_TIMEOUT_MILLIS else FINAL_SOURCE_TIMEOUT_MILLIS)
        if (buffering && !paused && fatalError == null) handleStreamFailed(true)
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2800)
            toast = null
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3500)
            notice = null
        }
    }

    // Focus management: menu opens on the current channel in the sidebar, everything else returns focus to the root.
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) {
            selectedSidebarIndex = currentIndex
            runCatching { sidebarState.scrollToItem((currentIndex - 1).coerceAtLeast(0)) }
            repeat(10) {
                val requester = sidebarRequesters[currentIndex]
                if (requester != null && runCatching { requester.requestFocus() }.isSuccess) return@LaunchedEffect
                withFrameNanos { }
                delay(30)
            }
        } else if (fatalError == null) {
            runCatching { rootFocus.requestFocus() }
        }
    }

    LaunchedEffect(fatalError) {
        if (fatalError != null) {
            overlayVisible = false
            repeat(10) {
                if (runCatching { retryFocus.requestFocus() }.isSuccess) return@LaunchedEffect
                withFrameNanos { }
                delay(30)
            }
        } else if (!overlayVisible) {
            runCatching { rootFocus.requestFocus() }
        }
    }

    val onRemoteKey: (KeyEvent) -> Boolean = { ke ->
        val code = ke.keyCode
        val firstDown = ke.action == KeyEvent.ACTION_DOWN && ke.repeatCount == 0
        when (code) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (firstDown) handleBack()
                true
            }
            KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (firstDown) goTo(currentIndex + 1)
                true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (firstDown) goTo(currentIndex - 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_UP -> if (overlayVisible) false else {
                if (firstDown) goTo(currentIndex + 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (overlayVisible) false else {
                if (firstDown) goTo(currentIndex - 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MENU ->
                if (overlayVisible || fatalError != null) false else {
                    if (firstDown) openOverlay()
                    true
                }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (overlayVisible || fatalError != null) false else {
                if (firstDown) openOverlay()
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> false
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (firstDown) {
                    paused = !paused
                    exo.playWhenReady = !paused
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (firstDown) {
                    paused = false
                    exo.playWhenReady = true
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (firstDown) {
                    paused = true
                    exo.playWhenReady = false
                }
                true
            }
            else -> false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { event -> onRemoteKey(event.nativeKeyEvent) }
            .focusable(),
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view -> exo.setVideoTextureView(view) }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (!overlayVisible) {
            LiveBadge(modifier = Modifier.align(Alignment.TopEnd).padding(20.dp))
        }

        if (buffering && fatalError == null && !paused) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = WorldColors.Accent, strokeWidth = 3.dp, modifier = Modifier.size(46.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Tuning in to ${channel.name}…",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (sourceIndex > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Backup source ${sourceIndex + 1} of ${channel.streams.size}",
                        color = WorldColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                } else if (variantIndex > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Trying alternate stream format",
                        color = WorldColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (paused && !buffering && fatalError == null && !overlayVisible) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("⏸", fontSize = 40.sp)
                Spacer(Modifier.height(8.dp))
                Text("Paused — press Play to resume", color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp)
            }
        }

        val currentToast = toast
        if (currentToast != null && !overlayVisible && fatalError == null) {
            ZapToast(
                number = currentToast.first + 1,
                total = channels.size,
                channel = currentToast.second,
                contextTitle = contextTitle,
                catalog = catalog,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        notice?.takeIf { !overlayVisible }?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xE60E1729))
                    .border(1.dp, WorldColors.Warning.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text("⟳ $text", color = WorldColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }

        if (overlayVisible) {
            ChannelMenu(
                channels = channels,
                currentIndex = currentIndex,
                sourceIndex = sourceIndex,
                contextTitle = contextTitle,
                catalog = catalog,
                isFavorite = isFav,
                sidebarState = sidebarState,
                sidebarRequesters = sidebarRequesters,
                onSidebarFocused = { selectedSidebarIndex = it },
                onSelect = { index -> goTo(index) },
                onToggleFavorite = { prefs.toggleFavorite(channel.id) },
                onNextSource = { switchSourceManually() },
            )
        }

        val error = fatalError
        if (error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(580.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF2111A2E))
                    .border(1.dp, WorldColors.Outline, RoundedCornerShape(22.dp))
                    .padding(horizontal = 30.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("📡", fontSize = 38.sp)
                Spacer(Modifier.height(6.dp))
                Text("Channel unavailable", style = MaterialTheme.typography.headlineMedium, color = WorldColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error,
                    color = WorldColors.TextSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(text = "↻ Try again", onClick = { retry() }, primary = true, focusRequester = retryFocus)
                    if (currentIndex < channels.lastIndex) {
                        TvButton(text = "Next channel ▶", onClick = { goTo(currentIndex + 1) }, primary = false)
                    }
                    if (currentIndex > 0) {
                        TvButton(text = "◀ Previous", onClick = { goTo(currentIndex - 1) }, primary = false)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Tip: press ▲ or ▼ to surf to another channel",
                    color = WorldColors.TextSecondary.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun ZapToast(
    number: Int,
    total: Int,
    channel: Channel,
    contextTitle: String,
    catalog: Catalog,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(22.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE60E1729))
            .border(1.dp, WorldColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelArt(channel, Modifier.width(84.dp).height(50.dp), corner = 9.dp, logoPadding = 3.dp, monogramSize = 15.sp)
        Spacer(Modifier.width(13.dp))
        Column {
            Text(
                text = "CHANNEL $number OF $total · ${contextTitle.uppercase()}",
                color = WorldColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 460.dp),
            )
            Spacer(Modifier.height(2.dp))
            val meta = listOfNotNull(
                channel.bestQuality,
                channel.countryCode.takeIf { it.isNotEmpty() }?.let { catalog.countryName(it) },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, color = WorldColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ChannelMenu(
    channels: List<Channel>,
    currentIndex: Int,
    sourceIndex: Int,
    contextTitle: String,
    catalog: Catalog,
    isFavorite: Boolean,
    sidebarState: androidx.compose.foundation.lazy.LazyListState,
    sidebarRequesters: MutableMap<Int, FocusRequester>,
    onSidebarFocused: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onNextSource: () -> Unit,
) {
    val channel = channels[currentIndex]
    val stream = channel.streams.getOrNull(sourceIndex)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xF20A1120), Color(0xE60A1120), Color(0xF70A1120))
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 34.dp, end = 22.dp, top = 26.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelArt(channel, Modifier.width(104.dp).height(62.dp), corner = 12.dp, monogramSize = 22.sp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiveBadge()
                            if (channel.countryCode.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${catalog.countryFlag(channel.countryCode)} ${catalog.countryName(channel.countryCode)}",
                                    color = WorldColors.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            channel.categories.firstOrNull()?.let { cat ->
                                Spacer(Modifier.width(8.dp))
                                Text("· ${catalog.categoryName(cat)}", color = WorldColors.TextSecondary, fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = channel.name,
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            lineHeight = 31.sp,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Channel ${currentIndex + 1} of ${channels.size} · $contextTitle",
                    color = WorldColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val meta = buildString {
                    append("Source ${sourceIndex + 1} of ${channel.streams.size}")
                    stream?.quality?.let { append(" · $it") }
                    if (stream != null) append(" · ${describeProtocol(stream.url)}")
                    append(" · ${channel.streams.size} source${if (channel.streams.size > 1) "s" else ""} total")
                }
                Text(meta, color = WorldColors.TextSecondary, fontSize = 13.sp)
            }

            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionPill(
                        text = if (isFavorite) "★ Favorited" else "☆ Favorite",
                        active = isFavorite,
                        activeColor = WorldColors.Gold,
                        onClick = onToggleFavorite,
                    )
                    if (channel.streams.size > 1) {
                        ActionPill(text = "⟳ Next source", active = false, onClick = onNextSource)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "▲▼ Browse channels · OK watch · ◀ Action buttons · Back close",
                    color = WorldColors.TextSecondary.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                )
            }
        }

        Column(
            modifier = Modifier
                .width(368.dp)
                .fillMaxHeight()
                .background(Color(0xF70A1120))
                .padding(top = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Channels", color = WorldColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$contextTitle · ${formatCount(channels.size)}",
                    color = WorldColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(WorldColors.Outline.copy(alpha = 0.6f)),
            )
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                state = sidebarState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                itemsIndexed(channels, key = { _, c -> c.id }) { index, ch ->
                    val requester = sidebarRequesters.getOrPut(index) { FocusRequester() }
                    SidebarItem(
                        number = index + 1,
                        channel = ch,
                        isCurrent = index == currentIndex,
                        catalog = catalog,
                        focusRequester = requester,
                        onFocused = { onSidebarFocused(index) },
                        onClick = { onSelect(index) },
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarItem(
    number: Int,
    channel: Channel,
    isCurrent: Boolean,
    catalog: Catalog,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(
                when {
                    focused -> WorldColors.Accent.copy(alpha = 0.26f)
                    isCurrent -> WorldColors.SurfaceVariant.copy(alpha = 0.7f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) WorldColors.Accent else Color.Transparent,
                shape = shape,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = number.toString(),
            color = if (focused || isCurrent) WorldColors.TextPrimary else WorldColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(32.dp),
        )
        Spacer(Modifier.width(8.dp))
        ChannelArt(channel, Modifier.width(50.dp).height(30.dp), corner = 6.dp, logoPadding = 2.dp, monogramSize = 11.sp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = if (isCurrent) WorldColors.Accent2 else WorldColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = buildString {
                channel.bestQuality?.let { append(it) }
                if (channel.countryCode.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append(catalog.countryName(channel.countryCode))
                }
            }
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    color = WorldColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isCurrent) {
            LiveBadge(compact = true, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun ActionPill(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    activeColor: Color = WorldColors.Accent,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "actionPillScale")
    val shape = RoundedCornerShape(50)
    val background = when {
        active && focused -> activeColor
        active -> activeColor.copy(alpha = 0.22f)
        focused -> WorldColors.Accent
        else -> WorldColors.SurfaceVariant
    }
    val foreground = when {
        active && focused -> Color.Black
        active -> activeColor
        focused -> WorldColors.OnAccent
        else -> WorldColors.TextPrimary
    }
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
            .background(background)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    active -> activeColor
                    focused -> Color.White.copy(alpha = 0.85f)
                    else -> WorldColors.Outline
                },
                shape = shape,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun buildMediaSource(stream: StreamSource, format: StreamFormat, okHttp: OkHttpClient): MediaSource {
    val headers = HashMap<String, String>()
    headers["User-Agent"] = stream.userAgent ?: IptvApi.USER_AGENT
    stream.referrer?.let { ref ->
        headers["Referer"] = ref
        runCatching {
            val uri = java.net.URI(ref)
            if (uri.scheme != null && uri.host != null) headers["Origin"] = "${uri.scheme}://${uri.host}"
        }
    }
    val dataSourceFactory = OkHttpDataSource.Factory(okHttp).setDefaultRequestProperties(headers)
    val mime = when (format) {
        StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
        StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
        StreamFormat.PROGRESSIVE -> null
    }
    val item = MediaItem.Builder()
        .setUri(stream.url)
        .apply { if (mime != null) setMimeType(mime) }
        .build()
    return DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(item)
}

private fun describeProtocol(url: String): String = detectStreamFormat(url)?.label ?: "stream"

private const val SOURCE_TIMEOUT_MILLIS = 12_000L
private const val FINAL_SOURCE_TIMEOUT_MILLIS = 30_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
