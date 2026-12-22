package com.dmusic.app.feature.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaRouter
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.dmusic.app.CommentsUiState
import com.dmusic.app.RelatedUiState
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.StreamOrigin
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.TrackComment
import com.dmusic.app.core.player.PlaybackUiState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.window.DialogProperties
import com.dmusic.app.feature.settings.DMusicOptionChip
import com.dmusic.app.feature.settings.DMusicPrimaryButton
import com.dmusic.app.feature.settings.DMusicSecondaryButton
import com.dmusic.app.feature.settings.DMusicSlider
import com.dmusic.app.feature.settings.DMusicToggle
import com.dmusic.app.feature.components.ShelfSection

@Composable
fun RelatedPane(
    uiState: RelatedUiState,
    currentTrackId: String?,
    onRetry: () -> Unit,
    onOpenTarget: (Target) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    when {
        uiState.loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.5.dp)
            }
        }
        uiState.error != null -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(uiState.error, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Coba Lagi", color = Color.White, fontSize = 13.sp)
                }
            }
        }
        uiState.shelves.isEmpty() -> {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Belum ada rekomendasi terkait untuk lagu ini",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 14.sp,
                )
            }
        }
        else -> {
            val darkVisuals = visuals.copy(
                isLight = false,
                text = Color.White,
                textDim = Color.White.copy(alpha = 0.72f),
                textFaint = Color.White.copy(alpha = 0.45f),
                surface = Color(0xFF17141C),
                surfaceElevated = Color(0xFF231F2A),
            )
            androidx.compose.runtime.CompositionLocalProvider(LocalAppVisuals provides darkVisuals) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(uiState.shelves, key = { idx, s -> "rel_${idx}_${s.title}" }) { _, shelf ->
                        ShelfSection(
                            shelf = shelf,
                            currentTrackId = currentTrackId,
                            onOpenTarget = onOpenTarget,
                            onPlayTrackFromShelf = { track, _ -> onPlayTrack(track) },
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onDownloadTrack = onDownloadTrack,
                            onAddToPlaylist = onAddToPlaylist,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CommentsPane(
    uiState: CommentsUiState,
    signedIn: Boolean,
    onRetry: () -> Unit,
    onSort: (newest: Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onLoadReplies: (TrackComment) -> Unit,
    onToggleLike: (TrackComment) -> Unit,
    onPostComment: (String) -> Unit,
    onPostReply: (TrackComment, String) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var draft by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<TrackComment?>(null) }
    var replyDraft by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Sort toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (uiState.countText.isNotBlank()) "Komentar · ${uiState.countText}" else "Komentar",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (uiState.sortTopToken != null && uiState.sortNewestToken != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(false to "Teratas", true to "Terbaru").forEach { (isNewest, label) ->
                        val active = uiState.sortNewest == isNewest
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) visuals.accent else Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSort(isNewest) },
                        ) {
                            Text(
                                label,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Composer when signed in and allowed
        if (signedIn && !uiState.createParams.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Tulis komentar...", color = Color.White.copy(alpha = 0.48f), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = visuals.accent,
                        focusedBorderColor = visuals.accent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val txt = draft.trim()
                        if (txt.isNotEmpty()) {
                            onPostComment(txt)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank() && !uiState.sending,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, "Kirim", tint = if (draft.isNotBlank()) visuals.accent else Color.White.copy(alpha = 0.4f))
                }
            }
        }

        when {
            uiState.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.5.dp)
                }
            }
            uiState.error != null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(uiState.error, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                        Text("Coba Lagi", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            uiState.commentsDisabled || uiState.comments.isEmpty() -> {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (uiState.commentsDisabled) "Komentar dinonaktifkan untuk lagu ini" else "Belum ada komentar",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 14.sp,
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(uiState.comments, key = { idx, c -> "${idx}_${c.id}" }) { _, comment ->
                        val replies = uiState.repliesByCommentId[comment.id]
                        val loadingReplies = comment.id in uiState.loadingRepliesIds
                        CommentItemCard(
                            comment = comment,
                            signedIn = signedIn,
                            onLike = { onToggleLike(comment) },
                            onReplyClick = if (signedIn && !comment.replyParams.isNullOrBlank()) {
                                {
                                    replyingTo = if (replyingTo?.id == comment.id) null else comment
                                    replyDraft = ""
                                }
                            } else null,
                        )
                        if (replyingTo?.id == comment.id) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = replyDraft,
                                    onValueChange = { replyDraft = it },
                                    placeholder = { Text("Balas ${comment.author}...", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = visuals.accent,
                                        focusedBorderColor = visuals.accent,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val txt = replyDraft.trim()
                                        if (txt.isNotEmpty()) {
                                            onPostReply(comment, txt)
                                            replyDraft = ""
                                            replyingTo = null
                                        }
                                    },
                                    enabled = replyDraft.isNotBlank() && !uiState.sending,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, "Kirim balasan", tint = visuals.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        if (replies != null) {
                            Column(
                                modifier = Modifier.padding(start = 34.dp, top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                replies.forEach { rep ->
                                    CommentItemCard(
                                        comment = rep,
                                        signedIn = signedIn,
                                        onLike = { onToggleLike(rep) },
                                        onReplyClick = null,
                                    )
                                }
                            }
                        } else if (!comment.repliesToken.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .padding(start = 34.dp, top = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !loadingReplies) { onLoadReplies(comment) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (loadingReplies) {
                                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    text = if (comment.repliesCountText.isNotBlank()) "Lihat ${comment.repliesCountText} balasan" else "Lihat balasan",
                                    color = visuals.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (uiState.nextToken != null) {
                        item(key = "more_comments") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                if (uiState.loadingMore) {
                                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                } else {
                                    OutlinedButton(onClick = onLoadMore, shape = RoundedCornerShape(10.dp)) {
                                        Text("Muat komentar lainnya", color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItemCard(
    comment: TrackComment,
    signedIn: Boolean,
    onLike: () -> Unit,
    onReplyClick: (() -> Unit)?,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = comment.avatarUrl.takeIf { it.isNotBlank() },
            contentDescription = comment.author,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = comment.author,
                    color = if (comment.isCreator) visuals.accent else Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (comment.publishedTime.isNotBlank()) {
                    Text(
                        text = comment.publishedTime,
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 11.sp,
                    )
                }
            }
            Text(
                text = comment.text,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = signedIn || comment.likeAction != null, onClick = onLike)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = if (comment.isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                        contentDescription = "Suka",
                        tint = if (comment.isLiked) visuals.accent else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp),
                    )
                    val likeLabel = if (comment.isLiked && comment.likesLikedText.isNotBlank()) comment.likesLikedText else comment.likesText
                    if (likeLabel.isNotBlank()) {
                        Text(likeLabel, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
                    }
                }
                if (onReplyClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onReplyClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, "Balas", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                        Text("Balas", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/**
 * Editorial Liner-Notes Song Info Modal — zero stacked gray cards, clean blurred artwork hero,
 * hairline metadata rows, human-readable stream specs, and personal listening stats.
 */
@Composable
fun SongInfoDialog(
    state: PlaybackUiState,
    trackPlaySummary: Pair<Int, Long> = 0 to 0L,
    onOpenArtist: (Link) -> Unit,
    onOpenAlbum: () -> Unit,
    onSaveToPlaylist: () -> Unit,
    onOpenLyricsCard: (() -> Unit)? = null,
    onResetLyricOffset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val context = LocalContext.current
    val track = state.currentTrack ?: return
    val stream = state.streamInfo
    val (playCount, heardMs) = trackPlaySummary

    val streamSourceHuman = when (stream?.origin) {
        StreamOrigin.VisionOs -> "YouTube Music Audio"
        StreamOrigin.VisionOsHls -> "YouTube Music Adaptif (HLS)"
        StreamOrigin.WebMusicPremium -> "YouTube Music Premium HQ"
        StreamOrigin.IosProducer -> "YouTube Music Standar"
        StreamOrigin.RssFeed -> "Podcast RSS"
        StreamOrigin.Local -> if (stream.url.startsWith("content://")) "File Lokal Perangkat" else "Unduhan Offline D'Music"
        null -> "—"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                // Hero Liner-Notes Header with ambient blurred cover & floating X close button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                ) {
                    AsyncImage(
                        model = track.bestThumbUrl(480),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(26.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.36f),
                                        Color.Black.copy(alpha = 0.72f),
                                        visuals.surface,
                                    )
                                )
                            ),
                    )
                    // Floating close button (always visible, crisp contrast)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = Color.White, modifier = Modifier.size(18.dp))
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AsyncImage(
                            model = track.bestThumbUrl(300),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(82.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                .background(visuals.surfaceElevated),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artistLine,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val metaLine = buildList {
                                if (track.durationLabel.isNotEmpty()) add(track.durationLabel)
                                stream?.qualityBadge?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }.joinToString(" · ")
                            if (metaLine.isNotEmpty()) {
                                Text(
                                    text = metaLine,
                                    color = visuals.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Personal listening stat for this track (if played before)
                    if (playCount > 0 || heardMs >= 60_000L) {
                        val heardLabel = formatShortDurationId(heardMs)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(visuals.accent.copy(alpha = 0.10f))
                                .border(0.7.dp, visuals.accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.History, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = buildString {
                                    append("Diputar $playCount×")
                                    if (heardLabel.isNotEmpty()) append(" · Total $heardLabel")
                                },
                                color = visuals.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }

                    // Hairline Navigation Section: Artists & Album
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Kredit & Katalog", color = visuals.textFaint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        val artists = track.artists.ifEmpty { listOf(Link(track.artistLine)) }
                        artists.forEachIndexed { idx, art ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onOpenArtist(art)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Person, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text(art.name, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Artis", color = visuals.textFaint, fontSize = 11.sp)
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                            }
                            if (idx < artists.lastIndex || track.album != null) {
                                HorizontalDivider(color = visuals.text.copy(alpha = 0.07f))
                            }
                        }

                        track.album?.let { alb ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onOpenAlbum()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Album, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text(alb.name, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Album", color = visuals.textFaint, fontSize = 11.sp)
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                    // Editorial Spec Sheet (clean hairline rows, no heavy container soup)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Spesifikasi Audio", color = visuals.textFaint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        InfoMetaRow("Format", stream?.qualityBadge ?: "—")
                        InfoMetaRow("Sumber", streamSourceHuman)
                        stream?.loudnessDb?.let { InfoMetaRow("Loudness Normalisasi", "%+.1f dB".format(it)) }
                        state.songLyricOffsetMs?.let {
                            InfoMetaRow("Sinkronisasi Lirik", if (it == 0) "0 ms" else "%+d ms".format(it))
                        }
                        if (track.localUri == null) {
                            InfoMetaRow("ID Katalog", track.id)
                        }
                    }

                    if (state.songLyricOffsetMs != null && state.songLyricOffsetMs != 0) {
                        Text(
                            text = "Reset sinkronisasi lirik lagu ini",
                            color = visuals.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onResetLyricOffset)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }

                    // Studio Action Row
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (track.localUri == null) {
                            DMusicPrimaryButton(
                                text = "Ke Playlist",
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                onClick = {
                                    onDismiss()
                                    onSaveToPlaylist()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DMusicSecondaryButton(
                                text = "Salin Link",
                                icon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("D'Music Link", "https://music.youtube.com/watch?v=${track.id}"))
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else if (onOpenLyricsCard != null) {
                            DMusicPrimaryButton(
                                text = "Kartu Kutipan Lirik",
                                icon = Icons.Rounded.FormatQuote,
                                onClick = {
                                    onDismiss()
                                    onOpenLyricsCard()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (track.localUri == null && onOpenLyricsCard != null && state.activeLyrics?.lines?.isNotEmpty() == true) {
                        DMusicSecondaryButton(
                            text = "Buat Kartu Kutipan Lirik",
                            icon = Icons.Rounded.FormatQuote,
                            onClick = {
                                onDismiss()
                                onOpenLyricsCard()
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatShortDurationId(ms: Long): String {
    val totalMin = (ms / 60_000L).toInt()
    if (totalMin <= 0) return ""
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h} jam ${m} mnt"
        h > 0 -> "${h} jam"
        else -> "${m} mnt"
    }
}

@Composable
private fun InfoMetaRow(label: String, value: String) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = visuals.textDim, fontSize = 12.sp)
        Text(value, color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

/**
 * Refined Studio Audio Deck for Playback Speed, Pitch/Transpose, and Sing (Vocal Remover) —
 * built on strict 4dp rhythm, studio faders, tactile 13-step pitch scale, and clean hierarchy.
 */
@Composable
fun PacePitchSingDialog(
    speed: Float,
    pitchSemitones: Int,
    linkPitchToSpeed: Boolean,
    singEnabled: Boolean,
    singVocalLevel: Float,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Int) -> Unit,
    onSetLinkPitch: (Boolean) -> Unit,
    onResetPacePitch: () -> Unit,
    onToggleSing: () -> Unit,
    onSetSingVocalLevel: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val isModified = speed != 1.0f || pitchSemitones != 0 || linkPitchToSpeed
    val speedPresets = remember { listOf(0.75f, 0.85f, 1.0f, 1.25f, 1.5f, 2.0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Kecepatan, Pitch & Sing", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isModified) {
                            Text(
                                text = "Reset",
                                color = visuals.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onResetPacePitch)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // 1. Tempo / Speed block
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text("Kecepatan putar", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = String.format(java.util.Locale.US, "%.2f×", speed),
                            color = if (speed != 1.0f) visuals.accent else visuals.text,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    DMusicSlider(
                        value = speed,
                        range = 0.5f..2.0f,
                        onValueChange = { onSetSpeed((kotlin.math.round(it * 20f) / 20f).coerceIn(0.5f, 2.0f)) },
                        onValueChangeFinished = {},
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        speedPresets.forEach { preset ->
                            val active = kotlin.math.abs(speed - preset) < 0.02f
                            DMusicOptionChip(
                                label = if (preset == 1.0f) "1.0×" else "${preset}×",
                                selected = active,
                                onClick = { onSetSpeed(preset) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                // 2. Pitch / Transpose block with 13-step musical scale indicator
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Pitch / Transpose", color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("Geser kunci nada dalam semitone", color = visuals.textDim, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.07f))
                                    .clickable(enabled = !linkPitchToSpeed && pitchSemitones > -6) { onSetPitch(pitchSemitones - 1) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Remove, "Turunkan", tint = visuals.text, modifier = Modifier.size(17.dp))
                            }
                            Text(
                                text = when {
                                    linkPitchToSpeed -> "Vinyl"
                                    pitchSemitones > 0 -> "+$pitchSemitones st"
                                    pitchSemitones < 0 -> "$pitchSemitones st"
                                    else -> "0 st"
                                },
                                color = if (pitchSemitones != 0 || linkPitchToSpeed) visuals.accent else visuals.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.width(52.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.07f))
                                    .clickable(enabled = !linkPitchToSpeed && pitchSemitones < 6) { onSetPitch(pitchSemitones + 1) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, "Naikkan", tint = visuals.text, modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    // Interactive 13-step semitone bar (-6 .. 0 .. +6)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        (-6..6).forEach { st ->
                            val isSelected = !linkPitchToSpeed && pitchSemitones == st
                            val isOrigin = st == 0
                            val inRange = !linkPitchToSpeed && (
                                (pitchSemitones > 0 && st in 1..pitchSemitones) ||
                                    (pitchSemitones < 0 && st in pitchSemitones..-1)
                                )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (isSelected) 24.dp else if (isOrigin) 18.dp else 12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        when {
                                            isSelected -> visuals.accent
                                            inRange -> visuals.accent.copy(alpha = 0.42f)
                                            isOrigin -> visuals.text.copy(alpha = 0.28f)
                                            else -> visuals.text.copy(alpha = 0.10f)
                                        }
                                    )
                                    .clickable { onSetPitch(st) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetLinkPitch(!linkPitchToSpeed) }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tautkan pitch ke kecepatan", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("Efek piringan vinyl / slowed + reverb natural", color = visuals.textDim, fontSize = 11.sp)
                        }
                        DMusicToggle(
                            checked = linkPitchToSpeed,
                            onCheckedChange = onSetLinkPitch,
                        )
                    }
                }

                HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                // 3. Mode Sing (Vocal Remover DSP)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (singEnabled) visuals.accent.copy(alpha = 0.10f) else visuals.text.copy(alpha = 0.04f)
                        )
                        .border(
                            0.8.dp,
                            if (singEnabled) visuals.accent.copy(alpha = 0.34f) else visuals.text.copy(alpha = 0.08f),
                            RoundedCornerShape(16.dp),
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleSing() },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Rounded.MicOff,
                                null,
                                tint = if (singEnabled) visuals.accent else visuals.textDim,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text("Mode Sing (Karaoke)", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Redam vokal utama sambil menjaga bass & instrumen", color = visuals.textDim, fontSize = 11.sp)
                            }
                        }
                        DMusicToggle(
                            checked = singEnabled,
                            onCheckedChange = { onToggleSing() },
                        )
                    }

                    if (singEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Instrumental", color = visuals.textDim, fontSize = 11.sp)
                                Text(
                                    "Vokal ${(singVocalLevel * 100).toInt()}%",
                                    color = visuals.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Text("Vokal Penuh", color = visuals.textDim, fontSize = 11.sp)
                            }
                            DMusicSlider(
                                value = singVocalLevel,
                                range = 0f..1f,
                                onValueChange = onSetSingVocalLevel,
                                onValueChangeFinished = {},
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    0.0f to "0% Instrumental",
                                    0.15f to "15% Karaoke",
                                    0.40f to "40% Panduan",
                                ).forEach { (lvl, lbl) ->
                                    DMusicOptionChip(
                                        label = lbl,
                                        selected = kotlin.math.abs(singVocalLevel - lvl) < 0.04f,
                                        onClick = { onSetSingVocalLevel(lvl) },
                                    )
                                }
                            }
                        }
                    }
                }

                DMusicPrimaryButton(
                    text = "Selesai",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun CastOutputDialog(onDismiss: () -> Unit) {
    val visuals = LocalAppVisuals.current
    val context = LocalContext.current
    val router = remember(context) { context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter }
    val routes = remember(router) {
        if (router == null) emptyList()
        else (0 until router.routeCount).mapNotNull { i -> runCatching { router.getRouteAt(i) }.getOrNull() }
    }
    var selectedName by remember(router) {
        mutableStateOf(router?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)?.name?.toString().orEmpty())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Cast, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                        Text("Output Audio & Cast", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                if (routes.isEmpty()) {
                    Text("Perangkat speaker ponsel aktif.", color = visuals.textDim, fontSize = 13.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        routes.forEach { route ->
                            val name = route.name?.toString().orEmpty().ifBlank { "Perangkat Audio" }
                            val isSelected = name == selectedName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) visuals.accent.copy(alpha = 0.16f) else visuals.surfaceElevated.copy(alpha = 0.55f))
                                    .clickable {
                                        runCatching { router?.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, route) }
                                        selectedName = name
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.Speaker, null, tint = if (isSelected) visuals.accent else visuals.textDim, modifier = Modifier.size(18.dp))
                                    Text(name, color = if (isSelected) visuals.accent else visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val launched = runCatching {
                            context.startActivity(
                                Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                                    .putExtra("package_name", context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.isSuccess
                        if (!launched) {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }
                        }
                        onDismiss()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = visuals.text, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Buka Pengalih Output Sistem / Cast", color = visuals.text, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Card>,
    localPlaylists: List<com.dmusic.app.core.database.LocalPlaylistRecord> = emptyList(),
    signedIn: Boolean,
    onSelectPlaylist: (playlistId: String, title: String) -> Unit,
    onCreateLocalPlaylist: (title: String) -> Unit = {},
    onCreateNewPlaylist: (title: String) -> Unit,
    onOpenSignIn: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var newTitle by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Simpan ke Playlist", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(track.title, color = visuals.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                // Always works offline without Google login! Creates Local Playlist (or YTM if user picks online)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        placeholder = {
                            Text(
                                if (signedIn) "Buat playlist lokal baru..." else "Nama playlist lokal baru...",
                                color = visuals.textDim,
                                fontSize = 13.sp,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            if (newTitle.isNotBlank()) {
                                onCreateLocalPlaylist(newTitle.trim())
                                onDismiss()
                            }
                        },
                        enabled = newTitle.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Buat", color = visuals.onAccent, fontSize = 12.sp)
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (localPlaylists.isNotEmpty()) {
                        item(key = "hdr_local") {
                            Text(
                                "Playlist Lokal Offline",
                                color = visuals.textDim,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                        }
                        itemsIndexed(localPlaylists, key = { idx, pl -> "locpick_${idx}_${pl.id}" }) { _, pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.surfaceElevated.copy(alpha = 0.55f))
                                    .clickable {
                                        onSelectPlaylist(pl.id, pl.title)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = pl.thumbUrl,
                                    contentDescription = pl.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(visuals.accent.copy(alpha = 0.16f)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.tracks.size} lagu · Lokal", color = visuals.textDim, fontSize = 11.sp)
                                }
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    if (signedIn && playlists.isNotEmpty()) {
                        item(key = "hdr_ytm") {
                            Text(
                                "YouTube Music",
                                color = visuals.textDim,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }
                        itemsIndexed(playlists, key = { idx, c -> "plpick_${idx}_${c.title}" }) { _, card ->
                            val plId = (card.target as? Target.Playlist)?.id ?: return@itemsIndexed
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.surfaceElevated.copy(alpha = 0.5f))
                                    .clickable {
                                        onSelectPlaylist(plId, card.title)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = card.bestThumbUrl(120),
                                    contentDescription = card.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(visuals.surfaceElevated),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(card.title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (card.subtitle.isNotBlank()) {
                                        Text(card.subtitle, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    if (!signedIn) {
                        item(key = "signin_hint") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.05f))
                                    .clickable { onDismiss(); onOpenSignIn() }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Ingin sinkron ke YouTube Music?", color = visuals.textDim, fontSize = 12.sp)
                                Text("Masuk", color = visuals.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
