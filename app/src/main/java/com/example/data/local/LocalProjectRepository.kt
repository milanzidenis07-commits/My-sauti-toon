package com.example.data.local

import android.content.Context
import com.example.data.StudioRepository
import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.ChapterSeed
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageTheme
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

private data class LocalStoreSnapshot(
    val projects: List<AnimationProject> = emptyList(),
    val chaptersByProject: Map<String, List<DramaChapter>> = emptyMap(),
)

/**
 * Fallback repository used only when the APK was built externally without
 * `google-services.json`, preventing startup crashes while keeping full studio functionality.
 */
class LocalProjectRepository(context: Context) : StudioRepository {
    private val storeFile = File(context.applicationContext.filesDir, "sautitoon_local_studio.json")
    private val mutex = Mutex()
    private val stateFlow = MutableStateFlow(loadFromDisk())

    override fun observeProjects(userId: String): Flow<List<AnimationProject>> {
        return stateFlow.map { snap ->
            snap.projects.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
    }

    override fun observeChapters(userId: String, projectId: String): Flow<List<DramaChapter>> {
        return stateFlow.map { snap ->
            (snap.chaptersByProject[projectId] ?: emptyList()).sortedBy { it.chapterNumber }
        }
    }

    override suspend fun createProject(
        userId: String,
        title: String,
        stageTheme: StageTheme,
        characters: List<ScriptCharacter>,
        lines: List<ScriptLine>,
        storySummary: String,
        continuityNotes: List<String>,
        initialChapters: List<ChapterSeed>,
        animationStyle: AnimationStyle,
    ): Result<String> = mutex.withLock {
        val now = Timestamp(Date())
        val newId = "proj_${UUID.randomUUID().toString().take(8)}"
        val project = AnimationProject(
            id = newId,
            userId = userId,
            title = title.trim().ifBlank { "Tamthilia Mpya" }.take(80),
            stageTheme = stageTheme.name,
            animationStyle = animationStyle.name,
            characters = characters.take(12),
            lines = lines.take(80),
            storySummary = storySummary.trim().take(2000),
            continuityNotes = continuityNotes.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(30),
            createdAt = now,
            updatedAt = now,
        )
        val chapters = initialChapters.map { seed ->
            DramaChapter(
                id = "chap_${UUID.randomUUID().toString().take(8)}",
                userId = userId,
                projectId = newId,
                chapterNumber = seed.chapterNumber.coerceIn(1L, 500L),
                title = seed.title.trim().ifBlank { "Sura ya ${seed.chapterNumber}" }.take(80),
                stageTheme = seed.stageTheme.name,
                summary = seed.summary.trim().take(1000),
                lines = seed.lines.take(120),
                createdAt = now,
                updatedAt = now,
            )
        }
        val current = stateFlow.value
        val updated = current.copy(
            projects = listOf(project) + current.projects,
            chaptersByProject = current.chaptersByProject + (newId to chapters),
        )
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(newId)
    }

    override suspend fun updateProject(
        userId: String,
        projectId: String,
        title: String,
        stageTheme: StageTheme,
        characters: List<ScriptCharacter>,
        lines: List<ScriptLine>,
        storySummary: String,
        continuityNotes: List<String>,
        animationStyle: AnimationStyle,
    ): Result<Unit> = mutex.withLock {
        val now = Timestamp(Date())
        val current = stateFlow.value
        val updatedProjects = current.projects.map { proj ->
            if (proj.id == projectId) {
                proj.copy(
                    title = title.trim().ifBlank { "Tamthilia Mpya" }.take(80),
                    stageTheme = stageTheme.name,
                    animationStyle = animationStyle.name,
                    characters = characters.take(12),
                    lines = lines.take(80),
                    storySummary = storySummary.trim().take(2000),
                    continuityNotes = continuityNotes.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(30),
                    updatedAt = now,
                )
            } else {
                proj
            }
        }
        val updated = current.copy(projects = updatedProjects)
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(Unit)
    }

    override suspend fun createChapter(
        userId: String,
        projectId: String,
        chapterNumber: Long,
        title: String,
        stageTheme: StageTheme,
        summary: String,
        lines: List<ScriptLine>,
    ): Result<String> = mutex.withLock {
        val now = Timestamp(Date())
        val chapId = "chap_${UUID.randomUUID().toString().take(8)}"
        val chapter = DramaChapter(
            id = chapId,
            userId = userId,
            projectId = projectId,
            chapterNumber = chapterNumber.coerceIn(1L, 500L),
            title = title.trim().ifBlank { "Sura ya $chapterNumber" }.take(80),
            stageTheme = stageTheme.name,
            summary = summary.trim().take(1000),
            lines = lines.take(120),
            createdAt = now,
            updatedAt = now,
        )
        val current = stateFlow.value
        val existing = current.chaptersByProject[projectId] ?: emptyList()
        val updated = current.copy(
            chaptersByProject = current.chaptersByProject + (projectId to (existing + chapter)),
        )
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(chapId)
    }

    override suspend fun updateChapter(
        userId: String,
        projectId: String,
        chapter: DramaChapter,
    ): Result<Unit> = mutex.withLock {
        val now = Timestamp(Date())
        val current = stateFlow.value
        val existing = current.chaptersByProject[projectId] ?: emptyList()
        val updatedChaps = existing.map {
            if (it.id == chapter.id) chapter.copy(updatedAt = now) else it
        }
        val updated = current.copy(
            chaptersByProject = current.chaptersByProject + (projectId to updatedChaps),
        )
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(Unit)
    }

    override suspend fun deleteChapter(
        userId: String,
        projectId: String,
        chapterId: String,
    ): Result<Unit> = mutex.withLock {
        val current = stateFlow.value
        val existing = current.chaptersByProject[projectId] ?: emptyList()
        val updated = current.copy(
            chaptersByProject = current.chaptersByProject + (projectId to existing.filterNot { it.id == chapterId }),
        )
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(Unit)
    }

    override suspend fun deleteProject(userId: String, projectId: String): Result<Unit> = mutex.withLock {
        val current = stateFlow.value
        val updated = current.copy(
            projects = current.projects.filterNot { it.id == projectId },
            chaptersByProject = current.chaptersByProject - projectId,
        )
        stateFlow.value = updated
        saveToDisk(updated)
        Result.success(Unit)
    }

    private suspend fun saveToDisk(snapshot: LocalStoreSnapshot) = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject()
            val projArr = JSONArray()
            snapshot.projects.forEach { proj ->
                projArr.put(projectToJson(proj))
            }
            root.put("projects", projArr)

            val chapsObj = JSONObject()
            snapshot.chaptersByProject.forEach { (projectId, chapters) ->
                val arr = JSONArray()
                chapters.forEach { arr.put(chapterToJson(it)) }
                chapsObj.put(projectId, arr)
            }
            root.put("chaptersByProject", chapsObj)
            storeFile.writeText(root.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadFromDisk(): LocalStoreSnapshot {
        if (!storeFile.exists()) return LocalStoreSnapshot()
        return try {
            val root = JSONObject(storeFile.readText())
            val projArr = root.optJSONArray("projects") ?: JSONArray()
            val projects = buildList {
                for (i in 0 until projArr.length()) {
                    add(jsonToProject(projArr.getJSONObject(i)))
                }
            }
            val chapsObj = root.optJSONObject("chaptersByProject") ?: JSONObject()
            val chapMap = mutableMapOf<String, List<DramaChapter>>()
            chapsObj.keys().forEach { projectId ->
                val arr = chapsObj.optJSONArray(projectId) ?: JSONArray()
                chapMap[projectId] = buildList {
                    for (i in 0 until arr.length()) {
                        add(jsonToChapter(arr.getJSONObject(i)))
                    }
                }
            }
            LocalStoreSnapshot(projects, chapMap)
        } catch (_: Exception) {
            LocalStoreSnapshot()
        }
    }

    private fun projectToJson(p: AnimationProject): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("title", p.title)
        put("stageTheme", p.stageTheme)
        put("animationStyle", p.animationStyle)
        put("storySummary", p.storySummary)
        put("continuityNotes", JSONArray(p.continuityNotes))
        put("characters", JSONArray().apply { p.characters.forEach { put(charToJson(it)) } })
        put("lines", JSONArray().apply { p.lines.forEach { put(lineToJson(it)) } })
        put("updatedMs", (p.updatedAt?.seconds ?: 0L) * 1000L)
    }

    private fun jsonToProject(o: JSONObject): AnimationProject {
        val notesArr = o.optJSONArray("continuityNotes") ?: JSONArray()
        val notes = buildList {
            for (i in 0 until notesArr.length()) add(notesArr.optString(i))
        }
        val charsArr = o.optJSONArray("characters") ?: JSONArray()
        val chars = buildList {
            for (i in 0 until charsArr.length()) add(jsonToChar(charsArr.getJSONObject(i)))
        }
        val linesArr = o.optJSONArray("lines") ?: JSONArray()
        val lines = buildList {
            for (i in 0 until linesArr.length()) add(jsonToLine(linesArr.getJSONObject(i)))
        }
        val updatedMs = o.optLong("updatedMs", 0L)
        val ts = if (updatedMs > 0L) Timestamp(Date(updatedMs)) else null
        return AnimationProject(
            id = o.optString("id"),
            userId = o.optString("userId"),
            title = o.optString("title"),
            stageTheme = o.optString("stageTheme", StageTheme.LIVING_ROOM.name),
            animationStyle = o.optString("animationStyle", AnimationStyle.PIXAR_3D.name),
            characters = chars,
            lines = lines,
            storySummary = o.optString("storySummary"),
            continuityNotes = notes,
            createdAt = ts,
            updatedAt = ts,
        )
    }

    private fun chapterToJson(c: DramaChapter): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("userId", c.userId)
        put("projectId", c.projectId)
        put("chapterNumber", c.chapterNumber)
        put("title", c.title)
        put("stageTheme", c.stageTheme)
        put("summary", c.summary)
        put("lines", JSONArray().apply { c.lines.forEach { put(lineToJson(it)) } })
    }

