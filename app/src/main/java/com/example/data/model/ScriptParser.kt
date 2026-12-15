package com.example.data.model

import java.util.UUID

data class ParsedScriptResult(
    val characters: List<ScriptCharacter>,
    val lines: List<ScriptLine>,
)

data class AutoDramaPlan(
    val title: String,
    val primaryTheme: StageTheme,
    val animationStyle: AnimationStyle,
    val characters: List<ScriptCharacter>,
    val chapters: List<ChapterSeed>,
    val storySummary: String,
    val continuityNotes: List<String>,
)

object ScriptParser {
    private val colonLineRegex = Regex("""^\s*([^:\[\]()]{1,36}?)\s*(?:\[([^\]]*)\])?\s*(?:\(([^)]*)\))?\s*:\s*(.+?)\s*$""")
    private val dashLineRegex = Regex("""^\s*([A-ZÀ-Ža-zà-ž][A-Za-zÀ-ž0-9 .'-]{0,28}?)\s+[-–—]\s+(.+?)\s*$""")
    private val parensInlineRegex = Regex("""\(([^)]+)\)""")
    private val chapterHeadingRegex = Regex(
        """^\s*(?:#{1,3}\s*)?(?:sura(?:\s+ya)?|chapter|part|sehemu(?:\s+ya)?|act)\s*(\d+)\b[:.\-–\s]*(.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val sceneHeadingRegex = Regex(
        """^\s*(?:mandhari|scene|location|mahali|setting)\s*[:\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val titleHeadingRegex = Regex(
        """^\s*(?:title|kichwa|mada|hadithi|tamthilia)\s*[:\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val quotedSpeechRegex = Regex(""""([^"]{2,380})"""")
    private val singleQuotedSpeechRegex = Regex("""'([^']{4,380})'""")
    private val upperCueRegex = Regex("""^[A-ZÀ-Ž][A-ZÀ-Ž0-9 .'-]{1,26}$""")

    private val femaleTokens = setOf(
        "amina", "fatuma", "zuri", "asha", "neema", "mariam", "rehema", "halima", "salma",
        "zainab", "hadija", "khadija", "mwanaisha", "subira", "pendo", "upendo", "bariki",
        "sara", "sarah", "mary", "anna", "grace", "joy", "rose", "jane", "lisa", "emily",
        "emma", "lucy", "sophia", "chloe", "mama", "mamaa", "bibi", "shangazi", "dada",
        "binti", "msichana", "malkia", "queen", "princess", "girl", "woman", "lady", "mother",
        "sister", "aunt", "wife", "mke", "muuguzi", "nurse", "miss", "mrs", "bi",
    )

    private val maleTokens = setOf(
        "juma", "musa", "ali", "hassan", "omari", "hamisi", "bakari", "baraka", "rajab",
        "salim", "iddi", "suleiman", "ramadhan", "ismail", "yusuf", "rashid", "ibrahim",
        "issa", "said", "abdul", "kelvin", "kevin", "john", "peter", "david", "paul",
        "mark", "luke", "james", "michael", "daniel", "joseph", "samuel", "brian", "alex",
        "emmanuel", "george", "kaka", "mjomba", "bwana", "mvulana", "mume", "husband",
        "brother", "boy", "man", "guy",
    )

    private val elderTokens = setOf(
        "babu", "mzee", "daktari", "dokta", "dr", "doctor", "profesa", "professor", "mwalimu",
        "teacher", "sheikh", "padre", "mchungaji", "chifu", "chief", "mfalme", "king",
        "elder", "grandpa", "grandfather", "boss", "mkurugenzi", "hakimu", "judge", "baba",
    )

    private val childTokens = setOf(
        "mtoto", "toto", "mdogo", "junior", "kid", "child", "baby", "kijana",
    )

    private val robotTokens = setOf(
        "roboti", "robot", "kibo", "bot", "cyborg", "android", "ai",
    )

    private val catTokens = setOf(
        "paka", "simba", "sungura", "nyau", "cat", "kitty", "kitten",
    )

    private val narratorTokens = setOf(
        "msimulizi", "narrator", "hadithi", "storyteller", "sauti", "voiceover",
    )

    private val englishMarkers = setOf(
        "the", "and", "you", "are", "is", "was", "were", "have", "has", "will", "would",
        "what", "when", "where", "why", "how", "please", "sorry", "thank", "doctor",
        "hospital", "love", "never", "always", "here", "there", "going", "don't", "can't",
    )

    private val swahiliMarkers = setOf(
        "na", "kwa", "ya", "wa", "ni", "si", "hii", "hiyo", "huyu", "yule", "sana", "kabisa",
        "habari", "asante", "samahani", "pole", "tafadhali", "karibu", "kwaheri", "lakini",
        "kwamba", "kuwa", "ndiyo", "hapana", "mimi", "wewe", "yeye", "sisi", "ninyi",
        "wao", "tuko", "niko", "hospitali", "nyumbani", "rafiki", "mama", "baba", "daktari",
    )

    private data class RawCue(
        val speaker: String,
        val dialogue: String,
        val explicitTags: String,
        val contextHint: String,
        val chapterIndex: Int,
        val chapterTitleHint: String,
        val sceneHint: StageTheme?,
    )

    fun parse(
        rawScript: String,
        existingCharacters: List<ScriptCharacter>,
        defaultLanguage: String = "sw",
    ): ParsedScriptResult {
        val detectedLang = detectLanguage(rawScript, fallback = defaultLanguage)
        val rawCues = extractCues(rawScript).cues
        val characterList = existingCharacters.toMutableList()
        val parsedLines = mutableListOf<ScriptLine>()
        val slotPool = listOf(StageSlot.LEFT, StageSlot.RIGHT, StageSlot.CENTER)

        var previousSlot = StageSlot.RIGHT
        rawCues.take(120).forEach { cue ->
            val character = resolveOrCreateCharacter(
                speakerName = cue.speaker,
                hintText = "${cue.contextHint} ${cue.dialogue}",
                characterList = characterList,
                defaultLanguage = detectedLang,
            )

            val combinedHints = "${cue.explicitTags} ${cue.contextHint}".trim().lowercase()
            val emotion = inferEmotion(cue.dialogue, combinedHints)
            val action = inferAction(cue.dialogue, combinedHints, emotion)
            val explicitSlot = parseSlotTag(combinedHints)
            val slot = if (explicitSlot != null) {
                explicitSlot
            } else if (characterList.size <= 1) {
                StageSlot.CENTER
            } else {
                val charIdx = characterList.indexOfFirst { it.id == character.id }.coerceAtLeast(0)
                val preferred = slotPool[charIdx % slotPool.size]
                if (preferred == previousSlot && characterList.size >= 2) {
                    if (previousSlot == StageSlot.LEFT) StageSlot.RIGHT else StageSlot.LEFT
                } else {
                    preferred
                }
            }
            previousSlot = slot

            val explicitScene = parseSceneTag(combinedHints)
                ?: cue.sceneHint
                ?: inferSceneFromText("${cue.contextHint} ${cue.dialogue}")

            parsedLines.add(
                ScriptLine(
                    id = "line_${UUID.randomUUID().toString().take(8)}",
                    characterId = character.id,
                    dialogue = cue.dialogue.take(400),
                    emotion = emotion.name,
                    action = action.name,
                    positionSlot = slot.name,
                    pauseAfterMs = estimatePauseMs(cue.dialogue, emotion),
                    sceneTheme = explicitScene?.name.orEmpty(),
                )
            )
        }

        return ParsedScriptResult(
            characters = characterList.take(12),
            lines = parsedLines.take(120),
        )
    }

    /**
     * One-tap full drama analyzer: takes raw pasted story or script text in ANY style,
     * auto-splits chapters, extracts/profiles characters with matching voices & avatars,
     * detects locations, emotions, actions, and generates continuity memory.
     */
    fun analyzeFullDrama(
        rawScript: String,
        preferredTitle: String = "",
        animationStyle: AnimationStyle = AnimationStyle.PIXAR_3D,
    ): AutoDramaPlan {
        val cleanRaw = rawScript.trim()
        val extracted = extractCues(cleanRaw)
        val detectedLang = detectLanguage(cleanRaw, fallback = "sw")
        val characterList = mutableListOf<ScriptCharacter>()
        val slotPool = listOf(StageSlot.LEFT, StageSlot.RIGHT, StageSlot.CENTER)

        val chapterBuckets = extracted.cues.groupBy { it.chapterIndex }
        val chapterSeeds = mutableListOf<ChapterSeed>()

        val globalSceneGuess = inferSceneFromText(cleanRaw) ?: StageTheme.LIVING_ROOM
        var carryTheme = globalSceneGuess

        chapterBuckets.toSortedMap().forEach { (chapIdx, cues) ->
            val explicitChapTitle = cues.firstOrNull { it.chapterTitleHint.isNotBlank() }?.chapterTitleHint.orEmpty()
            val chapterSceneText = "$explicitChapTitle " + cues.take(4).joinToString(" ") { "${it.contextHint} ${it.dialogue}" }
            val chapterTheme = cues.firstNotNullOfOrNull { it.sceneHint }
                ?: inferSceneFromText(chapterSceneText)
                ?: carryTheme
            carryTheme = chapterTheme

            val lines = mutableListOf<ScriptLine>()
            var lastSceneForLine = chapterTheme
            var previousSlot = StageSlot.RIGHT

            cues.take(120).forEach { cue ->
                val character = resolveOrCreateCharacter(
                    speakerName = cue.speaker,
                    hintText = "${cue.contextHint} ${cue.dialogue}",
                    characterList = characterList,
                    defaultLanguage = detectedLang,
                )

                val combinedHints = "${cue.explicitTags} ${cue.contextHint}".trim().lowercase()
                val emotion = inferEmotion(cue.dialogue, combinedHints)
                val action = inferAction(cue.dialogue, combinedHints, emotion)

                val explicitSlot = parseSlotTag(combinedHints)
                val slot = if (explicitSlot != null) {
                    explicitSlot
                } else if (character.resolvedPreset() == VoicePreset.NARRATOR && characterList.size > 1) {
                    StageSlot.CENTER
                } else {
                    val idx = characterList.indexOfFirst { it.id == character.id }.coerceAtLeast(0)
                    val candidate = slotPool[idx % slotPool.size]
                    if (candidate == previousSlot && characterList.size >= 2) {
                        if (previousSlot == StageSlot.LEFT) StageSlot.RIGHT else StageSlot.LEFT
                    } else {
                        candidate
                    }
                }
                previousSlot = slot

                val lineScene = parseSceneTag(combinedHints)
                    ?: cue.sceneHint
                    ?: inferSceneFromText("${cue.contextHint} ${cue.dialogue}")
                    ?: lastSceneForLine
                lastSceneForLine = lineScene

                lines.add(
                    ScriptLine(
                        id = "line_${UUID.randomUUID().toString().take(8)}",
                        characterId = character.id,
                        dialogue = cue.dialogue.take(400),
                        emotion = emotion.name,
                        action = action.name,
                        positionSlot = slot.name,
                        pauseAfterMs = estimatePauseMs(cue.dialogue, emotion),
                        sceneTheme = if (lineScene != chapterTheme) lineScene.name else "",
                    )
                )
            }

            if (lines.isNotEmpty()) {
                val chapterNum = (chapterSeeds.size + 1).toLong()
                val title = explicitChapTitle.ifBlank {
                    "Sura ya $chapterNum: ${chapterTheme.displayName}"
                }.take(80)
                val dummyChap = DramaChapter(
                    chapterNumber = chapterNum,
                    title = title,
                    stageTheme = chapterTheme.name,
                    lines = lines,
                )
                chapterSeeds.add(
                    ChapterSeed(
                        chapterNumber = chapterNum,
                        title = title,
                        stageTheme = chapterTheme,
                        summary = StoryContinuityHelper.buildAutoChapterSummary(dummyChap, characterList),
                        lines = lines,
                    )
                )
            }
        }

        if (characterList.isEmpty()) {
            characterList.add(
                ScriptCharacter(
                    id = "char_${UUID.randomUUID().toString().take(8)}",
                    name = "Msimulizi",
                    avatarStyle = AvatarStyle.ELDER.name,
                    colorHex = CharacterColorPalette[0],
                    voicePitch = VoicePreset.NARRATOR.pitch,
                    voiceRate = VoicePreset.NARRATOR.rate,
                    voicePreset = VoicePreset.NARRATOR.name,
                    languageCode = detectedLang,
                )
            )
        }

        val resolvedPrimaryTheme = chapterSeeds.firstOrNull()?.stageTheme ?: globalSceneGuess
        val resolvedTitle = preferredTitle.trim()
            .ifBlank { extracted.titleHint }
            .ifBlank {
                val names = characterList.take(2).joinToString(" & ") { it.name }
                if (names.isNotBlank()) "$names (${resolvedPrimaryTheme.displayName})" else "Tamthilia Mpya"
            }
            .take(80)

        val continuityNotes = buildList {
            if (characterList.isNotEmpty()) {
                add("Wahusika wakuu: ${characterList.joinToString(", ") { it.name }}")
            }
            val themesUsed = chapterSeeds.map { it.stageTheme.displayName }.distinct()
            if (themesUsed.isNotEmpty()) {
                add("Mandhari: ${themesUsed.joinToString(" -> ")}")
            }
        }

        val storySummary = chapterSeeds
            .joinToString(" | ") { "Sura ${it.chapterNumber}: ${it.summary}" }
            .take(1900)

        return AutoDramaPlan(
            title = resolvedTitle,
            primaryTheme = resolvedPrimaryTheme,
            animationStyle = animationStyle,
            characters = characterList.take(12),
            chapters = chapterSeeds,
            storySummary = storySummary,
            continuityNotes = continuityNotes,
        )
    }

    private data class ExtractedScript(
        val titleHint: String,
        val cues: List<RawCue>,
    )

    private fun extractCues(rawScript: String): ExtractedScript {
        val rawLines = rawScript.lines().map { it.trim() }
        val cues = mutableListOf<RawCue>()

        var titleHint = ""
        var currentChapterIdx = 1
        var currentChapterTitle = ""
        var activeSceneHint: StageTheme? = null
        var pendingUpperSpeaker: String? = null

        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i]
            if (line.isBlank()) {
                pendingUpperSpeaker = null
                i++
                continue
            }

            // Divider implies new chapter if cues already exist
            if (line == "---" || line == "===" || line == "***") {
                if (cues.any { it.chapterIndex == currentChapterIdx }) {
                    currentChapterIdx++
                    currentChapterTitle = ""
                }
                i++
                continue
            }

            // Markdown or explicit title header on top lines
            if (titleHint.isBlank() && cues.isEmpty()) {
                val titleMatch = titleHeadingRegex.find(line)
                if (titleMatch != null) {
                    titleHint = titleMatch.groupValues[1].trim().take(80)
                    i++
                    continue
                }
                if (line.startsWith("# ") && !chapterHeadingRegex.matches(line)) {
                    titleHint = line.removePrefix("# ").trim().take(80)
                    i++
                    continue
                }
            }

            // Chapter heading
            val chapMatch = chapterHeadingRegex.find(line)
            if (chapMatch != null && line.length <= 90) {
                if (cues.any { it.chapterIndex == currentChapterIdx }) {
                    currentChapterIdx++
                }
                val num = chapMatch.groupValues[1]
                val subtitle = chapMatch.groupValues[2].trim().trimStart(':', '-', ' ')
                currentChapterTitle = if (subtitle.isNotBlank()) "Sura ya $num: $subtitle" else "Sura ya $num"
                val inferred = inferSceneFromText(line)
                if (inferred != null) activeSceneHint = inferred
                pendingUpperSpeaker = null
                i++
                continue
            }

            // Explicit scene direction line: "MANDHARI: Hospitali" or "[Hospitalini]"
            val sceneMatch = sceneHeadingRegex.find(line)
            if (sceneMatch != null) {
                activeSceneHint = inferSceneFromText(sceneMatch.groupValues[1]) ?: activeSceneHint
                pendingUpperSpeaker = null
                i++
                continue
            }
            if ((line.startsWith("[") && line.endsWith("]")) || (line.startsWith("(") && line.endsWith(")"))) {
                val inside = line.substring(1, line.length - 1)
                val scene = parseSceneTag(inside.lowercase()) ?: inferSceneFromText(inside)
                if (scene != null) activeSceneHint = scene
                pendingUpperSpeaker = null
                i++
                continue
            }

            // Pending screenplay cue: ALL CAPS speaker on previous line
            if (pendingUpperSpeaker != null) {
                val speaker = normalizeSpeakerName(pendingUpperSpeaker)
                val (cleaned, stageDirs) = stripStageDirections(line)
                if (cleaned.isNotBlank()) {
                    cues.add(
                        RawCue(
                            speaker = speaker,
                            dialogue = cleaned,
                            explicitTags = stageDirs,
                            contextHint = line,
                            chapterIndex = currentChapterIdx,
                            chapterTitleHint = currentChapterTitle,
                            sceneHint = activeSceneHint,
                        )
                    )
                }
                pendingUpperSpeaker = null
                i++
                continue
            }

            // Standard `Speaker [tags] (direction): dialogue`
            val colonMatch = colonLineRegex.find(line)
            if (colonMatch != null) {
                val speakerRaw = colonMatch.groupValues[1].trim()
                val brackets = colonMatch.groupValues[2].trim()
                val parens = colonMatch.groupValues[3].trim()
                val rawDialogue = colonMatch.groupValues[4].trim()
                val (cleaned, inlineDirs) = stripStageDirections(rawDialogue)
                val dialogue = cleaned.ifBlank { rawDialogue }
                if (dialogue.isNotBlank()) {
                    cues.add(
                        RawCue(
                            speaker = normalizeSpeakerName(speakerRaw),
                            dialogue = dialogue,
                            explicitTags = "$brackets $parens $inlineDirs".trim().lowercase(),
                            contextHint = "$speakerRaw $brackets $parens $rawDialogue",
                            chapterIndex = currentChapterIdx,
                            chapterTitleHint = currentChapterTitle,
                            sceneHint = activeSceneHint,
                        )
                    )
                }
                i++
                continue
            }

            // Dash dialogue format: `Juma - Habari rafiki`
            val dashMatch = dashLineRegex.find(line)
            if (dashMatch != null) {
                val speakerRaw = dashMatch.groupValues[1].trim()
                val rawDialogue = dashMatch.groupValues[2].trim()
                if (speakerRaw.split(" ").size <= 3 && rawDialogue.isNotBlank()) {
                    val (cleaned, inlineDirs) = stripStageDirections(rawDialogue)
                    cues.add(
                        RawCue(
                            speaker = normalizeSpeakerName(speakerRaw),
                            dialogue = cleaned.ifBlank { rawDialogue },
                            explicitTags = inlineDirs,
                            contextHint = line,
                            chapterIndex = currentChapterIdx,
                            chapterTitleHint = currentChapterTitle,
                            sceneHint = activeSceneHint,
                        )
                    )
                    i++
                    continue
                }
            }

            // Screenplay style ALL CAPS speaker line followed by dialogue
            if (upperCueRegex.matches(line) && line.split(" ").size <= 3 && i + 1 < rawLines.size && rawLines[i + 1].isNotBlank()) {
                pendingUpperSpeaker = line
                i++
                continue
            }

            // Prose story paragraph with quotes or pure narrative
            val proseCues = extractProseCues(
                paragraph = line,
                chapterIndex = currentChapterIdx,
                chapterTitleHint = currentChapterTitle,
                activeSceneHint = activeSceneHint,
            )
            cues.addAll(proseCues)
            val lineScene = inferSceneFromText(line)
            if (lineScene != null) activeSceneHint = lineScene
            i++
        }

        return ExtractedScript(titleHint = titleHint, cues = cues)
    }

    private fun extractProseCues(
        paragraph: String,
        chapterIndex: Int,
        chapterTitleHint: String,
        activeSceneHint: StageTheme?,
    ): List<RawCue> {
        val quoteMatches = quotedSpeechRegex.findAll(paragraph).toList().ifEmpty {
            singleQuotedSpeechRegex.findAll(paragraph).toList()
        }
        val sceneFromPara = inferSceneFromText(paragraph) ?: activeSceneHint

        if (quoteMatches.isEmpty()) {
            // Break long prose paragraphs cleanly into readable narrator beats
            val sentences = splitIntoSentences(paragraph)
            return sentences.map { sentence ->
                RawCue(
                    speaker = "Msimulizi",
                    dialogue = sentence,
                    explicitTags = "",
                    contextHint = paragraph,
                    chapterIndex = chapterIndex,
                    chapterTitleHint = chapterTitleHint,
                    sceneHint = sceneFromPara,
                )
            }
        }

        val out = mutableListOf<RawCue>()
        var cursor = 0
        quoteMatches.forEach { match ->
            val before = paragraph.substring(cursor, match.range.first).trim()
            val afterIdx = (match.range.last + 1).coerceAtMost(paragraph.length)
            val afterSnippet = paragraph.substring(afterIdx, (afterIdx + 80).coerceAtMost(paragraph.length)).trim()
            val spoken = match.groupValues[1].trim()

            // Try to detect speaker right after quote ("..." alisema Juma) or before quote (Juma alisema: "...")
            val speakerFromAfter = extractSpeakerFromAttribution(afterSnippet)
            val speakerFromBefore = extractSpeakerFromAttribution(before)
            val speaker = speakerFromAfter ?: speakerFromBefore ?: "Msimulizi"

            // If there is substantive narration before the quote, keep it as Narrator context if not just "Juma alisema:"
            val cleanedBefore = stripTrailingAttribution(before)
            if (cleanedBefore.split(" ").size >= 5) {
                out.add(
                    RawCue(
                        speaker = "Msimulizi",
                        dialogue = cleanedBefore,
                        explicitTags = "",
                        contextHint = paragraph,
                        chapterIndex = chapterIndex,
                        chapterTitleHint = chapterTitleHint,
                        sceneHint = sceneFromPara,
                    )
                )
            }

            if (spoken.isNotBlank()) {
                out.add(
                    RawCue(
                        speaker = speaker,
                        dialogue = spoken,
                        explicitTags = "",
                        contextHint = "$before $afterSnippet",
                        chapterIndex = chapterIndex,
                        chapterTitleHint = chapterTitleHint,
                        sceneHint = sceneFromPara,
                    )
                )
            }
            cursor = afterIdx
        }
        return out
    }

    private fun extractSpeakerFromAttribution(snippet: String): String? {
        if (snippet.isBlank()) return null
        val verbAfterName = Regex(
            """(?:^|[.!?]\s*)([A-ZÀ-Ž][a-zà-ž]+(?:\s+[A-ZÀ-Ž][a-zà-ž]+)?)\s+(?:alisema|alijibu|aliuliza|alipaza|alilia|alinong'ona|alicheka|said|asked|replied|whispered|shouted|cried)\b""",
            RegexOption.IGNORE_CASE,
        ).find(snippet)
        if (verbAfterName != null) return normalizeSpeakerName(verbAfterName.groupValues[1])

        val nameAfterVerb = Regex(
            """\b(?:alisema|alijibu|aliuliza|alilia|alicheka|said|asked|replied|whispered|shouted)\s+([A-ZÀ-Ž][a-zà-ž]+(?:\s+[A-ZÀ-Ž][a-zà-ž]+)?)""",
            RegexOption.IGNORE_CASE,
        ).find(snippet)
        if (nameAfterVerb != null) return normalizeSpeakerName(nameAfterVerb.groupValues[1])

        return null
    }

    private fun stripTrailingAttribution(before: String): String {
        return before
            .replace(Regex("""[,:\s]+(?:alisema|alijibu|aliuliza|said|asked|replied)\s*[:,]?\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun splitIntoSentences(text: String): List<String> {
        if (text.length <= 240) return listOf(text)
        val raw = text.split(Regex("""(?<=[.!?])\s+""")).filter { it.isNotBlank() }
        val grouped = mutableListOf<String>()
        var current = ""
        raw.forEach { sentence ->
            if (current.isEmpty()) {
                current = sentence
            } else if (current.length + sentence.length + 1 <= 240) {
                current = "$current $sentence"
            } else {
                grouped.add(current)
                current = sentence
            }
        }
        if (current.isNotBlank()) grouped.add(current)
        return grouped.ifEmpty { listOf(text.take(380)) }
    }

    private fun stripStageDirections(raw: String): Pair<String, String> {
        val dirs = parensInlineRegex.findAll(raw).map { it.groupValues[1] }.joinToString(" ").lowercase()
        val cleaned = parensInlineRegex.replace(raw, " ").replace(Regex("""\s+"""), " ").trim()
        return cleaned to dirs
    }

    private fun normalizeSpeakerName(raw: String): String {
        val trimmed = raw.trim().replace(Regex("""\s+"""), " ").take(32)
        if (trimmed.isBlank()) return "Msimulizi"
        return if (trimmed.all { !it.isLetter() || it.isUpperCase() }) {
            trimmed.lowercase().split(" ").joinToString(" ") { part ->
                part.replaceFirstChar { ch -> ch.uppercase() }
            }
        } else {
            trimmed
        }
    }

    private fun resolveOrCreateCharacter(
        speakerName: String,
        hintText: String,
        characterList: MutableList<ScriptCharacter>,
        defaultLanguage: String,
    ): ScriptCharacter {
        val existing = characterList.firstOrNull {
            it.name.equals(speakerName, ignoreCase = true)
        }
        if (existing != null) return existing

        if (characterList.size >= 12) return characterList.last()

        val idx = characterList.size
        val profile = inferCharacterProfile(speakerName, hintText, idx)
        val color = CharacterColorPalette[idx % CharacterColorPalette.size]
        val lang = detectLanguage(hintText, fallback = defaultLanguage)

        val created = ScriptCharacter(
            id = "char_${UUID.randomUUID().toString().take(8)}",
            name = speakerName.ifBlank { "Mhusika ${idx + 1}" }.take(32),
            avatarStyle = profile.first.name,
            colorHex = color,
            voicePitch = profile.second.pitch,
            voiceRate = profile.second.rate,
            voicePreset = profile.second.name,
            languageCode = lang,
        )
        characterList.add(created)
        return created
    }

    private fun inferCharacterProfile(
        speakerName: String,
        hintText: String,
        fallbackIndex: Int,
    ): Pair<AvatarStyle, VoicePreset> {
        val tokens = speakerName.lowercase()
            .split(Regex("""[^a-zà-ž]+"""))
            .filter { it.isNotBlank() }
            .toSet()

        if (tokens.any { it in narratorTokens }) {
            return AvatarStyle.ELDER to VoicePreset.NARRATOR
        }
        if (tokens.any { it in robotTokens }) {
            return AvatarStyle.ROBOT to VoicePreset.ROBOT_SYNTH
        }
        if (tokens.any { it in catTokens }) {
            return AvatarStyle.CAT to VoicePreset.CHILD_BRIGHT
        }
        if (tokens.any { it in femaleTokens }) {
            val isGrandma = tokens.contains("bibi") || tokens.contains("grandma")
            val preset = if (isGrandma) VoicePreset.BALANCED else VoicePreset.FEMALE_WARM
            val avatar = if (isGrandma) AvatarStyle.ELDER else AvatarStyle.HERO_GIRL
            return avatar to preset
        }
        if (tokens.any { it in elderTokens }) {
            return AvatarStyle.ELDER to VoicePreset.MALE_DEEP
        }
        if (tokens.any { it in maleTokens }) {
            return AvatarStyle.HERO_BOY to VoicePreset.MALE_DEEP
        }
        if (tokens.any { it in childTokens }) {
            return AvatarStyle.HERO_BOY to VoicePreset.CHILD_BRIGHT
        }

        // Check hint context pronouns/roles ("daktari alimwambia", "msichana", etc.)
        val lowerHint = hintText.lowercase()
        if (lowerHint.contains("bibi ") || lowerHint.contains("babu ") || lowerHint.contains("mzee ")) {
            return AvatarStyle.ELDER to VoicePreset.MALE_DEEP
        }

        // Alternate clean Boy / Girl defaults so multi-character dialogues look & sound distinct automatically
        return if (fallbackIndex % 2 == 0) {
            AvatarStyle.HERO_BOY to VoicePreset.MALE_DEEP
        } else {
            AvatarStyle.HERO_GIRL to VoicePreset.FEMALE_WARM
        }
    }

    private fun detectLanguage(text: String, fallback: String): String {
        val words = text.lowercase().split(Regex("""[^a-z']+""")).filter { it.isNotBlank() }
        if (words.isEmpty()) return fallback
        val enCount = words.count { it in englishMarkers }
        val swCount = words.count { it in swahiliMarkers }
        return when {
            enCount > swCount && enCount >= 2 -> "en"
            swCount >= 1 -> "sw"
            else -> fallback
        }
    }

    private fun inferEmotion(dialogue: String, tagsAndContext: String): Emotion {
        parseEmotionTagOrNull(tagsAndContext)?.let { return it }

        val combined = "$tagsAndContext $dialogue".lowercase()
        return when {
            containsAny(
                combined,
                "lia", "huzuni", "machozi", "pole", "msiba", "kufa", "fariki", "maumivu",
                "mgonjwa", "samahani", "nimeshindwa", "sad", "cry", "sorry", "hurt", "die", "pain",
            ) -> Emotion.SAD
            containsAny(
                combined,
                "hasira", "kelele", "toka", "ondoka", "acha", "mjinga", "chukia", "ghadhabu",
                "sitaki", "angry", "mad", "furious", "hate", "shut up", "stop it",
            ) -> Emotion.ANGRY
            combined.contains("?!") || combined.contains("!?") || containsAny(
                combined,
                "mshangao", "kweli", "nini?!", "lo!", "jamani!", "ghafla", "haiwezekani",
                "seriously", "what?!", "omg", "surprised", "shocked", "no way",
            ) -> Emotion.SURPRISED
            containsAny(
                combined,
                "hongera", "safi sana", "shangilia", "tumeshinda", "sherehe", "yee", "wohoo",
                "amazing", "awesome", "excited", "win", "celebrate",
            ) -> Emotion.EXCITED
            containsAny(
                combined,
                "furaha", "asante", "karibu", "nakupenda", "cheka", "tabasamu", "haha",
                "safi", "vizuri", "nzuri", "happy", "love", "thank", "laugh", "smile", "great",
            ) -> Emotion.HAPPY
            combined.count { it == '!' } >= 2 -> Emotion.EXCITED
            else -> Emotion.NEUTRAL
        }
    }

    private fun inferAction(dialogue: String, tagsAndContext: String, emotion: Emotion): StageAction {
        parseActionTagOrNull(tagsAndContext)?.let { return it }

        val combined = "$tagsAndContext $dialogue".lowercase()
        return when {
            containsAny(
                combined,
                "haha", "hehe", "hoho", "cheka", "kicheko", "kucheka", "laugh", "lol", "funny",
            ) -> StageAction.LAUGH
            containsAny(
                combined,
                "lia", "machozi", "unalia", "analia", "kilio", "cry", "sobbing", "tears",
            ) -> StageAction.CRY
            emotion == Emotion.ANGRY || containsAny(
                combined,
                "kemea", "nyoosha kidole", "toka", "ondoka", "acha", "kelele", "shauri yako", "point", "get out",
            ) -> StageAction.ANGRY_POINT
            emotion == Emotion.SURPRISED || containsAny(
                combined,
                "shtuka", "jamani!", "nini?!", "kweli?!", "haiwezekani", "shock", "what?!", "omg",
            ) -> StageAction.SHOCK
            dialogue.trim().endsWith("?") && containsAny(
                combined,
                "kwa nini", "mbona", "vipi", "je,", "labda", "fikiri", "waza", "why", "think", "wonder", "how",
            ) -> StageAction.THINK
            containsAny(
                combined,
                "habari", "hujambo", "mambo", "karibu", "kwaheri", "baadaye", "salamu",
                "hello", "hi ", "hey ", "goodbye", "bye", "welcome", "punga",
            ) -> StageAction.WAVE
            containsAny(
                combined,
                "nimefika", "naingia", "amefika", "alifika", "ingia", "tufike", "tembea", "arrived", "walk", "enter",
            ) -> StageAction.WALK_IN
            containsAny(
                combined,
                "cheza", "muziki", "ngoma", "sherehe", "dance", "party",
            ) -> StageAction.DANCE
            emotion == Emotion.EXCITED || containsAny(combined, "ruka", "jump", "yee", "hongera", "tumeshinda") -> StageAction.JUMP
            emotion == Emotion.SAD -> StageAction.CRY
            containsAny(
                combined,
                "ndiyo", "ndio", "sawa", "kweli", "hakika", "ninaelewa", "yes", "okay", "sure", "agree", "nod",
            ) -> StageAction.NOD
            else -> StageAction.TALK
        }
    }

    private fun inferSceneFromText(text: String): StageTheme? {
        val lower = text.lowercase()
        return when {
            containsAny(
                lower,
                "hospitali", "wodi", "daktari", "dokta", "muuguzi", "mgonjwa", "zahanati",
                "kliniki", "dawa", "hospital", "ward", "clinic", "doctor", "nurse", "patient",
            ) -> StageTheme.HOSPITAL
            containsAny(
                lower,
                "darasa", "shule", "ubao", "mwanafunzi", "mtihani", "mwalimu",
                "school", "class", "classroom", "teacher", "student", "exam",
            ) -> StageTheme.CLASSROOM
            containsAny(
                lower,
                "angani", "sayari", "nyota", "mwezi", "roketi", "chombo", "space", "planet", "rocket", "galaxy",
            ) -> StageTheme.SPACE
            containsAny(
                lower,
                "ufukwe", "pwani", "bahari", "jua linazama", "mchanga", "beach", "ocean", "sunset", "shore",
            ) -> StageTheme.SUNSET
            containsAny(
                lower,
                "kijiji", "soko", "shamba", "kibanda", "village", "market", "farm", "hut",
            ) -> StageTheme.VILLAGE
            containsAny(
                lower,
                "mjini", "mji ", "barabara", "usiku", "ofisi", "gari", "duka", "street", "city", "night", "office",
            ) -> StageTheme.CITY
            containsAny(
                lower,
                "bustani", "miti", "maua", "uwanjani", "park", "garden", "forest",
            ) -> StageTheme.PARK
            containsAny(
                lower,
                "sebule", "nyumbani", "chumba", "sofa", "nyumba", "jikoni", "home", "house", "living room", "sofa",
            ) -> StageTheme.LIVING_ROOM
            else -> null
        }
    }

    private fun estimatePauseMs(dialogue: String, emotion: Emotion): Long {
        val base = when {
            dialogue.endsWith("...") || emotion == Emotion.SAD -> 520L
            dialogue.endsWith("!") || emotion == Emotion.EXCITED -> 340L
            dialogue.endsWith("?") -> 420L
            else -> 360L
        }
        return base
    }

    private fun containsAny(text: String, vararg terms: String): Boolean {
        return terms.any { text.contains(it) }
    }

    private fun parseEmotionTagOrNull(tags: String): Emotion? = when {
        tags.contains("furaha") || tags.contains("happy") || tags.contains("cheka") || tags.contains("tabasamu") -> Emotion.HAPPY
        tags.contains("msisimko") || tags.contains("excited") || tags.contains("shangilia") -> Emotion.EXCITED
        tags.contains("huzuni") || tags.contains("sad") || tags.contains("lia") -> Emotion.SAD
        tags.contains("hasira") || tags.contains("angry") -> Emotion.ANGRY
        tags.contains("mshangao") || tags.contains("surprised") || tags.contains("wow") -> Emotion.SURPRISED
        else -> null
    }

    private fun parseActionTagOrNull(tags: String): StageAction? = when {
        tags.contains("cheka") || tags.contains("laugh") -> StageAction.LAUGH
        tags.contains("lia") || tags.contains("cry") -> StageAction.CRY
        tags.contains("kemea") || tags.contains("point") -> StageAction.ANGRY_POINT
        tags.contains("fikiri") || tags.contains("think") -> StageAction.THINK
        tags.contains("shtuka") || tags.contains("shock") -> StageAction.SHOCK
        tags.contains("punga") || tags.contains("wave") || tags.contains("salimu") -> StageAction.WAVE
        tags.contains("ruka") || tags.contains("jump") -> StageAction.JUMP
        tags.contains("ingia") || tags.contains("walk") -> StageAction.WALK_IN
        tags.contains("tikisa") || tags.contains("nod") -> StageAction.NOD
        tags.contains("cheza") || tags.contains("dance") -> StageAction.DANCE
        else -> null
    }

    private fun parseSlotTag(tags: String): StageSlot? = when {
        tags.contains("kushoto") || tags.contains("left") -> StageSlot.LEFT
        tags.contains("kulia") || tags.contains("right") -> StageSlot.RIGHT
        tags.contains("katikati") || tags.contains("center") -> StageSlot.CENTER
        else -> null
    }

    private fun parseSceneTag(tags: String): StageTheme? = when {
        tags.contains("hospital") || tags.contains("wodi") || tags.contains("kliniki") -> StageTheme.HOSPITAL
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
