package com.worldtv.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.worldtv.app.data.Catalog
import com.worldtv.app.data.Channel
import java.util.Locale
import kotlinx.coroutines.delay

fun formatCount(n: Int): String = String.format(Locale.US, "%,d", n)

/** Focuses [requester] once its target is attached; retries across a few frames because lazy items compose late. */
suspend fun focusWhenReady(requester: FocusRequester?, tries: Int = 6): Boolean {
    if (requester == null) return false
    repeat(tries) {
        if (runCatching { requester.requestFocus() }.isSuccess) return true
        delay(70)
    }
    return false
}

fun channelHue(id: String): Float = (((id.hashCode() % 360) + 360) % 360).toFloat()

fun channelTileColors(id: String): List<Color> {
    val h = channelHue(id)
    return listOf(Color.hsl(h, 0.42f, 0.24f), Color.hsl((h + 38f) % 360f, 0.50f, 0.12f))
}

fun channelHeroColors(id: String): List<Color> {
    val h = channelHue(id)
    return listOf(
        Color.hsl(h, 0.58f, 0.34f),
        Color.hsl((h + 45f) % 360f, 0.60f, 0.16f),
        WorldColors.Background,
    )
}

fun monogramOf(name: String): String {
    val words = name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return "?"
    return if (words.size == 1) {
        words[0].take(2).uppercase(Locale.ROOT)
    } else {
        (words[0].take(1) + words[1].take(1)).uppercase(Locale.ROOT)
    }
}

/**
 * Channel logo on a coloured gradient tile. Falls back to a monogram when the
 * channel has no logo or the remote image fails to load.
 */
@Composable
fun ChannelArt(
    channel: Channel,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    logoPadding: Dp = 8.dp,
    monogramSize: TextUnit = 18.sp,
) {
    val url = channel.logoUrl
    var failed by remember(url) { mutableStateOf(false) }
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(channelTileColors(channel.id))),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null && !failed) {
            AsyncImage(
                model = url,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(logoPadding),
            )
        } else {
            Text(
                text = monogramOf(channel.name),
                color = Color.White.copy(alpha = 0.88f),
                fontWeight = FontWeight.Black,
                fontSize = monogramSize,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun Pill(
    text: String,
    color: Color = WorldColors.TextSecondary,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    fontSize: TextUnit = 12.sp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = if (filled) 1f else 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = if (filled) WorldColors.OnAccent else color,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(WorldColors.Live.copy(alpha = 0.18f))
            .border(1.dp, WorldColors.Live.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(WorldColors.Live))
        if (!compact) {
            Spacer(Modifier.width(5.dp))
            Text("LIVE", color = WorldColors.Live, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        }
    }
}

fun channelSubtitle(channel: Channel, catalog: Catalog): String {
    val country = if (channel.countryCode.isNotEmpty()) {
        "${catalog.countryFlag(channel.countryCode)} ${catalog.countryName(channel.countryCode)}"
    } else null
    val category = channel.categories.firstOrNull()?.let { catalog.categoryName(it) }
    return listOfNotNull(country, category).joinToString(" · ").ifEmpty {
        "${channel.streams.size} source${if (channel.streams.size > 1) "s" else ""}"
    }
}

/** 16:9 channel tile with logo, flag and quality badge, plus name and subtitle below. */
@Composable
fun ChannelCard(
    channel: Channel,
    catalog: Catalog,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    isFavorite: Boolean = false,
    showSubtitle: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "channelCardScale")
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusable()
            .clickable { onClick() }
            .clip(shape)
            .background(if (focused) WorldColors.SurfaceVariant else WorldColors.Surface)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) WorldColors.Accent else WorldColors.Outline.copy(alpha = 0.7f),
                shape = shape,
            )
            .padding(7.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ChannelArt(
                channel = channel,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                corner = 10.dp,
                logoPadding = 6.dp,
                monogramSize = 20.sp,
            )
            if (channel.countryCode.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB3070B14))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(catalog.countryFlag(channel.countryCode), fontSize = 12.sp)
                }
            }
            val quality = channel.bestQuality
            if (quality != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB3070B14))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        quality.uppercase(Locale.ROOT),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (isFavorite) {
                Text(
                    "★",
                    color = WorldColors.Gold,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = channel.name,
            color = WorldColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            minLines = 2,
            lineHeight = 17.sp,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
        if (showSubtitle) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = channelSubtitle(channel, catalog),
                color = WorldColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 3.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Pill-shaped button with focus zoom; used for primary actions and dialogs. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    focusRequester: FocusRequester? = null,
    accentColor: Color? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "btnScale")
    val shape = RoundedCornerShape(50)
    val background = when {
        accentColor != null -> if (focused) accentColor else accentColor.copy(alpha = 0.18f)
        primary -> WorldColors.Accent
        else -> if (focused) WorldColors.SurfaceHigh else WorldColors.SurfaceVariant
    }
    val foreground = when {
        accentColor != null -> if (focused) Color.Black else accentColor
        primary -> WorldColors.OnAccent
        else -> WorldColors.TextPrimary
    }
    Box(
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
            .background(background)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> if (primary) Color.White.copy(alpha = 0.85f) else WorldColors.Accent
                    accentColor != null -> accentColor.copy(alpha = 0.5f)
                    else -> WorldColors.Outline
                },
                shape = shape,
            )
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun TopTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "tabScale")
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    selected -> WorldColors.Accent
                    focused -> WorldColors.SurfaceVariant
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused && !selected) 2.dp else 0.dp,
                color = WorldColors.Accent,
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 13.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                selected -> WorldColors.OnAccent
                focused -> WorldColors.TextPrimary
                else -> WorldColors.TextSecondary
            },
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun BackPill(onBack: () -> Unit, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null) {
    TvButton(text = "← Back", onClick = onBack, modifier = modifier, primary = false, focusRequester = focusRequester)
}

@Composable
fun EmptyState(
    icon: String,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    actionFocus: FocusRequester? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(icon, fontSize = 44.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = WorldColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            text = message,
            color = WorldColors.TextSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 60.dp),
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(22.dp))
            TvButton(text = actionText, onClick = onAction, focusRequester = actionFocus)
        }
    }
}
