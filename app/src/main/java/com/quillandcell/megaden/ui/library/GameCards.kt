package com.quillandcell.megaden.ui.library

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.ExperimentalFoundationApi
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.rom.MdHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Short, friendly labels for the library ("USA", "6-button"...). */
internal fun GameEntity.regionLabel(): String? =
    runCatching { MdHeader.DisplayRegion.valueOf(region ?: "") }.getOrNull()
        ?.takeIf { it != MdHeader.DisplayRegion.UNKNOWN }?.label

/** The badge: unsupported hardware first (so nobody wonders why it won't run), else a feature. */
internal fun GameEntity.chipLabel(): String? {
    val cart = runCatching { MdHeader.CartType.valueOf(mapMode ?: "") }.getOrNull()
    if (cart != null && !cart.supported) return "${cart.label}: not supported"
    if (cart == MdHeader.CartType.MEGA_CD) return "CD"
    return runCatching { MdHeader.Feature.valueOf(chip ?: "") }.getOrNull()?.label
}

/**
 * 4:3 cover for the home screen and the game menu: the player's own picture, box art (shown whole
 * on the game's colours), or a gradient tile. Box art comes only from the player's folders or the
 * optional download (covers/CoverArt.kt); none is bundled with the app.
 */
@Composable
fun GameCover(game: GameEntity, modifier: Modifier = Modifier) {
    val hue = ((game.crc32 and 0xFFFFFFFFL) % 360).toFloat()
    val top = Color.hsl(hue, 0.45f, 0.42f)
    val bottom = Color.hsl((hue + 40f) % 360f, 0.55f, 0.22f)
    val cover = rememberCover(game)
    Box(
        modifier
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(top, bottom))),
    ) {
        cover?.let { (img, boxArt) ->
            if (boxArt) {
                // Box art is portrait: a soft, blurred copy fills the wide card and the
                // whole cover sits on the right, so nothing is cut off or letterboxed.
                Image(
                    img, contentDescription = null, contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.fillMaxSize().blur(18.dp),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                Image(
                    img, contentDescription = null, contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        .padding(vertical = 6.dp).padding(end = 6.dp)
                        .aspectRatio(0.72f).clip(RoundedCornerShape(6.dp)),
                )
            } else {
                Image(
                    img, contentDescription = null, contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Darken the bottom so the title stays readable over any picture.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
        }
        Text(
            game.displayTitle,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
        game.chipLabel()?.let { chip ->
            Surface(
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) {
                Text(chip, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        if (game.isFavorite) {
            Icon(
                Icons.Filled.Favorite, contentDescription = "Favorite", tint = Color(0xFFF2B8C6),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp),
            )
        }
    }
}

/** Grid card: tap to play, ⋮ (or long-press) for details. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameCard(game: GameEntity, onPlay: () -> Unit, onDetails: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth().combinedClickable(onClickLabel = "Play", onLongClickLabel = "Game details", onClick = onPlay, onLongClick = onDetails)) {
        Column {
            GameCover(game, Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 10.dp, top = 6.dp, bottom = 8.dp)) {
                    Text(game.displayTitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(game.regionLabel(), game.fileName.substringAfterLast('.').uppercase()).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDetails) { Icon(Icons.Filled.MoreVert, contentDescription = "Details for ${game.displayTitle}") }
            }
        }
    }
}

/** Compact card for the "Continue playing" row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentGameCard(game: GameEntity, onPlay: () -> Unit, onDetails: () -> Unit) {
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(onClickLabel = "Play", onLongClickLabel = "Game details", onClick = onPlay, onLongClick = onDetails),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GameCover(game, Modifier.fillMaxWidth())
        Text(formatPlayTime(game.playTimeSeconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun formatPlayTime(seconds: Long): String = when {
    seconds < 60 -> "Just started"
    seconds < 3600 -> "${seconds / 60} min played"
    else -> "%.1f h played".format(seconds / 3600.0)
}
