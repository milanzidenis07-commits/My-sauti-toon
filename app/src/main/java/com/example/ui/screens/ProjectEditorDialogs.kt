package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationStyle
import com.example.data.model.AvatarStyle
import com.example.data.model.CharacterColorPalette
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageAction
import com.example.data.model.StageSlot
import com.example.data.model.StageTheme
import com.example.data.model.VoicePreset
import com.example.render.StageRenderer
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LineEditorDialog(
    initialLine: ScriptLine,
    characters: List<ScriptCharacter>,
    chapterTheme: StageTheme = StageTheme.LIVING_ROOM,
    onDismiss: () -> Unit,
    onSave: (ScriptLine) -> Unit,
) {
    var selectedCharId by remember(initialLine) {
        mutableStateOf(
            if (characters.any { it.id == initialLine.characterId }) initialLine.characterId
            else characters.firstOrNull()?.id.orEmpty()
        )
    }
    var dialogue by remember(initialLine) { mutableStateOf(initialLine.dialogue) }
    var emotion by remember(initialLine) { mutableStateOf(initialLine.resolvedEmotion()) }
    var action by remember(initialLine) { mutableStateOf(initialLine.resolvedAction()) }
    var slot by remember(initialLine) { mutableStateOf(initialLine.resolvedSlot()) }
    var sceneOverride by remember(initialLine) { mutableStateOf(initialLine.resolvedSceneOverride()) }
    var pauseMs by remember(initialLine) { mutableLongStateOf(initialLine.pauseAfterMs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mstari wa Script") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Mhusika", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    characters.forEach { character ->
                        FilterChip(
                            selected = character.id == selectedCharId,
                            onClick = { selectedCharId = character.id },
                            label = { Text(character.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = dialogue,
                    onValueChange = { if (it.length <= 400) dialogue = it },
                    label = { Text("Maneno ya Mhusika") },
                    placeholder = { Text("Mfano: Habari! Twende tukacheze...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("line_dialogue_input"),
                )

                Text("Hisia (Emotion)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Emotion.entries.forEach { item ->
                        FilterChip(
                            selected = emotion == item,
                            onClick = { emotion = item },
                            label = { Text(item.displayName) },
                        )
                    }
                }

                Text("Tendo (Animation)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StageAction.entries.forEach { item ->
                        FilterChip(
                            selected = action == item,
                            onClick = { action = item },
                            label = { Text(item.displayName) },
                        )
                    }
                }

                Text("Nafasi Jukwaani", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageSlot.entries.forEach { item ->
                        FilterChip(
                            selected = slot == item,
                            onClick = { slot = item },
                            label = { Text(item.displayName) },
                        )
                    }
                }

                Text("Mazingira ya Mstari Huu", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = sceneOverride == null,
                        onClick = { sceneOverride = null },
                        label = { Text("Sura (${chapterTheme.displayName})") },
                    )
                    StageTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = sceneOverride == theme,
                            onClick = { sceneOverride = theme },
                            label = { Text(theme.displayName) },
                        )
                    }
                }

                Text(
                    text = "Mapumziko baada ya mstari: ${pauseMs}ms",
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = pauseMs.toFloat(),
                    onValueChange = { pauseMs = it.roundToInt().toLong() },
                    valueRange = 100f..2000f,
                    steps = 18,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialLine.copy(
                            characterId = selectedCharId,
                            dialogue = dialogue.trim(),
                            emotion = emotion.name,
                            action = action.name,
                            positionSlot = slot.name,
                            pauseAfterMs = pauseMs,
                            sceneTheme = sceneOverride?.name.orEmpty(),
                        )
                    )
                },
                enabled = dialogue.isNotBlank() && selectedCharId.isNotBlank(),
                modifier = Modifier.testTag("save_line_button"),
            ) {
                Text("Hifadhi Mstari")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterEditorDialog(
    initialCharacter: ScriptCharacter,
    onTestVoice: (ScriptCharacter) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ScriptCharacter) -> Unit,
) {
    var name by remember(initialCharacter) { mutableStateOf(initialCharacter.name) }
    var avatar by remember(initialCharacter) { mutableStateOf(initialCharacter.resolvedAvatar()) }
    var colorHex by remember(initialCharacter) { mutableStateOf(initialCharacter.colorHex) }
    var preset by remember(initialCharacter) { mutableStateOf(initialCharacter.resolvedPreset()) }
    var pitch by remember(initialCharacter) { mutableDoubleStateOf(initialCharacter.voicePitch) }
    var rate by remember(initialCharacter) { mutableDoubleStateOf(initialCharacter.voiceRate) }
    var languageCode by remember(initialCharacter) { mutableStateOf(initialCharacter.languageCode) }

    fun buildCurrent(): ScriptCharacter = initialCharacter.copy(
        name = name.trim().ifBlank { "Mhusika" }.take(32),
        avatarStyle = avatar.name,
        colorHex = colorHex,
        voicePitch = pitch,
        voiceRate = rate,
        voicePreset = preset.name,
        languageCode = languageCode,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mhusika na Sauti") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 32) name = it },
                    label = { Text("Jina la Mhusika") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_name_input"),
                )

                Text("Muonekano (Avatar)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AvatarStyle.entries.forEach { style ->
                        FilterChip(
                            selected = avatar == style,
                            onClick = { avatar = style },
                            label = { Text(style.displayName) },
                        )
                    }
                }

                Text("Rangi ya Vazi", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CharacterColorPalette.forEach { hex ->
                        val parsed = Color(StageRenderer.parseColorSafe(hex, android.graphics.Color.RED))
                        val isSelected = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parsed)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Text("Lugha ya Sauti", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = languageCode == "sw",
                        onClick = { languageCode = "sw" },
                        label = { Text("Kiswahili") },
                    )
                    FilterChip(
                        selected = languageCode == "en",
                        onClick = { languageCode = "en" },
                        label = { Text("English") },
                    )
                }

                Text("Aina ya Sauti", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    VoicePreset.entries.forEach { item ->
                        FilterChip(
                            selected = preset == item,
                            onClick = {
                                preset = item
                                pitch = item.pitch
                                rate = item.rate
                            },
                            label = { Text(item.displayName) },
                        )
                    }
                }

                Text(
                    text = "Ukali / Uzito wa Sauti (Pitch): ${String.format("%.2f", pitch)}",
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = pitch.toFloat(),
                    onValueChange = { pitch = it.toDouble() },
                    valueRange = 0.55f..1.65f,
                )

                Text(
                    text = "Kasi ya Kuongea (Speed): ${String.format("%.2f", rate)}",
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = rate.toFloat(),
                    onValueChange = { rate = it.toDouble() },
                    valueRange = 0.65f..1.55f,
                )

                FilledTonalButton(
                    onClick = { onTestVoice(buildCurrent()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_test_voice_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Jaribu Sauti")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(buildCurrent()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_character_button"),
            ) {
                Text("Hifadhi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        },
    )
}

@Composable
fun PasteScriptDialog(
    onDismiss: () -> Unit,
    onImport: (String, Boolean) -> Unit,
) {
    var rawText by remember {
        mutableStateOf(
            "Neema: Musa, kwa nini unalia? Daktari alisema nitapona!\n" +
                "Musa: Sitaki kukupoteza dada yangu, tuko hospitalini pamoja.\n" +
                "Daktari: Habari njema! Vipimo vimetoka safi kabisa!"
        )
    }
    var replaceExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bandika Script Yoyote") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Bandika script au hadithi kama kawaida — app itatambua wahusika, sauti, hisia, tendo na mandhari yenyewe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    minLines = 5,
                    maxLines = 9,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_script_input"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { replaceExisting = !replaceExisting },
                ) {
                    Checkbox(
                        checked = replaceExisting,
                        onCheckedChange = { replaceExisting = it },
                    )
                    Text(
                        text = "Badilisha mistari iliyopo",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawText, replaceExisting) },
                enabled = rawText.isNotBlank(),
                modifier = Modifier.testTag("import_script_confirm_button"),
            ) {
                Text("Chambua & Ingiza")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ghairi")
            }
        },
    )
}

