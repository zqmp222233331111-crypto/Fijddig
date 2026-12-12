package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AutoCaptionState
import com.example.model.CaptionAnimationStyle
import com.example.model.CaptionLanguage
import com.example.model.ColorGradePreset
import com.example.model.ColorGradeSettings
import com.example.model.EditorAspectRatio
import com.example.model.EditorTextOverlay
import com.example.model.OverlayTextColor
import com.example.model.ProEditorProject
import com.example.ui.theme.AmberVoice
import com.example.ui.theme.CoralCut
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import kotlin.math.roundToInt

@Composable
fun FiltersToolPanel(
    currentSettings: ColorGradeSettings,
    onSelectPreset: (ColorGradePreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "এক-ক্লিক আল্ট্রা HDR CC ও ৪কে কালার গ্রেডিং:",
            style = MaterialTheme.typography.titleSmall
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 6.dp)
        ) {
            items(ColorGradePreset.entries, key = { it.name }) { preset ->
                val selected = currentSettings.preset == preset
                val accent = Color(preset.previewColorHex)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) accent.copy(alpha = 0.22f) else SlateSurfaceHigh,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else SlateOutline),
                    modifier = Modifier
                        .width(126.dp)
                        .clickable { onSelectPreset(preset) }
                        .testTag("filter_preset_${preset.name}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accent.copy(alpha = 0.90f),
                                            Color(0xFF0F172A),
                                            accent.copy(alpha = 0.45f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = preset.labelBn,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SlateSurfaceHigh,
            border = BorderStroke(1.dp, SlateOutline)
        ) {
            Text(
                text = "${currentSettings.preset.labelBn}: ${currentSettings.preset.descriptionBn}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
fun AdjustToolPanel(
    settings: ColorGradeSettings,
    onUpdateGrade: ((ColorGradeSettings) -> ColorGradeSettings) -> Unit,
    onReset: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("কাস্টম HDR ও ৪কে কালার অ্যাডজাস্ট", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(onClick = onReset, modifier = Modifier.height(36.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("রিসেট", style = MaterialTheme.typography.labelSmall)
            }
        }

        CcSliderRow(
            label = "4K Sharpness / Clarity",
            value = settings.sharpness,
            valueRange = 0f..1.5f,
            displayValue = "${(settings.sharpness * 100).roundToInt()}%",
            accent = CyanTrack
        ) { v -> onUpdateGrade { it.copy(sharpness = v) } }

        CcSliderRow(
            label = "HDR Depth (হাইলাইট ও শ্যাডো)",
            value = settings.hdrDepth,
            valueRange = 0f..1.5f,
            displayValue = "${(settings.hdrDepth * 100).roundToInt()}%",
            accent = AmberVoice
        ) { v -> onUpdateGrade { it.copy(hdrDepth = v) } }

        CcSliderRow(
            label = "Blue / Teal Tone",
            value = settings.blueTealTone,
            valueRange = 0f..1f,
            displayValue = "${(settings.blueTealTone * 100).roundToInt()}%",
            accent = Color(0xFF38BDF8)
        ) { v -> onUpdateGrade { it.copy(blueTealTone = v) } }

        CcSliderRow(
            label = "Red Pop & Glow Bloom",
            value = settings.crimsonGlow,
            valueRange = 0f..1f,
            displayValue = "${(settings.crimsonGlow * 100).roundToInt()}%",
            accent = CoralCut
        ) { v -> onUpdateGrade { it.copy(crimsonGlow = v) } }

        CcSliderRow(
            label = "Brightness (আলো)",
            value = settings.brightness,
            valueRange = -0.4f..0.4f,
            displayValue = "${(settings.brightness * 100).roundToInt()}%",
            accent = CyanTrack
        ) { v -> onUpdateGrade { it.copy(brightness = v) } }

        CcSliderRow(
            label = "Contrast (কনট্রাস্ট)",
            value = settings.contrast,
            valueRange = -0.4f..0.8f,
            displayValue = "${(settings.contrast * 100).roundToInt()}%",
            accent = AmberVoice
        ) { v -> onUpdateGrade { it.copy(contrast = v) } }

        CcSliderRow(
            label = "Saturation (রঙের গাঢ়ত্ব)",
            value = settings.saturation,
            valueRange = -0.8f..1.0f,
            displayValue = "${(settings.saturation * 100).roundToInt()}%",
            accent = CoralCut
        ) { v -> onUpdateGrade { it.copy(saturation = v) } }

        CcSliderRow(
            label = "Vignette (ধারে ডার্ক)",
            value = settings.vignette,
            valueRange = 0f..0.8f,
            displayValue = "${(settings.vignette * 100).roundToInt()}%",
            accent = Color(0xFF94A3B8)
        ) { v -> onUpdateGrade { it.copy(vignette = v) } }
    }
}

@Composable
private fun CcSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(displayValue, style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoCaptionsToolPanel(
    project: ProEditorProject,
    captionState: AutoCaptionState,
    currentPlayPositionMs: Long,
    onSelectLanguage: (CaptionLanguage) -> Unit,
    onGenerateCaptions: () -> Unit,
    onSelectStyle: (CaptionAnimationStyle) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateScale: (Float) -> Unit,
    onUpdatePositionY: (Float) -> Unit,
    onUpdateCaptionText: (String, String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onAddManualCaption: (Long) -> Unit,
    onSeekToMs: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("অটোমেটিক ক্যাপশন ও অ্যানিমেশন", style = MaterialTheme.typography.titleSmall)
                Text(
                    "ভিডিওর কথা শুনে অটো সাবটাইটেল তৈরি হবে",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = project.captionsEnabled,
                onCheckedChange = onToggleEnabled
            )
        }

        Text("ক্যাপশনের ভাষা বাছুন:", style = MaterialTheme.typography.labelMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CaptionLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = project.captionLanguage == lang,
                    onClick = { onSelectLanguage(lang) },
                    label = { Text(lang.labelBn, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanTrack,
                        selectedLabelColor = ObsidianBg
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onGenerateCaptions,
                enabled = captionState !is AutoCaptionState.Generating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanTrack,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("generate_auto_captions_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (captionState is AutoCaptionState.Generating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ObsidianBg
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("তৈরি হচ্ছে...", maxLines = 1)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI অটো ক্যাপশন")
                }
            }
            OutlinedButton(
                onClick = { onAddManualCaption(currentPlayPositionMs) },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("নিজে লিখুন")
            }
        }

        if (captionState is AutoCaptionState.Error) {
            Text(
                text = captionState.message,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorRose
            )
        }

        Text("সাবটাইটেল অ্যানিমেশন ও ইফেক্ট (৮টি স্টাইল):", style = MaterialTheme.typography.labelMedium)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 6.dp)
        ) {
            items(CaptionAnimationStyle.entries, key = { it.name }) { style ->
                val selected = project.captionStyle == style
                val accent = Color(style.previewAccentHex)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) accent.copy(alpha = 0.2f) else SlateSurfaceHigh,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else SlateOutline),
                    modifier = Modifier
                        .width(134.dp)
                        .clickable { onSelectStyle(style) }
                        .testTag("caption_style_${style.name}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = style.tagText,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = style.labelBn,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        CcSliderRow(
            label = "ক্যাপশন সাইজ",
            value = project.captionScale,
            valueRange = 0.7f..1.4f,
            displayValue = "${(project.captionScale * 100).roundToInt()}%",
            accent = AmberVoice,
            onValueChange = onUpdateScale
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val positions = listOf("উপরে" to 0.18f, "মাঝে" to 0.50f, "নিচে" to 0.78f)
            positions.forEach { (label, pos) ->
                val selected = kotlin.math.abs(project.captionPositionY - pos) < 0.08f
                FilterChip(
                    selected = selected,
                    onClick = { onUpdatePositionY(pos) },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (project.captions.isNotEmpty()) {
            Text(
                text = "ক্যাপশন টাইমলাইন (${project.captions.size}টি):",
                style = MaterialTheme.typography.labelMedium
            )
            project.captions.forEach { cap ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurfaceHigh),
                    border = BorderStroke(1.dp, SlateOutline),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = CyanTrack.copy(alpha = 0.16f),
                                modifier = Modifier.clickable { onSeekToMs(cap.startMs) }
                            ) {
                                Text(
                                    text = "${formatMillisShort(cap.startMs)} – ${formatMillisShort(cap.endMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanTrack,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteCaption(cap.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "মুছুন",
                                    tint = ErrorRose,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = cap.text,
                            onValueChange = { onUpdateCaptionText(cap.id, it) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrimSpeedAudioPanel(
    project: ProEditorProject,
    currentPlayPositionMs: Long,
    onUpdateTrim: (Long, Long) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onUpdateVolume: (Float) -> Unit
) {
    val maxDur = (project.sourceVideo?.durationMs ?: 10_000L).coerceAtLeast(1_000L).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "ট্রিম (কাটা): ${formatMillisShort(project.trimStartMs)} – ${formatMillisShort(project.trimEndMs)}",
            style = MaterialTheme.typography.titleSmall
        )
        RangeSlider(
            value = project.trimStartMs.toFloat()..project.trimEndMs.toFloat().coerceAtLeast(project.trimStartMs + 500f),
            onValueChange = { range ->
                onUpdateTrim(range.start.toLong(), range.endInclusive.toLong())
            },
            valueRange = 0f..maxDur
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onUpdateTrim(currentPlayPositionMs, project.trimEndMs) },
                modifier = Modifier.weight(1f)
            ) {
                Text("এখান থেকে শুরু", maxLines = 1)
            }
            OutlinedButton(
                onClick = { onUpdateTrim(project.trimStartMs, currentPlayPositionMs) },
                modifier = Modifier.weight(1f)
            ) {
                Text("এখানে শেষ", maxLines = 1)
            }
        }

        Text("ভিডিও স্পিড (Slow-Mo / Fast):", style = MaterialTheme.typography.titleSmall)
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            speeds.forEach { sp ->
                val selected = kotlin.math.abs(project.playbackSpeed - sp) < 0.05f
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSpeed(sp) },
                    label = { Text("${sp}x") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberVoice,
                        selectedLabelColor = ObsidianBg
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    if (project.volumeMultiplier <= 0.01f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = null,
                    tint = CyanTrack,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (project.volumeMultiplier <= 0.01f) "ভলিউম: মিউট (0%)"
                    else "ভলিউম: ${(project.volumeMultiplier * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            OutlinedButton(
                onClick = {
                    onUpdateVolume(if (project.volumeMultiplier <= 0.01f) 1.0f else 0f)
                },
                modifier = Modifier.height(34.dp)
            ) {
                Text(if (project.volumeMultiplier <= 0.01f) "আনমিউট" else "মিউট", style = MaterialTheme.typography.labelSmall)
            }
        }
        Slider(
            value = project.volumeMultiplier,
            onValueChange = onUpdateVolume,
            valueRange = 0f..1.5f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatioAndTextToolPanel(
    project: ProEditorProject,
    onSelectRatio: (EditorAspectRatio) -> Unit,
    onUpdateTextOverlay: ((EditorTextOverlay) -> EditorTextOverlay) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ফ্রেম রেশিও (সবগুলো 1080p HD এক্সপোর্ট):", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorAspectRatio.entries.forEach { ratio ->
                FilterChip(
                    selected = project.aspectRatio == ratio,
                    onClick = { onSelectRatio(ratio) },
                    label = { Text(ratio.labelBn) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanTrack,
                        selectedLabelColor = ObsidianBg
                    )
                )
            }
        }

        Text("কাস্টম টাইটেল / ওয়াটারমার্ক টেক্সট:", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = project.customTextOverlay.text,
            onValueChange = { txt -> onUpdateTextOverlay { it.copy(text = txt) } },
            label = { Text("ভিডিওর ওপর কোনো লেখা বা চ্যানেলের নাম লিখুন") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("টেক্সট কালার:", style = MaterialTheme.typography.labelMedium)
            OverlayTextColor.entries.forEach { c ->
                val selected = project.customTextOverlay.color == c
                Surface(
                    shape = CircleShape,
                    color = Color(c.argb),
                    border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) CyanTrack else SlateOutline),
                    modifier = Modifier
                        .size(30.dp)
                        .clickable { onUpdateTextOverlay { it.copy(color = c) } }
                ) {}
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val positions = listOf("উপরে" to 0.14f, "মাঝে" to 0.50f, "নিচে" to 0.86f)
            positions.forEach { (label, pos) ->
                val selected = kotlin.math.abs(project.customTextOverlay.positionYNormalized - pos) < 0.08f
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateTextOverlay { it.copy(positionYNormalized = pos) } },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun formatMillisShort(ms: Long): String {
    val totalTenths = (ms.coerceAtLeast(0L) / 100L)
    val secs = totalTenths / 10L
    val tenths = totalTenths % 10L
    val mins = secs / 60L
    val remSecs = secs % 60L
    return String.format(java.util.Locale.US, "%02d:%02d.%d", mins, remSecs, tenths)
}
