package com.example

import com.example.data.model.DramaChapter
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.ScriptParser
import com.example.data.model.StageAction
import com.example.data.model.StageTheme
import com.example.data.model.StoryContinuityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun parseScreenplayCreatesCharactersAndParsesTags() {
        val raw = """
            Juma [furaha, punga, sebule]: Habari Amina!
            Amina [msisimko, ruka, kijiji]: Safi kabisa!
        """.trimIndent()

        val result = ScriptParser.parse(raw, existingCharacters = emptyList())
        assertEquals(2, result.characters.size)
        assertEquals("Juma", result.characters[0].name)
        assertEquals("Amina", result.characters[1].name)

        assertEquals(2, result.lines.size)
        assertEquals(Emotion.HAPPY, result.lines[0].resolvedEmotion())
        assertEquals(StageAction.WAVE, result.lines[0].resolvedAction())
        assertEquals(StageTheme.LIVING_ROOM, result.lines[0].resolvedSceneOverride())
        assertEquals(Emotion.EXCITED, result.lines[1].resolvedEmotion())
        assertEquals(StageAction.JUMP, result.lines[1].resolvedAction())
        assertEquals(StageTheme.VILLAGE, result.lines[1].resolvedSceneOverride())
    }

    @Test
    fun storyContinuityTracksCharacterHistoryAcrossChapters() {
        val juma = ScriptCharacter(id = "c1", name = "Juma")
        val amina = ScriptCharacter(id = "c2", name = "Amina")
        val chap1 = DramaChapter(
            id = "ch1",
            chapterNumber = 1L,
            title = "Mwanzo",
            stageTheme = StageTheme.LIVING_ROOM.name,
            lines = listOf(
                ScriptLine(
                    id = "l1",
                    characterId = "c1",
                    dialogue = "Tunaondoka kesho asubuhi.",
                    emotion = Emotion.HAPPY.name,
                )
            ),
        )
        val chap2 = DramaChapter(
            id = "ch2",
            chapterNumber = 2L,
            title = "Safari",
            stageTheme = StageTheme.VILLAGE.name,
            lines = listOf(
                ScriptLine(
                    id = "l2",
                    characterId = "c1",
                    dialogue = "Tumefika salama sokoni!",
                    emotion = Emotion.EXCITED.name,
                    sceneTheme = StageTheme.SUNSET.name,
                ),
                ScriptLine(
                    id = "l3",
                    characterId = "c2",
                    dialogue = "Karibu sana Juma!",
                    emotion = Emotion.HAPPY.name,
                ),
            ),
        )

        val memories = StoryContinuityHelper.buildCharacterMemories(
            chapters = listOf(chap2, chap1),
            characters = listOf(juma, amina),
        )
        assertEquals(2, memories.size)
        assertEquals(2, memories[0].totalLines)
        assertEquals(Emotion.EXCITED, memories[0].lastEmotion)
        assertEquals(StageTheme.SUNSET, memories[0].lastScene)
        assertEquals(2, memories[0].recentQuotes.size)

        val autoSummary = StoryContinuityHelper.buildAutoChapterSummary(chap2, listOf(juma, amina))
        assertTrue(autoSummary.contains("Juma"))
        assertTrue(autoSummary.contains("Ufukweni"))
    }
}
