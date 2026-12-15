package com.example.data

import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.ChapterSeed
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageTheme
import kotlinx.coroutines.flow.Flow

interface StudioRepository {
    fun observeProjects(userId: String): Flow<List<AnimationProject>>

    fun observeChapters(userId: String, projectId: String): Flow<List<DramaChapter>>

    suspend fun createProject(
        userId: String,
        title: String,
        stageTheme: StageTheme,
        characters: List<ScriptCharacter>,
        lines: List<ScriptLine>,
        storySummary: String = "",
        continuityNotes: List<String> = emptyList(),
        initialChapters: List<ChapterSeed> = emptyList(),
        animationStyle: AnimationStyle = AnimationStyle.PIXAR_3D,
    ): Result<String>

    suspend fun updateProject(
        userId: String,
        projectId: String,
        title: String,
        stageTheme: StageTheme,
        characters: List<ScriptCharacter>,
        lines: List<ScriptLine>,
        storySummary: String,
        continuityNotes: List<String>,
        animationStyle: AnimationStyle = AnimationStyle.PIXAR_3D,
    ): Result<Unit>

    suspend fun createChapter(
        userId: String,
        projectId: String,
        chapterNumber: Long,
        title: String,
        stageTheme: StageTheme,
        summary: String,
        lines: List<ScriptLine>,
    ): Result<String>

    suspend fun updateChapter(
        userId: String,
        projectId: String,
        chapter: DramaChapter,
    ): Result<Unit>

    suspend fun deleteChapter(
        userId: String,
        projectId: String,
        chapterId: String,
    ): Result<Unit>

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit>
}
