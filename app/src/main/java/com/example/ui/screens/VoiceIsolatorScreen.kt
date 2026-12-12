package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ExportedVideo
import com.example.model.VideoMetadata
import com.example.model.VoiceIsolationState
import com.example.model.VoiceIsolationStep
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatSeconds
import com.example.ui.components.shareExportedVideo
import com.example.ui.theme.AmberVoice
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.SuccessEmerald
import kotlin.math.sin

@Composable
fun VoiceIsolatorScreen(
    sourceVideo: VideoMetadata?,
    isolationState: VoiceIsolationState,
    recentExports: List<ExportedVideo>,
    onPickVideoUri: (Uri) -> Unit,
    onPickExistingExport: (ExportedVideo) -> Unit,
    onStartIsolation: () -> Unit,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Card with Audio Wave Visual
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, AmberVoice.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberVoice.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = AmberVoice,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Column {
                        Text("পিওর ভয়েস আইসোলেটর", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "সব ব্যাকগ্রাউন্ড মিউজিক, সাউন্ড ইফেক্ট ও নয়েজ রিমুভ করে শুধু ভয়েস রাখুন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                VoiceWaveformGraphic(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateSurfaceHigh
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = CyanTrack, modifier = Modifier.size(18.dp))
                        Text(
                            "১০০% ব্যাকগ্রাউন্ড রিমুভাল (কপিরাইট মিউজিক ঝুঁকিমুক্ত শুধু মানুষের কথা)",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanTrack
                        )
                    }
                }
            }
        }

        // Video Selection Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, SlateOutline),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("যে ভিডিওর ব্যাকগ্রাউন্ড সাউন্ড রিমুভ করবেন:", style = MaterialTheme.typography.titleMedium)

                Button(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberVoice,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("voice_pick_video_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("গ্যালারি থেকে ভিডিও বাছুন")
                }

                if (recentExports.isNotEmpty()) {
                    Text(
                        text = "অথবা আপনার তৈরি করা ক্লিপ থেকে বাছুন:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                                    .width(170.dp)
                                    .clickable { onPickExistingExport(item) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${formatSeconds(item.durationSec)} • ${item.exportType.labelBn}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberVoice,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (sourceVideo != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateSurfaceHigh,
                        border = BorderStroke(1.dp, AmberVoice.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                sourceVideo.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${formatSeconds(sourceVideo.durationSec)} • ${formatFileSize(sourceVideo.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberVoice
                            )
                        }
                    }

                    Button(
                        onClick = onStartIsolation,
                        enabled = isolationState !is VoiceIsolationState.Processing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("isolate_voice_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("সব ব্যাকগ্রাউন্ড রিমুভ করে শুধু ভয়েস রাখুন")
                    }
                }
            }
        }

        // Live 5-Step Pipeline Progress
        if (isolationState is VoiceIsolationState.Processing) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "প্রসেসিং চলছে (${isolationState.progressPercent}%)",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyanTrack
                    )
                    LinearProgressIndicator(
                        progress = { isolationState.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = AmberVoice
                    )
                    if (isolationState.detail.isNotBlank()) {
                        Text(
                            isolationState.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    VoiceIsolationStep.entries.forEach { step ->
                        val isDone = step.ordinal < isolationState.step.ordinal
                        val isCurrent = step == isolationState.step
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = when {
                                    isDone -> SuccessEmerald
                                    isCurrent -> AmberVoice
                                    else -> SlateOutline
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = step.labelBn,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isDone -> SuccessEmerald
                                    isCurrent -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        if (isolationState is VoiceIsolationState.Error) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ErrorRose.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRose)
                    Text(isolationState.message, style = MaterialTheme.typography.bodySmall, color = ErrorRose)
                }
            }
        }

        if (isolationState is VoiceIsolationState.Completed) {
            val exported = isolationState.exportedVideo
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
                        Column {
                            Text(
                                "ব্যাকগ্রাউন্ড সাউন্ড রিমুভ সম্পন্ন!",
                                style = MaterialTheme.typography.titleMedium,
                                color = SuccessEmerald
                            )
                            Text(
                                "এখন ভিডিওতে শুধু পরিষ্কার ভয়েস রয়েছে (গ্যালারিতে সেভ হয়েছে)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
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

@Composable
private fun VoiceWaveformGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val barCount = 44
        val step = size.width / barCount
        val centerY = size.height / 2f
        for (i in 0 until barCount) {
            val normalized = i.toFloat() / barCount
            val amp = (0.25f + 0.72f * kotlin.math.abs(sin(normalized * 11.5f))) * (size.height * 0.44f)
            val x = (i + 0.5f) * step
            val color = if (i % 3 == 0) CyanTrack else AmberVoice
            drawLine(
                color = color,
                start = Offset(x, centerY - amp),
                end = Offset(x, centerY + amp),
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
        }
    }
}
