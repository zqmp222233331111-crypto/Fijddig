package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DubLanguage
import com.example.model.DubRenderState
import com.example.model.DubScriptState
import com.example.model.DubVoiceType
import com.example.model.ExportedVideo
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

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun BengaliDubScreen(
    sourceVideo: VideoMetadata?,
    selectedLanguage: DubLanguage,
    customLanguage: String,
    scriptState: DubScriptState,
    renderState: DubRenderState,
    recentExports: List<ExportedVideo>,
    onPickVideoUri: (Uri) -> Unit,
    onPickExistingExport: (ExportedVideo) -> Unit,
    onSelectLanguage: (DubLanguage) -> Unit,
    onCustomLanguageChange: (String) -> Unit,
    onExtractScript: () -> Unit,
    onUpdateLineText: (String, String) -> Unit,
    onUpdateLineVoice: (String, DubVoiceType) -> Unit,
    onDeleteLine: (String) -> Unit,
    onRenderDubbedVideo: () -> Unit,
    onPreviewExport: (ExportedVideo) -> Unit
) {
    val context = LocalContext.current
    val activeLangLabel = if (selectedLanguage == DubLanguage.CUSTOM) {
        customLanguage.trim().ifBlank { "অন্য ভাষা" }
    } else {
        selectedLanguage.labelBn
    }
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
        // Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CyanTrack.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            Icons.Default.Translate,
                            contentDescription = null,
                            tint = CyanTrack,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Column {
                        Text("AI মাল্টি-ল্যাঙ্গুয়েজ ডাবিং", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "ইংলিশ, হিন্দি বা বাংলা যেকোনো ক্লিপকে ছেলে-মেয়ে আলাদা কণ্ঠে টাইমিং ঠিক রেখে আপনার পছন্দের ভাষায় ডাব করুন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateSurfaceHigh
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = AmberVoice, modifier = Modifier.size(18.dp))
                        Text(
                            "যেকোনো ভাষা অটো-ডিটেক্ট করে বাংলা, হিন্দি, ইংলিশ বা কাস্টম ভাষায় ডাবিং ভয়েস বসাবে",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberVoice
                        )
                    }
                }
            }
        }

        // Source Selection Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            border = BorderStroke(1.dp, SlateOutline),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("১. যে ক্লিপটি ডাব করবেন:", style = MaterialTheme.typography.titleMedium)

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
                        .height(50.dp)
                        .testTag("dub_pick_video_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("গ্যালারি থেকে ক্লিপ বাছুন")
                }

                if (recentExports.isNotEmpty()) {
                    Text(
                        text = "অথবা আপনার তৈরি করা শর্টস থেকে বাছুন:",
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
                                    .width(175.dp)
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
                                        color = CyanTrack,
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
                        border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.4f))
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
                                color = CyanTrack
                            )
                        }
                    }

                    Text(
                        text = "২. কোন ভাষায় ডাব করবেন বাছুন (ইংলিশ ↔ হিন্দি ↔ বাংলা):",
                        style = MaterialTheme.typography.titleSmall
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DubLanguage.entries.forEach { lang ->
                            val isSelected = selectedLanguage == lang
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.labelBn) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanTrack,
                                    selectedLabelColor = ObsidianBg
                                ),
                                modifier = Modifier.testTag("dub_language_chip_${lang.name}")
                            )
                        }
                    }

                    if (selectedLanguage == DubLanguage.CUSTOM) {
                        OutlinedTextField(
                            value = customLanguage,
                            onValueChange = onCustomLanguageChange,
                            label = { Text("পছন্দের ভাষার নাম লিখুন (যেমন: Urdu, Japanese, French)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_dub_language_input")
                        )
                    }

                    Button(
                        onClick = onExtractScript,
                        enabled = scriptState !is DubScriptState.Extracting && renderState !is DubRenderState.Rendering,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("extract_dub_script_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (scriptState is DubScriptState.Extracting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBg
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(scriptState.message, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("AI দিয়ে $activeLangLabel সংলাপ তৈরি করুন")
                        }
                    }
                }
            }
        }

        if (scriptState is DubScriptState.Error) {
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
                    Text(scriptState.message, style = MaterialTheme.typography.bodySmall, color = ErrorRose)
                }
            }
        }

        // Editable Timed Multi-Speaker Script Section
        if (scriptState is DubScriptState.Ready) {
            val lines = scriptState.lines
            if (lines.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Text(
                        text = "এই ক্লিপে কোনো স্পষ্ট কথাবার্তা (Dialogue) পাওয়া যায়নি।",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Text(
                    text = "৩. $activeLangLabel সংলাপ ও কণ্ঠ এডিট করুন (${lines.size}টি সংলাপ)",
                    style = MaterialTheme.typography.titleMedium
                )

                lines.forEach { line ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        border = BorderStroke(1.dp, SlateOutline),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CyanTrack.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${formatMillisLabel(line.startMs)} – ${formatMillisLabel(line.endMs)} • ${line.speakerLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanTrack,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteLine(line.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "সংলাপ মুছুন",
                                        tint = ErrorRose,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (line.originalText.isNotBlank()) {
                                Text(
                                    text = "মূল কথা: \"${line.originalText}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            OutlinedTextField(
                                value = line.translatedText,
                                onValueChange = { onUpdateLineText(line.id, it) },
                                label = { Text("$activeLangLabel সংলাপ") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "কণ্ঠ বাছুন (ছেলে / মেয়ে / বর্ণনাকারী):",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberVoice
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DubVoiceType.entries.forEach { voice ->
                                    val selected = line.voiceType == voice
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onUpdateLineVoice(line.id, voice) },
                                        label = { Text(voice.labelBn, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AmberVoice,
                                            selectedLabelColor = ObsidianBg
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onRenderDubbedVideo,
                    enabled = renderState !is DubRenderState.Rendering,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("render_dub_video_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("$activeLangLabel ডাবিং ভিডিও তৈরি ও সেভ করুন", style = MaterialTheme.typography.labelLarge)
                }

                if (renderState is DubRenderState.Rendering) {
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

                if (renderState is DubRenderState.Error) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ErrorRose.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = renderState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRose,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (renderState is DubRenderState.Completed) {
                    val exported = renderState.exportedVideo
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
                                    "$activeLangLabel ডাবিং সম্পন্ন ও গ্যালারিতে সেভ হয়েছে!",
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
}

private fun formatMillisLabel(ms: Long): String {
    val totalTenths = (ms.coerceAtLeast(0L) / 100L)
    val secs = totalTenths / 10L
    val tenths = totalTenths % 10L
    val mins = secs / 60L
    val remSecs = secs % 60L
    return String.format(java.util.Locale.US, "%02d:%02d.%d", mins, remSecs, tenths)
}
