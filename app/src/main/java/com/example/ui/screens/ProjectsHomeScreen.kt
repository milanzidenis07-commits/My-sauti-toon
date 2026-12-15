package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimationProject
import com.example.data.model.ScriptTemplate
import com.example.data.model.StageTheme
import com.example.data.model.StarterTemplates
import com.example.ui.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsHomeScreen(
    projectsState: UiState<List<AnimationProject>>,
    isCreating: Boolean,
    isLocalMode: Boolean = false,
    onQuickAutoScript: (rawScript: String, title: String, style: com.example.data.model.AnimationStyle, openEditorInstead: Boolean) -> Unit,
    onCreateFromTemplate: (ScriptTemplate) -> Unit,
    onEditProject: (AnimationProject) -> Unit,
    onPlayProject: (AnimationProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<AnimationProject?>(null) }
    var showQuickScriptDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "SautiToon Studio",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = if (isLocalMode) {
                                "Hifadhi ya Simu • Andika script na uunde video"
                            } else {
                                "Andika script • Cheza na sauti"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (!isLocalMode) {
                        IconButton(
                            onClick = onSignOutClick,
                            modifier = Modifier.testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Toka kwenye akaunti",
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onCreateFromTemplate(StarterTemplates.blankProjectTemplate()) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_blank_project_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Unda mradi mpya")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 96.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Weka Script Tu • Ijichambue Yenyewe",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "Bandika hadithi au mazungumzo yoyote — app itatambua wahusika, sauti, hisia na mandhari yenyewe bila mambo mengi!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Button(
                            onClick = { showQuickScriptDialog = true },
                            enabled = !isCreating,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("quick_auto_script_button"),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Bandika Script & Cheza Moja kwa Moja")
                        }
                    }
                }
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MovieFilter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Mifano ya Kujaribu Haraka",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(StarterTemplates.templates, key = { it.id }) { tpl ->
                            TemplateCard(
                                template = tpl,
                                enabled = !isCreating,
                                onClick = { onCreateFromTemplate(tpl) },
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Miradi Yako ya Animation",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
            }

            when (projectsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = projectsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    val projects = projectsState.data
                    if (projects.isEmpty()) {
                        item {
                            EmptyProjectsCard(
                                onNewBlank = { onCreateFromTemplate(StarterTemplates.blankProjectTemplate()) },
                                onStarterSample = { onCreateFromTemplate(StarterTemplates.templates.first()) },
                            )
                        }
                    } else {
                        items(projects, key = { it.id }) { project ->
                            ProjectCard(
                                project = project,
                                onEdit = { onEditProject(project) },
                                onPlay = { onPlayProject(project) },
                                onDelete = { pendingDelete = project },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickScriptDialog) {
        QuickAutoScriptDialog(
            isBusy = isCreating,
            onDismiss = { showQuickScriptDialog = false },
            onCreateAndPlay = { raw, title, style, openEditorInstead ->
                showQuickScriptDialog = false
                onQuickAutoScript(raw, title, style, openEditorInstead)
            },
        )
    }

    pendingDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Futa Mradi?") },
            text = { Text("Una uhakika unataka kufuta \"${project.title}\"? Hatua hii haiwezi kurudishwa.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(project.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Futa")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Ghairi")
                }
            },
        )
    }
}

@Composable
private fun TemplateCard(
    template: ScriptTemplate,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .width(216.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("template_card_${template.id}"),
    ) {
        Column {
            StagePreviewThumb(
                theme = template.stageTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val totalTemplateLines = if (template.chapters.isNotEmpty()) {
                    template.chapters.sumOf { it.lines.size }
                } else {
                    template.lines.size
                }
                val chapLabel = if (template.chapters.isNotEmpty()) {
                    "${template.chapters.size} sura • "
                } else {
                    ""
                }
                Text(
                    text = "$chapLabel${template.characters.size} wahusika • $totalTemplateLines mistari",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: AnimationProject,
    onEdit: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = project.resolvedStageTheme()
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Box {
                StagePreviewThumb(
                    theme = theme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = "${theme.displayName} • ${project.resolvedAnimationStyle().displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Futa mradi",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                val metaParts = buildList {
                    add("${project.characters.size} wahusika")
                    if (project.lines.isNotEmpty()) add("${project.lines.size} mistari")
                    if (project.continuityNotes.isNotEmpty()) add("${project.continuityNotes.size} kumbukumbu")
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (project.storySummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = project.storySummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_project_${project.id}"),
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hariri Sura")
                    }
                    Button(
                        onClick = onPlay,
                        enabled = project.characters.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("play_project_${project.id}"),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cheza")
                    }
                }
            }
        }
    }
}

@Composable
fun StagePreviewThumb(
    theme: StageTheme,
    modifier: Modifier = Modifier,
) {
    val resId = theme.drawableRes
    if (resId != null) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = theme.displayName,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        val brush = when (theme) {
            StageTheme.CLASSROOM -> Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.tertiaryContainer)
            )
            StageTheme.SUNSET -> Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
            )
            StageTheme.LIVING_ROOM -> Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.primary)
            )
            StageTheme.VILLAGE -> Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.secondary)
            )
            else -> Brush.verticalGradient(
                listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer)
            )
        }
        Box(
            modifier = modifier.background(brush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.MovieFilter,
                contentDescription = theme.displayName,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun EmptyProjectsCard(
    onNewBlank: () -> Unit,
    onStarterSample: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Default.MovieFilter,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Bado Huna Mradi",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Unda mradi mpya wa script au chagua mfano hapo juu kuona wahusika wakicheza kwa sauti!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = onStarterSample) {
                    Text("Jaribu Mfano")
                }
                Button(onClick = onNewBlank) {
                    Text("Andika Script")
                }
            }
        }
    }
}
