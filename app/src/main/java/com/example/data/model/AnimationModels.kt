package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StageTheme(
    val displayName: String,
    @DrawableRes val drawableRes: Int?,
    val floorFraction: Float = 0.915f,
) {
    HOSPITAL("Hospitalini", R.drawable.img_stage_hospital, 0.915f),
    LIVING_ROOM("Sebule", R.drawable.img_stage_living_room, 0.92f),
    PARK("Bustani", R.drawable.img_stage_park, 0.905f),
    VILLAGE("Kijiji / Soko", R.drawable.img_stage_village, 0.91f),
    CLASSROOM("Darasa", R.drawable.img_stage_classroom, 0.92f),
    SUNSET("Ufukweni", R.drawable.img_stage_sunset, 0.91f),
    CITY("Mji Usiku", R.drawable.img_stage_city, 0.925f),
    SPACE("Angani", R.drawable.img_stage_space, 0.91f);

    companion object {
        fun fromRaw(raw: String?): StageTheme =
            entries.firstOrNull { it.name == raw } ?: LIVING_ROOM

        fun fromRawOrNull(raw: String?): StageTheme? =
            if (raw.isNullOrBlank()) null else entries.firstOrNull { it.name == raw }
    }
}

enum class AnimationStyle(val displayName: String, val description: String) {
    PIXAR_3D("3D Comedy Muvi", "Wahusika wa 3D wenye sura halisi za kibinadamu na uigizaji wa sinema"),
    STORY_CARTOON("3D Katuni", "Wahusika wa 3D wenye mistari laini ya katuni na hisia kali"),
    ;

    companion object {
        fun fromRaw(raw: String?): AnimationStyle =
            entries.firstOrNull { it.name == raw } ?: PIXAR_3D
    }
}

enum class AvatarStyle(val displayName: String) {
    HERO_BOY("Mvulana"),
    HERO_GIRL("Msichana"),
    ROBOT("Roboti"),
    ELDER("Mzee"),
    CAT("Paka"),
    STAR("Nyota");

    companion object {
        fun fromRaw(raw: String?): AvatarStyle =
            entries.firstOrNull { it.name == raw } ?: HERO_BOY
    }
}

enum class Emotion(val displayName: String) {
    NEUTRAL("Kawaida"),
    HAPPY("Furaha"),
    EXCITED("Msisimko"),
    SAD("Huzuni"),
    ANGRY("Hasira"),
    SURPRISED("Mshangao");

    companion object {
        fun fromRaw(raw: String?): Emotion =
            entries.firstOrNull { it.name == raw } ?: NEUTRAL
    }
}

enum class StageAction(val displayName: String) {
    TALK("Zungumza"),
    WAVE("Punga Mkono"),
    LAUGH("Cheka Sana"),
    CRY("Lia / Huzuni"),
    ANGRY_POINT("Kemea / Hasira"),
    THINK("Fikiri"),
    SHOCK("Shtuka"),
    JUMP("Ruka"),
    WALK_IN("Ingia Ukitembea"),
    NOD("Tikisa Kichwa"),
    DANCE("Cheza Ngoma");

    companion object {
        fun fromRaw(raw: String?): StageAction =
            entries.firstOrNull { it.name == raw } ?: TALK
    }
}

enum class StageSlot(val displayName: String) {
    LEFT("Kushoto"),
    CENTER("Katikati"),
    RIGHT("Kulia");

    companion object {
        fun fromRaw(raw: String?): StageSlot =
            entries.firstOrNull { it.name == raw } ?: LEFT
    }
}

