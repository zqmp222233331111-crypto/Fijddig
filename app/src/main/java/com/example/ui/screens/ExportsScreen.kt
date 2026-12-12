package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ExportType
import com.example.model.ExportedVideo
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatSeconds
import com.example.ui.components.shareExportedVideo
import com.example.ui.theme.AmberVoice
import com.example.ui.theme.CoralCut
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface

@Composable
fun ExportsScreen(
    exports: List<ExportedVideo>,
    onPlay: (ExportedVideo) -> Unit,
    onSendToProEditor: (ExportedVideo) -> Unit,
    onSendToVoiceIsolator: (ExportedVideo) -> Unit,
    onSendToBengaliDub: (ExportedVideo) -> Unit,
    onDelete: (ExportedVideo) -> Unit
) {
    val context = LocalContext.current

    if (exports.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = CyanTrack,
                        modifier = Modifier
                            .padding(20.dp)
                            .size(40.dp)
                    )
                }
                Text("এখনো কোনো ক্লিপ রেন্ডার করা হয়নি", style = MaterialTheme.typography.titleLarge)
                Text(
                    "স্মার্ট শর্টস, ভয়েস রিমুভার বা AI ডাবিং থেকে ভিডিও তৈরি করলে এখানে দেখতে ও শেয়ার করতে পারবেন।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(exports, key = { it.id }) { item ->
            val accent = when (item.exportType) {
                ExportType.SHORTS_CUT -> CoralCut
                ExportType.VOICE_ISOLATED -> AmberVoice
                ExportType.AI_DUBBED -> CyanTrack
                ExportType.PRO_EDIT -> CoralCut
            }
            val icon = when (item.exportType) {
                ExportType.SHORTS_CUT -> Icons.Default.ContentCut
                ExportType.VOICE_ISOLATED -> Icons.Default.GraphicEq
                ExportType.AI_DUBBED -> Icons.Default.Translate
                ExportType.PRO_EDIT -> Icons.Default.AutoFixHigh
            }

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
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.exportType.labelBn} • ${formatSeconds(item.durationSec)} • ${formatFileSize(item.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                        IconButton(onClick = { onDelete(item) }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "মুছুন",
                                tint = ErrorRose
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onPlay(item) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("প্লে")
                        }
                        Button(
                            onClick = { shareExportedVideo(context, item) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("শেয়ার")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendToProEditor(item) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HDR এডিট", maxLines = 1)
                        }
                        if (item.exportType == ExportType.SHORTS_CUT) {
                            OutlinedButton(
                                onClick = { onSendToVoiceIsolator(item) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ভয়েস ক্লিন", maxLines = 1)
                            }
                        }
                        if (item.exportType != ExportType.AI_DUBBED) {
                            OutlinedButton(
                                onClick = { onSendToBengaliDub(item) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("AI ডাবিং", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
