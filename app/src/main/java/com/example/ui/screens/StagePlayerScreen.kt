package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ScriptVoicePlayer
import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.render.StageBackdropCache
import com.example.render.StageRenderState
import com.example.render.StageRenderer
import com.example.video.ExportAspectRatio
import com.example.video.ExportProgress
import com.example.video.ExportQuality
import com.example.video.ExportedVideo
import com.example.video.VideoExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StagePlayerScreen(
    project: AnimationProject,
    chapters: List<DramaChapter>,
    initialChapterId: String? = null,
    voicePlayer: ScriptVoicePlayer,
    onExportedVideoReady: (ExportedVideo) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = {
        voicePlayer.stop()
        onBack()
    })

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdropCache = remember(context) { StageBackdropCache(context) }

    DisposableEffect(Unit) {
        onDispose {
            voicePlayer.stop()
            backdropCache.release()
        }
    }

    val effectiveChapters = remember(chapters, project) {
        if (chapters.isNotEmpty()) {
            chapters.sortedBy { it.chapterNumber }
        } else {
            listOf(
                DramaChapter(
                    id = "legacy",
                    projectId = project.id,
                    chapterNumber = 1L,
                    title = "Sura ya 1",
                    stageTheme = project.stageTheme,
                    summary = project.storySummary,
                    lines = project.lines,
                )
            )
        }
    }

    val initialIdx = remember(project.id, initialChapterId, effectiveChapters.size) {
        effectiveChapters.indexOfFirst { it.id == initialChapterId }.takeIf { it >= 0 } ?: 0
    }

    var currentChapterIndex by remember(project.id) { mutableIntStateOf(initialIdx) }
    val safeChapterIndex = currentChapterIndex.coerceIn(0, effectiveChapters.lastIndex)
    val currentChapter = effectiveChapters[safeChapterIndex]
    val lines = currentChapter.lines

    val charMap = remember(project.characters) { project.characters.associateBy { it.id } }
    val fallbackChar = remember(project.characters) {
        project.characters.firstOrNull() ?: ScriptCharacter(id = "default", name = "Msimulizi")
    }

    var currentLineIndex by remember(project.id, safeChapterIndex) { mutableIntStateOf(0) }
    var isPlaying by remember(project.id) { mutableStateOf(false) }
    var isSpeaking by remember(project.id) { mutableStateOf(false) }
    var autoAdvanceChapters by remember { mutableStateOf(true) }
    var showSubtitles by remember { mutableStateOf(true) }
    var showSpeechBubbles by remember { mutableStateOf(false) }
    var stageStyle by remember(project.id) { mutableStateOf(project.resolvedAnimationStyle()) }
    var exportAspectRatio by remember(project.id) {
        mutableStateOf(
            if (project.resolvedAnimationStyle() == AnimationStyle.STORY_CARTOON) {
                ExportAspectRatio.PORTRAIT_9_16
            } else {
                ExportAspectRatio.LANDSCAPE_16_9
            }
        )
    }
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }

    var totalElapsedMs by remember { mutableLongStateOf(0L) }
    var lineElapsedMs by remember(currentLineIndex, safeChapterIndex) { mutableLongStateOf(0L) }
    var exportQuality by remember { mutableStateOf(ExportQuality.HD_720P) }
    var exportAllChapters by remember(effectiveChapters.size) { mutableStateOf(effectiveChapters.size > 1) }
    var exportState by remember { mutableStateOf<ExportProgress?>(null) }
    var pendingSaveVideo by remember { mutableStateOf<ExportedVideo?>(null) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? ->
        val video = pendingSaveVideo
        pendingSaveVideo = null
        if (uri != null && video != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        video.file.inputStream().use { input -> input.copyTo(out) }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Video imehifadhiwa kwenye kifaa!", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Imeshindwa kuhifadhi: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // Continuous 30-60fps animation clock for character actions, blinking & lip sync
    LaunchedEffect(Unit) {
        var lastFrameMs = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val delta = (now - lastFrameMs).coerceIn(0L, 100L)
            lastFrameMs = now
            totalElapsedMs += delta
            if (isPlaying) {
                lineElapsedMs += delta
            }
        }
    }

    // Synchronized TTS, mid-chapter environment switching, and chapter-to-chapter auto-advance
    LaunchedEffect(isPlaying, safeChapterIndex, currentLineIndex, speedMultiplier, lines.size) {
        if (!isPlaying) {
            isSpeaking = false
            voicePlayer.stop()
            return@LaunchedEffect
        }
        if (lines.isEmpty()) {
            if (autoAdvanceChapters && safeChapterIndex < effectiveChapters.lastIndex) {
                currentChapterIndex = safeChapterIndex + 1
                currentLineIndex = 0
            } else {
                isPlaying = false
                isSpeaking = false
            }
            return@LaunchedEffect
        }
        if (currentLineIndex !in lines.indices) {
            isPlaying = false
            isSpeaking = false
            return@LaunchedEffect
        }

        val line = lines[currentLineIndex]
        val speaker = charMap[line.characterId] ?: fallbackChar
        lineElapsedMs = 0L
        isSpeaking = true
        voicePlayer.speakLineAndAwait(
            text = line.dialogue,
            character = speaker,
            speedMultiplier = speedMultiplier,
        )
        isSpeaking = false
        delay(line.pauseAfterMs.coerceIn(150L, 2500L))
        if (isPlaying) {
            if (currentLineIndex < lines.lastIndex) {
                currentLineIndex += 1
            } else if (autoAdvanceChapters && safeChapterIndex < effectiveChapters.lastIndex) {
                delay(450L)
                currentChapterIndex = safeChapterIndex + 1
                currentLineIndex = 0
            } else {
                isPlaying = false
            }
        }
    }

    val activeLine = lines.getOrNull(currentLineIndex)
    val currentSceneTheme = activeLine?.resolvedSceneOverride() ?: currentChapter.resolvedStageTheme()
    val chapterBanner = if (currentLineIndex == 0 && lineElapsedMs < 2400L) {
        currentChapter.title.ifBlank { "Sura ya ${currentChapter.chapterNumber}" }
    } else {
        null
    }
    val mouthOpen = if (isSpeaking && isPlaying) {
        (0.32f + 0.62f * abs(sin(lineElapsedMs * 0.017)).toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val anyExportableLines = if (exportAllChapters) {
        effectiveChapters.any { it.lines.isNotEmpty() }
    } else {
        lines.isNotEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = {
                            voicePlayer.stop()
                            onBack()
                        },
                        modifier = Modifier.testTag("stage_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rudi")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = project.title.ifBlank { "Ukumbi wa Animation" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "Sura ${currentChapter.chapterNumber} • ${currentSceneTheme.displayName} • Mstari ${if (lines.isEmpty()) 0 else currentLineIndex + 1}/${lines.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSpeechBubbles = !showSpeechBubbles }) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = "Viputo vya mazungumzo",
                            tint = if (showSpeechBubbles) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showSubtitles = !showSubtitles }) {
                        Icon(
                            imageVector = Icons.Default.ClosedCaption,
                            contentDescription = "Maneno ya chini",
                            tint = if (showSubtitles) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (effectiveChapters.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    effectiveChapters.forEachIndexed { idx, chap ->
                        FilterChip(
                            selected = idx == safeChapterIndex,
                            onClick = {
                                currentChapterIndex = idx
                                currentLineIndex = 0
                                lineElapsedMs = 0L
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            label = { Text("Sura ${chap.chapterNumber}") },
                        )
                    }
                }
            }

            // Responsive 9:16 TikTok or 16:9 Landscape Live Animation Stage
            val stageRatio = if (exportAspectRatio == ExportAspectRatio.PORTRAIT_9_16) 9f / 16f else 16f / 9f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(max = 330.dp)
                        .aspectRatio(
                            ratio = stageRatio,
                            matchHeightConstraintsFirst = exportAspectRatio == ExportAspectRatio.PORTRAIT_9_16,
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            StageRenderer.drawStageFrame(
                                canvas = canvas.nativeCanvas,
                                width = size.width,
                                height = size.height,
                                state = StageRenderState(
                                    projectId = project.id,
                                    projectTitle = project.title,
                                    stageTheme = currentSceneTheme,
                                    animationStyle = stageStyle,
                                    characters = project.characters,
                                    activeLine = activeLine,
                                    lineElapsedMs = lineElapsedMs,
                                    totalElapsedMs = totalElapsedMs,
                                    mouthOpen = mouthOpen,
                                    showSubtitles = showSubtitles,
                                    showSpeechBubbles = showSpeechBubbles,
                                    chapterBanner = chapterBanner,
                                ),
                                backdropCache = backdropCache,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Playback controls & MP4 Export action
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                isPlaying = false
                                currentChapterIndex = 0
                                currentLineIndex = 0
                                lineElapsedMs = 0L
                            },
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = "Anza upya")
                        }
                        IconButton(
                            onClick = {
                                if (currentLineIndex > 0) {
                                    currentLineIndex -= 1
                                    lineElapsedMs = 0L
                                } else if (safeChapterIndex > 0) {
                                    val prevChap = effectiveChapters[safeChapterIndex - 1]
                                    currentChapterIndex = safeChapterIndex - 1
                                    currentLineIndex = (prevChap.lines.lastIndex).coerceAtLeast(0)
                                    lineElapsedMs = 0L
                                }
                            },
                            enabled = currentLineIndex > 0 || safeChapterIndex > 0,
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Mstari uliopita")
                        }
                        FilledIconButton(
                            onClick = {
                                if (effectiveChapters.any { it.lines.isNotEmpty() }) {
                                    if (!isPlaying && currentLineIndex >= lines.lastIndex && safeChapterIndex >= effectiveChapters.lastIndex && !isSpeaking) {
                                        currentChapterIndex = 0
                                        currentLineIndex = 0
                                    }
                                    isPlaying = !isPlaying
                                }
                            },
                            enabled = effectiveChapters.any { it.lines.isNotEmpty() },
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("stage_play_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Simamisha" else "Cheza",
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (currentLineIndex < lines.lastIndex) {
                                    currentLineIndex += 1
                                    lineElapsedMs = 0L
                                } else if (safeChapterIndex < effectiveChapters.lastIndex) {
                                    currentChapterIndex = safeChapterIndex + 1
                                    currentLineIndex = 0
                                    lineElapsedMs = 0L
                                }
                            },
                            enabled = currentLineIndex < lines.lastIndex || safeChapterIndex < effectiveChapters.lastIndex,
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Mstari unaofuata")
                        }

                        FilterChip(
                            selected = speedMultiplier != 1.0f,
                            onClick = {
                                speedMultiplier = when {
                                    speedMultiplier < 1.0f -> 1.0f
                                    speedMultiplier == 1.0f -> 1.25f
                                    else -> 0.85f
                                }
                            },
                            label = { Text("${speedMultiplier}x") },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimationStyle.entries.forEach { style ->
                            FilterChip(
                                selected = stageStyle == style,
                                onClick = { stageStyle = style },
                                label = { Text(style.displayName) },
                            )
                        }
                        ExportAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = exportAspectRatio == ratio,
                                onClick = { exportAspectRatio = ratio },
                                label = { Text(ratio.label) },
                            )
                        }
                        ExportQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = exportQuality == quality,
                                onClick = { exportQuality = quality },
                                label = { Text(quality.label) },
                            )
                        }
                        if (effectiveChapters.size > 1) {
                            FilterChip(
                                selected = autoAdvanceChapters,
                                onClick = { autoAdvanceChapters = !autoAdvanceChapters },
                                label = { Text("Endelea Sura") },
                            )
                            FilterChip(
                                selected = exportAllChapters,
                                onClick = { exportAllChapters = !exportAllChapters },
                                label = {
                                    Text(
                                        if (exportAllChapters) "Export Sura Zote"
                                        else "Sura ${currentChapter.chapterNumber} Pekee"
                                    )
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = {
                            isPlaying = false
                            voicePlayer.stop()
                            val targetChapters = if (exportAllChapters) {
                                effectiveChapters
                            } else {
                                listOf(currentChapter)
                            }
                            val titleForFile = if (exportAllChapters || effectiveChapters.size == 1) {
                                project.title
                            } else {
                                "${project.title}_Sura_${currentChapter.chapterNumber}"
                            }
                            exportState = ExportProgress.Running("Kuanza kutengeneza video (${exportAspectRatio.label} • ${exportQuality.label})...", 0.05f)
                            scope.launch {
                                val res = VideoExporter.exportProjectToMp4(
                                    context = context,
                                    project = project,
                                    chapters = targetChapters,
                                    voicePlayer = voicePlayer,
                                    quality = exportQuality,
                                    aspectRatio = exportAspectRatio,
                                    animationStyle = stageStyle,
                                    showSubtitles = showSubtitles,
                                    showSpeechBubbles = showSpeechBubbles,
                                    exportTitle = titleForFile,
                                    onProgress = { label, pct ->
                                        exportState = ExportProgress.Running(label, pct)
                                    },
                                )
                                res.onSuccess { exported ->
                                    exportState = ExportProgress.Success(exported)
                                }.onFailure { err ->
                                    exportState = ExportProgress.Error(
                                        err.localizedMessage ?: "Imeshindwa kutengeneza video."
                                    )
                                }
                            }
                        },
                        enabled = anyExportableLines && exportState !is ExportProgress.Running,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_mp4_button"),
                    ) {
                        Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (effectiveChapters.size > 1 && exportAllChapters) {
                                "Tengeneza Video Yote (${exportAspectRatio.label})"
                            } else {
                                "Tengeneza Video (${exportAspectRatio.label})"
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Script Cue Timeline for current chapter
            if (lines.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Sura hii haina mistari bado. Rudi kwenye mhariri kuandika mazungumzo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(lines, key = { _, item -> item.id }) { index, line ->
                        val speaker = charMap[line.characterId] ?: fallbackChar
                        val isCurrent = index == currentLineIndex
                        val accent = Color(StageRenderer.parseColorSafe(speaker.colorHex, android.graphics.Color.RED))
                        val lineScene = line.resolvedSceneOverride()
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentLineIndex = index
                                    lineElapsedMs = 0L
                                    isPlaying = true
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val sceneHint = if (lineScene != null && lineScene != currentChapter.resolvedStageTheme()) {
                                        " • ${lineScene.displayName}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${speaker.name} • ${line.resolvedAction().displayName}$sceneHint",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = line.dialogue,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (val state = exportState) {
        is ExportProgress.Running -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Inatengeneza Video ya MP4") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.stepLabel, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {},
            )
        }
        is ExportProgress.Success -> {
            val video = state.video
            AlertDialog(
                onDismissRequest = { exportState = null },
                title = { Text("Video Iko Tayari!") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Video yako \"${video.title}\" (${video.sizeBytes / 1024} KB) imehifadhiwa.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        FilledTonalButton(
                            onClick = {
                                val uri = VideoExporter.getShareUri(context, video.file)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Shiriki Video"))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Shiriki Video")
                        }
                        FilledTonalButton(
                            onClick = {
                                pendingSaveVideo = video
                                saveDocumentLauncher.launch("${video.title.replace(' ', '_')}.mp4")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hifadhi Kwenye Simu")
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            exportState = null
                            onExportedVideoReady(video)
                        }
                    ) {
                        Text("Tazama Video")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { exportState = null }) {
                        Text("Funga")
                    }
                },
            )
        }
        is ExportProgress.Error -> {
            AlertDialog(
                onDismissRequest = { exportState = null },
                title = { Text("Hitilafu Wakati wa Export") },
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = { exportState = null }) {
                        Text("Sawa")
                    }
                },
            )
        }
        null -> Unit
    }
}
