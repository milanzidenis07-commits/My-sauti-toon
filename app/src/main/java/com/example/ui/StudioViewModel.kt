package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StudioRepository
import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.AvatarStyle
import com.example.data.model.CharacterColorPalette
import com.example.data.model.CharacterMemory
import com.example.data.model.DramaChapter
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.ScriptParser
import com.example.data.model.ScriptTemplate
import com.example.data.model.StageAction
import com.example.data.model.StageSlot
import com.example.data.model.StageTheme
import com.example.data.model.StoryContinuityHelper
import com.example.data.model.VoicePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: StudioRepository,
    val currentUserId: String,
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<AnimationProject>>> =
        repository.observeProjects(currentUserId)
            .map<List<AnimationProject>, UiState<List<AnimationProject>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: "Imeshindwa kupakia miradi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    private val _activeDraft = MutableStateFlow<AnimationProject?>(null)
    val activeDraft: StateFlow<AnimationProject?> = _activeDraft.asStateFlow()

    private val _activeChapterDraft = MutableStateFlow<DramaChapter?>(null)
    val activeChapterDraft: StateFlow<DramaChapter?> = _activeChapterDraft.asStateFlow()

    val chaptersState: StateFlow<UiState<List<DramaChapter>>> =
        _activeDraft
            .map { it?.id.orEmpty() }
            .distinctUntilChanged()
            .flatMapLatest { projectId ->
                if (projectId.isBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeChapters(currentUserId, projectId)
                        .map<List<DramaChapter>, UiState<List<DramaChapter>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val root = firestoreError ?: error
                            emit(UiState.Error(root.localizedMessage ?: "Imeshindwa kupakia sura."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Success(emptyList()),
            )

    val effectiveChapters: StateFlow<List<DramaChapter>> =
        combine(chaptersState, _activeDraft, _activeChapterDraft) { chState, project, activeChap ->
            val remote = (chState as? UiState.Success)?.data ?: emptyList()
            val merged = if (remote.isNotEmpty()) {
                remote.map { ch ->
                    if (activeChap != null && ch.id == activeChap.id) activeChap else ch
                }
            } else if (activeChap != null && project != null && activeChap.projectId == project.id) {
                listOf(activeChap)
            } else if (project != null && project.lines.isNotEmpty()) {
                listOf(
                    DramaChapter(
                        id = LEGACY_CHAPTER_ID,
                        userId = currentUserId,
                        projectId = project.id,
                        chapterNumber = 1L,
                        title = "Sura ya 1",
                        stageTheme = project.stageTheme,
                        summary = project.storySummary,
                        lines = project.lines,
                    )
                )
            } else {
                emptyList()
            }
            merged.sortedBy { it.chapterNumber }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    val characterMemories: StateFlow<List<CharacterMemory>> =
        combine(effectiveChapters, _activeDraft) { chapters, project ->
            if (project == null) {
                emptyList()
            } else {
                StoryContinuityHelper.buildCharacterMemories(chapters, project.characters)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            chaptersState.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val project = _activeDraft.value ?: return@collect
                val current = _activeChapterDraft.value
                if (list.isNotEmpty()) {
                    val matchingRemote = current?.let { c -> list.firstOrNull { it.id == c.id } }
                    if (current == null || current.projectId != project.id || current.id == LEGACY_CHAPTER_ID) {
                        _activeChapterDraft.value = list.first()
                    } else if (matchingRemote == null) {
                        _activeChapterDraft.value = list.first()
                    }
                } else if (current == null || current.projectId != project.id) {
                    _activeChapterDraft.value = DramaChapter(
                        id = LEGACY_CHAPTER_ID,
                        userId = currentUserId,
                        projectId = project.id,
                        chapterNumber = 1L,
                        title = "Sura ya 1",
                        stageTheme = project.stageTheme,
                        summary = project.storySummary,
                        lines = project.lines,
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun openProject(project: AnimationProject) {
        _activeDraft.value = project
        _activeChapterDraft.value = if (project.lines.isNotEmpty()) {
            DramaChapter(
                id = LEGACY_CHAPTER_ID,
                userId = currentUserId,
                projectId = project.id,
                chapterNumber = 1L,
                title = "Sura ya 1",
                stageTheme = project.stageTheme,
                summary = project.storySummary,
                lines = project.lines,
            )
        } else {
            null
        }
    }

    fun selectChapter(chapter: DramaChapter) {
        val current = _activeChapterDraft.value
        val project = _activeDraft.value
        if (current != null && project != null && current.id != chapter.id && current.id != LEGACY_CHAPTER_ID) {
            viewModelScope.launch {
                val withSummary = if (current.summary.isBlank() && current.lines.isNotEmpty()) {
                    current.copy(summary = StoryContinuityHelper.buildAutoChapterSummary(current, project.characters))
                } else {
                    current
                }
                repository.updateChapter(currentUserId, project.id, withSummary)
            }
        }
        _activeChapterDraft.value = chapter
    }

    fun createFromTemplate(
        template: ScriptTemplate,
        onCreated: (AnimationProject) -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createProject(
                userId = currentUserId,
                title = template.title,
                stageTheme = template.stageTheme,
                characters = template.characters,
                lines = template.lines,
                storySummary = template.storySummary,
                continuityNotes = template.continuityNotes,
                initialChapters = template.chapters,
                animationStyle = template.animationStyle,
            )
            _isSaving.value = false
            result.onSuccess { newId ->
                val created = AnimationProject(
                    id = newId,
                    userId = currentUserId,
                    title = template.title,
                    stageTheme = template.stageTheme.name,
                    animationStyle = template.animationStyle.name,
                    characters = template.characters,
                    lines = template.lines,
                    storySummary = template.storySummary,
                    continuityNotes = template.continuityNotes,
                )
                _activeDraft.value = created
                val firstSeed = template.chapters.firstOrNull()
                _activeChapterDraft.value = if (firstSeed != null) {
                    DramaChapter(
                        id = LEGACY_CHAPTER_ID,
                        userId = currentUserId,
                        projectId = newId,
                        chapterNumber = firstSeed.chapterNumber,
                        title = firstSeed.title,
                        stageTheme = firstSeed.stageTheme.name,
                        summary = firstSeed.summary,
                        lines = firstSeed.lines,
                    )
                } else {
                    null
                }
                onCreated(created)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kuunda mradi."
            }
        }
    }

    fun createFromRawScript(
        rawScript: String,
        preferredTitle: String = "",
        animationStyle: AnimationStyle = AnimationStyle.PIXAR_3D,
        onCreated: (AnimationProject) -> Unit,
    ) {
        if (_isSaving.value) return
        val plan = ScriptParser.analyzeFullDrama(
            rawScript = rawScript,
            preferredTitle = preferredTitle,
            animationStyle = animationStyle,
        )
        if (plan.chapters.isEmpty() || plan.chapters.all { it.lines.isEmpty() }) {
            _statusMessage.value = "Bandika script au hadithi yenye mazungumzo ili app iichambue."
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val firstChapter = plan.chapters.first()
            val result = repository.createProject(
                userId = currentUserId,
                title = plan.title,
                stageTheme = plan.primaryTheme,
                characters = plan.characters,
                lines = firstChapter.lines,
                storySummary = plan.storySummary,
                continuityNotes = plan.continuityNotes,
                initialChapters = plan.chapters,
                animationStyle = plan.animationStyle,
            )
            _isSaving.value = false
            result.onSuccess { newId ->
                val created = AnimationProject(
                    id = newId,
                    userId = currentUserId,
                    title = plan.title,
                    stageTheme = plan.primaryTheme.name,
                    animationStyle = plan.animationStyle.name,
                    characters = plan.characters,
                    lines = firstChapter.lines,
                    storySummary = plan.storySummary,
                    continuityNotes = plan.continuityNotes,
                )
                _activeDraft.value = created
                _activeChapterDraft.value = DramaChapter(
                    id = LEGACY_CHAPTER_ID,
                    userId = currentUserId,
                    projectId = newId,
                    chapterNumber = firstChapter.chapterNumber,
                    title = firstChapter.title,
                    stageTheme = firstChapter.stageTheme.name,
                    summary = firstChapter.summary,
                    lines = firstChapter.lines,
                )
                _statusMessage.value = "Wahusika ${plan.characters.size} na sura ${plan.chapters.size} zimechambuliwa zenyewe!"
                onCreated(created)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kuunda tamthilia."
            }
        }
    }

    fun createNextChapter() {
        val project = _activeDraft.value ?: return
        if (_isSaving.value) return

        val existing = effectiveChapters.value
        val nextNum = (existing.maxOfOrNull { it.chapterNumber } ?: 0L) + 1L
        val prev = existing.lastOrNull()
        val carryTheme = prev?.lines?.lastOrNull()?.resolvedSceneOverride()
            ?: prev?.resolvedStageTheme()
            ?: project.resolvedStageTheme()

        viewModelScope.launch {
            _isSaving.value = true
            // Persist current chapter first if it exists in Firestore
            val currentChap = _activeChapterDraft.value
            if (currentChap != null && currentChap.id.isNotBlank() && currentChap.id != LEGACY_CHAPTER_ID) {
                val preparedCurrent = if (currentChap.summary.isBlank() && currentChap.lines.isNotEmpty()) {
                    currentChap.copy(summary = StoryContinuityHelper.buildAutoChapterSummary(currentChap, project.characters))
                } else {
                    currentChap
                }
                repository.updateChapter(currentUserId, project.id, preparedCurrent)
            }

            val defaultTitle = "Sura ya $nextNum"
            val result = repository.createChapter(
                userId = currentUserId,
                projectId = project.id,
                chapterNumber = nextNum,
                title = defaultTitle,
                stageTheme = carryTheme,
                summary = "",
                lines = emptyList(),
            )
            _isSaving.value = false

            result.onSuccess { newChapId ->
                _activeChapterDraft.value = DramaChapter(
                    id = newChapId,
                    userId = currentUserId,
                    projectId = project.id,
                    chapterNumber = nextNum,
                    title = defaultTitle,
                    stageTheme = carryTheme.name,
                    summary = "",
                    lines = emptyList(),
                )
                _statusMessage.value = "Sura ya $nextNum imeongezwa!"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kuunda sura mpya."
            }
        }
    }

    fun deleteChapter(chapterId: String) {
        val project = _activeDraft.value ?: return
        if (chapterId == LEGACY_CHAPTER_ID) return
        val remaining = effectiveChapters.value.filterNot { it.id == chapterId }
        if (remaining.isEmpty()) {
            _statusMessage.value = "Acha angalau sura moja kwenye tamthilia."
            return
        }
        viewModelScope.launch {
            val res = repository.deleteChapter(currentUserId, project.id, chapterId)
            res.onSuccess {
                if (_activeChapterDraft.value?.id == chapterId) {
                    _activeChapterDraft.value = remaining.firstOrNull()
                }
                _statusMessage.value = "Sura imefutwa."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kufuta sura."
            }
        }
    }

    fun updateDraft(transform: (AnimationProject) -> AnimationProject) {
        val current = _activeDraft.value ?: return
        _activeDraft.value = transform(current)
    }

    fun updateChapterDraft(transform: (DramaChapter) -> DramaChapter) {
        val current = _activeChapterDraft.value ?: return
        _activeChapterDraft.value = transform(current)
    }

    fun updateStorySummary(summary: String) {
        updateDraft { it.copy(storySummary = summary.take(2000)) }
    }

    fun addContinuityNote(note: String) {
        val clean = note.trim().take(200)
        if (clean.isBlank()) return
        updateDraft { project ->
            if (project.continuityNotes.size >= 30) {
                _statusMessage.value = "Kiwango cha juu ni kumbukumbu 30."
                project
            } else {
                project.copy(continuityNotes = project.continuityNotes + clean)
            }
        }
    }

    fun removeContinuityNote(index: Int) {
        updateDraft { project ->
            if (index !in project.continuityNotes.indices) project
            else project.copy(
                continuityNotes = project.continuityNotes.filterIndexed { i, _ -> i != index }
            )
        }
    }

    fun insertRecapNarrationLine() {
        val project = _activeDraft.value ?: return
        val chapter = _activeChapterDraft.value ?: return
        val allChapters = effectiveChapters.value
        val prev = allChapters.lastOrNull { it.chapterNumber < chapter.chapterNumber }

        val recapBody = when {
            prev != null -> StoryContinuityHelper.buildAutoChapterSummary(prev, project.characters)
            project.storySummary.isNotBlank() -> project.storySummary
            project.continuityNotes.isNotEmpty() -> project.continuityNotes.takeLast(2).joinToString(". ")
            else -> ""
        }

        if (recapBody.isBlank()) {
            _statusMessage.value = "Andika muhtasari au sura iliyopita kwanza ili kuunda kumbukumbu."
            return
        }

        var narrator = project.characters.firstOrNull {
            it.name.contains("msimulizi", ignoreCase = true) || it.resolvedPreset() == VoicePreset.NARRATOR
        }
        if (narrator == null) {
            if (project.characters.size < 12) {
                narrator = ScriptCharacter(
                    id = "char_${UUID.randomUUID().toString().take(8)}",
                    name = "Msimulizi",
                    avatarStyle = AvatarStyle.ELDER.name,
                    colorHex = "#7C5CFF",
                    voicePitch = VoicePreset.NARRATOR.pitch,
                    voiceRate = VoicePreset.NARRATOR.rate,
                    voicePreset = VoicePreset.NARRATOR.name,
                    languageCode = "sw",
                )
                updateDraft { it.copy(characters = it.characters + narrator) }
            } else {
                narrator = project.characters.firstOrNull() ?: return
            }
        }

        val recapLine = ScriptLine(
            id = "line_${UUID.randomUUID().toString().take(8)}",
            characterId = narrator.id,
            dialogue = "Katika sura iliyopita: $recapBody".take(400),
            emotion = Emotion.NEUTRAL.name,
            action = StageAction.TALK.name,
            positionSlot = StageSlot.CENTER.name,
            pauseAfterMs = 500L,
            sceneTheme = chapter.stageTheme,
        )

        updateChapterDraft { chap ->
            chap.copy(lines = (listOf(recapLine) + chap.lines).take(120))
        }
        _statusMessage.value = "Mstari wa muhtasari umewekwa mwanzoni mwa sura!"
    }

    fun saveDraft(onSaved: () -> Unit = {}) {
        val draft = _activeDraft.value ?: return
        if (draft.id.isBlank() || _isSaving.value) return

        viewModelScope.launch {
            _isSaving.value = true

            val chapterDraft = _activeChapterDraft.value
            val preparedChapter = chapterDraft?.let { chap ->
                if (chap.summary.isBlank() && chap.lines.isNotEmpty()) {
                    chap.copy(summary = StoryContinuityHelper.buildAutoChapterSummary(chap, draft.characters))
                } else {
                    chap
                }
            }

            // Refresh overall project story summary automatically if still blank
            val autoStorySummary = if (draft.storySummary.isBlank()) {
                val chapSummaries = effectiveChapters.value
                    .map { ch ->
                        val target = if (preparedChapter != null && ch.id == preparedChapter.id) preparedChapter else ch
                        val s = target.summary.ifBlank {
                            StoryContinuityHelper.buildAutoChapterSummary(target, draft.characters)
                        }
                        if (s.isNotBlank()) "Sura ${target.chapterNumber}: $s" else ""
                    }
                    .filter { it.isNotBlank() }
                chapSummaries.joinToString(" | ").take(1900)
            } else {
                draft.storySummary
            }

            val projectRes = repository.updateProject(
                userId = currentUserId,
                projectId = draft.id,
                title = draft.title,
                stageTheme = draft.resolvedStageTheme(),
                characters = draft.characters,
                lines = preparedChapter?.lines ?: draft.lines,
                storySummary = autoStorySummary,
                continuityNotes = draft.continuityNotes,
                animationStyle = draft.resolvedAnimationStyle(),
            )

            var chapterError: Throwable? = null
            if (preparedChapter != null) {
                if (preparedChapter.id == LEGACY_CHAPTER_ID || preparedChapter.id.isBlank()) {
                    val created = repository.createChapter(
                        userId = currentUserId,
                        projectId = draft.id,
                        chapterNumber = preparedChapter.chapterNumber,
                        title = preparedChapter.title,
                        stageTheme = preparedChapter.resolvedStageTheme(),
                        summary = preparedChapter.summary,
                        lines = preparedChapter.lines,
                    )
                    created.onSuccess { newChapId ->
                        _activeChapterDraft.value = preparedChapter.copy(id = newChapId)
                    }.onFailure { chapterError = it }
                } else {
                    repository.updateChapter(currentUserId, draft.id, preparedChapter)
                        .onSuccess { _activeChapterDraft.value = preparedChapter }
                        .onFailure { chapterError = it }
                }
            }

            _isSaving.value = false
            projectRes.onSuccess {
                _activeDraft.value = draft.copy(storySummary = autoStorySummary)
                if (chapterError == null) {
                    _statusMessage.value = "Tamthilia na kumbukumbu zimehifadhiwa!"
                    onSaved()
                } else {
                    _statusMessage.value = chapterError?.localizedMessage ?: "Imeshindwa kuhifadhi sura."
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kuhifadhi mradi."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val result = repository.deleteProject(currentUserId, projectId)
            result.onSuccess {
                if (_activeDraft.value?.id == projectId) {
                    _activeDraft.value = null
                    _activeChapterDraft.value = null
                }
                _statusMessage.value = "Mradi umefutwa."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Imeshindwa kufuta mradi."
            }
        }
    }

    fun addOrUpdateCharacter(character: ScriptCharacter) {
        updateDraft { project ->
            val exists = project.characters.any { it.id == character.id }
            val updatedChars = if (exists) {
                project.characters.map { if (it.id == character.id) character else it }
            } else {
                if (project.characters.size >= 12) {
                    _statusMessage.value = "Kiwango cha juu ni wahusika 12."
                    project.characters
                } else {
                    project.characters + character
                }
            }
            project.copy(characters = updatedChars)
        }
    }

    fun createNewCharacterStub(): ScriptCharacter {
        val existingCount = _activeDraft.value?.characters?.size ?: 0
        val avatars = AvatarStyle.entries
        val presets = VoicePreset.entries
        return ScriptCharacter(
            id = "char_${UUID.randomUUID().toString().take(8)}",
            name = "Mhusika ${existingCount + 1}",
            avatarStyle = avatars[existingCount % avatars.size].name,
            colorHex = CharacterColorPalette[existingCount % CharacterColorPalette.size],
            voicePitch = presets[existingCount % presets.size].pitch,
            voiceRate = presets[existingCount % presets.size].rate,
            voicePreset = presets[existingCount % presets.size].name,
            languageCode = "sw",
        )
    }

    fun removeCharacter(characterId: String) {
        val project = _activeDraft.value ?: return
        if (project.characters.size <= 1) {
            _statusMessage.value = "Acha angalau mhusika mmoja."
            return
        }
        val remaining = project.characters.filterNot { it.id == characterId }
        val fallbackId = remaining.first().id
        updateDraft {
            it.copy(
                characters = remaining,
                lines = it.lines.map { line ->
                    if (line.characterId == characterId) line.copy(characterId = fallbackId) else line
                },
            )
        }
        updateChapterDraft { chap ->
            chap.copy(
                lines = chap.lines.map { line ->
                    if (line.characterId == characterId) line.copy(characterId = fallbackId) else line
                },
            )
        }
    }

    fun addOrUpdateLine(line: ScriptLine) {
        updateChapterDraft { chap ->
            val exists = chap.lines.any { it.id == line.id }
            val updatedLines = if (exists) {
                chap.lines.map { if (it.id == line.id) line else it }
            } else {
                if (chap.lines.size >= 120) {
                    _statusMessage.value = "Kiwango cha juu ni mistari 120 kwa sura moja."
                    chap.lines
                } else {
                    chap.lines + line
                }
            }
            chap.copy(lines = updatedLines)
        }
    }

    fun moveLine(index: Int, delta: Int) {
        updateChapterDraft { chap ->
            val target = index + delta
            if (index !in chap.lines.indices || target !in chap.lines.indices) {
                return@updateChapterDraft chap
            }
            val mutable = chap.lines.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            chap.copy(lines = mutable)
        }
    }

    fun removeLine(lineId: String) {
        updateChapterDraft { chap ->
            chap.copy(lines = chap.lines.filterNot { it.id == lineId })
        }
    }

    fun createNewLineStub(): ScriptLine {
        val project = _activeDraft.value
        val chap = _activeChapterDraft.value
        val defaultCharId = project?.characters?.firstOrNull()?.id ?: ""
        val slot = when ((chap?.lines?.size ?: 0) % 2) {
            0 -> StageSlot.LEFT
            else -> StageSlot.RIGHT
        }
        val carryScene = chap?.lines?.lastOrNull()?.sceneTheme.orEmpty()
        return ScriptLine(
            id = "line_${UUID.randomUUID().toString().take(8)}",
            characterId = defaultCharId,
            dialogue = "",
            emotion = Emotion.HAPPY.name,
            action = StageAction.TALK.name,
            positionSlot = slot.name,
            pauseAfterMs = 350L,
            sceneTheme = carryScene,
        )
    }

    fun importParsedScript(rawScript: String, replaceExisting: Boolean) {
        val current = _activeDraft.value ?: return
        val chap = _activeChapterDraft.value ?: return
        val result = ScriptParser.parse(
            rawScript = rawScript,
            existingCharacters = current.characters,
            defaultLanguage = "sw",
        )
        if (result.lines.isEmpty()) {
            _statusMessage.value = "Andika angalau mstari mmoja wa mazungumzo."
            return
        }
        val mergedLines = if (replaceExisting) {
            result.lines
        } else {
            (chap.lines + result.lines).take(120)
        }
        val firstScene = result.lines.firstOrNull()?.resolvedSceneOverride()
        _activeDraft.value = current.copy(characters = result.characters)
        _activeChapterDraft.value = chap.copy(
            lines = mergedLines,
            stageTheme = if (replaceExisting && firstScene != null) firstScene.name else chap.stageTheme,
        )
        _statusMessage.value = "Wahusika ${result.characters.size} na mistari ${result.lines.size} vimepangwa vyenyewe!"
    }

    companion object {
        const val LEGACY_CHAPTER_ID = "__legacy__"
    }
}
