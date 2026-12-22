package com.dmusic.app.feature.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dmusic.app.core.database.MonthlyCapsuleData
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.model.Track

/**
 * Quiet editorial banner shown at the start of a new month on Home (and always available in Koleksi)
 * inviting the user to open their Spotify-style Monthly Listening Capsule.
 */
@Composable
fun MonthlyCapsuleBannerCard(
    capsule: MonthlyCapsuleData,
    isStartOfMonthHighlight: Boolean,
    onOpen: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val mins = (capsule.totalHeardMs / 60_000L).coerceAtLeast(1L)
    val durationText = if (mins >= 60) "${mins / 60} jam ${mins % 60} menit" else "$mins menit"
    val heroArt = capsule.topSongs.firstOrNull()?.thumbUrl

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        visuals.accent.copy(alpha = if (visuals.isLight) 0.14f else 0.24f),
                        visuals.surface.copy(alpha = if (visuals.isLight) 0.92f else 0.58f),
                    )
                )
            )
            .border(
                width = 0.8.dp,
                color = visuals.accent.copy(alpha = 0.34f),
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onOpen)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(visuals.accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!heroArt.isNullOrBlank()) {
                    AsyncImage(
                        model = heroArt,
                        contentDescription = capsule.monthLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = visuals.accent, modifier = Modifier.size(24.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isStartOfMonthHighlight) "Kapsul ${capsule.monthLabel} siap dibuka" else "Kapsul ${capsule.monthLabel}",
                    color = visuals.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$durationText · ${capsule.totalPlays} putar · ${capsule.peakVibeLabel}",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textFaint, modifier = Modifier.size(16.dp))
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = visuals.accent,
                ) {
                    Text(
                        text = "Buka",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Full-screen interactive 4-slide Monthly Recap Capsule viewer (inspired by Spotify Sound Capsule).
 */
@Composable
fun MonthlyCapsuleDialog(
    capsules: List<MonthlyCapsuleData>,
    initialIndex: Int = 0,
    onPlayTracks: (List<Track>) -> Unit,
    onDismiss: () -> Unit,
) {
    if (capsules.isEmpty()) return
    val visuals = LocalAppVisuals.current
    var selectedMonthIdx by remember(capsules, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, capsules.lastIndex))
    }
    var slide by remember(selectedMonthIdx) { mutableIntStateOf(0) }
    val capsule = capsules[selectedMonthIdx]
    val totalSlides = 4

    val mins = (capsule.totalHeardMs / 60_000L).coerceAtLeast(1L)
    val hours = mins / 60L
    val remMins = mins % 60L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0D14))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            visuals.accent.copy(alpha = 0.34f),
                            Color(0xFF100E15),
                            Color(0xFF09080D),
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                // Segmented story progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(totalSlides) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx <= slide) Color.White else Color.White.copy(alpha = 0.22f)
                                ),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Top bar: title + month selector + close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Kapsul Bulanan",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = capsule.monthLabel,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = Color.White)
                    }
                }

                // Month switcher if multiple months exist
                if (capsules.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        capsules.forEachIndexed { idx, item ->
                            val active = idx == selectedMonthIdx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color.White else Color.White.copy(alpha = 0.10f))
                                    .clickable { selectedMonthIdx = idx }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = item.monthLabel,
                                    color = if (active) Color(0xFF111016) else Color.White.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Interactive slide content
                AnimatedContent(
                    targetState = slide,
                    transitionSpec = {
                        val dir = if (targetState >= initialState) 1 else -1
                        (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 6 * dir }) togetherWith
                            (fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it / 6 * dir })
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "capsule_slide",
                ) { activeSlide ->
                    when (activeSlide) {
                        0 -> {
                            // Slide 1: Listening Time & Persona
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = "Total waktu dengar",
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 14.sp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (hours > 0) "${hours}j ${remMins}m" else "$mins menit",
                                    color = Color.White,
                                    fontSize = 52.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Spacer(Modifier.height(20.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CapsuleStatTile(
                                        value = "${capsule.totalPlays}",
                                        label = "Pemutaran",
                                        modifier = Modifier.weight(1f),
                                    )
                                    CapsuleStatTile(
                                        value = "${capsule.uniqueSongs}",
                                        label = "Lagu unik",
                                        modifier = Modifier.weight(1f),
                                    )
                                    CapsuleStatTile(
                                        value = "${capsule.listeningDays} hr",
                                        label = "Hari aktif",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(Modifier.height(24.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                        .padding(16.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = capsule.peakVibeLabel,
                                            color = visuals.accent,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = capsule.peakVibeSubtitle,
                                            color = Color.White.copy(alpha = 0.80f),
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp,
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Slide 2: Top Songs with Album Art
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                val top1 = capsule.topSongs.firstOrNull()
                                if (top1 != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        AsyncImage(
                                            model = top1.thumbUrl,
                                            contentDescription = top1.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(92.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color.White.copy(alpha = 0.10f)),
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Lagu #1 bulan ini", color = visuals.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                top1.name,
                                                color = Color.White,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${top1.subtitle} · ${top1.playCount}× diputar",
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 13.sp,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(22.dp))
                                }
                                Text(
                                    "Lagu paling sering diputar",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    capsule.topSongs.forEachIndexed { idx, s ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .clickable {
                                                    val tracks = capsule.topSongs.mapNotNull { it.track }
                                                    if (tracks.isNotEmpty()) {
                                                        val tapped = s.track
                                                        val ordered = if (tapped != null) listOf(tapped) + tracks.filter { it.id != tapped.id } else tracks
                                                        onPlayTracks(ordered)
                                                        onDismiss()
                                                    }
                                                }
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                "${idx + 1}",
                                                color = if (idx == 0) visuals.accent else Color.White.copy(alpha = 0.55f),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                                modifier = Modifier.width(18.dp),
                                            )
                                            AsyncImage(
                                                model = s.thumbUrl,
                                                contentDescription = s.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.White.copy(alpha = 0.10f)),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(s.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(s.subtitle, color = Color.White.copy(alpha = 0.66f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(
                                                "${s.playCount}×",
                                                color = Color.White.copy(alpha = 0.80f),
                                                fontSize = 13.sp,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Slide 3: Top Artists
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    "Artis favoritmu di ${capsule.monthLabel}",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${capsule.uniqueArtists} artis berbeda kamu dengarkan bulan ini",
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 13.sp,
                                )
                                Spacer(Modifier.height(20.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    capsule.topArtists.forEachIndexed { idx, a ->
                                        val artMins = (a.totalHeardMs / 60_000L).coerceAtLeast(1L)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color.White.copy(alpha = 0.07f))
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                "${idx + 1}",
                                                color = if (idx == 0) visuals.accent else Color.White.copy(alpha = 0.55f),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                                modifier = Modifier.width(20.dp),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (!a.thumbUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = a.thumbUrl,
                                                        contentDescription = a.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.6f))
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(a.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${a.playCount}× putar · $artMins menit",
                                                    color = Color.White.copy(alpha = 0.68f),
                                                    fontSize = 12.sp,
                                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Slide 4: Summary card + Play Top Songs CTA
                            val topTracks = remember(capsule) { capsule.topSongs.mapNotNull { it.track } }
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    visuals.accent.copy(alpha = 0.34f),
                                                    Color(0xFF181622),
                                                )
                                            )
                                        )
                                        .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                                        .padding(20.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("D'Music Kapsul", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text(capsule.monthLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        val leadCover = capsule.topSongs.firstOrNull()?.thumbUrl
                                        if (!leadCover.isNullOrBlank()) {
                                            AsyncImage(
                                                model = leadCover,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(120.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .align(Alignment.CenterHorizontally),
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = if (hours > 0) "${hours} jam ${remMins} menit" else "$mins menit",
                                                color = Color.White,
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                            Text(
                                                text = "${capsule.totalPlays} putar · ${capsule.peakVibeLabel}",
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 13.sp,
                                            )
                                        }
                                        capsule.topSongs.firstOrNull()?.let { top ->
                                            Text(
                                                text = "Lagu #1: ${top.name} — ${top.subtitle}",
                                                color = Color.White.copy(alpha = 0.88f),
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        capsule.topArtists.firstOrNull()?.let { art ->
                                            Text(
                                                text = "Artis #1: ${art.name}",
                                                color = Color.White.copy(alpha = 0.80f),
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                if (topTracks.isNotEmpty()) {
                                    Spacer(Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            onPlayTracks(topTracks)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF111016), modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Putar Top ${capsule.monthLabel}",
                                            color = Color(0xFF111016),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom slide navigation controls
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = if (slide > 0) 0.14f else 0.05f),
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = slide > 0) { slide-- },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                "Sebelumnya",
                                tint = Color.White.copy(alpha = if (slide > 0) 0.92f else 0.3f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Text(
                        text = "${slide + 1} / $totalSlides",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )

                    Surface(
                        shape = CircleShape,
                        color = if (slide < totalSlides - 1) Color.White else Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (slide < totalSlides - 1) slide++ else onDismiss()
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (slide < totalSlides - 1) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Close,
                                "Berikutnya",
                                tint = if (slide < totalSlides - 1) Color(0xFF111016) else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.64f),
            fontSize = 11.sp,
        )
    }
}
