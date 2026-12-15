package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ScriptVoicePlayer
import com.example.data.model.AnimationProject
import com.example.data.model.CharacterMemory
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageTheme
import com.example.render.StageRenderer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectEditorScreen(
    project: AnimationProject,
    chapters: List<DramaChapter>,
    activeChapter: DramaChapter?,
    characterMemories: List<CharacterMemory>,
    isSaving: Boolean,
    voicePlayer: ScriptVoicePlayer,
    onSelectChapter: (DramaChapter) -> Unit,
    onAddChapter: () -> Unit,
    onDeleteChapter: (String) -> Unit,
    onUpdateChapter: ((DramaChapter) -> DramaChapter) -> Unit,
    onUpdateProject: ((AnimationProject) -> AnimationProject) -> Unit,
    onAddOrUpdateCharacter: (ScriptCharacter) -> Unit,
    onCreateCharacterStub: () -> ScriptCharacter,
    onRemoveCharacter: (String) -> Unit,
    onAddOrUpdateLine: (ScriptLine) -> Unit,
    onCreateLineStub: () -> ScriptLine,
    onMoveLine: (Int, Int) -> Unit,
    onRemoveLine: (String) -> Unit,
    onImportScript: (String, Boolean) -> Unit,
    onUpdateStorySummary: (String) -> Unit,
    onAddContinuityNote: (String) -> Unit,
    onRemoveContinuityNote: (Int) -> Unit,
    onInsertRecapLine: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenStage: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingLine by remember { mutableStateOf<ScriptLine?>(null) }
    var editingCharacter by remember { mutableStateOf<ScriptCharacter?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pendingDeleteChapter by remember { mutableStateOf<DramaChapter?>(null) }

    val scope = rememberCoroutineScope()
    val charMap = remember(project.characters) { project.characters.associateBy { it.id } }
    val currentChapter = activeChapter ?: chapters.firstOrNull()
    val activeLines = currentChapter?.lines ?: project.lines
    val anyPlayableLines = chapters.any { it.lines.isNotEmpty() } || activeLines.isNotEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = project.title.ifBlank { "Tamthilia" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (currentChapter != null) {
                            Text(
                                text = "Sura ${currentChapter.chapterNumber}: ${currentChapter.resolvedStageTheme().displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSaveProject,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("save_project_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Save, contentDescription = "Hifadhi tamthilia")
                        }
                    }
                    Button(
                        onClick = {
                            onSaveProject()
                            onOpenStage()
                        },
                        enabled = anyPlayableLines,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("open_stage_button"),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cheza")
                    }
                },
            )
        },
        floatingActionButton = {
            when (selectedTab) {
                0 -> FloatingActionButton(
                    onClick = { editingLine = onCreateLineStub() },
                    modifier = Modifier.testTag("add_line_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ongeza mstari")
                }
                1 -> FloatingActionButton(
                    onClick = { editingCharacter = onCreateCharacterStub() },
                    modifier = Modifier.testTag("add_character_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ongeza mhusika")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Chapter Bar: quick switch between chapters & add next chapter
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(chapters, key = { it.id }) { chap ->
                    val isSelected = currentChapter?.id == chap.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectChapter(chap) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text("Sura ${chap.chapterNumber} (${chap.lines.size})")
                        },
                        modifier = Modifier.testTag("chapter_chip_${chap.chapterNumber}"),
                    )
                }
                item {
                    FilledTonalButton(
                        onClick = onAddChapter,
                        enabled = !isSaving,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("add_chapter_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sura Mpya")
                    }
                }
            }

            val tabs = listOf(
                "Script (${activeLines.size})",
                "Wahusika (${project.characters.size})",
                "Kumbukumbu",
                "Jukwaa",
            )
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
            ) {
                tabs.forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("editor_tab_$index"),
                    )
                }
            }

            when (selectedTab) {
                0 -> ScriptLinesTab(
                    chapter = currentChapter,
                    canDeleteChapter = chapters.size > 1 && currentChapter != null,
                    lines = activeLines,
                    charMap = charMap,
                    onChapterTitleChange = { title ->
                        onUpdateChapter { it.copy(title = title.take(80)) }
                    },
                    onChapterSummaryChange = { summary ->
                        onUpdateChapter { it.copy(summary = summary.take(1000)) }
                    },
                    onDeleteChapterClick = {
                        if (currentChapter != null) pendingDeleteChapter = currentChapter
                    },
                    onPasteClick = { showPasteDialog = true },
                    onAddClick = { editingLine = onCreateLineStub() },
                    onEditLine = { editingLine = it },
                    onMoveLine = onMoveLine,
                    onDeleteLine = onRemoveLine,
                )
                1 -> CastEditorTab(
                    characters = project.characters,
                    onEditCharacter = { editingCharacter = it },
                    onTestVoice = { character ->
                        scope.launch {
                            voicePlayer.speakPreview(
                                character = character,
                                sampleText = if (character.languageCode == "sw") {
                                    "Habari! Mimi ni ${character.name}."
                                } else {
                                    "Hello! My name is ${character.name}."
                                },
                            )
                        }
                    },
                    onDeleteCharacter = onRemoveCharacter,
                )
                2 -> ContinuityMemoryTab(
                    storySummary = project.storySummary,
                    continuityNotes = project.continuityNotes,
                    chapters = chapters,
                    characters = project.characters,
                    characterMemories = characterMemories,
                    onUpdateStorySummary = onUpdateStorySummary,
                    onAddContinuityNote = onAddContinuityNote,
                    onRemoveContinuityNote = onRemoveContinuityNote,
                    onInsertRecapLine = {
                        onInsertRecapLine()
                        selectedTab = 0
                    },
                )
                3 -> StageSettingsTab(
                    projectId = project.id,
                    title = project.title,
                    chapterTitle = currentChapter?.title.orEmpty(),
                    selectedTheme = currentChapter?.resolvedStageTheme() ?: project.resolvedStageTheme(),
                    selectedStyle = project.resolvedAnimationStyle(),
                    onTitleChange = { newTitle ->
                        onUpdateProject { it.copy(title = newTitle.take(80)) }
                    },
                    onChapterTitleChange = { newChapTitle ->
                        onUpdateChapter { it.copy(title = newChapTitle.take(80)) }
                    },
                    onThemeSelect = { theme ->
                        onUpdateChapter { it.copy(stageTheme = theme.name) }
                        if ((currentChapter?.chapterNumber ?: 1L) == 1L) {
                            onUpdateProject { it.copy(stageTheme = theme.name) }
                        }
                    },
                    onStyleSelect = { style ->
                        onUpdateProject { it.copy(animationStyle = style.name) }
                    },
                )
            }
        }
    }

    editingLine?.let { line ->
        LineEditorDialog(
            initialLine = line,
            characters = project.characters,
            chapterTheme = currentChapter?.resolvedStageTheme() ?: project.resolvedStageTheme(),
            onDismiss = { editingLine = null },
            onSave = { updated ->
                onAddOrUpdateLine(updated)
                editingLine = null
            },
        )
    }

    editingCharacter?.let { character ->
        CharacterEditorDialog(
            initialCharacter = character,
            onTestVoice = { tested ->
                scope.launch {
                    voicePlayer.speakPreview(
                        character = tested,
                        sampleText = if (tested.languageCode == "sw") {
                            "Hii ni sauti yangu mpya, mimi ni ${tested.name}."
                        } else {
                            "This is my voice, I am ${tested.name}."
                        },
                    )
                }
            },
            onDismiss = { editingCharacter = null },
            onSave = { saved ->
                onAddOrUpdateCharacter(saved)
                editingCharacter = null
            },
        )
    }

    if (showPasteDialog) {
        PasteScriptDialog(
            onDismiss = { showPasteDialog = false },
            onImport = { raw, replace ->
                onImportScript(raw, replace)
                showPasteDialog = false
            },
        )
    }

    pendingDeleteChapter?.let { chap ->
        AlertDialog(
            onDismissRequest = { pendingDeleteChapter = null },
            title = { Text("Futa Sura ya ${chap.chapterNumber}?") },
            text = { Text("Una uhakika unataka kufuta \"${chap.title}\" na mistari yake yote?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteChapter(chap.id)
                        pendingDeleteChapter = null
                    }
                ) {
                    Text("Futa Sura")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChapter = null }) {
                    Text("Ghairi")
                }
            },
        )
    }
}

