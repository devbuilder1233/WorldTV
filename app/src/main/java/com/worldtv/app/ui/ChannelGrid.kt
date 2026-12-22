package com.worldtv.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worldtv.app.data.Catalog
import com.worldtv.app.data.Channel

internal const val GRID_COLUMNS = 6

/**
 * Requests focus on the card that was last playing (or the first card) once the
 * grid's items are attached. When the target is off-screen the grid is scrolled to it first.
 */
@Composable
internal fun GridFocusRestore(
    gridState: LazyGridState,
    restoreIndex: Int,
    restoreRequester: FocusRequester,
    firstRequester: FocusRequester,
    columns: Int,
    keyA: Any? = null,
    keyB: Any? = null,
) {
    LaunchedEffect(restoreIndex, keyA, keyB) {
        if (restoreIndex >= 0) {
            val visible = gridState.layoutInfo.visibleItemsInfo.any { it.index == restoreIndex }
            if (!visible) {
                runCatching { gridState.scrollToItem((restoreIndex - columns).coerceAtLeast(0)) }
            }
            focusWhenReady(restoreRequester, tries = 15)
        } else {
            focusWhenReady(firstRequester, tries = 15)
        }
    }
}

/** 6-column grid of channel cards driven by the D-pad. */
@Composable
fun ChannelGrid(
    channels: List<Channel>,
    catalog: Catalog,
    favoriteIds: Set<String>,
    gridState: LazyGridState,
    restoreChannelId: String?,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focusNonce: Int = 0,
) {
    val restoreIndex = remember(channels, restoreChannelId) {
        if (restoreChannelId == null) -1 else channels.indexOfFirst { it.id == restoreChannelId }
    }
    val restoreFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }

    if (channels.isNotEmpty()) {
        GridFocusRestore(
            gridState = gridState,
            restoreIndex = restoreIndex,
            restoreRequester = restoreFocus,
            firstRequester = firstFocus,
            columns = GRID_COLUMNS,
            keyA = channels,
            keyB = focusNonce,
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 40.dp, end = 40.dp, bottom = 36.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
            ChannelCard(
                channel = channel,
                catalog = catalog,
                onClick = { onPlay(index) },
                modifier = Modifier.fillMaxWidth(),
                focusRequester = when {
                    index == restoreIndex -> restoreFocus
                    index == 0 -> firstFocus
                    else -> null
                },
                isFavorite = channel.id in favoriteIds,
            )
        }
    }
}

/** Full-screen list page with a title header and an optional back button. */
@Composable
fun ChannelGridScreen(
    title: String,
    subtitle: String,
    channels: List<Channel>,
    catalog: Catalog,
    favoriteIds: Set<String>,
    gridState: LazyGridState,
    focusChannelId: String?,
    onBack: (() -> Unit)?,
    onPlay: (Int) -> Unit,
) {
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(channels.isEmpty()) {
        if (channels.isEmpty() && onBack != null) focusWhenReady(backFocus, tries = 15)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp, end = 40.dp, top = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                BackPill(onBack = onBack, focusRequester = backFocus)
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = WorldColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = subtitle, color = WorldColors.TextSecondary, fontSize = 13.sp)
            }
        }
        if (channels.isEmpty()) {
            EmptyState(
                icon = "📺",
                title = "No channels here",
                message = "Nothing to show on this screen right now.",
            )
        } else {
            ChannelGrid(
                channels = channels,
                catalog = catalog,
                favoriteIds = favoriteIds,
                gridState = gridState,
                restoreChannelId = focusChannelId,
                onPlay = onPlay,
            )
        }
    }
}

/** Shared page header used by the top-level browse tabs. */
@Composable
internal fun PageHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, end = 40.dp, top = 6.dp, bottom = 14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = WorldColors.TextPrimary)
        Text(subtitle, color = WorldColors.TextSecondary, fontSize = 13.sp)
    }
}