    private fun jsonToChapter(o: JSONObject): DramaChapter {
        val linesArr = o.optJSONArray("lines") ?: JSONArray()
        val lines = buildList {
            for (i in 0 until linesArr.length()) add(jsonToLine(linesArr.getJSONObject(i)))
        }
        return DramaChapter(
            id = o.optString("id"),
            userId = o.optString("userId"),
            projectId = o.optString("projectId"),
            chapterNumber = o.optLong("chapterNumber", 1L),
            title = o.optString("title"),
            stageTheme = o.optString("stageTheme", StageTheme.PARK.name),
            summary = o.optString("summary"),
            lines = lines,
        )
    }

    private fun charToJson(c: ScriptCharacter): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("avatarStyle", c.avatarStyle)
        put("colorHex", c.colorHex)
        put("voicePitch", c.voicePitch)
        put("voiceRate", c.voiceRate)
        put("voicePreset", c.voicePreset)
        put("languageCode", c.languageCode)
    }

    private fun jsonToChar(o: JSONObject): ScriptCharacter = ScriptCharacter(
        id = o.optString("id"),
        name = o.optString("name"),
        avatarStyle = o.optString("avatarStyle"),
        colorHex = o.optString("colorHex", "#FF5E3A"),
        voicePitch = o.optDouble("voicePitch", 1.0),
        voiceRate = o.optDouble("voiceRate", 1.0),
        voicePreset = o.optString("voicePreset"),
        languageCode = o.optString("languageCode", "sw"),
    )

    private fun lineToJson(l: ScriptLine): JSONObject = JSONObject().apply {
        put("id", l.id)
        put("characterId", l.characterId)
        put("dialogue", l.dialogue)
        put("emotion", l.emotion)
        put("action", l.action)
        put("positionSlot", l.positionSlot)
        put("pauseAfterMs", l.pauseAfterMs)
        put("sceneTheme", l.sceneTheme)
    }

    private fun jsonToLine(o: JSONObject): ScriptLine = ScriptLine(
        id = o.optString("id"),
        characterId = o.optString("characterId"),
        dialogue = o.optString("dialogue"),
        emotion = o.optString("emotion"),
        action = o.optString("action"),
        positionSlot = o.optString("positionSlot"),
        pauseAfterMs = o.optLong("pauseAfterMs", 350L),
        sceneTheme = o.optString("sceneTheme"),
    )
}
