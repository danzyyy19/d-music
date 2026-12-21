package com.dmusic.app.feature.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Shelf
import com.dmusic.app.core.model.ShelfKind
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track

@Composable
fun ShelfSection(
    shelf: Shelf,
    currentTrackId: String?,
    onOpenTarget: (Target) -> Unit,
    onPlayTrackFromShelf: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onOpenArtistForTrack: ((Track) -> Unit)? = null,
) {
    val visuals = LocalAppVisuals.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            if (!shelf.strapline.isNullOrBlank()) {
                Text(
                    text = shelf.strapline,
                    color = visuals.textFaint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = shelf.title,
                color = visuals.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))

        when (val kind = shelf.kind) {
            is ShelfKind.Cards -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(kind.cards, key = { idx, c -> "card_${idx}_${c.title}_${c.subtitle}" }) { _, card ->
                        MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                    }
                }
            }
            is ShelfKind.Songs -> {
                val rowsPerCol = kind.rows.coerceIn(2, 4)
                val columns = kind.tracks.chunked(rowsPerCol)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(columns.size, key = { "col_$it" }) { colIdx ->
                        Column(
                            modifier = Modifier.width(305.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            columns[colIdx].forEach { track ->
                                TrackRowItem(
                                    track = track,
                                    isPlaying = track.id == currentTrackId,
                                    onClick = { onPlayTrackFromShelf(track, kind.tracks) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onAddToPlaylist = onAddToPlaylist?.let { cb -> { cb(track) } },
                                    onOpenArtist = onOpenArtistForTrack?.let { cb -> { cb(track) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MusicCardItem(
    card: Card,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val shape = if (card.round) CircleShape else RoundedCornerShape(visuals.preset.cardRadiusDp.coerceIn(6f, 22f).dp)

    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = if (card.round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box {
            AsyncImage(
                model = card.bestThumbUrl(360),
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(visuals.surfaceElevated),
            )
            if (card.target is Target.Song) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            color = visuals.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (card.round) TextAlign.Center else TextAlign.Start,
        )
        if (card.subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                color = visuals.textDim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (card.round) TextAlign.Center else TextAlign.Start,
            )
        }
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    indexNumber: Int? = null,
    extraNote: String? = null,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isPlaying) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (indexNumber != null) {
            Text(
                text = "$indexNumber",
                color = if (isPlaying) visuals.accent else visuals.textFaint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.width(26.dp),
                textAlign = TextAlign.Center,
            )
        }
        AsyncImage(
            model = track.bestThumbUrl(160),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(visuals.preset.thumbRadiusDp.coerceIn(6f, 10f).dp))
                .background(visuals.surfaceElevated),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.title,
                    color = if (isPlaying) visuals.accent else visuals.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.explicit) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = visuals.text.copy(alpha = 0.14f),
                    ) {
                        Text(
                            "E",
                            color = visuals.textDim,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOfNotNull(
                    track.artistLine,
                    track.durationLabel.takeIf { it.isNotEmpty() },
                    extraNote?.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                color = visuals.textDim,
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.MoreVert, "More", tint = visuals.textDim, modifier = Modifier.size(19.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(strings.playNext) },
                    onClick = {
                        menuOpen = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.addToQueue) },
                    onClick = {
                        menuOpen = false
                        onAddToQueue()
                    },
                )
                if (onAddToPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text("Simpan ke Playlist") },
                        onClick = {
                            menuOpen = false
                            onAddToPlaylist()
                        },
                    )
                }
                if (onOpenArtist != null) {
                    DropdownMenuItem(
                        text = { Text("Buka halaman artis") },
                        onClick = {
                            menuOpen = false
                            onOpenArtist()
                        },
                    )
                }
                if (onDownload != null) {
                    DropdownMenuItem(
                        text = { Text(strings.downloadOffline) },
                        onClick = {
                            menuOpen = false
                            onDownload()
                        },
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text("Hapus dari playlist", color = Color(0xFFE06C75)) },
                        onClick = {
                            menuOpen = false
                            onRemoveFromPlaylist()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorRetryBox(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(message, color = visuals.textDim, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
        ) {
            Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Coba lagi", color = Color.White)
        }
    }
}
