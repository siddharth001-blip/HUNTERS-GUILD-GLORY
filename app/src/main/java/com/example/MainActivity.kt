package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bot.BotRuntimeStatus
import com.example.bot.EngineSnapshot
import com.example.bot.GuildJoinState
import com.example.bot.LogLevel
import com.example.ui.CommandScreen
import com.example.ui.ConsoleScreen
import com.example.ui.GloryViewModel
import com.example.ui.HackerParticlesBackground
import com.example.ui.MainTab
import com.example.ui.SquadsScreen
import com.example.ui.theme.BorderGlow
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CrimsonStopContainer
import com.example.ui.theme.GloryBotTheme
import com.example.ui.theme.GloryOrange
import com.example.ui.theme.GloryOrangeContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintLive
import com.example.ui.theme.MintLiveContainer
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.MoltenGoldContainer
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StartGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSquad
import com.example.ui.theme.VioletSquadContainer
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GloryBotTheme {
                GloryBotApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GloryBotApp(viewModel: GloryViewModel = viewModel()) {
    val state by viewModel.engineState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val logFilter by viewModel.logFilter.collectAsStateWithLifecycle()
    val autoScroll by viewModel.autoScrollLogs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOverlayPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshOverlayPermission()
    }

    val requestSystemOverlay = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        overlayPermissionLauncher.launch(intent)
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        if (!state.isRunning) {
            viewModel.toggleEngine()
        }
    }

    val handleStartEngine = {
        if (!state.isRunning) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.toggleEngine()
                } else {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                viewModel.toggleEngine()
            }
        }
    }

    val handleStopEngine = {
        if (state.isRunning) {
            viewModel.toggleEngine()
        }
    }

    val handleMasterToggle = {
        if (state.isRunning) {
            handleStopEngine()
        } else {
            handleStartEngine()
        }
    }

    val handleFloatingToggle: (Boolean) -> Unit = { enable ->
        viewModel.toggleFloatingOverlay(enable)
        if (enable && !Settings.canDrawOverlays(context)) {
            requestSystemOverlay()
        }
    }

    if (selectedTab != MainTab.COMMAND) {
        BackHandler { viewModel.selectTab(MainTab.COMMAND) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        HackerParticlesBackground(
            isRunning = state.isRunning,
            modifier = Modifier.fillMaxSize(),
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = stringResource(R.string.brand_header),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        // Aura Music ON/OFF Button
                        IconButton(
                            onClick = { viewModel.toggleMusic(!state.config.musicEnabled) },
                            modifier = Modifier.testTag("music_toggle_button"),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (state.config.musicEnabled) GloryOrangeContainer else CarbonElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.config.musicEnabled) GloryOrange else BorderGlow,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (state.config.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                                    contentDescription = stringResource(R.string.btn_music_toggle),
                                    tint = if (state.config.musicEnabled) MoltenGold else TextSecondary,
                                    modifier = Modifier.padding(6.dp).size(19.dp),
                                )
                            }
                        }

                        // Floating Control IconButton right beside the header title
                        IconButton(
                            onClick = { handleFloatingToggle(!state.config.floatingEnabled) },
                            modifier = Modifier.testTag("floating_toggle_button"),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (state.config.floatingEnabled) GloryOrangeContainer else CarbonElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.config.floatingEnabled) GloryOrange else BorderGlow,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FilterCenterFocus,
                                    contentDescription = stringResource(R.string.btn_floating_toggle),
                                    tint = if (state.config.floatingEnabled) NeonCyan else TextSecondary,
                                    modifier = Modifier.padding(6.dp).size(19.dp),
                                )
                            }
                        }

                        Surface(
                            color = if (state.isRunning) MintLiveContainer else CarbonElevated,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(
                                1.dp,
                                if (state.isRunning) MintLive.copy(alpha = 0.7f) else GloryOrange.copy(alpha = 0.65f),
                            ),
                            modifier = Modifier.padding(end = 10.dp),
                        ) {
                            Text(
                                text = if (state.isRunning) "+${state.sessionGlory}" else "FREE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isRunning) MintLive else MoltenGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = CarbonSurface.copy(alpha = 0.94f),
                        titleContentColor = TextPrimary,
                    ),
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = CarbonSurface.copy(alpha = 0.95f),
                        contentColor = TextPrimary,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = selected, botCount = state.bots.size) },
                                label = { Text(tabLabel(tab)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = GloryOrange,
                                    selectedTextColor = MoltenGold,
                                    indicatorColor = GloryOrangeContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = CarbonSurface.copy(alpha = 0.95f),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = selected, botCount = state.bots.size) },
                                label = { Text(tabLabel(tab)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = GloryOrange,
                                    selectedTextColor = MoltenGold,
                                    indicatorColor = GloryOrangeContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        MainTab.COMMAND -> CommandScreen(
                            state = state,
                            isWideScreen = isWideScreen,
                            onToggleEngine = handleMasterToggle,
                            onToggleFloating = handleFloatingToggle,
                            onToggleMusic = viewModel::toggleMusic,
                            onClanUidChange = viewModel::updateClanUid,
                            onRegionSelect = viewModel::updateRegion,
                            onGamePackageSelect = viewModel::updateGamePackage,
                            onAdjustBotCount = viewModel::adjustBotCount,
                            onSetBotCount = viewModel::setBotCount,
                            onSetSquadCount = viewModel::setSquadCount,
                            onSetTargetGlory = viewModel::setTargetGlory,
                            onAdjustTargetGlory = viewModel::adjustTargetGlory,
                            onCaptainUidChange = viewModel::updateCaptainUid,
                            onAutoJoinToggle = viewModel::setAutoJoinClan,
                            onRefreshGuild = viewModel::refreshGuildInfo,
                        )

                        MainTab.SQUADS -> SquadsScreen(
                            state = state,
                            onGenerateBots = viewModel::generateBotsBatch,
                            onAddManualBot = viewModel::addManualBot,
                            onTogglePauseBot = viewModel::togglePauseBot,
                            onDeleteBot = viewModel::deleteBot,
                            onImportJson = viewModel::importAccountsJson,
                            onExportJson = viewModel::exportAccountsJson,
                        )

                        MainTab.CONSOLE -> ConsoleScreen(
                            logs = state.logs,
                            selectedFilter = logFilter,
                            autoScroll = autoScroll,
                            matchesFilter = viewModel::matchesFilter,
                            onSelectFilter = viewModel::setLogFilter,
                            onToggleAutoScroll = viewModel::toggleAutoScrollLogs,
                            onClearLogs = viewModel::clearLogs,
                        )
                    }
                }
            }
        }

        // In-app draggable Floating Control HUD fallback if overlay permission isn't granted yet
        if (state.config.floatingEnabled && !state.hasOverlayPermission) {
            InAppFloatingHud(
                state = state,
                onStartEngine = handleStartEngine,
                onStopEngine = handleStopEngine,
                onToggleMusic = { viewModel.toggleMusic(!state.config.musicEnabled) },
                onMinimizeChange = viewModel::setFloatingMinimized,
                onClose = { viewModel.toggleFloatingOverlay(false) },
                onGrantSystemOverlay = requestSystemOverlay,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 82.dp, end = 10.dp),
            )
        }
    }
}

