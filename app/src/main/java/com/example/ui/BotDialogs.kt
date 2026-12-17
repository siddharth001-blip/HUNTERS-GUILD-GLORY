package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GloryOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintLive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AddManualBotDialog(
    onDismiss: () -> Unit,
    onAdd: (uid: String, password: String) -> Boolean,
) {
    var uid by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "ADD GUEST BOT UID",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Apne existing Free Fire guest account ka UID aur Password JSON se daalein.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = uid,
                    onValueChange = {
                        uid = it.filter(Char::isDigit).take(16)
                        errorMsg = null
                    },
                    label = { Text("Guest UID") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_uid_input"),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it.trim()
                        errorMsg = null
                    },
                    label = { Text("Guest Password (64-char hex)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_password_input"),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onAdd(uid, password)) {
                        onDismiss()
                    } else {
                        errorMsg = "Valid numeric UID & min 6-char password required."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GloryOrange, contentColor = TextPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_add_manual_button"),
            ) {
                Text("ADD BOT")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("CANCEL")
            }
        },
    )
}

@Composable
fun GenerateBotsDialog(
    defaultCount: Int,
    region: String,
    onDismiss: () -> Unit,
    onGenerate: (Int) -> Unit,
) {
    val maxBots = com.example.bot.HunterNaming.MAX_BOT_LIMIT
    var count by remember { mutableIntStateOf(defaultCount.coerceIn(1, maxBots)) }
    var textValue by remember { mutableStateOf(count.toString()) }
    val presets = listOf(4, 8, 12, 20, 30)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "GENERATE GUEST BOTS ($region)",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Direct Garena server pe free guest IDs create hongi (Max $maxBots bots).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        OutlinedButton(
                            onClick = {
                                count = preset
                                textValue = preset.toString()
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gen_preset_$preset"),
                        ) {
                            Text(
                                text = "$preset",
                                color = if (count == preset) NeonCyan else TextPrimary,
                                fontWeight = if (count == preset) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            if (count > 1) {
                                count--
                                textValue = count.toString()
                            }
                        },
                        enabled = count > 1,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gen_dialog_minus"),
                    ) {
                        Text("-", style = MaterialTheme.typography.titleLarge)
                    }
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit).take(2)
                            textValue = digits
                            digits.toIntOrNull()?.let { parsed ->
                                count = parsed.coerceIn(1, maxBots)
                            }
                        },
                        label = { Text("Bots (1-$maxBots)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gen_dialog_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            if (count < maxBots) {
                                count++
                                textValue = count.toString()
                            }
                        },
                        enabled = count < maxBots,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gen_dialog_plus"),
                    ) {
                        Text("+", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalCount = (textValue.toIntOrNull() ?: count).coerceIn(1, maxBots)
                    onGenerate(finalCount)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = MaterialTheme.colorScheme.onSecondary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_generate_bots_button"),
            ) {
                Text("CREATE $count", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("CANCEL")
            }
        },
    )
}

@Composable
fun JsonImportExportDialog(
    initialExportJson: String,
    onDismiss: () -> Unit,
    onImport: (String) -> Int,
) {
    val clipboard = LocalClipboardManager.current
    var jsonText by remember { mutableStateOf(initialExportJson) }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "ACCOUNTS.JSON SYNC",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Python accounts.json paste karke import karein ya existing roster copy karein.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(jsonText))
                            feedback = "Copied JSON to clipboard!"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_json_button"),
                    ) {
                        Text("COPY")
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text
                            if (!pasted.isNullOrBlank()) {
                                jsonText = pasted
                                feedback = "Pasted from clipboard."
                            } else {
                                feedback = "Clipboard empty."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("paste_json_button"),
                    ) {
                        Text("PASTE")
                    }
                }
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    label = { Text("JSON Array [{uid, password}]") },
                    maxLines = 7,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .testTag("json_payload_input"),
                )
                if (feedback != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = feedback!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MintLive,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = onImport(jsonText)
                    if (count > 0) {
                        onDismiss()
                    } else {
                        feedback = "No new valid accounts found in JSON."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GloryOrange, contentColor = TextPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_import_json_button"),
            ) {
                Text("IMPORT JSON")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("CLOSE")
            }
        },
    )
}
