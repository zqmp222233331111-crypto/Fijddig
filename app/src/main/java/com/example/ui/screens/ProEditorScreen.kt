package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.media.CaptionCanvasOverlay
import com.example.media.HdrColorGradeGlEffect
import com.example.model.AutoCaptionState
import com.example.model.CaptionAnimationStyle
import com.example.model.CaptionLanguage
import com.example.model.ColorGradePreset
import com.example.model.ColorGradeSettings
import com.example.model.EditorAspectRatio
import com.example.model.EditorTextOverlay
import com.example.model.ExportedVideo
import com.example.model.ProEditorProject
import com.example.model.ProExportState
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
import java.util.concurrent.atomic.AtomicReference

private enum class ProEditorTab(val labelBn: String, val icon: ImageVector) {
    FILTERS("ফিল্টার", Icons.Default.AutoFixHigh),
    ADJUST("অ্যাডজাস্ট", Icons.Default.Tune),
    CAPTIONS("অটো ক্যাপশন", Icons.Default.Subtitles),
    EDIT("ট্রিম ও স্পিড", Icons.Default.ContentCut),
    RATIO_TEXT("রেশিও ও টেক্সট", Icons.Default.AspectRatio)
}

@OptIn(UnstableApi::class)
@Composable
fun ProEditorScreen(
    project: ProEditorProject,
    autoCaptionState: AutoCaptionState,
    exportState: ProExportState,
    recentExports: List<ExportedVideo>,
    onPickVideoUri: (Uri) -> Unit,
    onPickExistingExport: (ExportedVideo) -> Unit,
    onSelectColorPreset: (ColorGradePreset) -> Unit,
    onUpdateColorGrade: ((ColorGradeSettings) -> ColorGradeSettings) -> Unit,
    onUpdateTrim: (Long, Long) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onSelectAspectRatio: (EditorAspectRatio) -> Unit,
    onSelectCaptionLanguage: (CaptionLanguage) -> Unit,
    onGenerateAutoCaptions: () -> Unit,
    onSelectCaptionStyle: (CaptionAnimationStyle) -> Unit,
    onToggleCaptionsEnabled: (Boolean) -> Unit,
    onUpdateCaptionScale: (Float) -> Unit,
    onUpdateCaptionPositionY: (Float) -> Unit,
    onUpdateCaptionText: (String, String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onAddManualCaption: (Long) -> Unit,
    onUpdateCustomTextOverlay: ((EditorTextOverlay) -> EditorTextOverlay) -> Unit,
    onExport1080p: () -> Unit,
    onPreviewExport: (ExportedVideo) -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(ProEditorTab.FILTERS) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickVideoUri(uri)
        }
    }

    // Lock-free atomic state shared with GPU shader & CanvasOverlay for 60fps real-time preview
    val liveColorRef = remember { AtomicReference(project.colorGrade) }
    val liveOverlayRef = remember { AtomicReference(project.toOverlayConfig()) }
    liveColorRef.set(project.colorGrade)
    liveOverlayRef.set(project.toOverlayConfig())

    val sourceUriString = project.sourceVideo?.uriString
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(sourceUriString, project.aspectRatio) {
        if (sourceUriString == null) {
            exoPlayer.stop()
            isPlaying = false
            return@LaunchedEffect
        }
        val effects = buildList<Effect> {
            when (project.aspectRatio) {
                EditorAspectRatio.ORIGINAL -> add(Presentation.createForShortSide(720))
                EditorAspectRatio.PORTRAIT_9_16 -> add(
                    Presentation.createForWidthAndHeight(540, 960, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )
                EditorAspectRatio.LANDSCAPE_16_9 -> add(
                    Presentation.createForWidthAndHeight(960, 540, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )
                EditorAspectRatio.SQUARE_1_1 -> add(
                    Presentation.createForWidthAndHeight(720, 720, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )
                EditorAspectRatio.FEED_4_5 -> add(
                    Presentation.createForWidthAndHeight(720, 900, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                )
            }
            add(HdrColorGradeGlEffect(liveColorRef, alwaysKeepPipelineActive = true))
            add(OverlayEffect(listOf(CaptionCanvasOverlay(liveOverlayRef, baseOffsetMs = 0L))))
        }
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(sourceUriString)))
        exoPlayer.setVideoEffects(effects)
        exoPlayer.prepare()
        exoPlayer.seekTo(project.trimStartMs)
        exoPlayer.playWhenReady = true
        isPlaying = true
    }

    LaunchedEffect(project.playbackSpeed, project.volumeMultiplier) {
        exoPlayer.setPlaybackSpeed(project.playbackSpeed)
        exoPlayer.volume = project.volumeMultiplier.coerceIn(0f, 1f)
    }

    LaunchedEffect(sourceUriString, project.trimStartMs, project.trimEndMs) {
        while (sourceUriString != null) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPosMs = pos
            isPlaying = exoPlayer.isPlaying
            if (exoPlayer.isPlaying && project.trimEndMs > project.trimStartMs && pos >= project.trimEndMs) {
                exoPlayer.seekTo(project.trimStartMs)
            }
            delay(100L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Badge Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, CoralCut.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CoralCut.copy(alpha = 0.16f)
                ) {
                    Icon(
                        Icons.Default.HighQuality,
                        contentDescription = null,
                        tint = CoralCut,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pro এডিটর • Ultra HDR 4K & ক্যাপশন", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "এক-ক্লিক আল্ট্রা HDR CC, অটো অ্যানিমেটেড ক্যাপশন এবং সম্পূর্ণ ফ্রি 1080p HD এক্সপোর্ট",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Source Video Picker / Quick Recent Exports
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, SlateOutline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanTrack,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pro_editor_pick_video"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (project.sourceVideo == null) "গ্যালারি থেকে ভিডিও বাছুন" else "অন্য ভিডিও পাল্টান")
                }

                if (recentExports.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 6.dp)
                    ) {
                        items(recentExports.take(6), key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SlateSurfaceHigh,
                                border = BorderStroke(1.dp, SlateOutline),
                                modifier = Modifier
                                    .width(168.dp)
                                    .clickable { onPickExistingExport(item) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${formatSeconds(item.durationSec)} • ${item.exportType.labelBn}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanTrack,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val source = project.sourceVideo
        if (source != null) {
            // Live GPU Preview Viewport
            val previewRatio = when (project.aspectRatio) {
                EditorAspectRatio.ORIGINAL -> {
                    val w = source.width.coerceAtLeast(1).toFloat()
                    val h = source.height.coerceAtLeast(1).toFloat()
                    (w / h).coerceIn(0.56f, 1.85f)
                }
                EditorAspectRatio.PORTRAIT_9_16 -> 9f / 16f
                EditorAspectRatio.LANDSCAPE_16_9 -> 16f / 9f
                EditorAspectRatio.SQUARE_1_1 -> 1f
                EditorAspectRatio.FEED_4_5 -> 4f / 5f
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF060910)),
                border = BorderStroke(1.dp, SlateOutline),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .aspectRatio(previewRatio)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        useController = false
                                    }
                                },
                                update = { playerView ->
                                    playerView.player = exoPlayer
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "${project.colorGrade.preset.badgeText} • 1080p",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanTrack,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Transport Controls & Timeline Scrub
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (currentPosMs < project.trimStartMs || currentPosMs > project.trimEndMs) {
                                        exoPlayer.seekTo(project.trimStartMs)
                                    }
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "বিরতি" else "প্লে",
                                tint = CyanTrack
                            )
                        }
                        Slider(
                            value = currentPosMs.toFloat().coerceIn(0f, source.durationMs.coerceAtLeast(1L).toFloat()),
                            onValueChange = { pos ->
                                val target = pos.toLong()
                                currentPosMs = target
                                exoPlayer.seekTo(target)
                            },
                            valueRange = 0f..source.durationMs.coerceAtLeast(1L).toFloat(),
                            colors = SliderDefaults.colors(thumbColor = CyanTrack, activeTrackColor = CyanTrack),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatSeconds((currentPosMs / 1000L).toInt())}/${formatSeconds(source.durationSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // CapCut-Style Horizontal Tool Dock Tabs
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 6.dp)
            ) {
                items(ProEditorTab.entries, key = { it.name }) { tab ->
                    val selected = activeTab == tab
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) CyanTrack else SlateSurface,
                        border = BorderStroke(1.dp, if (selected) CyanTrack else SlateOutline),
                        modifier = Modifier
                            .clickable { activeTab = tab }
                            .testTag("pro_tab_${tab.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = null,
                                tint = if (selected) ObsidianBg else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tab.labelBn,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) ObsidianBg else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Active Tool Panel Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, SlateOutline),
                shape = RoundedCornerShape(20.dp)
            ) {
                Box(modifier = Modifier.padding(16.dp)) {
                    when (activeTab) {
                        ProEditorTab.FILTERS -> FiltersToolPanel(
                            currentSettings = project.colorGrade,
                            onSelectPreset = onSelectColorPreset
                        )
                        ProEditorTab.ADJUST -> AdjustToolPanel(
                            settings = project.colorGrade,
                            onUpdateGrade = onUpdateColorGrade,
                            onReset = { onSelectColorPreset(ColorGradePreset.NONE) }
                        )
                        ProEditorTab.CAPTIONS -> AutoCaptionsToolPanel(
                            project = project,
                            captionState = autoCaptionState,
                            currentPlayPositionMs = currentPosMs,
                            onSelectLanguage = onSelectCaptionLanguage,
                            onGenerateCaptions = onGenerateAutoCaptions,
                            onSelectStyle = onSelectCaptionStyle,
                            onToggleEnabled = onToggleCaptionsEnabled,
                            onUpdateScale = onUpdateCaptionScale,
                            onUpdatePositionY = onUpdateCaptionPositionY,
                            onUpdateCaptionText = onUpdateCaptionText,
                            onDeleteCaption = onDeleteCaption,
                            onAddManualCaption = onAddManualCaption,
                            onSeekToMs = { ms ->
                                currentPosMs = ms
                                exoPlayer.seekTo(ms)
                            }
                        )
                        ProEditorTab.EDIT -> TrimSpeedAudioPanel(
                            project = project,
                            currentPlayPositionMs = currentPosMs,
                            onUpdateTrim = onUpdateTrim,
                            onUpdateSpeed = onUpdateSpeed,
                            onUpdateVolume = onUpdateVolume
                        )
                        ProEditorTab.RATIO_TEXT -> RatioAndTextToolPanel(
                            project = project,
                            onSelectRatio = onSelectAspectRatio,
                            onUpdateTextOverlay = onUpdateCustomTextOverlay
                        )
                    }
                }
            }

            // Free 1080p Export Button
            Button(
                onClick = onExport1080p,
                enabled = exportState !is ProExportState.Exporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralCut,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("export_pro_1080p_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.HighQuality, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("ফ্রি 1080p Full HD ভিডিও এক্সপোর্ট ও সেভ করুন", style = MaterialTheme.typography.labelLarge)
            }

            if (exportState is ProExportState.Exporting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { exportState.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = CyanTrack
                    )
                    Text(
                        text = exportState.stageLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanTrack
                    )
                }
            }

            if (exportState is ProExportState.Error) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorRose.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = exportState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRose,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (exportState is ProExportState.Completed) {
                val exported = exportState.exportedVideo
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SuccessEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessEmerald)
                            Text(
                                "1080p HD ভিডিও গ্যালারিতে সেভ হয়েছে!",
                                style = MaterialTheme.typography.titleMedium,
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