@Composable
private fun InAppFloatingHud(
    state: EngineSnapshot,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
    onToggleMusic: () -> Unit,
    onMinimizeChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onGrantSystemOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val (ffLabel, ffColor, ffBg) = overlayFfStatus(state)
    val (guildLabel, guildColor, guildBg) = overlayGuildStatus(state.guildJoinState)
    val slots = if (state.totalSquadSlots > 0) state.totalSquadSlots else state.config.botCount
    val squadLabel = if (state.isRunning) {
        "Inv ${state.totalInvitedBots} • Team ${state.totalJoinedSquadBots}/$slots"
    } else {
        "${state.config.squadCount} Squad • Ready"
    }
    val squadAccent = when {
        !state.isRunning -> TextSecondary
        state.totalJoinedSquadBots >= slots && slots > 0 -> MintLive
        state.totalInvitedBots > 0 -> MoltenGold
        else -> NeonCyan
    }
    val squadBg = when {
        !state.isRunning -> CarbonElevated
        state.totalJoinedSquadBots >= slots && slots > 0 -> MintLiveContainer
        else -> GloryOrangeContainer
    }

    if (state.floatingMinimized) {
        Box(
            modifier = modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                        offsetY += dragAmount.y
                    }
                }
                .size(62.dp)
                .clip(CircleShape)
                .background(CarbonSurface)
                .border(2.5.dp, GloryOrange, CircleShape)
                .clickable { onMinimizeChange(false) }
                .testTag("inapp_floating_bubble"),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.hunter_app_icon_1797475130007),
                contentDescription = stringResource(R.string.btn_floating_toggle),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape),
            )
        }
    } else {
        Card(
            modifier = modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                        offsetY += dragAmount.y
                    }
                }
                .widthIn(min = 274.dp, max = 304.dp)
                .testTag("inapp_floating_panel"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CarbonSurface.copy(alpha = 0.96f)),
            border = BorderStroke(1.6.dp, GloryOrange),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.hunter_app_icon_1797475130007),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(24.dp).clip(CircleShape),
                        )
                        Text(
                            text = "HUNTER GLORY",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = GloryOrange,
                            maxLines = 1,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        IconButton(
                            onClick = onToggleMusic,
                            modifier = Modifier.testTag("floating_music_button"),
                        ) {
                            Icon(
                                imageVector = if (state.config.musicEnabled) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                                contentDescription = stringResource(R.string.btn_music_toggle),
                                tint = if (state.config.musicEnabled) MoltenGold else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onMinimizeChange(true) },
                            modifier = Modifier.testTag("floating_minimize_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Minimize,
                                contentDescription = "Minimize floating",
                                tint = NeonCyan,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("floating_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close floating",
                                tint = CrimsonStop,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                FloatingStatusLine("GUILD", guildLabel, guildColor, guildBg)
                FloatingStatusLine("FF BOT", ffLabel, ffColor, ffBg)
                FloatingStatusLine("SQUAD", squadLabel, squadAccent, squadBg)

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, BorderGlow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Live: ${state.liveMatches} | Done: ${state.totalMatchesCompleted} | +${state.sessionGlory} Glory",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MoltenGold,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }

                // Live Console Log Box inside In-App Floating HUD
                val recentLogs = remember(state.logs) { state.logs.takeLast(14) }
                val floatingLogListState = rememberLazyListState()
                LaunchedEffect(recentLogs.size, recentLogs.lastOrNull()?.id) {
                    if (recentLogs.isNotEmpty()) {
                        floatingLogListState.animateScrollToItem(recentLogs.lastIndex)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, BorderGlow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("floating_console_box"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "LIVE CONSOLE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                ),
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "(${state.logs.size})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                ),
                                color = TextSecondary,
                            )
                        }
                        if (recentLogs.isEmpty()) {
                            Text(
                                text = "No logs yet — tap START",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                ),
                                color = TextMuted,
                            )
                        } else {
                            LazyColumn(
                                state = floatingLogListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(106.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                items(recentLogs, key = { it.id }) { entry ->
                                    val tagColor = when (entry.level) {
                                        LogLevel.GLORY -> MoltenGold
                                        LogLevel.MATCH -> MintLive
                                        LogLevel.SQUAD -> VioletSquad
                                        LogLevel.SUCCESS -> NeonCyan
                                        LogLevel.WARNING -> GloryOrange
                                        LogLevel.ERROR -> CrimsonStop
                                        LogLevel.INFO -> TextSecondary
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(CarbonElevated.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                                            .padding(horizontal = 5.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = entry.time,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.5.sp,
                                                lineHeight = 12.sp,
                                            ),
                                            color = TextMuted,
                                        )
                                        Text(
                                            text = "[${entry.level.tag}]",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.5.sp,
                                                lineHeight = 12.sp,
                                            ),
                                            color = tagColor,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = entry.message,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.5.sp,
                                                lineHeight = 12.sp,
                                            ),
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onStartEngine,
                        enabled = !state.isRunning && !state.isStopping,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StartGreen,
                            contentColor = ObsidianBg,
                            disabledContainerColor = StartGreen.copy(alpha = 0.28f),
                            disabledContentColor = TextSecondary,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("floating_start_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("START", fontWeight = FontWeight.ExtraBold)
                    }

                    Button(
                        onClick = onStopEngine,
                        enabled = state.isRunning && !state.isStopping,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonStop,
                            contentColor = TextPrimary,
                            disabledContainerColor = CrimsonStopContainer.copy(alpha = 0.5f),
                            disabledContentColor = TextSecondary,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("floating_off_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (state.isStopping) "..." else "OFF",
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onGrantSystemOverlay,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, GloryOrange.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("grant_overlay_permission_button"),
                ) {
                    Text(
                        text = "FREE FIRE KE UPAR DIKHAO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MoltenGold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingStatusLine(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CarbonElevated)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = bg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

private fun overlayGuildStatus(joinState: GuildJoinState): Triple<String, Color, Color> = when (joinState) {
    GuildJoinState.JOINED -> Triple("JOINED GUILD", MintLive, MintLiveContainer)
    GuildJoinState.JOINING -> Triple("JOINING...", MoltenGold, MoltenGoldContainer)
    GuildJoinState.FAILED -> Triple("NOT JOINED", CrimsonStop, CrimsonStopContainer)
    GuildJoinState.PENDING -> Triple("WAIT TO JOIN", NeonCyan, NeonCyanContainer)
    GuildJoinState.NOT_SET -> Triple("NO GUILD UID", CrimsonStop, CrimsonStopContainer)
}

private fun overlayFfStatus(state: EngineSnapshot): Triple<String, Color, Color> {
    if (!state.isRunning) return Triple("OFFLINE", CrimsonStop, CrimsonStopContainer)
    val active = state.bots.filter { !it.isPaused }
    val inMatch = active.count { it.status == BotRuntimeStatus.IN_MATCH }
    if (inMatch > 0 || state.liveMatches > 0) {
        return Triple("IN GAME (${maxOf(inMatch, state.liveMatches)})", MintLive, MintLiveContainer)
    }
    if (active.any { it.status == BotRuntimeStatus.SEARCHING }) {
        return Triple("MATCHING (BR)...", NeonCyan, NeonCyanContainer)
    }
    if (active.any { it.status == BotRuntimeStatus.IN_TEAM }) {
        return Triple("IN SQUAD", VioletSquad, VioletSquadContainer)
    }
    if (active.any { it.status == BotRuntimeStatus.ONLINE }) {
        return Triple("FF LOBBY", NeonCyan, NeonCyanContainer)
    }
    return Triple("LOGIN / JOIN...", MoltenGold, MoltenGoldContainer)
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.COMMAND -> stringResource(R.string.nav_command)
    MainTab.SQUADS -> stringResource(R.string.nav_squads)
    MainTab.CONSOLE -> stringResource(R.string.nav_console)
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean, botCount: Int) {
    when (tab) {
        MainTab.COMMAND -> Icon(
            imageVector = if (selected) Icons.Filled.RocketLaunch else Icons.Outlined.RocketLaunch,
            contentDescription = stringResource(R.string.nav_command),
        )
        MainTab.SQUADS -> {
            BadgedBox(
                badge = {
                    if (botCount > 0) {
                        Badge(containerColor = NeonCyan, contentColor = ObsidianBg) {
                            Text("$botCount")
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.Groups else Icons.Outlined.Groups,
                    contentDescription = stringResource(R.string.nav_squads),
                )
            }
        }
        MainTab.CONSOLE -> Icon(
            imageVector = if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal,
            contentDescription = stringResource(R.string.nav_console),
        )
    }
}
