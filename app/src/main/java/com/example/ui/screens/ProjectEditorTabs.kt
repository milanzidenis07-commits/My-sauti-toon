package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationStyle
import com.example.data.model.CharacterMemory
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.StageTheme
import com.example.data.model.StoryContinuityHelper
import com.example.render.StageBackdropCache
import com.example.render.StageRenderer

@Composable
fun CastEditorTab(
    characters: List<ScriptCharacter>,
    onEditCharacter: (ScriptCharacter) -> Unit,
    onTestVoice: (ScriptCharacter) -> Unit,
    onDeleteCharacter: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(characters, key = { it.id }) { character ->
            val accent = Color(StageRenderer.parseColorSafe(character.colorHex, android.graphics.Color.RED))
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditCharacter(character) },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = character.name.take(2).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = character.name,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${character.resolvedAvatar().displayName} • ${character.resolvedPreset().displayName} (${if (character.languageCode == "sw") "SW" else "EN"})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { onTestVoice(character) },
                        modifier = Modifier.testTag("test_voice_${character.id}"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Jaribu sauti ya ${character.name}",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { onDeleteCharacter(character.id) },
                        enabled = characters.size > 1,
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Futa mhusika",
                            tint = if (characters.size > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContinuityMemoryTab(
    storySummary: String,
    continuityNotes: List<String>,
    chapters: List<DramaChapter>,
    characters: List<ScriptCharacter>,
    characterMemories: List<CharacterMemory>,
    onUpdateStorySummary: (String) -> Unit,
    onAddContinuityNote: (String) -> Unit,
    onRemoveContinuityNote: (Int) -> Unit,
    onInsertRecapLine: () -> Unit,
) {
    var noteInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.HistoryEdu,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Kumbukumbu ya Tamthilia",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Muhtasari na kumbukumbu za mazungumzo ya wahusika zinahifadhiwa kutoka sura moja kwenda nyingine ili hadithi isipoteze mtiririko.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onInsertRecapLine,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("insert_recap_line_button"),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Weka Muhtasari wa Sura Iliyopita Kwenye Script")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = storySummary,
                onValueChange = onUpdateStorySummary,
                label = { Text("Muhtasari Mkuu wa Riwaya / Tamthilia") },
                placeholder = { Text("Eleza msingi wa hadithi ili ukumbuke unapoandika sura zinazofuata...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_summary_input"),
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mambo Muhimu ya Kukumbuka (Continuity)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { if (it.length <= 200) noteInput = it },
                        placeholder = { Text("Mfano: Juma ana ufunguo wa shaba...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("continuity_note_input"),
                    )
                    Button(
                        onClick = {
                            onAddContinuityNote(noteInput)
                            noteInput = ""
                        },
                        enabled = noteInput.isNotBlank(),
                        modifier = Modifier.testTag("add_continuity_note_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Ongeza kumbukumbu")
                    }
                }
            }
        }

        if (continuityNotes.isNotEmpty()) {
            itemsIndexed(continuityNotes) { idx, note ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdded,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onRemoveContinuityNote(idx) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Ondoa kumbukumbu",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (chapters.isNotEmpty()) {
            item {
                Text(
                    text = "Mtiririko wa Sura (${chapters.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(chapters, key = { it.id }) { chapter ->
                val summaryText = chapter.summary.ifBlank {
                    StoryContinuityHelper.buildAutoChapterSummary(chapter, characters)
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Sura ${chapter.chapterNumber}: ${chapter.title.ifBlank { "Bila Jina" }} • ${chapter.resolvedStageTheme().displayName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (characterMemories.isNotEmpty()) {
            item {
                Text(
                    text = "Kumbukumbu ya Mazungumzo kwa Kila Mhusika",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(characterMemories, key = { it.character.id }) { memory ->
                val accent = Color(StageRenderer.parseColorSafe(memory.character.colorHex, android.graphics.Color.RED))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = memory.character.name.take(1).uppercase(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = memory.character.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                val sceneLabel = memory.lastScene?.displayName ?: "Haijapangwa"
                                Text(
                                    text = "${memory.totalLines} mistari • Hisia: ${memory.lastEmotion.displayName} • Mahali: $sceneLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (memory.recentQuotes.isEmpty()) {
                            Text(
                                text = "Bado hajazungumza kwenye sura zilizopo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            memory.recentQuotes.forEach { quote ->
                                Text(
                                    text = "• $quote",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StageSettingsTab(
    projectId: String,
    title: String,
    chapterTitle: String,
    selectedTheme: StageTheme,
    selectedStyle: AnimationStyle,
    onTitleChange: (String) -> Unit,
    onChapterTitleChange: (String) -> Unit,
    onThemeSelect: (StageTheme) -> Unit,
    onStyleSelect: (AnimationStyle) -> Unit,
) {
    val context = LocalContext.current
    var hasCustomPhoto by remember(projectId) {
        mutableStateOf(StageBackdropCache.hasCustomBackdrop(context, projectId))
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val saved = StageBackdropCache.saveCustomBackdropFromUri(context, projectId, uri)
            if (saved) {
                hasCustomPhoto = true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text("Jina la Tamthilia / Mradi") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_title_input"),
            )
        }
        item {
            OutlinedTextField(
                value = chapterTitle,
                onValueChange = onChapterTitleChange,
                label = { Text("Jina la Sura Hii") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chapter_title_input"),
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Mtindo wa Animation",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimationStyle.entries.forEach { style ->
                        val active = style == selectedStyle
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (active) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { onStyleSelect(style) },
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = style.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = style.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Mazingira Halisi (Picha Kutoka Simuni)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (hasCustomPhoto) {
                            "Unatumia picha yako halisi kama mandhari ya jukwaa."
                        } else {
                            "Chagua picha yoyote halisi (chumba, mtaa, ofisi, au mandhari) kutoka kwenye simu yako ili wahusika wachezee humo."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("pick_real_backdrop_button"),
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasCustomPhoto) "Badilisha Picha" else "Chagua Picha Halisi")
                        }
                        if (hasCustomPhoto) {
                            FilledTonalButton(
                                onClick = {
                                    StageBackdropCache.clearCustomBackdrop(context, projectId)
                                    hasCustomPhoto = false
                                }
                            ) {
                                Text("Ondoa Picha")
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "Mandhari Kuu ya Sura Hii",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(StageTheme.entries) { theme ->
            val isSelected = !hasCustomPhoto && theme == selectedTheme
            Card(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (isSelected) 2.5.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clickable {
                        if (hasCustomPhoto) {
                            StageBackdropCache.clearCustomBackdrop(context, projectId)
                            hasCustomPhoto = false
                        }
                        onThemeSelect(theme)
                    },
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StagePreviewThumb(
                        theme = theme,
                        modifier = Modifier
                            .size(width = 112.dp, height = 66.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(theme.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isSelected) "Imechaguliwa kwa sura hii" else "Gusa kuchagua mandhari haya",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