@Composable
fun QuickAutoScriptDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreateAndPlay: (rawScript: String, title: String, style: AnimationStyle, openEditorInstead: Boolean) -> Unit,
) {
    var titleInput by remember { mutableStateOf("") }
    var rawScript by remember {
        mutableStateOf(
            "Neema: Musa, mbona unalia hospitalini hivi? Nitaishi!\n" +
                "Musa: Sitaki kukupoteza dada yangu! Nimeahidi kuwa nawe.\n" +
                "Daktari: Hongera! Vipimo vimekuwa safi sana, kesho mnarudi nyumbani!"
        )
    }
    var selectedStyle by remember { mutableStateOf(AnimationStyle.STORY_CARTOON) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Weka Script • Ijichambue Yenyewe") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Bandika script au riwaya hapa chini. App itatambua wahusika, sauti zao, hisia, mazingira (kama Hospitalini, Sebuleni, Kijijini) na sura zenyewe!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { if (it.length <= 80) titleInput = it },
                    label = { Text("Jina la Tamthilia (hiari)") },
                    placeholder = { Text("Litaandikwa lenyewe ukiliacha wazi...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_script_title_input"),
                )
                Text("Mtindo wa Animation", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimationStyle.entries.forEach { style ->
                        FilterChip(
                            selected = selectedStyle == style,
                            onClick = { selectedStyle = style },
                            label = { Text(style.displayName) },
                        )
                    }
                }
                OutlinedTextField(
                    value = rawScript,
                    onValueChange = { rawScript = it },
                    label = { Text("Bandika Script / Hadithi Yako") },
                    placeholder = { Text("Mfano:\nJuma: Habari Amina!\nAmina: Safi kabisa, twende sokoni!") },
                    minLines = 6,
                    maxLines = 11,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_script_body_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreateAndPlay(rawScript, titleInput, selectedStyle, false) },
                enabled = rawScript.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("quick_script_play_button"),
            ) {
                Text("Chambua & Cheza")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onCreateAndPlay(rawScript, titleInput, selectedStyle, true) },
                    enabled = rawScript.isNotBlank() && !isBusy,
                ) {
                    Text("Hariri")
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                ) {
                    Text("Ghairi")
                }
            }
        },
    )
}
