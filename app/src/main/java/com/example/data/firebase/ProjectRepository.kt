package com.example.data.firebase

import com.example.data.StudioRepository
import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.ChapterSeed
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageTheme
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ProjectRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : StudioRepository {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Tafadhali ingia na Google kwanza.")
    }

    override fun observeProjects(userId: String): Flow<List<AnimationProject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AnimationProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeChapters(userId: String, projectId: String): Flow<List<DramaChapter>> = flow {
        require(userId.isNotBlank() && projectId.isNotBlank()) { "IDs must not be blank." }
        val path = "users/$userId/projects/$projectId/chapters"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("projects")
                .document(projectId)
                .collection("chapters")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DramaChapter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.chapterNumber }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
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
    ): Result<String> {
        var docPath = "users/$userId/projects"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kuhifadhi." }

            val cleanTitle = title.trim().ifBlank { "Tamthilia Mpya" }.take(80)
            val boundedCharacters = characters.take(12)
            val boundedLines = lines.take(80)
            val cleanSummary = storySummary.trim().take(2000)
            val cleanNotes = continuityNotes.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(30)

            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "stageTheme" to stageTheme.name,
                "animationStyle" to animationStyle.name,
                "characters" to boundedCharacters.map { it.toMap() },
                "lines" to boundedLines.map { it.toMap() },
                "storySummary" to cleanSummary,
                "continuityNotes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()

            initialChapters.forEach { seed ->
                val chapterRef = docRef.collection("chapters").document()
                val chapterPayload = mapOf(
                    "userId" to uid,
                    "projectId" to docRef.id,
                    "chapterNumber" to seed.chapterNumber.coerceIn(1L, 500L),
                    "title" to seed.title.trim().ifBlank { "Sura ya ${seed.chapterNumber}" }.take(80),
                    "stageTheme" to seed.stageTheme.name,
                    "summary" to seed.summary.trim().take(1000),
                    "lines" to seed.lines.take(120).map { it.toMap() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                chapterRef.set(chapterPayload).await()
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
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
    ): Result<Unit> {
        var docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kuhifadhi." }
            require(projectId.isNotBlank()) { "Project ID lazima iwepo." }

            val cleanTitle = title.trim().ifBlank { "Tamthilia Mpya" }.take(80)
            val boundedCharacters = characters.take(12)
            val boundedLines = lines.take(80)
            val cleanSummary = storySummary.trim().take(2000)
            val cleanNotes = continuityNotes.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(30)

            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "stageTheme" to stageTheme.name,
                    "animationStyle" to animationStyle.name,
                    "characters" to boundedCharacters.map { it.toMap() },
                    "lines" to boundedLines.map { it.toMap() },
                    "storySummary" to cleanSummary,
                    "continuityNotes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun createChapter(
        userId: String,
        projectId: String,
        chapterNumber: Long,
        title: String,
        stageTheme: StageTheme,
        summary: String,
        lines: List<ScriptLine>,
    ): Result<String> {
        var docPath = "users/$userId/projects/$projectId/chapters"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kuunda sura." }
            require(projectId.isNotBlank()) { "Project ID lazima iwepo." }

            val chapRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("chapters").document()
            docPath = chapRef.path

            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "chapterNumber" to chapterNumber.coerceIn(1L, 500L),
                "title" to title.trim().ifBlank { "Sura ya $chapterNumber" }.take(80),
                "stageTheme" to stageTheme.name,
                "summary" to summary.trim().take(1000),
                "lines" to lines.take(120).map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            chapRef.set(payload).await()
            Result.success(chapRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateChapter(
        userId: String,
        projectId: String,
        chapter: DramaChapter,
    ): Result<Unit> {
        var docPath = "users/$userId/projects/$projectId/chapters/${chapter.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kuhifadhi sura." }
            require(projectId.isNotBlank() && chapter.id.isNotBlank()) { "IDs lazima ziwepo." }

            val chapRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("chapters").document(chapter.id)
            docPath = chapRef.path

            chapRef.update(
                mapOf(
                    "chapterNumber" to chapter.chapterNumber.coerceIn(1L, 500L),
                    "title" to chapter.title.trim().ifBlank { "Sura ya ${chapter.chapterNumber}" }.take(80),
                    "stageTheme" to chapter.resolvedStageTheme().name,
                    "summary" to chapter.summary.trim().take(1000),
                    "lines" to chapter.lines.take(120).map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteChapter(
        userId: String,
        projectId: String,
        chapterId: String,
    ): Result<Unit> {
        var docPath = "users/$userId/projects/$projectId/chapters/$chapterId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kufuta sura." }
            require(projectId.isNotBlank() && chapterId.isNotBlank()) { "IDs lazima ziwepo." }

            val chapRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("chapters").document(chapterId)
            docPath = chapRef.path
            chapRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        var docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Mtumiaji amebadilika; haiwezi kufuta." }
            require(projectId.isNotBlank()) { "Project ID lazima iwepo." }

            val projRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = projRef.path
            // Delete chapters first so no orphan subcollection documents remain
            val chapters = projRef.collection("chapters").get().await()
            chapters.documents.forEach { it.reference.delete().await() }
            projRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