enum class VoicePreset(
    val displayName: String,
    val pitch: Double,
    val rate: Double,
) {
    MALE_DEEP("Sauti Nzito", 0.78, 0.96),
    FEMALE_WARM("Sauti Laini", 1.24, 1.02),
    CHILD_BRIGHT("Sauti ya Mtoto", 1.46, 1.08),
    ROBOT_SYNTH("Roboti", 0.64, 0.86),
    NARRATOR("Msimulizi", 0.90, 0.94),
    BALANCED("Kawaida", 1.0, 1.0);

    companion object {
        fun fromRaw(raw: String?): VoicePreset =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

val CharacterColorPalette = listOf(
    "#FF5E3A",
    "#00A89D",
    "#FFB830",
    "#7C5CFF",
    "#E84393",
    "#2ECC71",
    "#3B82F6",
    "#F97316",
)

@Keep
@IgnoreExtraProperties
data class ScriptCharacter(
    val id: String = "",
    val name: String = "",
    val avatarStyle: String = AvatarStyle.HERO_BOY.name,
    val colorHex: String = "#FF5E3A",
    val voicePitch: Double = 1.0,
    val voiceRate: Double = 1.0,
    val voicePreset: String = VoicePreset.BALANCED.name,
    val languageCode: String = "sw",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name.trim().take(32),
        "avatarStyle" to AvatarStyle.fromRaw(avatarStyle).name,
        "colorHex" to colorHex.ifBlank { "#FF5E3A" },
        "voicePitch" to voicePitch.coerceIn(0.5, 1.8),
        "voiceRate" to voiceRate.coerceIn(0.5, 1.8),
        "voicePreset" to VoicePreset.fromRaw(voicePreset).name,
        "languageCode" to if (languageCode == "en") "en" else "sw",
    )

    fun resolvedAvatar(): AvatarStyle = AvatarStyle.fromRaw(avatarStyle)
    fun resolvedPreset(): VoicePreset = VoicePreset.fromRaw(voicePreset)
}

@Keep
@IgnoreExtraProperties
data class ScriptLine(
    val id: String = "",
    val characterId: String = "",
    val dialogue: String = "",
    val emotion: String = Emotion.NEUTRAL.name,
    val action: String = StageAction.TALK.name,
    val positionSlot: String = StageSlot.LEFT.name,
    val pauseAfterMs: Long = 350L,
    val sceneTheme: String = "",
) {
    fun toMap(): Map<String, Any> {
        val base = mutableMapOf<String, Any>(
            "id" to id,
            "characterId" to characterId,
            "dialogue" to dialogue.trim().take(400),
            "emotion" to Emotion.fromRaw(emotion).name,
            "action" to StageAction.fromRaw(action).name,
            "positionSlot" to StageSlot.fromRaw(positionSlot).name,
            "pauseAfterMs" to pauseAfterMs.coerceIn(0L, 4000L),
        )
        val validScene = StageTheme.fromRawOrNull(sceneTheme)
        if (validScene != null) {
            base["sceneTheme"] = validScene.name
        }
        return base
    }

    fun resolvedEmotion(): Emotion = Emotion.fromRaw(emotion)
    fun resolvedAction(): StageAction = StageAction.fromRaw(action)
    fun resolvedSlot(): StageSlot = StageSlot.fromRaw(positionSlot)
    fun resolvedSceneOverride(): StageTheme? = StageTheme.fromRawOrNull(sceneTheme)
}

@Keep
@IgnoreExtraProperties
data class AnimationProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val stageTheme: String = StageTheme.LIVING_ROOM.name,
    val animationStyle: String = AnimationStyle.PIXAR_3D.name,
    val characters: List<ScriptCharacter> = emptyList(),
    val lines: List<ScriptLine> = emptyList(),
    val storySummary: String = "",
    val continuityNotes: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedStageTheme(): StageTheme = StageTheme.fromRaw(stageTheme)
    fun resolvedAnimationStyle(): AnimationStyle = AnimationStyle.fromRaw(animationStyle)
}

@Keep
@IgnoreExtraProperties
data class DramaChapter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val chapterNumber: Long = 1L,
    val title: String = "",
    val stageTheme: String = StageTheme.PARK.name,
    val summary: String = "",
    val lines: List<ScriptLine> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedStageTheme(): StageTheme = StageTheme.fromRaw(stageTheme)
}

data class CharacterMemory(
    val character: ScriptCharacter,
    val totalLines: Int,
    val lastEmotion: Emotion,
    val lastScene: StageTheme?,
    val recentQuotes: List<String>,
)

object StoryContinuityHelper {
    fun buildCharacterMemories(
        chapters: List<DramaChapter>,
        characters: List<ScriptCharacter>,
    ): List<CharacterMemory> {
        return characters.map { character ->
            var count = 0
            var lastEmotion = Emotion.NEUTRAL
            var lastScene: StageTheme? = null
            val quotes = mutableListOf<String>()

            chapters.sortedBy { it.chapterNumber }.forEach { chapter ->
                chapter.lines.forEach { line ->
                    if (line.characterId == character.id) {
                        count++
                        lastEmotion = line.resolvedEmotion()
                        lastScene = line.resolvedSceneOverride() ?: chapter.resolvedStageTheme()
                        if (line.dialogue.isNotBlank()) {
                            quotes.add("Sura ${chapter.chapterNumber}: \"${line.dialogue.take(90)}\"")
                        }
                    }
                }
            }

            CharacterMemory(
                character = character,
                totalLines = count,
                lastEmotion = lastEmotion,
                lastScene = lastScene,
                recentQuotes = quotes.takeLast(3),
            )
        }
    }

    fun buildAutoChapterSummary(
        chapter: DramaChapter,
        characters: List<ScriptCharacter>,
    ): String {
        if (chapter.summary.isNotBlank()) return chapter.summary
        if (chapter.lines.isEmpty()) return "Bado hakuna mazungumzo kwenye sura hii."
        val charMap = characters.associateBy { it.id }
        val speakers = chapter.lines.mapNotNull { charMap[it.characterId]?.name }.distinct()
        val lastLine = chapter.lines.last()
        val lastSpeaker = charMap[lastLine.characterId]?.name ?: "Mhusika"
        val scenes = chapter.lines.map { it.resolvedSceneOverride() ?: chapter.resolvedStageTheme() }.distinct()
        return buildString {
            append("Wahusika: ${speakers.joinToString(", ")}. ")
            append("Mazingira: ${scenes.joinToString(" -> ") { it.displayName }}. ")
            append("Mwisho $lastSpeaker alisema: \"${lastLine.dialogue.take(100)}\"")
        }.take(950)
    }
}
