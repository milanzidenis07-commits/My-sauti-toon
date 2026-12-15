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

    @Test
    fun autoDramaAnalyzerParsesPlainScriptAndAssignsVoicesAndScenes() {
        val raw = """
            Sura ya 1: Wodini
            Neema: Musa, kwa nini unalia hospitalini? Nitapona tu!
            Musa: Sitaki kukupoteza dada yangu!
            Daktari: Hongera! Vipimo viko safi kabisa!

            Sura ya 2: Nyumbani
            Amina: Karibu tena sebuleni kwetu!
        """.trimIndent()

        val plan = ScriptParser.analyzeFullDrama(
            rawScript = raw,
            animationStyle = com.example.data.model.AnimationStyle.STORY_CARTOON,
        )

        assertEquals(com.example.data.model.AnimationStyle.STORY_CARTOON, plan.animationStyle)
        assertEquals(StageTheme.HOSPITAL, plan.primaryTheme)
        assertEquals(2, plan.chapters.size)
        assertEquals(4, plan.characters.size)

        val neema = plan.characters.first { it.name == "Neema" }
        val musa = plan.characters.first { it.name == "Musa" }
        val daktari = plan.characters.first { it.name == "Daktari" }
        assertEquals(com.example.data.model.AvatarStyle.HERO_GIRL, neema.resolvedAvatar())
        assertEquals(com.example.data.model.VoicePreset.FEMALE_WARM, neema.resolvedPreset())
        assertEquals(com.example.data.model.AvatarStyle.HERO_BOY, musa.resolvedAvatar())
        assertEquals(com.example.data.model.AvatarStyle.ELDER, daktari.resolvedAvatar())

        // Emotion & scene inferred automatically without any [brackets]
        assertEquals(Emotion.SAD, plan.chapters[0].lines[0].resolvedEmotion())
        assertEquals(StageAction.CRY, plan.chapters[0].lines[0].resolvedAction())
        assertEquals(Emotion.EXCITED, plan.chapters[0].lines[2].resolvedEmotion())
        assertEquals(StageTheme.LIVING_ROOM, plan.chapters[1].stageTheme)
    }

    @Test
    fun comedyActionsAndFloorFractionsResolveAccurately() {
        val raw = """
            Juma: Hahaha, hii ni kali sana!
            Amina: Nini?! Haiwezekani kabisa!
            Daktari: Kwa nini umechelewa namna hii?
            Musa: Ondoka hapa sasa hivi!
        """.trimIndent()

        val plan = ScriptParser.analyzeFullDrama(raw)
        val lines = plan.chapters.first().lines
        assertEquals(StageAction.LAUGH, lines[0].resolvedAction())
        assertEquals(StageAction.SHOCK, lines[1].resolvedAction())
        assertEquals(StageAction.THINK, lines[2].resolvedAction())
        assertEquals(StageAction.ANGRY_POINT, lines[3].resolvedAction())

        StageTheme.entries.forEach { theme ->
            assertTrue(theme.floorFraction in 0.88f..0.94f)
        }
    }

    @Test
    fun propInferenceDetectsComedyAndSceneItems() {
        assertEquals(
            com.example.render.StageProp.GOLD_COIN,
            com.example.render.MovieRigHelper.inferProp(
                "Nimepata bahati ya pesa nyingi!",
                StageTheme.CITY,
                StageAction.TALK,
                com.example.data.model.AvatarStyle.HERO_BOY,
            ),
        )
        assertEquals(
            com.example.render.StageProp.KEY,
            com.example.render.MovieRigHelper.inferProp(
                "Umesahau funguo mezani tena?",
                StageTheme.LIVING_ROOM,
                StageAction.TALK,
                com.example.data.model.AvatarStyle.HERO_GIRL,
            ),
        )
        assertEquals(
            com.example.render.StageProp.MEDICAL_CLIPBOARD,
            com.example.render.MovieRigHelper.inferProp(
                "Karibu tukague afya yako.",
                StageTheme.HOSPITAL,
                StageAction.TALK,
                com.example.data.model.AvatarStyle.ELDER,
            ),
        )
    }
}
