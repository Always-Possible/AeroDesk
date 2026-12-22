// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.SlimSlider
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "flac", "wav", "ogg", "aac")

private data class AudioTrack(
    val title: String,
    val sourceLabel: String,
    val file: File,
    val sizeBytes: Long
)

@Composable
fun AeroMusicScreen(controller: AeroDeskController) {
    val palette = LocalAeroPalette.current
    val state by controller.uiState.collectAsState()

    var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }
    var scanNonce by remember { mutableIntStateOf(0) }

    var currentIndex by remember { mutableIntStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val mediaPlayer = remember { MediaPlayer() }
    var isReleased by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            isReleased = true
            runCatching {
                mediaPlayer.setOnCompletionListener(null)
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    LaunchedEffect(state.hasPhoneStoragePermission, scanNonce) {
        scanning = true
        val found = withContext(Dispatchers.IO) {
            val collected = mutableListOf<AudioTrack>()
            val scanDirs = buildList<Pair<File, String>> {
                controller.workspaceFs.resolveSafe("Downloads")?.let { add(it to "Workspace Downloads") }
                if (controller.phoneStorage.hasAllFilesAccess()) {
                    controller.phoneStorage.resolveSafe("Music")?.let { add(it to "D:\\Music") }
                    controller.phoneStorage.resolveSafe("Download")?.let { add(it to "D:\\Download") }
                }
            }
            for ((dir, label) in scanDirs) {
                if (!dir.exists() || !dir.isDirectory) continue
                dir.walkTopDown().maxDepth(3)
                    .filter { it.isFile && it.extension.lowercase() in AUDIO_EXTENSIONS }
                    .take(120)
                    .forEach { f ->
                        collected.add(
                            AudioTrack(
                                title = f.nameWithoutExtension,
                                sourceLabel = label,
                                file = f,
                                sizeBytes = f.length()
                            )
                        )
                    }
            }
            collected.distinctBy { it.file.absolutePath }.sortedBy { it.title.lowercase() }
        }
        tracks = found
        scanning = false
    }

    fun playTrackAt(index: Int) {
        if (isReleased) return
        val track = tracks.getOrNull(index) ?: return
        errorMessage = null
        runCatching {
            mediaPlayer.reset()
            mediaPlayer.setDataSource(track.file.absolutePath)
            mediaPlayer.prepare()
            mediaPlayer.setOnCompletionListener {
                if (isReleased) return@setOnCompletionListener
                if (tracks.isNotEmpty()) {
                    val next = (index + 1) % tracks.size
                    playTrackAt(next)
                } else {
                    isPlaying = false
                }
            }
            mediaPlayer.start()
            currentIndex = index
            durationMs = mediaPlayer.duration.coerceAtLeast(1)
            positionMs = 0
            isPlaying = true
        }.onFailure { err ->
            isPlaying = false
            errorMessage = "Playback failed for ${track.title}: ${err.message}"
        }
    }

    fun togglePlayPause() {
        if (currentIndex !in tracks.indices) {
            if (tracks.isNotEmpty()) playTrackAt(0)
            return
        }
        runCatching {
            if (mediaPlayer.isPlaying) {
                mediaPlayer.pause()
                isPlaying = false
            } else {
                mediaPlayer.start()
                isPlaying = true
            }
        }
    }

    LaunchedEffect(isPlaying, currentIndex) {
        while (isActive && isPlaying) {
            runCatching {
                positionMs = mediaPlayer.currentPosition.coerceAtLeast(0)
                if (mediaPlayer.duration > 0) durationMs = mediaPlayer.duration
            }
            delay(450)
        }
    }

    val currentTrack = tracks.getOrNull(currentIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.windowBg)
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AeroMusic",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${tracks.size} local track(s) · Music & Downloads",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.hasPhoneStoragePermission) {
                    AeroButton(
                        text = "Grant D: Access",
                        onClick = { controller.openPhoneStorageSettings() }
                    )
                }
                AeroOutlinedButton(
                    text = "Rescan",
                    onClick = { scanNonce++ }
                )
            }
        }

        HorizontalDivider(color = palette.border)

        errorMessage?.let { msg ->
            Text(
                text = msg,
                color = palette.red,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // Track list
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                scanning -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Scanning Music & Downloads...",
                            color = palette.textSecondary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp
                        )
                    }
                }
                tracks.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No .mp3, .m4a, .flac, .wav, .ogg, or .aac files found.",
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        if (!state.hasPhoneStoragePermission) {
                            Text(
                                text = "Grant Phone Storage (D:) access to scan Music/ and Download/ folders.",
                                color = palette.textSecondary,
                                fontFamily = AeroSansFamily,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(tracks) { idx, track ->
                            val selected = idx == currentIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable { playTrackAt(idx) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected && isPlaying) Icons.Rounded.Pause else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = if (selected) palette.accent else palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = if (selected) palette.accent else palette.textPrimary,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.sourceLabel} · ${track.file.extension.uppercase()}",
                                        color = palette.textSecondary,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    text = controller.formatBytes(track.sizeBytes),
                                    color = palette.textSecondary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp
                                )
                            }
                            HorizontalDivider(color = palette.border.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = palette.border)

        // Player Transport Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentTrack?.title ?: "Select a track to play",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )
            }

            SlimSlider(
                value = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { ratio ->
                    if (currentIndex in tracks.indices && durationMs > 0) {
                        val targetMs = (ratio * durationMs).toInt()
                        runCatching {
                            mediaPlayer.seekTo(targetMs)
                            positionMs = targetMs
                        }
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = palette.textPrimary,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(enabled = tracks.isNotEmpty()) {
                            val prev = if (currentIndex <= 0) tracks.lastIndex else currentIndex - 1
                            playTrackAt(prev)
                        }
                        .padding(3.dp)
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable(enabled = tracks.isNotEmpty()) { togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = palette.textPrimary,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(enabled = tracks.isNotEmpty()) {
                            val next = if (tracks.isEmpty()) 0 else (currentIndex + 1) % tracks.size
                            playTrackAt(next)
                        }
                        .padding(3.dp)
                )
            }
        }
    }
}

private fun formatDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