@Composable
private fun ScriptLinesTab(
    chapter: DramaChapter?,
    canDeleteChapter: Boolean,
    lines: List<ScriptLine>,
    charMap: Map<String, ScriptCharacter>,
    onChapterTitleChange: (String) -> Unit,
    onChapterSummaryChange: (String) -> Unit,
    onDeleteChapterClick: () -> Unit,
    onPasteClick: () -> Unit,
    onAddClick: () -> Unit,
    onEditLine: (ScriptLine) -> Unit,
    onMoveLine: (Int, Int) -> Unit,
    onDeleteLine: (String) -> Unit,
) {
    val defaultTheme = chapter?.resolvedStageTheme() ?: StageTheme.PARK

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (chapter != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = chapter.title,
                                onValueChange = onChapterTitleChange,
                                label = { Text("Kichwa cha Sura ${chapter.chapterNumber}") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            if (canDeleteChapter) {
                                IconButton(onClick = onDeleteChapterClick) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Futa sura hii",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = chapter.summary,
                            onValueChange = onChapterSummaryChange,
                            label = { Text("Kumbukumbu fupi ya sura hii (hiari)") },
                            placeholder = { Text("Inatunzwa moja kwa moja ukihifadhi...") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onPasteClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_script_button"),
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bandika Script")
                }
                Button(
                    onClick = onAddClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mstari Mpya")
                }
            }
        }

        if (lines.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Bado hujaongeza mistari kwenye sura hii. Gusa 'Mstari Mpya' au 'Bandika Script' kuanza!",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            itemsIndexed(lines, key = { _, item -> item.id }) { index, line ->
                val character = charMap[line.characterId]
                val accent = Color(
                    StageRenderer.parseColorSafe(character?.colorHex ?: "#FF5E3A", android.graphics.Color.RED)
                )
                val sceneOverride = line.resolvedSceneOverride()
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditLine(line) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = (index + 1).toString(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = character?.name ?: "Mhusika",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = "${line.resolvedEmotion().displayName} • ${line.resolvedAction().displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (sceneOverride != null && sceneOverride != defaultTheme) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Landscape,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        Text(
                                            text = "Mazingira: ${sceneOverride.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = line.dialogue,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onMoveLine(index, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Sogeza juu", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveLine(index, 1) },
                                    enabled = index < lines.lastIndex,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Sogeza chini", modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { onEditLine(line) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Hariri mstari", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteLine(line.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Futa mstari",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
