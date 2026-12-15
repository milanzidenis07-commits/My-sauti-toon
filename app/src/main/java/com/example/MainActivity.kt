package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.ScriptVoicePlayer
import com.example.data.firebase.ProjectRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.data.local.LocalProjectRepository
import com.example.ui.StudioViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ProjectEditorScreen
import com.example.ui.screens.ProjectsHomeScreen
import com.example.ui.screens.StagePlayerScreen
import com.example.ui.screens.VideosGalleryScreen
import com.example.ui.theme.SautiToonTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_PROJECTS = "projects"
private const val ROUTE_VIDEOS = "videos"
private const val ROUTE_EDITOR = "editor"
private const val ROUTE_STAGE = "stage"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SautiToonTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val hasFirebase = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }

    if (!hasFirebase) {
        MainStudioShell(currentUserId = "local_studio", isLocalMode = true)
    } else {
        val auth = remember { Firebase.auth }
        val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
        val user = currentUser

        if (user == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            val uid = user.uid
            key(uid) {
                MainStudioShell(currentUserId = uid, isLocalMode = false)
            }
        }
    }
}

@Composable
private fun MainStudioShell(
    currentUserId: String,
    isLocalMode: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = "${currentUserId}_$isLocalMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val repo = if (isLocalMode) {
                    LocalProjectRepository(app)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    ProjectRepository(db)
                }
                StudioViewModel(repo, currentUserId)
            }
        },
    )

    val voicePlayer = remember(context) { ScriptVoicePlayer(context) }
    DisposableEffect(voicePlayer) {
        onDispose { voicePlayer.release() }
    }

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val activeDraft by viewModel.activeDraft.collectAsStateWithLifecycle()
    val activeChapterDraft by viewModel.activeChapterDraft.collectAsStateWithLifecycle()
    val effectiveChapters by viewModel.effectiveChapters.collectAsStateWithLifecycle()
    val characterMemories by viewModel.characterMemories.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_PROJECTS

    var pendingVideoPath by remember { mutableStateOf<String?>(null) }

    val showTopLevelNav = currentRoute == ROUTE_PROJECTS || currentRoute == ROUTE_VIDEOS

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_PROJECTS,
                            onClick = {
                                navController.navigate(ROUTE_PROJECTS) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_PROJECTS) { inclusive = false }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PROJECTS) {
                                        Icons.Filled.MovieCreation
                                    } else {
                                        Icons.Outlined.MovieCreation
                                    },
                                    contentDescription = stringResource(id = R.string.nav_projects),
                                )
                            },
                            label = { Text(stringResource(id = R.string.nav_projects)) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_VIDEOS,
                            onClick = {
                                navController.navigate(ROUTE_VIDEOS) {
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_VIDEOS) {
                                        Icons.Filled.VideoLibrary
                                    } else {
                                        Icons.Outlined.VideoLibrary
                                    },
                                    contentDescription = stringResource(id = R.string.nav_videos),
                                )
                            },
                            label = { Text(stringResource(id = R.string.nav_videos)) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_PROJECTS,
                            onClick = {
                                navController.navigate(ROUTE_PROJECTS) {
                                    launchSingleTop = true
                                    popUpTo(ROUTE_PROJECTS) { inclusive = false }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_PROJECTS) {
                                        Icons.Filled.MovieCreation
                                    } else {
                                        Icons.Outlined.MovieCreation
                                    },
                                    contentDescription = stringResource(id = R.string.nav_projects),
                                )
                            },
                            label = { Text(stringResource(id = R.string.nav_projects)) },
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_VIDEOS,
                            onClick = {
                                navController.navigate(ROUTE_VIDEOS) {
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_VIDEOS) {
                                        Icons.Filled.VideoLibrary
                                    } else {
                                        Icons.Outlined.VideoLibrary
                                    },
                                    contentDescription = stringResource(id = R.string.nav_videos),
                                )
                            },
                            label = { Text(stringResource(id = R.string.nav_videos)) },
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_PROJECTS,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(ROUTE_PROJECTS) {
                        ProjectsHomeScreen(
                            projectsState = projectsState,
                            isCreating = isSaving,
                            isLocalMode = isLocalMode,
                            onQuickAutoScript = { rawScript, title, style, openEditorInstead ->
                                viewModel.createFromRawScript(
                                    rawScript = rawScript,
                                    preferredTitle = title,
                                    animationStyle = style,
                                ) {
                                    navController.navigate(if (openEditorInstead) ROUTE_EDITOR else ROUTE_STAGE)
                                }
                            },
                            onCreateFromTemplate = { template ->
                                viewModel.createFromTemplate(template) {
                                    navController.navigate(ROUTE_EDITOR)
                                }
                            },
                            onEditProject = { project ->
                                viewModel.openProject(project)
                                navController.navigate(ROUTE_EDITOR)
                            },
                            onPlayProject = { project ->
                                viewModel.openProject(project)
                                navController.navigate(ROUTE_STAGE)
                            },
                            onDeleteProject = { id -> viewModel.deleteProject(id) },
                            onSignOutClick = {
                                voicePlayer.stop()
                                if (!isLocalMode) {
                                    signOut(credentialManager, scope)
                                }
                            },
                        )
                    }

                    composable(ROUTE_VIDEOS) {
                        VideosGalleryScreen(
                            initialVideoPath = pendingVideoPath,
                            onClearInitialVideo = { pendingVideoPath = null },
                        )
                    }

                    composable(ROUTE_EDITOR) {
                        val project = activeDraft
                        if (project != null) {
                            ProjectEditorScreen(
                                project = project,
                                chapters = effectiveChapters,
                                activeChapter = activeChapterDraft,
                                characterMemories = characterMemories,
                                isSaving = isSaving,
                                voicePlayer = voicePlayer,
                                onSelectChapter = viewModel::selectChapter,
                                onAddChapter = viewModel::createNextChapter,
                                onDeleteChapter = viewModel::deleteChapter,
                                onUpdateChapter = viewModel::updateChapterDraft,
                                onUpdateProject = viewModel::updateDraft,
                                onAddOrUpdateCharacter = viewModel::addOrUpdateCharacter,
                                onCreateCharacterStub = viewModel::createNewCharacterStub,
                                onRemoveCharacter = viewModel::removeCharacter,
                                onAddOrUpdateLine = viewModel::addOrUpdateLine,
                                onCreateLineStub = viewModel::createNewLineStub,
                                onMoveLine = viewModel::moveLine,
                                onRemoveLine = viewModel::removeLine,
                                onImportScript = viewModel::importParsedScript,
                                onUpdateStorySummary = viewModel::updateStorySummary,
                                onAddContinuityNote = viewModel::addContinuityNote,
                                onRemoveContinuityNote = viewModel::removeContinuityNote,
                                onInsertRecapLine = viewModel::insertRecapNarrationLine,
                                onSaveProject = { viewModel.saveDraft() },
                                onOpenStage = { navController.navigate(ROUTE_STAGE) },
                                onBack = {
                                    voicePlayer.stop()
                                    navController.popBackStack()
                                },
                            )
                        }
                    }

                    composable(ROUTE_STAGE) {
                        val project = activeDraft
                        if (project != null) {
                            StagePlayerScreen(
                                project = project,
                                chapters = effectiveChapters,
                                initialChapterId = activeChapterDraft?.id,
                                voicePlayer = voicePlayer,
                                onExportedVideoReady = { exported ->
                                    pendingVideoPath = exported.file.absolutePath
                                    navController.navigate(ROUTE_VIDEOS) {
                                        popUpTo(ROUTE_PROJECTS) { inclusive = false }
                                    }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
