package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.FolderVideoScanner
import com.example.media.LinkedFolderInfo
import com.example.media.ScannedVideoItem
import com.example.ui.theme.AmberVoice
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import kotlinx.coroutines.launch
import java.util.Locale

private class ChooserAnyAppPickerContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        val getContent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
        return Intent.createChooser(getContent, "অন্য ফাইল ম্যানেজার বা অ্যাপ দিয়ে ভিডিও বাছুন")
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}

private class InternalStorageRootDocumentContract : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).apply {
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    Uri.parse("content://com.android.externalstorage.documents/document/primary%3A")
                )
            }
        }
    }
}

private class VideoFolderTreeContract : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return super.createIntent(context, input).apply {
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPickerButtons(
    primaryLabel: String,
    primaryContainerColor: Color = CyanTrack,
    primaryContentColor: Color = ObsidianBg,
    primaryTestTag: String,
    onVideoPicked: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSourceSheet by remember { mutableStateOf(false) }
    var linkedFolders by remember { mutableStateOf<List<LinkedFolderInfo>>(emptyList()) }
    var scannedVideos by remember { mutableStateOf<List<ScannedVideoItem>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var scanNonce by remember { mutableIntStateOf(0) }

    fun refreshScannedFolders() {
        linkedFolders = FolderVideoScanner.getLinkedFolders(context)
        if (linkedFolders.isEmpty()) {
            scannedVideos = emptyList()
            isScanning = false
            return
        }
        isScanning = true
        scope.launch {
            scannedVideos = FolderVideoScanner.scanAllLinkedFolders(context)
            isScanning = false
        }
    }

    LaunchedEffect(showSourceSheet, scanNonce) {
        if (showSourceSheet) {
            refreshScannedFolders()
        }
    }

    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = VideoFolderTreeContract()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scanNonce++
            showSourceSheet = true
        }
    }

    val internalRootDocumentLauncher = rememberLauncherForActivityResult(
        contract = InternalStorageRootDocumentContract()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            showSourceSheet = false
            onVideoPicked(uri)
        }
    }

    val chooserLauncher = rememberLauncherForActivityResult(
        contract = ChooserAnyAppPickerContract()
    ) { uri ->
        if (uri != null) {
            showSourceSheet = false
            onVideoPicked(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            showSourceSheet = false
            onVideoPicked(uri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { showSourceSheet = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryContainerColor,
                contentColor = primaryContentColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag(primaryTestTag),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(primaryLabel)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val moviesInitial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies")
                    } else null
                    folderTreeLauncher.launch(moviesInitial)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("link_folder_scanner_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ফোল্ডার স্ক্যান", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = {
                    internalRootDocumentLauncher.launch(
                        arrayOf("video/*", "application/x-matroska", "application/mp4")
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("browse_storage_files_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ফাইল ব্রাউজ", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (showSourceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            sheetState = sheetState,
            containerColor = SlateSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ভিডিও বেছে নিন",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ফোনের লুকানো ফোল্ডার বা স্টোরেজ থেকে ভিডিও আনুন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { refreshScannedFolders() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "রিফ্রেশ", tint = CyanTrack)
                    }
                }

                // 1. In-App Folder Scanner (Bypasses Gallery / .nomedia / My Files "Videos" 0 B bug)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateSurfaceHigh,
                    border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = CyanTrack)
                            Text(
                                "১. অ্যাপের ভেতরে ফোল্ডার স্ক্যান করুন (সবচেয়ে সহজ)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanTrack
                            )
                        }
                        Text(
                            "গ্যালারি বা My Files-এ না দেখালে Movies, VidMate, Telegram, DCIM বা SD Card ফোল্ডারটি একবার লিংক করুন। নিচে 'Use this folder' কাজ না করলে যেকোনো ভেতরের ফোল্ডারে ঢুকে চাপুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val moviesInitial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies")
                                } else null
                                folderTreeLauncher.launch(moviesInitial)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sheet_add_folder_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanTrack,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (linkedFolders.isEmpty()) "ফোল্ডার লিংক ও স্ক্যান করুন"
                                else "আরও ফোল্ডার যোগ করুন"
                            )
                        }

                        if (linkedFolders.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(top = 2.dp)
                            ) {
                                items(linkedFolders, key = { it.treeUri.toString() }) { folder ->
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = SlateSurface,
                                        border = BorderStroke(1.dp, SlateOutline)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = folder.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        context.contentResolver.releasePersistableUriPermission(
                                                            folder.treeUri,
                                                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                        )
                                                    }
                                                    scanNonce++
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "ফোল্ডার সরান",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isScanning) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CyanTrack)
                                Text("ফোল্ডারের ভিডিও খোঁজা হচ্ছে...", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (scannedVideos.isNotEmpty()) {
                            Text(
                                text = "পাওয়া গেছে ${scannedVideos.size}টি ভিডিও (ট্যাপ করুন):",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanTrack
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(scannedVideos, key = { it.uri.toString() }) { item ->
                                    ScannedVideoRow(
                                        item = item,
                                        onClick = {
                                            showSourceSheet = false
                                            onVideoPicked(item.uri)
                                        }
                                    )
                                }
                            }
                        } else if (linkedFolders.isNotEmpty()) {
                            Text(
                                "লিংক করা ফোল্ডারে কোনো ভিডিও পাওয়া যায়নি। অন্য ফোল্ডার যোগ করুন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberVoice
                            )
                        }
                    }
                }

                // 2. Direct Pickers + Explicit warning against "Videos" chip in Files
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateSurfaceHigh,
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "২. সরাসরি ফোনের ফাইল বা অন্য অ্যাপ থেকে",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = AmberVoice,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "Files খুললে উপরের নীল 'Videos' বাটনে চাপ দেবেন না — সরাসরি Download / Movies ফোল্ডারে ঢুকুন!",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberVoice
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                internalRootDocumentLauncher.launch(
                                    arrayOf("video/*", "application/x-matroska", "application/mp4")
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sheet_open_files_root_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ফাইল ব্রাউজার খুলুন (Internal Storage)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { chooserLauncher.launch(Unit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheet_chooser_picker_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("অন্য অ্যাপ (Chooser)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("sheet_gallery_picker_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("গ্যালারি", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // 3. Always-works Share -> ClipCraft tip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, SlateOutline)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = CyanTrack)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "৩. কোথাও না পেলে সরাসরি Share করুন",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanTrack
                            )
                            Text(
                                "আপনার ফোনের My Files (Internal Storage), MX Player, VidMate বা Telegram-এ গিয়ে ভিডিও থেকে Share → ClipCraft চাপুন।",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedVideoRow(
    item: ScannedVideoItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(initialValue = null, item.uri) {
        value = FolderVideoScanner.loadVideoThumbnail(context, item.uri)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail!!.asImageBitmap(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = CyanTrack,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeMb = item.sizeBytes / (1024f * 1024f)
                Text(
                    text = String.format(Locale.US, "%s • %.1f MB", item.folderLabel, sizeMb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
