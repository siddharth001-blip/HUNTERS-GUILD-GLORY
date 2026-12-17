package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bot.BotRuntimeStatus
import com.example.bot.ClanInfo
import com.example.bot.EngineSnapshot
import com.example.bot.FreeFireConstants
import com.example.bot.GamePackage
import com.example.bot.GuildJoinState
import com.example.bot.HunterNaming
import com.example.bot.SquadStage
import com.example.bot.SquadTelemetry
import com.example.ui.theme.BorderGlow
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CrimsonStopContainer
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
import com.example.ui.theme.StartGreenContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSquad
import com.example.ui.theme.VioletSquadContainer
import kotlinx.coroutines.delay

@Composable
fun CommandScreen(
    state: EngineSnapshot,
    isWideScreen: Boolean,
    onToggleEngine: () -> Unit,
    onToggleFloating: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onClanUidChange: (String) -> Unit,
    onRegionSelect: (String) -> Unit,
    onGamePackageSelect: (GamePackage) -> Unit,
    onAdjustBotCount: (Int) -> Unit,
    onSetBotCount: (Int) -> Unit,
    onSetSquadCount: (Int) -> Unit,
    onSetTargetGlory: (Long) -> Unit,
    onAdjustTargetGlory: (Long) -> Unit,
    onCaptainUidChange: (String) -> Unit,
    onAutoJoinToggle: (Boolean) -> Unit,
    onRefreshGuild: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var showTargetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.isRunning, state.startedAtMs) {
        if (state.isRunning && state.startedAtMs > 0L) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - state.startedAtMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    if (showTargetDialog) {
        TargetGloryEditDialog(
            currentTarget = state.config.targetGlory,
            onDismiss = { showTargetDialog = false },
            onConfirm = { newTarget ->
                onSetTargetGlory(newTarget)
                showTargetDialog = false
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
            ) {
                HeroCommandCard(
                    state = state,
                    elapsedSeconds = elapsedSeconds,
                    onToggleEngine = onToggleEngine,
                )
            }
        }

        if (state.genProgress.active) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp),
                ) {
                    BatchProgressCard(
                        done = state.genProgress.done,
                        total = state.genProgress.total,
                        stageText = state.genProgress.stageText,
                        routeLabel = state.genProgress.routeLabel,
                    )
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
            ) {
                SquadAutoMonitorCard(state = state)
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
            ) {
                GuildTargetProgressCard(
                    state = state,
                    onAdjustTargetGlory = onAdjustTargetGlory,
                    onSetTargetGlory = onSetTargetGlory,
                    onEditClick = { showTargetDialog = true },
                )
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
            ) {
                TelemetryKpiGrid(state = state)
            }
        }

        if (isWideScreen) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        LiveGuildCard(
                            clanUid = state.config.clanUid,
                            region = state.config.region,
                            clanInfo = state.clanInfo,
                            joinState = state.guildJoinState,
                            onRefreshGuild = onRefreshGuild,
                        )
                    }
                    Box(modifier = Modifier.weight(1.15f)) {
                        BotSetupCard(
                            state = state,
                            onToggleFloating = onToggleFloating,
                            onToggleMusic = onToggleMusic,
                            onClanUidChange = onClanUidChange,
                            onRegionSelect = onRegionSelect,
                            onGamePackageSelect = onGamePackageSelect,
                            onAdjustBotCount = onAdjustBotCount,
                            onSetBotCount = onSetBotCount,
                            onSetSquadCount = onSetSquadCount,
                            onCaptainUidChange = onCaptainUidChange,
                            onAutoJoinToggle = onAutoJoinToggle,
                        )
                    }
                }
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                ) {
                    LiveGuildCard(
                        clanUid = state.config.clanUid,
                        region = state.config.region,
                        clanInfo = state.clanInfo,
                        joinState = state.guildJoinState,
                        onRefreshGuild = onRefreshGuild,
                    )
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                ) {
                    BotSetupCard(
                        state = state,
                        onToggleFloating = onToggleFloating,
                        onToggleMusic = onToggleMusic,
                        onClanUidChange = onClanUidChange,
                        onRegionSelect = onRegionSelect,
                        onGamePackageSelect = onGamePackageSelect,
                        onAdjustBotCount = onAdjustBotCount,
                        onSetBotCount = onSetBotCount,
                        onSetSquadCount = onSetSquadCount,
                        onCaptainUidChange = onCaptainUidChange,
                        onAutoJoinToggle = onAutoJoinToggle,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun HeroCommandCard(
    state: EngineSnapshot,
    elapsedSeconds: Long,
    onToggleEngine: () -> Unit,
) {
    val pulseTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            state.isStopping -> MoltenGold
            state.isRunning -> MintLive.copy(alpha = 0.85f)
            else -> GloryOrange.copy(alpha = 0.72f)
        },
        label = "hero_border",
    )

    val buttonColor by animateColorAsState(
        targetValue = if (state.isRunning) CrimsonStop else StartGreen,
        label = "master_btn_color",
    )

    val (guildText, guildAccent, guildBg) = guildJoinColors(state.guildJoinState)
    val (ffText, ffAccent, ffBg) = ffActivityColors(state)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface),
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hunter_hero_1797475130356),
                contentDescription = stringResource(R.string.banner_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.45f),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.48f),
                                CarbonSurface.copy(alpha = 0.84f),
                                ObsidianBg.copy(alpha = 0.96f),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (state.isRunning) MintLiveContainer else CrimsonStopContainer,
                        border = BorderStroke(
                            1.dp,
                            if (state.isRunning) MintLive else CrimsonStop.copy(alpha = 0.75f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isRunning) MintLive.copy(alpha = pulseAlpha)
                                        else CrimsonStop,
                                    ),
                            )
                            Text(
                                text = when {
                                    state.isStopping -> "STOPPING..."
                                    state.isRunning -> stringResource(R.string.status_running)
                                    else -> stringResource(R.string.status_stopped)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.isRunning) MintLive else CrimsonStop,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianBg.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = if (state.isRunning) formatDuration(elapsedSeconds) else "FREE • ZERO KEY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isRunning) NeonCyan else MoltenGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "AUTO GUILD GLORY ENGINE",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${state.config.gamePackage.displayName} • ${state.config.region} • ${state.config.squadCount} Squad (${state.config.botCount} Bots)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Color-coded Live Guild + FF Activity Indicators
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = guildBg,
                        border = BorderStroke(1.dp, guildAccent.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "GUILD JOIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                            Text(
                                text = guildText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = guildAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ffBg,
                        border = BorderStroke(1.dp, ffAccent.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "FF BOT LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                            Text(
                                text = ffText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ffAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Dynamic START -> OFF Button
                Button(
                    onClick = onToggleEngine,
                    enabled = !state.isStopping,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonColor,
                        contentColor = if (state.isRunning) TextPrimary else ObsidianBg,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("master_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (state.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            state.isStopping -> "STOPPING..."
                            state.isRunning -> stringResource(R.string.btn_stop_bot)
                            else -> stringResource(R.string.btn_start_bot)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuildTargetProgressCard(
    state: EngineSnapshot,
    onAdjustTargetGlory: (Long) -> Unit,
    onSetTargetGlory: (Long) -> Unit,
    onEditClick: () -> Unit,
) {
    val target = state.config.targetGlory.coerceAtLeast(100L)
    val added = state.sessionGlory
    val remaining = (target - added).coerceAtLeast(0L)
    val fraction = (added.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val pct = (fraction * 100f).toInt()
    val presets = listOf(
        10_000L to "10K",
        50_000L to "50K",
        100_000L to "1 LAKH+",
        250_000L to "2.5L",
        500_000L to "5 LAKH",
    )
    var gloryInput by remember(target) { mutableStateOf(target.toString()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface),
        border = BorderStroke(1.2.dp, VioletSquad.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.WorkspacePremium,
                        contentDescription = null,
                        tint = MoltenGold,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = "GUILD GLORY TARGET",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (target >= 100_000L) "1 LAKH+ GLORY TARGET ACTIVE" else "Custom Target Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (target >= 100_000L) MintLive else TextSecondary,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (target >= 100_000L) MintLiveContainer else MoltenGoldContainer,
                        border = BorderStroke(1.dp, if (target >= 100_000L) MintLive else MoltenGold),
                    ) {
                        Text(
                            text = if (target >= 100_000L) "1 LAKH+" else formatIndianNumber(target),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (target >= 100_000L) MintLive else MoltenGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.testTag("target_glory_edit"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit custom glory target",
                            tint = VioletSquad,
                        )
                    }
                }
            }

            // Direct Editable Target Glory Input + +/- 25K Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onAdjustTargetGlory(-25_000L) },
                    enabled = target > 100L,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("target_glory_minus"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Decrease glory target",
                    )
                }

                OutlinedTextField(
                    value = gloryInput,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(9)
                        gloryInput = digits
                        digits.toLongOrNull()?.let { parsed ->
                            if (parsed >= 100L) onSetTargetGlory(parsed)
                        }
                    },
                    label = { Text("Kitna Glory chahiye (e.g. 100000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = NeonCyan,
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = BorderGlow,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("target_glory_input"),
                )

                OutlinedButton(
                    onClick = { onAdjustTargetGlory(+25_000L) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("target_glory_plus"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Increase glory target",
                    )
                }
            }

            // Preset chips (10K .. 5 LAKH)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets) { (presetVal, presetLabel) ->
                    FilterChip(
                        selected = target == presetVal,
                        onClick = { onSetTargetGlory(presetVal) },
                        label = {
                            Text(
                                text = presetLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (presetVal >= 100_000L) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletSquadContainer,
                            selectedLabelColor = NeonCyan,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("target_preset_$presetVal"),
                    )
                }
            }

            // Circular Ring + Target Stats
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CarbonElevated)
                    .border(1.dp, BorderGlow, MaterialTheme.shapes.medium)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TargetMetricLine("Target Glory", formatIndianNumber(target), MoltenGold)
                    TargetMetricLine("Added Glory", "+${formatIndianNumber(added)}", MintLive)
                    TargetMetricLine("Remaining", formatIndianNumber(remaining), if (remaining == 0L) MintLive else GloryOrange)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(92.dp),
                ) {
                    val ringTrack = CarbonHighlight
                    val ringColor = if (pct >= 100) MintLive else NeonCyan
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = ringTrack,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke,
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(VioletSquad, ringColor, MoltenGold, ringColor),
                            ),
                            startAngle = -90f,
                            sweepAngle = (360f * fraction).coerceAtLeast(if (added > 0L) 8f else 0f),
                            useCenter = false,
                            style = stroke,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (pct >= 100) MintLive else TextPrimary,
                        )
                        Text(
                            text = if (pct >= 100) "DONE" else "GOAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetMetricLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(0.92f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$label :",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

@Composable
private fun TargetGloryEditDialog(
    currentTarget: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var input by remember { mutableStateOf(currentTarget.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = { Text("Set Guild Glory Target", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { raw -> input = raw.filter(Char::isDigit).take(9) },
                label = { Text("Target Glory (100 - 10,00,00,000)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("target_glory_dialog_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = input.toLongOrNull() ?: currentTarget
                    onConfirm(value)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                modifier = Modifier.testTag("target_glory_dialog_save"),
            ) {
                Text("SET TARGET")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun BatchProgressCard(
    done: Int,
    total: Int,
    stageText: String,
    routeLabel: String,
) {
    val progress = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = GloryOrangeContainer.copy(alpha = 0.72f)),
        border = BorderStroke(1.dp, GloryOrange.copy(alpha = 0.75f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "MULTI-ROUTE BOT GENERATOR",
                    style = MaterialTheme.typography.labelLarge,
                    color = MoltenGold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (routeLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = routeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "$done / $total",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = GloryOrange,
                trackColor = CarbonElevated,
            )
            Text(
                text = stageText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SquadAutoMonitorCard(state: EngineSnapshot) {
    val slots = if (state.totalSquadSlots > 0) state.totalSquadSlots else state.config.botCount
    val active = state.bots.filter { !it.isPaused }
    val matchingCount = active.count { it.status == BotRuntimeStatus.SEARCHING }
    val inGameCount = maxOf(active.count { it.status == BotRuntimeStatus.IN_MATCH }, state.liveMatches)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("squad_auto_monitor_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface.copy(alpha = 0.94f)),
        border = BorderStroke(1.2.dp, GloryOrange.copy(alpha = 0.68f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = GloryOrange,
                        modifier = Modifier.size(21.dp),
                    )
                    Column {
                        Text(
                            text = "LIVE SQUAD & AUTO-START",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (state.isRunning) {
                                "Matching: $matchingCount • In Game: $inGameCount • Auto-Start Ready"
                            } else {
                                "Ek squad full hote hi BR match AUTO-START hoga"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.isRunning && state.totalJoinedSquadBots >= slots) MintLiveContainer else GloryOrangeContainer,
                    border = BorderStroke(
                        1.dp,
                        if (state.isRunning && state.totalJoinedSquadBots >= slots) MintLive else GloryOrange,
                    ),
                ) {
                    Text(
                        text = "Inv ${state.totalInvitedBots} • ${state.totalJoinedSquadBots}/$slots",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (state.isRunning && state.totalJoinedSquadBots >= slots) MintLive else MoltenGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (state.squadTelemetries.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CarbonElevated)
                        .border(1.dp, BorderGlow, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.config.squadCount} Squad (${state.config.botCount} Bots) Standby",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Text(
                        text = "START TO INVITE",
                        style = MaterialTheme.typography.labelSmall,
                        color = GloryOrange,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.squadTelemetries.forEach { sq ->
                        SquadTelemetryRow(sq)
                    }
                }
            }
        }
    }
}

@Composable
private fun SquadTelemetryRow(sq: SquadTelemetry) {
    val (stageColor, stageBg) = when (sq.stage) {
        SquadStage.IN_MATCH -> MintLive to MintLiveContainer
        SquadStage.SQUAD_FULL -> MoltenGold to MoltenGoldContainer
        SquadStage.MATCHING -> NeonCyan to NeonCyanContainer
        SquadStage.INVITING -> GloryOrange to GloryOrangeContainer
        SquadStage.IDLE -> TextSecondary to CarbonHighlight
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CarbonElevated)
            .border(1.dp, stageColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SQUAD #${sq.squadIndex}  •  Inv ${sq.invitedCount}  •  Team ${sq.joinedCount}/${sq.targetSize}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = stageBg,
                border = BorderStroke(1.dp, stageColor.copy(alpha = 0.7f)),
            ) {
                Text(
                    text = sq.stage.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = stageColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            text = sq.detail,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TelemetryKpiGrid(state: EngineSnapshot) {
    val activeBots = state.bots.count {
        it.status in setOf(
            BotRuntimeStatus.ONLINE,
            BotRuntimeStatus.IN_TEAM,
            BotRuntimeStatus.SEARCHING,
            BotRuntimeStatus.IN_MATCH,
            BotRuntimeStatus.AUTHENTICATED,
            BotRuntimeStatus.CONNECTING,
            BotRuntimeStatus.JOINING_CLAN,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KpiTile(
                label = "TOTAL GLORY +",
                value = "+${state.totalGlory}",
                subValue = "Session +${state.sessionGlory}",
                accent = MoltenGold,
                icon = Icons.Filled.EmojiEvents,
                modifier = Modifier.weight(1f),
            )
            KpiTile(
                label = "ONLINE BOTS",
                value = "$activeBots / ${state.config.botCount}",
                subValue = "${state.bots.size} saved IDs",
                accent = NeonCyan,
                icon = Icons.Filled.Groups,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KpiTile(
                label = "LIVE MATCHES",
                value = "${state.liveMatches}",
                subValue = if (state.liveMatches > 0) "UDP Active" else "Lobby Idle",
                accent = MintLive,
                icon = Icons.Filled.Bolt,
                modifier = Modifier.weight(1f),
            )
            KpiTile(
                label = "COMPLETED",
                value = "${state.totalMatchesCompleted}",
                subValue = "${state.config.region} • ${state.config.gamePackage.shortName}",
                accent = VioletSquad,
                icon = Icons.Filled.SportsEsports,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KpiTile(
    label: String,
    value: String,
    subValue: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LiveGuildCard(
    clanUid: String,
    region: String,
    clanInfo: ClanInfo?,
    joinState: GuildJoinState,
    onRefreshGuild: () -> Unit,
) {
    val (joinText, joinColor, joinBg) = guildJoinColors(joinState)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface),
        border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MoltenGoldContainer,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.padding(8.dp).size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = clanInfo?.clanName?.takeIf { it.isNotBlank() }
                                ?: if (clanUid.isNotBlank()) "GUILD #$clanUid" else "TARGET GUILD",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (clanInfo != null) {
                                "Lv.${clanInfo.level} • ${clanInfo.memberCount}/${clanInfo.capacity} Members • ${clanInfo.region}"
                            } else {
                                "Server $region • $joinText"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = joinBg,
                        border = BorderStroke(1.dp, joinColor.copy(alpha = 0.65f)),
                    ) {
                        Text(
                            text = joinText,
                            style = MaterialTheme.typography.labelSmall,
                            color = joinColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    IconButton(
                        onClick = onRefreshGuild,
                        modifier = Modifier.testTag("refresh_guild_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.btn_refresh_guild),
                            tint = NeonCyan,
                        )
                    }
                }
            }

            if (clanInfo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(CarbonElevated)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GuildMetricCol("TOTAL GLORY", clanInfo.totalGlory.toString(), MoltenGold)
                    GuildMetricCol("WEEKLY", clanInfo.weeklyGlory.toString(), NeonCyan)
                    GuildMetricCol("GAINED", "+${clanInfo.weeklyGained}", MintLive)
                }
            } else {
                Text(
                    text = if (clanUid.isBlank()) {
                        "Neeche apna Real Guild UID daalein — bots automatically guild join karke Glory push karenge."
                    } else {
                        "Guild UID $clanUid ready. START dabate hi live Guild Glory sync ho jayega."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun GuildMetricCol(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
private fun BotSetupCard(
    state: EngineSnapshot,
    onToggleFloating: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onClanUidChange: (String) -> Unit,
    onRegionSelect: (String) -> Unit,
    onGamePackageSelect: (GamePackage) -> Unit,
    onAdjustBotCount: (Int) -> Unit,
    onSetBotCount: (Int) -> Unit,
    onSetSquadCount: (Int) -> Unit,
    onCaptainUidChange: (String) -> Unit,
    onAutoJoinToggle: (Boolean) -> Unit,
) {
    val cfg = state.config
    val maxBots = HunterNaming.MAX_BOT_LIMIT
    val clipboardManager = LocalClipboardManager.current
    var squadInput by remember(cfg.squadCount) { mutableStateOf(cfg.squadCount.toString()) }
    var botInput by remember(cfg.botCount) { mutableStateOf(cfg.botCount.toString()) }
    var pasteNotice by remember { mutableStateOf<String?>(null) }

    val maxSeq = remember(state.bots) {
        maxOf(
            state.bots.mapNotNull { HunterNaming.extractBotNumber(it.nickname) }.maxOrNull() ?: 0,
            state.bots.size,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface.copy(alpha = 0.94f)),
        border = BorderStroke(1.dp, BorderGlow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "SQUAD & GUILD SETUP",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )

            // Guild UID + Direct Clipboard Paste Button
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = cfg.clanUid,
                        onValueChange = {
                            pasteNotice = null
                            onClanUidChange(it)
                        },
                        label = { Text("Guild UID (e.g. 3085729410)") },
                        placeholder = { Text("Apna Free Fire Guild UID daalein") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GloryOrange,
                            unfocusedBorderColor = BorderGlow,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("guild_uid_input"),
                    )

                    Button(
                        onClick = {
                            val clip = clipboardManager.getText()?.text.orEmpty()
                            val digits = clip.filter(Char::isDigit).take(16)
                            if (digits.isNotBlank()) {
                                onClanUidChange(digits)
                                pasteNotice = "Pasted Guild UID: $digits"
                            } else {
                                pasteNotice = "Clipboard me koi Guild UID number nahi mila"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GloryOrange,
                            contentColor = TextPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("paste_guild_uid_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = stringResource(R.string.btn_paste_guild),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.btn_paste_guild),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (pasteNotice != null) {
                    Text(
                        text = pasteNotice.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pasteNotice!!.startsWith("Pasted")) MintLive else MoltenGold,
                    )
                }
            }

            // Locked Bot Name Display (HUNTERS¹²³⁴⁵⁶⁷⁸⁹⁰) - Non-editable, strictly sequential
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("locked_bot_naming_card"),
                shape = MaterialTheme.shapes.medium,
                color = CarbonElevated,
                border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LOCKED BOT NAME SERIES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoltenGold,
                        )
                        Text(
                            text = HunterNaming.LOCKED_DISPLAY_TAG,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Next bot: ${HunterNaming.formatBotName(maxSeq + 1)} • Non-editable",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MoltenGoldContainer,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked bot naming",
                            tint = MoltenGold,
                            modifier = Modifier.padding(8.dp).size(18.dp),
                        )
                    }
                }
            }

            // Target Game Package
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "TARGET GAME APP",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GamePackage.entries.forEach { pkg ->
                        val selected = cfg.gamePackage == pkg
                        FilterChip(
                            selected = selected,
                            onClick = { onGamePackageSelect(pkg) },
                            label = {
                                Text(
                                    text = pkg.shortName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GloryOrangeContainer,
                                selectedLabelColor = MoltenGold,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pkg_chip_${pkg.name.lowercase()}"),
                        )
                    }
                }
            }

            // Server Region Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SERVER REGION (${cfg.region})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FreeFireConstants.SERVERS) { srv ->
                        val selected = cfg.region == srv
                        FilterChip(
                            selected = selected,
                            onClick = { onRegionSelect(srv) },
                            label = {
                                Text(
                                    text = srv,
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyanContainer,
                                selectedLabelColor = NeonCyan,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("server_chip_${srv.lowercase()}"),
                        )
                    }
                }
            }

            // Direct Squad Selector (1, 2, 3 or custom number)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CarbonElevated)
                    .border(1.dp, VioletSquad.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SQUADS IN GUILD (${cfg.squadCount} SQUAD)",
                            style = MaterialTheme.typography.labelMedium,
                            color = VioletSquad,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "1, 2, 3 ya jitna squad chahiye select/type karo",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                    OutlinedTextField(
                        value = squadInput,
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit).take(1)
                            squadInput = digits
                            digits.toIntOrNull()?.let { parsed ->
                                onSetSquadCount(parsed.coerceIn(1, 8))
                            }
                        },
                        label = { Text("Squads") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("squad_count_input"),
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1, 2, 3, 5, 7)) { sq ->
                        FilterChip(
                            selected = cfg.squadCount == sq,
                            onClick = { onSetSquadCount(sq) },
                            label = {
                                Text(
                                    text = if (sq == 1) "1 Squad" else "$sq Squads",
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VioletSquadContainer,
                                selectedLabelColor = NeonCyan,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("squad_chip_$sq"),
                        )
                    }
                }
            }

            // Bot Count Selector (1 to 30 Max — never > 30)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CarbonElevated)
                    .border(1.dp, BorderGlow, MaterialTheme.shapes.medium)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TOTAL BOTS TO RUN (${cfg.botCount} / $maxBots MAX)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Max 30 Bots • 30 se zyada allowed nahi",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onAdjustBotCount(-1) },
                        enabled = cfg.botCount > 1,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bot_count_minus"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Decrease bot count",
                        )
                    }
                    OutlinedTextField(
                        value = botInput,
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit).take(2)
                            botInput = digits
                            digits.toIntOrNull()?.let { parsed ->
                                onSetBotCount(parsed.coerceIn(1, maxBots))
                            }
                        },
                        label = { Text("Kitna Bot (1-30)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = NeonCyan,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bot_count_input"),
                    )
                    OutlinedButton(
                        onClick = { onAdjustBotCount(+1) },
                        enabled = cfg.botCount < maxBots,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bot_count_plus"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Increase bot count",
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(4, 8, 12, 20, 30)) { presetBots ->
                        FilterChip(
                            selected = cfg.botCount == presetBots,
                            onClick = { onSetBotCount(presetBots) },
                            label = {
                                Text(
                                    text = if (presetBots == 30) "30 MAX" else "$presetBots BOTS",
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyanContainer,
                                selectedLabelColor = NeonCyan,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bot_preset_$presetBots"),
                        )
                    }
                }
            }

            // Captain UID (Optional)
            OutlinedTextField(
                value = cfg.captainUid,
                onValueChange = onCaptainUidChange,
                label = { Text("Captain UID (Optional — saath khelne ke liye)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("captain_uid_input"),
            )

            // Floating Control Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CarbonElevated)
                    .border(1.dp, GloryOrange.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterCenterFocus,
                        contentDescription = null,
                        tint = GloryOrange,
                    )
                    Column {
                        Text(
                            text = "Floating Control",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Free Fire ke upar live status & START/OFF",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
                Switch(
                    checked = cfg.floatingEnabled,
                    onCheckedChange = onToggleFloating,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = GloryOrange,
                    ),
                    modifier = Modifier.testTag("floating_setup_switch"),
                )
            }

            // Aura Background Music Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(CarbonElevated)
                    .border(1.dp, MoltenGold.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MoltenGold,
                    )
                    Column {
                        Text(
                            text = "Aura Hacker Music",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (cfg.musicEnabled) "Dark Aura Synth ON" else "Muted (OFF)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
                Switch(
                    checked = cfg.musicEnabled,
                    onCheckedChange = onToggleMusic,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = MoltenGold,
                    ),
                    modifier = Modifier.testTag("music_setup_switch"),
                )
            }

            // Auto-Join Guild Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Join Guild",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Bots automatically RequestJoinClan bhejenge",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                Switch(
                    checked = cfg.autoJoinClan,
                    onCheckedChange = onAutoJoinToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = MintLive,
                    ),
                    modifier = Modifier.testTag("auto_join_switch"),
                )
            }
        }
    }
}

private fun guildJoinColors(joinState: GuildJoinState): Triple<String, Color, Color> = when (joinState) {
    GuildJoinState.JOINED -> Triple("JOINED GUILD", MintLive, MintLiveContainer)
    GuildJoinState.JOINING -> Triple("JOINING...", MoltenGold, MoltenGoldContainer)
    GuildJoinState.FAILED -> Triple("NOT JOINED", CrimsonStop, CrimsonStopContainer)
    GuildJoinState.PENDING -> Triple("WAIT TO JOIN", NeonCyan, NeonCyanContainer)
    GuildJoinState.NOT_SET -> Triple("NO GUILD UID", CrimsonStop, CrimsonStopContainer)
}

private fun ffActivityColors(state: EngineSnapshot): Triple<String, Color, Color> {
    if (!state.isRunning) {
        return Triple("OFFLINE", CrimsonStop, CrimsonStopContainer)
    }
    val active = state.bots.filter { !it.isPaused }
    val inMatch = active.count { it.status == BotRuntimeStatus.IN_MATCH }
    if (inMatch > 0 || state.liveMatches > 0) {
        val count = maxOf(inMatch, state.liveMatches)
        return Triple("IN GAME ($count LIVE)", MintLive, MintLiveContainer)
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
    if (active.any { it.status == BotRuntimeStatus.JOINING_CLAN }) {
        return Triple("JOINING GUILD", MoltenGold, MoltenGoldContainer)
    }
    if (state.genProgress.active) {
        return Triple("CREATING BOTS...", MoltenGold, MoltenGoldContainer)
    }
    return Triple("LOGIN / AUTH...", MoltenGold, MoltenGoldContainer)
}

private fun formatIndianNumber(value: Long): String {
    val s = value.coerceAtLeast(0L).toString()
    if (s.length <= 3) return s
    val last3 = s.takeLast(3)
    val rest = s.dropLast(3)
    val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
    return "$grouped,$last3"
}

private fun formatDuration(totalSec: Long): String {
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return "%02d:%02d:%02d".format(h, m, s)
}
