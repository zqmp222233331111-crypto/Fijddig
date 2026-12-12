package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.AiAnalysisState
import com.example.model.ClipHighlight
import com.example.model.ExportedVideo
import com.example.model.FocusRegion
import com.example.model.RenderState
import com.example.model.ShotCut
import com.example.model.VideoMetadata
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatSeconds
import com.example.ui.components.shareExportedVideo
import com.example.ui.theme.AmberVoice
import com.example.ui.theme.CoralCut
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.SuccessEmerald
import kotlinx.coroutines.delay

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShortsStudioScreen(
    sourceVideo: VideoMetadata?,
    urlInput: String,
    urlLoadingProgress: Int?,
    urlError: String?,
    aiState: AiAnalysisState,
    clips: List<ClipHighlight>,
    selectedClipId: String?,
    selectedShotId: String?,
    isolateVoiceOnExport: Boolean,
    renderState: RenderState,
    onUrlChange: (String) -> Unit,
    onLoadUrl: () -> Unit,
    onPickVideoUri: (Uri) -> Unit,
    onAnalyzeWithGemini: () -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectShot: (String) -> Unit,
    onShiftClipWindow: (Int) -> Unit,
    onUpdateShotFocus: (String, FocusRegion) -> Unit,
    onSplitShot: (String) -> Unit,
    onDeleteShot: (String) -> Unit,
    onToggleIsolateVoiceOnExport: (Boolean) -> Unit,
    onRenderShort: () -> Unit,
    onPreviewExport: (ExportedVideo) -> Unit
) {
    val context = LocalContext.current
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickVideoUri(uri)
        }
    }

    val selectedClip = clips.firstOrNull { it.id == selectedClipId }
    val selectedShot = selectedClip?.shots?.firstOrNull { it.id == selectedShotId }
        ?: selectedClip?.shots?.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Video Input Card (Gallery + Direct Video Link)
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, SlateOutline),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = CoralCut)
                    Column {
                        Text("১. বড় ভিডিও বা মুভি নির্বাচন করুন", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "গ্যালারি থেকে বা সরাসরি ভিডিও (.mp4) লিংক দিন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pick_gallery_video_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("গ্যালারি থেকে ভিডিও বাছুন")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        placeholder = { Text("https://.../video.mp4 লিংক পেস্ট করুন") },
                        leadingIcon = {
                            Icon(Icons.Default.Link, contentDescription = null, tint = CyanTrack)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_url_input")
                    )
                    OutlinedButton(
                        onClick = onLoadUrl,
                        enabled = urlLoadingProgress == null,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("load_url_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "লিংক লোড করুন", modifier = Modifier.size(18.dp))
                    }
                }

                if (urlLoadingProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { urlLoadingProgress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "ভিডিও ডাউনলোড হচ্ছে ($urlLoadingProgress%)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanTrack
                        )
                    }
                }

                if (urlError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ErrorRose.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRose, modifier = Modifier.size(18.dp))
                            Text(urlError, style = MaterialTheme.typography.bodySmall, color = ErrorRose)
                        }
                    }
                }

                if (sourceVideo != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateSurfaceHigh,
                        border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sourceVideo.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatSeconds(sourceVideo.durationSec)} • ${sourceVideo.width}x${sourceVideo.height} (${sourceVideo.aspectLabel}) • ${formatFileSize(sourceVideo.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanTrack
                                )
                            }
                        }
                    }

                    // AI Highlight Discovery CTA
                    Button(
                        onClick = onAnalyzeWithGemini,
                        enabled = aiState !is AiAnalysisState.Analyzing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanTrack,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("analyze_clips_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (aiState is AiAnalysisState.Analyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBg
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(aiState.statusMessage, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gemini AI দিয়ে ৩০ সেকেন্ডের ক্লিপ ও শট খুঁজুন")
                        }
                    }
                }

                if (aiState is AiAnalysisState.Error) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ErrorRose.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = aiState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRose,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // 2. Generated 30s Clips Selector + Live 9:16 Shot-Cutting Preview & Self-Editor
        if (sourceVideo != null && selectedClip != null) {
            if (clips.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "২. নির্বাচিত ৩০ সেকেন্ডের ক্লিপসমূহ (${clips.size}টি)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(clips, key = { it.id }) { clip ->
                            val isSelected = clip.id == selectedClip.id
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) CoralCut.copy(alpha = 0.18f) else SlateSurface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) CoralCut else SlateOutline
                                ),
                                modifier = Modifier
                                    .width(230.dp)
                                    .clickable { onSelectClip(clip.id) }
                                    .testTag("clip_card_${clip.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${formatSeconds(clip.startSec)} – ${formatSeconds(clip.endSec)} (${clip.durationSec}s)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) CoralCut else CyanTrack
                                    )
                                    Text(
                                        text = clip.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = clip.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live 9:16 Shot-by-Shot Preview & Self-Editor Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedClip.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "শট-বাই-শট ৯:১৬ লাইভ প্রিভিউ ও নিজস্ব এডিটর",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanTrack
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CoralCut.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${selectedClip.shots.size} কাট",
                                style = MaterialTheme.typography.labelMedium,
                                color = CoralCut,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Live 9:16 shot-cutting preview player
                    LiveShotCutPreviewPlayer(
                        videoUri = Uri.parse(sourceVideo.uriString),
                        sourceWidth = sourceVideo.width,
                        sourceHeight = sourceVideo.height,
                        clip = selectedClip,
                        selectedShotId = selectedShot?.id,
                        onActiveShotChanged = { activeShot ->
                            onSelectShot(activeShot.id)
                        }
                    )

                    // Clip window shift controls (-5s / +5s)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onShiftClipWindow(-5) },
                            enabled = selectedClip.startSec > 0,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("-5s")
                        }
                        Text(
                            text = "${formatSeconds(selectedClip.startSec)} – ${formatSeconds(selectedClip.endSec)} (${selectedClip.durationSec}s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { onShiftClipWindow(5) },
                            enabled = selectedClip.endSec < sourceVideo.durationSec,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("+5s")
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Shot-Cut Timeline
                    Text(
                        text = "শট-বাই-শট কাট টাইমলাইন (ট্যাপ করে ফ্রেম বদলান)",
                        style = MaterialTheme.typography.titleSmall
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(selectedClip.shots, key = { it.id }) { shot ->
                            val isActive = shot.id == selectedShot?.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) CyanTrack.copy(alpha = 0.2f) else SlateSurfaceHigh,
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) CyanTrack else SlateOutline
                                ),
                                modifier = Modifier
                                    .clickable { onSelectShot(shot.id) }
                                    .testTag("shot_chip_${shot.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${shot.startOffsetSec}s–${shot.endOffsetSec}s • ${shot.focusRegion.shortLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) CyanTrack else CoralCut
                                    )
                                    Text(
                                        text = shot.actionNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Self-Editor controls for selected Shot
                    if (selectedShot != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SlateSurfaceHigh,
                            border = BorderStroke(1.dp, SlateOutline)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "নির্বাচিত শট (${selectedShot.startOffsetSec}s–${selectedShot.endOffsetSec}s): ফ্রেমের কোন অংশে কাট করবে?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanTrack
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FocusRegion.entries.forEach { region ->
                                        val selected = selectedShot.focusRegion == region
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onUpdateShotFocus(selectedShot.id, region) },
                                            label = { Text(region.labelBn) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CoralCut,
                                                selectedLabelColor = ObsidianBg
                                            )
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onSplitShot(selectedShot.id) },
                                        enabled = selectedShot.durationSec >= 2,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("split_shot_button")
                                    ) {
                                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("কাট ভাগ করুন")
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteShot(selectedShot.id) },
                                        enabled = selectedClip.shots.size > 1,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("delete_shot_button")
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("কাট মুছুন")
                                    }
                                }
                            }
                        }
                    }

                    // Optional Pure Voice toggle on export
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateSurfaceHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AmberVoice)
                                Column {
                                    Text("শুধু ভয়েস রেখে রেন্ডার করুন", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "ব্যাকগ্রাউন্ড সব সাউন্ড রিমুভ করবে",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = isolateVoiceOnExport,
                                onCheckedChange = onToggleIsolateVoiceOnExport,
                                modifier = Modifier.testTag("isolate_voice_on_export_switch")
                            )
                        }
                    }

                    // Render CTA
                    Button(
                        onClick = onRenderShort,
                        enabled = renderState !is RenderState.Rendering,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("render_shorts_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("৯:১৬ শর্ট ভিডিও রেন্ডার ও সেভ করুন", style = MaterialTheme.typography.labelLarge)
                    }

                    AnimatedVisibility(visible = renderState is RenderState.Rendering) {
                        if (renderState is RenderState.Rendering) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { renderState.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CoralCut
                                )
                                Text(
                                    text = renderState.stageLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralCut
                                )
                            }
                        }
                    }

                    if (renderState is RenderState.Error) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ErrorRose.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = renderState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorRose,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (renderState is RenderState.Completed) {
                        val exported = renderState.exportedVideo
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SuccessEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessEmerald)
                                    Text(
                                        text = "৯:১৬ শর্টস তৈরি ও গ্যালারিতে সেভ হয়েছে!",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SuccessEmerald
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPreviewExport(exported) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("প্লে করুন")
                                    }
                                    Button(
                                        onClick = { shareExportedVideo(context, exported) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("শেয়ার করুন")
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

@OptIn(UnstableApi::class)
@Composable
private fun LiveShotCutPreviewPlayer(
    videoUri: Uri,
    sourceWidth: Int,
    sourceHeight: Int,
    clip: ClipHighlight,
    selectedShotId: String?,
    onActiveShotChanged: (ShotCut) -> Unit
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentOffsetSec by remember(clip.id) { mutableIntStateOf(0) }

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(videoUri, clip.startSec, clip.endSec) {
        val clippedItem = MediaItem.Builder()
            .setUri(videoUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.startSec * 1000L)
                    .setEndPositionMs(clip.endSec * 1000L)
                    .build()
            )
            .build()
        exoPlayer.setMediaItem(clippedItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = false
        isPlaying = false
        currentOffsetSec = 0
    }

    // Jump to selected shot when user taps a shot chip manually while paused
    LaunchedEffect(selectedShotId) {
        val shot = clip.shots.firstOrNull { it.id == selectedShotId } ?: return@LaunchedEffect
        if (!exoPlayer.isPlaying) {
            exoPlayer.seekTo(shot.startOffsetSec * 1000L)
            currentOffsetSec = shot.startOffsetSec
        }
    }

    LaunchedEffect(exoPlayer, clip) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            val posSec = (exoPlayer.currentPosition / 1000L).toInt().coerceIn(0, clip.durationSec)
            currentOffsetSec = posSec
            if (exoPlayer.isPlaying) {
                val activeShot = clip.shots.firstOrNull {
                    posSec >= it.startOffsetSec && posSec < it.endOffsetSec
                } ?: clip.shots.lastOrNull()
                if (activeShot != null && activeShot.id != selectedShotId) {
                    onActiveShotChanged(activeShot)
                }
            }
            delay(150L)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    val activeShot = clip.shots.firstOrNull { it.id == selectedShotId }
        ?: clip.shots.firstOrNull()
    val activeFocus = activeShot?.focusRegion ?: FocusRegion.CENTER

    val sourceAspect = (sourceWidth.coerceAtLeast(1).toFloat() / sourceHeight.coerceAtLeast(1).toFloat())
        .coerceAtLeast(0.5f)
    val targetAspect = 9f / 16f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Vertical 9:16 live shot-cut viewport
        BoxWithConstraints(
            modifier = Modifier
                .width(210.dp)
                .aspectRatio(targetAspect)
                .clip(RoundedCornerShape(18.dp))
                .background(ObsidianBg)
                .border(2.dp, CoralCut.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .clipToBounds()
        ) {
            val density = LocalDensity.current
            val boxW = maxWidth
            val boxH = maxHeight
            val isLandscapeSource = sourceAspect > targetAspect + 0.05f

            val scaledWidth = if (activeFocus != FocusRegion.FULL_FIT && isLandscapeSource) {
                boxH * sourceAspect
            } else {
                boxW
            }

            val panMaxPx = with(density) { (scaledWidth - boxW).toPx().coerceAtLeast(0f) }
            val desiredLeftRatio = if (activeFocus == FocusRegion.FULL_FIT || !isLandscapeSource) {
                0.5f
            } else {
                activeFocus.normalizedCenterX
            }
            // Translate centered PlayerView left/right to simulate the exact 9:16 crop window
            val shiftPx = (0.5f - desiredLeftRatio) * panMaxPx

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier
                    .width(scaledWidth)
                    .fillMaxHeight()
                    .align(Alignment.Center)
                    .graphicsLayer {
                        translationX = shiftPx
                    }
            )

            // Active shot badge overlay
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "কাট: ${activeFocus.labelBn}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanTrack,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Center Play/Pause tap target
            IconButton(
                onClick = {
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    } else {
                        exoPlayer.play()
                    }
                    isPlaying = exoPlayer.isPlaying
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(48.dp)
                    .background(CoralCut.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                    .testTag("preview_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "বিরতি" else "চালু করুন",
                    tint = Color.White
                )
            }
        }

        // Wide Frame Camera Window Map (shows where 9:16 crop is looking inside full 16:9 shot)
        if (activeFocus != FocusRegion.FULL_FIT && sourceAspect > targetAspect + 0.05f) {
            BoxWithConstraints(
                modifier = Modifier
                    .width(210.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SlateSurfaceHigh)
                    .border(1.dp, SlateOutline, RoundedCornerShape(8.dp))
            ) {
                val windowFraction = (targetAspect / sourceAspect).coerceIn(0.2f, 0.9f)
                val indicatorW = maxWidth * windowFraction
                val maxOffset = (maxWidth - indicatorW)
                val offsetX = maxOffset * activeFocus.normalizedCenterX

                Box(
                    modifier = Modifier
                        .offset(x = offsetX)
                        .width(indicatorW)
                        .fillMaxHeight()
                        .background(CoralCut.copy(alpha = 0.35f))
                        .border(1.5.dp, CoralCut, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "9:16",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        Text(
            text = "সময়: ${formatSeconds(currentOffsetSec)} / ${formatSeconds(clip.durationSec)} • ${activeShot?.actionNote.orEmpty()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
