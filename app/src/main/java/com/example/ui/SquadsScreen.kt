package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bot.BotAccount
import com.example.bot.BotRuntimeStatus
import com.example.bot.EngineSnapshot
import com.example.ui.theme.BorderGlow
import com.example.ui.theme.CarbonElevated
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSquad

@Composable
fun SquadsScreen(
    state: EngineSnapshot,
    onGenerateBots: (Int) -> Unit,
    onAddManualBot: (String, String) -> Boolean,
    onTogglePauseBot: (String) -> Unit,
    onDeleteBot: (String) -> Unit,
    onImportJson: (String) -> Int,
    onExportJson: () -> String,
    modifier: Modifier = Modifier,
) {
    var showGenDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showJsonDialog by remember { mutableStateOf(false) }

    if (showGenDialog) {
        GenerateBotsDialog(
            defaultCount = state.config.botCount,
            region = state.config.region,
            onDismiss = { showGenDialog = false },
            onGenerate = onGenerateBots,
        )
    }
    if (showManualDialog) {
        AddManualBotDialog(
            onDismiss = { showManualDialog = false },
            onAdd = onAddManualBot,
        )
    }
    if (showJsonDialog) {
        JsonImportExportDialog(
            initialExportJson = onExportJson(),
            onDismiss = { showJsonDialog = false },
            onImport = onImportJson,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = CarbonSurface),
                border = BorderStroke(1.dp, BorderGlow),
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
                        Column {
                            Text(
                                text = "BOT SQUAD ROSTER",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "${state.bots.size} saved bots • Target ${state.config.botCount} active",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NeonCyanContainer,
                        ) {
                            Text(
                                text = state.config.region,
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showGenDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = ObsidianBg,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gen_bots_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.btn_gen_bots), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showManualDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_manual_button"),
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("UID / PASS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = { showJsonDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("import_export_json_button"),
                    ) {
                        Icon(Icons.Filled.SyncAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("IMPORT / EXPORT ACCOUNTS.JSON")
                    }
                }
            }
        }

        if (state.bots.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = CarbonSurface),
                    border = BorderStroke(1.dp, BorderGlow),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "NO BOT ACCOUNTS YET",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Generate Bots dabayein ya Command tab pe seedha START dabayein — engine khud free guest IDs bana lega.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
        } else {
            items(state.bots, key = { it.uid }) { bot ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp),
                ) {
                    BotRosterCard(
                        bot = bot,
                        onTogglePause = { onTogglePauseBot(bot.uid) },
                        onDelete = { onDeleteBot(bot.uid) },
                    )
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun BotRosterCard(
    bot: BotAccount,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit,
) {
    val (badgeBg, badgeFg) = statusColors(bot.status)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bot_card_${bot.uid}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = CarbonSurface),
        border = BorderStroke(
            1.dp,
            if (bot.status == BotRuntimeStatus.IN_MATCH) MintLive.copy(alpha = 0.6f) else BorderGlow,
        ),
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = bot.nickname.ifBlank { "HUNTERS" },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBg,
                        ) {
                            Text(
                                text = bot.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "UID ${bot.uid} • ${bot.region} • Lv.${bot.level} • ${bot.matchesPlayed} Matches",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier.testTag("pause_bot_${bot.uid}"),
                    ) {
                        Icon(
                            imageVector = if (bot.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (bot.isPaused) "Resume bot" else "Pause bot",
                            tint = if (bot.isPaused) MintLive else MoltenGold,
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_bot_${bot.uid}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete bot",
                            tint = CrimsonStop,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonElevated, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = bot.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (bot.clanJoined && bot.clanId.isNotBlank()) {
                    Text(
                        text = "Guild ${bot.clanId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MoltenGold,
                    )
                }
            }
        }
    }
}

private fun statusColors(status: BotRuntimeStatus): Pair<Color, Color> = when (status) {
    BotRuntimeStatus.IN_MATCH -> MintLiveContainer to MintLive
    BotRuntimeStatus.SEARCHING -> NeonCyanContainer to NeonCyan
    BotRuntimeStatus.IN_TEAM -> GloryOrangeContainer to VioletSquad
    BotRuntimeStatus.ONLINE, BotRuntimeStatus.AUTHENTICATED -> NeonCyanContainer to MintLive
    BotRuntimeStatus.CONNECTING, BotRuntimeStatus.JOINING_CLAN -> MoltenGoldContainer to MoltenGold
    BotRuntimeStatus.PAUSED -> CarbonElevated to TextMuted
    BotRuntimeStatus.ERROR -> CrimsonStopContainer to CrimsonStop
    BotRuntimeStatus.IDLE -> CarbonElevated to TextSecondary
}
