package com.example.data.model

import java.util.UUID

data class ParsedScriptResult(
    val characters: List<ScriptCharacter>,
    val lines: List<ScriptLine>,
)

object ScriptParser {
    private val lineRegex = Regex("""^\s*([^:\[\]]+?)\s*(?:\[([^\]]*)\])?\s*:\s*(.+?)\s*$""")

    fun parse(
        rawScript: String,
        existingCharacters: List<ScriptCharacter>,
        defaultLanguage: String = "sw",
    ): ParsedScriptResult {
        val characterList = existingCharacters.toMutableList()
        val parsedLines = mutableListOf<ScriptLine>()

        val avatarPool = AvatarStyle.entries
        val presetPool = listOf(
            VoicePreset.MALE_DEEP,
            VoicePreset.FEMALE_WARM,
            VoicePreset.CHILD_BRIGHT,
            VoicePreset.NARRATOR,
            VoicePreset.ROBOT_SYNTH,
            VoicePreset.BALANCED,
        )
        val slotPool = listOf(StageSlot.LEFT, StageSlot.RIGHT, StageSlot.CENTER)

        rawScript.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(120)
            .forEach { rawLine ->
                val match = lineRegex.find(rawLine)
                val speakerName: String
                val tagsRaw: String
                val dialogueText: String

                if (match != null) {
                    speakerName = match.groupValues[1].trim().take(32)
                    tagsRaw = match.groupValues[2].trim().lowercase()
                    dialogueText = match.groupValues[3].trim().take(400)
                } else {
                    speakerName = characterList.firstOrNull()?.name ?: "Msimulizi"
                    tagsRaw = ""
                    dialogueText = rawLine.take(400)
                }

                if (dialogueText.isBlank()) return@forEach

                var character = characterList.firstOrNull {
                    it.name.equals(speakerName, ignoreCase = true)
                }
                if (character == null) {
                    if (characterList.size < 12) {
                        val idx = characterList.size
                        val preset = presetPool[idx % presetPool.size]
                        val avatar = avatarPool[idx % avatarPool.size]
                        val color = CharacterColorPalette[idx % CharacterColorPalette.size]
                        character = ScriptCharacter(
                            id = "char_${UUID.randomUUID().toString().take(8)}",
                            name = speakerName.ifBlank { "Mhusika ${idx + 1}" },
                            avatarStyle = avatar.name,
                            colorHex = color,
                            voicePitch = preset.pitch,
                            voiceRate = preset.rate,
                            voicePreset = preset.name,
                            languageCode = defaultLanguage,
                        )
                        characterList.add(character)
                    } else {
                        character = characterList.last()
                    }
                }

                val emotion = parseEmotionTag(tagsRaw)
                val action = parseActionTag(tagsRaw)
                val slot = parseSlotTag(tagsRaw)
                    ?: slotPool[characterList.indexOfFirst { it.id == character.id }.coerceAtLeast(0) % slotPool.size]
                val scene = parseSceneTag(tagsRaw)

                parsedLines.add(
                    ScriptLine(
                        id = "line_${UUID.randomUUID().toString().take(8)}",
                        characterId = character.id,
                        dialogue = dialogueText,
                        emotion = emotion.name,
                        action = action.name,
                        positionSlot = slot.name,
                        pauseAfterMs = 350L,
                        sceneTheme = scene?.name.orEmpty(),
                    )
                )
            }

        return ParsedScriptResult(
            characters = characterList.take(12),
            lines = parsedLines.take(120),
        )
    }

    private fun parseEmotionTag(tags: String): Emotion = when {
        tags.contains("furaha") || tags.contains("happy") || tags.contains("cheka") -> Emotion.HAPPY
        tags.contains("msisimko") || tags.contains("excited") || tags.contains("shangilia") -> Emotion.EXCITED
        tags.contains("huzuni") || tags.contains("sad") || tags.contains("lia") -> Emotion.SAD
        tags.contains("hasira") || tags.contains("angry") -> Emotion.ANGRY
        tags.contains("mshangao") || tags.contains("surprised") || tags.contains("wow") -> Emotion.SURPRISED
        else -> Emotion.NEUTRAL
    }

    private fun parseActionTag(tags: String): StageAction = when {
        tags.contains("punga") || tags.contains("wave") || tags.contains("salimu") -> StageAction.WAVE
        tags.contains("ruka") || tags.contains("jump") -> StageAction.JUMP
        tags.contains("ingia") || tags.contains("walk") -> StageAction.WALK_IN
        tags.contains("tikisa") || tags.contains("nod") -> StageAction.NOD
        tags.contains("cheza") || tags.contains("dance") -> StageAction.DANCE
        else -> StageAction.TALK
    }

    private fun parseSlotTag(tags: String): StageSlot? = when {
        tags.contains("kushoto") || tags.contains("left") -> StageSlot.LEFT
        tags.contains("kulia") || tags.contains("right") -> StageSlot.RIGHT
        tags.contains("katikati") || tags.contains("center") -> StageSlot.CENTER
        else -> null
    }

    private fun parseSceneTag(tags: String): StageTheme? = when {
        tags.contains("sebule") || tags.contains("nyumbani") || tags.contains("living") -> StageTheme.LIVING_ROOM
        tags.contains("kijiji") || tags.contains("soko") || tags.contains("village") -> StageTheme.VILLAGE
        tags.contains("bustani") || tags.contains("park") -> StageTheme.PARK
        tags.contains("mji") || tags.contains("city") || tags.contains("usiku") -> StageTheme.CITY
        tags.contains("angani") || tags.contains("space") -> StageTheme.SPACE
        tags.contains("darasa") || tags.contains("shule") || tags.contains("classroom") -> StageTheme.CLASSROOM
        tags.contains("ufukwe") || tags.contains("pwani") || tags.contains("sunset") -> StageTheme.SUNSET
        else -> null
    }
}
