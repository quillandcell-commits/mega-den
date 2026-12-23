package com.quillandcell.megaden.ui.library

import android.util.LruCache
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quillandcell.megaden.DenApplication
import com.quillandcell.megaden.R
import com.quillandcell.megaden.covers.CoverArt
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.rom.MdHeader
import com.quillandcell.megaden.rom.GameSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Decoded covers, shared by every tile (a few MB at most). */
private val coverCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/** A game's picture (chosen, found in the player's folders, or downloaded), or null for a generated tile. */
@Composable
internal fun rememberCover(game: GameEntity): Pair<ImageBitmap, Boolean>? {
    val app = LocalContext.current.applicationContext as DenApplication
    val version by app.covers.version.collectAsState()
    val result by produceState<Pair<ImageBitmap, Boolean>?>(null, game.id, game.coverPath, game.crc32, version) {
        value = withContext(Dispatchers.IO) {
            val file: File = app.covers.fileFor(game) ?: return@withContext null
            val key = "${file.absolutePath}:${file.lastModified()}"
            val bmp = coverCache.get(key) ?: CoverArt.decodeScaled({ file.inputStream() }, 480)?.asImageBitmap()?.also { coverCache.put(key, it) }
            bmp?.let { it to app.covers.isBoxArt(game) }
        }
    }
    return result
}

/**
 * Generated tile for a game with no picture: the title on Mega Den's arcade red, shaded a little
 * differently per game (from its CRC) so a shelf of them doesn't look like one block. Never box art.
 */
@Composable
internal fun PlaceholderTile(game: GameEntity, modifier: Modifier = Modifier, titleSize: Int = 15, compact: Boolean = false) {
    val seed = game.crc32 and 0xFFFFFFFFL
    val hue = 2f + (seed % 22).toFloat()            // reds and warm oranges only: the app's colours
    val top = Color.hsl(hue, 0.62f, 0.44f + (seed % 7) / 100f)
    val bottom = Color(0xFF1E1D26)                  // the theme's surfaceContainer
    Box(modifier.background(Brush.linearGradient(listOf(top, bottom)))) {
        if (compact) {
            // Too small for a readable title (it's printed right beside it): just the Den mark.
            Image(
                painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(48.dp).alpha(0.55f),
            )
            return@Box
        }
        Image(
            painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
            modifier = Modifier.align(Alignment.TopEnd).size(56.dp).alpha(0.22f),
        )
        Text(
            game.displayTitle,
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = titleSize.sp,
            lineHeight = (titleSize + 3).sp,
            textAlign = TextAlign.Center,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(12.dp),
        )
    }
}

/** Portrait box-art tile: the grid view's main element. */
@Composable
internal fun BoxArt(game: GameEntity, modifier: Modifier = Modifier, titleSize: Int = 15, compact: Boolean = false, systemBadge: String? = null) {
    val cover = rememberCover(game)
    Box(modifier.aspectRatio(0.72f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (cover != null) {
            Image(
                cover.first, contentDescription = null,
                // Box art fills the tile; the player's own 4:3 screenshots are shown whole.
                contentScale = if (cover.second) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PlaceholderTile(game, Modifier.fillMaxSize(), titleSize, compact)
        }
        if (!compact) game.chipLabel()?.let { chip ->
            Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                Text(chip, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        if (game.isFavorite) {
            Icon(Icons.Filled.Favorite, contentDescription = "Favorite", tint = Color(0xFFF2B8C6),
                modifier = Modifier.align(Alignment.BottomEnd).padding(if (compact) 3.dp else 6.dp).size(if (compact) 14.dp else 18.dp))
        }
        if (systemBadge != null && !compact) {
            // Which console the game is for (only when the library has more than one).
            Surface(color = systemColor(game), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Text(systemBadge, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

/** Badge colour per system (Den family warm reds for the 16-bit games, cooler tones for 8-bit). */
internal fun systemColor(game: GameEntity): Color = when (GameSystem.of(game.mapMode)) {
    GameSystem.MEGA_DRIVE -> Color(0xE0B3261E)
    GameSystem.MEGA_CD -> Color(0xE07A3B9A)
    GameSystem.MASTER_SYSTEM -> Color(0xE01F5FA8)
    GameSystem.GAME_GEAR -> Color(0xE0286B3C)
    GameSystem.SG_1000 -> Color(0xE0A0601A)
}

/** "Cartridge · MD · USA", "Master System · SMS · Japan": the console and what kind of file it is. */
internal fun GameEntity.formatLine(): String = listOfNotNull(
    when (val sys = GameSystem.of(mapMode)) {
        GameSystem.MEGA_CD -> "CD"
        GameSystem.MEGA_DRIVE -> "Cartridge"
        else -> sys.label
    },
    fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotEmpty() },
    regionLabel(),
).joinToString(" · ")

internal fun lastPlayedLabel(game: GameEntity): String =
    game.lastPlayedAt?.let { at ->
        val days = java.time.temporal.ChronoUnit.DAYS.between(
            java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
            java.time.LocalDate.now(),
        )
        when (days) {
            0L -> "Last played today"
            1L -> "Last played yesterday"
            else -> "Last played " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at))
        }
    } ?: "Not played yet"

/** Grid view: cover tile with the title underneath. Tap to play, long-press (or ⋮) for the game menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverGridItem(game: GameEntity, onPlay: () -> Unit, onDetails: () -> Unit, modifier: Modifier = Modifier, showSystem: Boolean = false) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClickLabel = "Play", onLongClickLabel = "Game menu", onClick = onPlay, onLongClick = onDetails),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BoxArt(game, Modifier.fillMaxWidth(), systemBadge = if (showSystem) GameSystem.of(game.mapMode).short else null)
        Text(game.displayTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** List view: small cover, title, file type and last played. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverListItem(game: GameEntity, onPlay: () -> Unit, onDetails: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClickLabel = "Play", onLongClickLabel = "Game menu", onClick = onPlay, onLongClick = onDetails),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxArt(game, Modifier.width(52.dp), compact = true)
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(game.displayTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(game.formatLine(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(lastPlayedLabel(game), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDetails) { Icon(Icons.Filled.MoreVert, contentDescription = "Game menu for ${game.displayTitle}") }
        }
    }
}

/** Toolbar icons (drawn here: the core icon set has no grid / sort icons). */
internal object LibraryIcons {
    val Grid: ImageVector = ImageVector.Builder("GridView", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            for ((x, y) in listOf(3f to 3f, 13f to 3f, 3f to 13f, 13f to 13f)) {
                moveTo(x, y); horizontalLineTo(x + 8f); verticalLineTo(y + 8f); horizontalLineTo(x); close()
            }
        }
    }.build()

    val List: ImageVector = ImageVector.Builder("ListView", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            for (y in listOf(4f, 10f, 16f)) {
                moveTo(3f, y); horizontalLineTo(7f); verticalLineTo(y + 4f); horizontalLineTo(3f); close()
                moveTo(9f, y + 1f); horizontalLineTo(21f); verticalLineTo(y + 3f); horizontalLineTo(9f); close()
            }
        }
    }.build()

    val Sort: ImageVector = ImageVector.Builder("Sort", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 6f); horizontalLineTo(21f); verticalLineTo(8f); horizontalLineTo(3f); close()
            moveTo(3f, 11f); horizontalLineTo(15f); verticalLineTo(13f); horizontalLineTo(3f); close()
            moveTo(3f, 16f); horizontalLineTo(9f); verticalLineTo(18f); horizontalLineTo(3f); close()
        }
    }.build()
}
