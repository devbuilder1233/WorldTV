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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * On-screen keyboard driven entirely by the TV remote's D-pad, so search never
 * depends on the system IME being available on the device.
 */
@Composable
fun TvKeyboard(
    initial: String,
    hint: String,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    keyWidth: Dp = 58.dp,
) {
    var text by remember { mutableStateOf(initial) }
    val firstKeyRequester = remember { FocusRequester() }

    val rows = remember {
        listOf(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("z", "x", "c", "v", "b", "n", "m"),
        )
    }

    LaunchedEffect(Unit) { runCatching { firstKeyRequester.requestFocus() } }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(WorldColors.Background)
                .border(2.dp, WorldColors.Accent, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text.ifEmpty { hint },
                color = if (text.isEmpty()) WorldColors.TextSecondary else WorldColors.TextPrimary,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(18.dp))

        rows.forEachIndexed { rowIndex, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { colIndex, key ->
                    TvKey(
                        label = key,
                        wide = false,
                        accent = false,
                        keyWidth = keyWidth,
                        modifier = if (rowIndex == 1 && colIndex == 0) Modifier.focusRequester(firstKeyRequester) else Modifier,
                        onClick = { if (text.length < 40) text += key },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TvKey("SPACE", wide = true, accent = false, onClick = { if (text.length < 40) text += " " })
            TvKey("DEL", wide = true, accent = false, onClick = { text = text.dropLast(1) })
            TvKey("CLEAR", wide = true, accent = false, onClick = { text = "" })
            TvKey("CANCEL", wide = true, accent = false, onClick = onCancel)
            TvKey("DONE ✓", wide = true, accent = true, onClick = { onDone(text.trim()) })
        }
    }
}

@Composable
private fun TvKey(
    label: String,
    wide: Boolean,
    accent: Boolean,
    modifier: Modifier = Modifier,
    keyWidth: Dp = 58.dp,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, label = "keyScale")
    Box(
        modifier = modifier
            .then(if (wide) Modifier.width(104.dp) else Modifier.width(keyWidth))
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    accent && focused -> WorldColors.Accent2
                    accent -> WorldColors.Accent
                    focused -> WorldColors.SurfaceHigh
                    else -> WorldColors.SurfaceVariant
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) (if (accent) WorldColors.Accent2 else WorldColors.Accent) else WorldColors.Outline,
                shape = RoundedCornerShape(12.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                accent -> WorldColors.OnAccent
                focused -> WorldColors.TextPrimary
                else -> WorldColors.TextPrimary
            },
            fontSize = if (wide) 14.sp else 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
