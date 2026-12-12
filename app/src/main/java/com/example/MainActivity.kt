package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.ui.components.ApiSettingsDialog
import com.example.ui.components.VideoPlayerModal
import com.example.ui.screens.ApiSetupScreen
import com.example.ui.screens.BengaliDubScreen
import com.example.ui.screens.ExportsScreen
import com.example.ui.screens.ProEditorScreen
import com.example.ui.screens.ShortsStudioScreen
import com.example.ui.screens.VoiceIsolatorScreen
import com.example.ui.theme.ClipCraftTheme
import com.example.ui.theme.CyanTrack
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh

const val ROUTE_SHORTS_STUDIO = "shorts_studio"
const val ROUTE_PRO_EDITOR = "pro_editor"
const val ROUTE_VOICE_ISOLATOR = "voice_isolator"
const val ROUTE_BENGALI_DUB = "bengali_dub"
const val ROUTE_EXPORTS = "exports"

private data class StudioDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE setContent / ViewModels
        configureAppCheck(this, intent)

        mainViewModel = ViewModelProvider(this)[MainViewModel::class.java]
        extractSharedVideoUri(intent)?.let { uri ->
            mainViewModel.handleIncomingSharedVideo(uri)
        }

        enableEdgeToEdge()
        setContent {
            ClipCraftTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBg
                ) {
                    ClipCraftApp(viewModel = mainViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedVideoUri(intent)?.let { uri ->
            mainViewModel.handleIncomingSharedVideo(uri)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSharedVideoUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        return streamUri ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipCraftApp(
    viewModel: MainViewModel = viewModel()
) {
    val tokenGate by viewModel.tokenGateState.collectAsStateWithLifecycle()
    val replicateToken by viewModel.replicateToken.collectAsStateWithLifecycle()

    when (tokenGate) {
        TokenGateState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CyanTrack)
            }
        }

        TokenGateState.NeedsSetup -> {
            ApiSetupScreen(
                onSaveToken = { token -> viewModel.saveReplicateToken(token) }
            )
        }

        is TokenGateState.Ready -> {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_SHORTS_STUDIO

            val shortsSource by viewModel.shortsSource.collectAsStateWithLifecycle()
            val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
            val urlLoadingProgress by viewModel.urlLoadingProgress.collectAsStateWithLifecycle()
            val urlError by viewModel.urlError.collectAsStateWithLifecycle()
            val aiState by viewModel.aiState.collectAsStateWithLifecycle()
            val clips by viewModel.clips.collectAsStateWithLifecycle()
            val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
            val selectedShotId by viewModel.selectedShotId.collectAsStateWithLifecycle()
            val isolateVoiceOnExport by viewModel.isolateVoiceOnExport.collectAsStateWithLifecycle()
            val renderState by viewModel.renderState.collectAsStateWithLifecycle()

            val voiceSource by viewModel.voiceSource.collectAsStateWithLifecycle()
            val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

            val dubSource by viewModel.dubSource.collectAsStateWithLifecycle()
            val selectedDubLanguage by viewModel.selectedDubLanguage.collectAsStateWithLifecycle()
            val customDubLanguage by viewModel.customDubLanguage.collectAsStateWithLifecycle()
            val dubScriptState by viewModel.dubScriptState.collectAsStateWithLifecycle()
            val dubRenderState by viewModel.dubRenderState.collectAsStateWithLifecycle()

            val proProject by viewModel.proProject.collectAsStateWithLifecycle()
            val autoCaptionState by viewModel.autoCaptionState.collectAsStateWithLifecycle()
            val proExportState by viewModel.proExportState.collectAsStateWithLifecycle()

            val exports by viewModel.exportedVideos.collectAsStateWithLifecycle()
            val previewVideo by viewModel.previewVideo.collectAsStateWithLifecycle()
            val sharedImportStatus by viewModel.sharedImportStatus.collectAsStateWithLifecycle()
            val sharedVideoMeta by viewModel.sharedVideoMeta.collectAsStateWithLifecycle()

            var showApiDialog by remember { mutableStateOf(false) }

            val destinations = remember {
                listOf(
                    StudioDestination(
                        route = ROUTE_SHORTS_STUDIO,
                        label = "শর্টস",
                        selectedIcon = Icons.Filled.ContentCut,
                        unselectedIcon = Icons.Outlined.ContentCut
                    ),
                    StudioDestination(
                        route = ROUTE_PRO_EDITOR,
                        label = "এডিটর",
                        selectedIcon = Icons.Filled.AutoFixHigh,
                        unselectedIcon = Icons.Outlined.AutoFixHigh
                    ),
                    StudioDestination(
                        route = ROUTE_VOICE_ISOLATOR,
                        label = "ভয়েস",
                        selectedIcon = Icons.Filled.GraphicEq,
                        unselectedIcon = Icons.Outlined.GraphicEq
                    ),
                    StudioDestination(
                        route = ROUTE_BENGALI_DUB,
                        label = "ডাবিং",
                        selectedIcon = Icons.Filled.Translate,
                        unselectedIcon = Icons.Outlined.Translate
                    ),
                    StudioDestination(
                        route = ROUTE_EXPORTS,
                        label = "ক্লিপ",
                        selectedIcon = Icons.Filled.VideoLibrary,
                        unselectedIcon = Icons.Outlined.VideoLibrary
                    )
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = ObsidianBg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = SlateSurface
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_clipcraft_logo_1797073200683),
                                        contentDescription = "ClipCraft লোগো",
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Text(
                                        text = "ClipCraft",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showApiDialog = true },
                                    modifier = Modifier.testTag("open_api_settings_button")
                                ) {
                                    Icon(
                                        Icons.Default.Key,
                                        contentDescription = "API Key সেটিংস",
                                        tint = CyanTrack
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                containerColor = SlateSurface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                destinations.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            if (dest.route == ROUTE_EXPORTS && exports.isNotEmpty()) {
                                                BadgedBox(badge = { Badge { Text("${exports.size}") } }) {
                                                    Icon(
                                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = dest.label
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            NavigationRail(containerColor = SlateSurface) {
                                destinations.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) }
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (sharedImportStatus != null || sharedVideoMeta != null) {
                                Surface(
                                    color = SlateSurfaceHigh,
                                    border = BorderStroke(1.dp, CyanTrack.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = sharedImportStatus
                                                    ?: "শেয়ার করা ভিডিও রেডি: ${sharedVideoMeta?.displayName.orEmpty()}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyanTrack,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = viewModel::dismissSharedBanner,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "বন্ধ করুন",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (sharedVideoMeta != null) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(
                                                    ROUTE_PRO_EDITOR to "এডিটর",
                                                    ROUTE_SHORTS_STUDIO to "শর্টস",
                                                    ROUTE_BENGALI_DUB to "ডাবিং",
                                                    ROUTE_VOICE_ISOLATOR to "ভয়েস"
                                                ).forEach { (route, title) ->
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.dismissSharedBanner()
                                                            navController.navigate(route) {
                                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        }
                                                    ) {
                                                        Text(title)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = ROUTE_SHORTS_STUDIO,
                                    modifier = Modifier.widthIn(max = 720.dp)
                                ) {
                                composable(ROUTE_SHORTS_STUDIO) {
                                    ShortsStudioScreen(
                                        sourceVideo = shortsSource,
                                        urlInput = urlInput,
                                        urlLoadingProgress = urlLoadingProgress,
                                        urlError = urlError,
                                        aiState = aiState,
                                        clips = clips,
                                        selectedClipId = selectedClipId,
                                        selectedShotId = selectedShotId,
                                        isolateVoiceOnExport = isolateVoiceOnExport,
                                        renderState = renderState,
                                        onUrlChange = viewModel::updateUrlInput,
                                        onLoadUrl = viewModel::loadShortsSourceFromUrl,
                                        onPickVideoUri = viewModel::loadShortsSourceFromUri,
                                        onAnalyzeWithGemini = viewModel::analyzeWithGemini,
                                        onSelectClip = viewModel::selectClip,
                                        onSelectShot = viewModel::selectShot,
                                        onShiftClipWindow = viewModel::shiftSelectedClipWindow,
                                        onUpdateShotFocus = viewModel::updateShotFocusRegion,
                                        onSplitShot = viewModel::splitShot,
                                        onDeleteShot = viewModel::deleteShot,
                                        onToggleIsolateVoiceOnExport = viewModel::toggleIsolateVoiceOnExport,
                                        onRenderShort = viewModel::renderSelectedShort,
                                        onPreviewExport = viewModel::setPreviewVideo
                                    )
                                }
                                composable(ROUTE_PRO_EDITOR) {
                                    ProEditorScreen(
                                        project = proProject,
                                        autoCaptionState = autoCaptionState,
                                        exportState = proExportState,
                                        recentExports = exports,
                                        onPickVideoUri = viewModel::loadProEditorSourceFromUri,
                                        onPickExistingExport = viewModel::loadProEditorSourceFromExport,
                                        onSelectColorPreset = viewModel::selectColorPreset,
                                        onUpdateColorGrade = viewModel::updateColorGrade,
                                        onUpdateTrim = viewModel::updateProTrim,
                                        onUpdateSpeed = viewModel::updateProSpeed,
                                        onUpdateVolume = viewModel::updateProVolume,
                                        onSelectAspectRatio = viewModel::updateProAspectRatio,
                                        onSelectCaptionLanguage = viewModel::updateCaptionLanguage,
                                        onGenerateAutoCaptions = viewModel::generateAutoCaptions,
                                        onSelectCaptionStyle = viewModel::updateCaptionStyle,
                                        onToggleCaptionsEnabled = viewModel::toggleCaptionsEnabled,
                                        onUpdateCaptionScale = viewModel::updateCaptionScale,
                                        onUpdateCaptionPositionY = viewModel::updateCaptionPositionY,
                                        onUpdateCaptionText = viewModel::updateCaptionText,
                                        onDeleteCaption = viewModel::deleteCaptionItem,
                                        onAddManualCaption = viewModel::addManualCaption,
                                        onUpdateCustomTextOverlay = viewModel::updateCustomTextOverlay,
                                        onExport1080p = viewModel::exportProVideo1080p,
                                        onPreviewExport = viewModel::setPreviewVideo
                                    )
                                }
                                composable(ROUTE_VOICE_ISOLATOR) {
                                    VoiceIsolatorScreen(
                                        sourceVideo = voiceSource,
                                        isolationState = voiceState,
                                        recentExports = exports,
                                        onPickVideoUri = viewModel::loadVoiceSourceFromUri,
                                        onPickExistingExport = viewModel::loadVoiceSourceFromExport,
                                        onStartIsolation = viewModel::startPureVoiceIsolation,
                                        onPreviewExport = viewModel::setPreviewVideo
                                    )
                                }
                                composable(ROUTE_BENGALI_DUB) {
                                    BengaliDubScreen(
                                        sourceVideo = dubSource,
                                        selectedLanguage = selectedDubLanguage,
                                        customLanguage = customDubLanguage,
                                        scriptState = dubScriptState,
                                        renderState = dubRenderState,
                                        recentExports = exports,
                                        onPickVideoUri = viewModel::loadDubSourceFromUri,
                                        onPickExistingExport = viewModel::loadDubSourceFromExport,
                                        onSelectLanguage = viewModel::selectDubLanguage,
                                        onCustomLanguageChange = viewModel::updateCustomDubLanguage,
                                        onExtractScript = viewModel::extractDubScript,
                                        onUpdateLineText = viewModel::updateDubLineText,
                                        onUpdateLineVoice = viewModel::updateDubLineVoice,
                                        onDeleteLine = viewModel::deleteDubLine,
                                        onRenderDubbedVideo = viewModel::renderDubbedVideo,
                                        onPreviewExport = viewModel::setPreviewVideo
                                    )
                                }
                                composable(ROUTE_EXPORTS) {
                                    ExportsScreen(
                                        exports = exports,
                                        onPlay = viewModel::setPreviewVideo,
                                        onSendToProEditor = { exported ->
                                            viewModel.loadProEditorSourceFromExport(exported)
                                            navController.navigate(ROUTE_PRO_EDITOR) {
                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onSendToVoiceIsolator = { exported ->
                                            viewModel.loadVoiceSourceFromExport(exported)
                                            navController.navigate(ROUTE_VOICE_ISOLATOR) {
                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onSendToBengaliDub = { exported ->
                                            viewModel.loadDubSourceFromExport(exported)
                                            navController.navigate(ROUTE_BENGALI_DUB) {
                                                popUpTo(ROUTE_SHORTS_STUDIO) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onDelete = viewModel::deleteExport
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            previewVideo?.let { video ->
                VideoPlayerModal(
                    video = video,
                    onDismiss = { viewModel.setPreviewVideo(null) }
                )
            }

            if (showApiDialog) {
                ApiSettingsDialog(
                    currentToken = replicateToken,
                    onSaveToken = { token -> viewModel.saveReplicateToken(token) },
                    onDismiss = { showApiDialog = false }
                )
            }
        }
    }
}
