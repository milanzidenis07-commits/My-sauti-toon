package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.AnimationStyle
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageAction
import com.example.data.model.StageSlot
import com.example.data.model.StageTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.sin

data class StageRenderState(
    val projectId: String = "",
    val projectTitle: String,
    val stageTheme: StageTheme,
    val animationStyle: AnimationStyle = AnimationStyle.PIXAR_3D,
    val characters: List<ScriptCharacter>,
    val activeLine: ScriptLine?,
    val lineElapsedMs: Long,
    val totalElapsedMs: Long,
    val mouthOpen: Float,
    val showSubtitles: Boolean = true,
    val showSpeechBubbles: Boolean = false,
    val chapterBanner: String? = null,
)

class StageBackdropCache(context: Context) {
    private val appContext = context.applicationContext
    private val bitmaps = mutableMapOf<StageTheme, Bitmap?>()
    private val customBitmaps = mutableMapOf<String, Bitmap?>()

    fun getBackdrop(theme: StageTheme, projectId: String = ""): Bitmap? {
        if (projectId.isNotBlank()) {
            val customFile = customBackdropFile(appContext, projectId)
            if (customFile.exists()) {
                val cached = customBitmaps[projectId]
                if (cached != null && !cached.isRecycled) return cached
                val decoded = BitmapFactory.decodeFile(customFile.absolutePath)
                if (decoded != null) {
                    customBitmaps[projectId] = decoded
                    return decoded
                }
            }
        }
        val resId = theme.drawableRes ?: return null
        return bitmaps.getOrPut(theme) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            BitmapFactory.decodeResource(appContext.resources, resId, opts)
        }
    }

    fun invalidateCustom(projectId: String) {
        customBitmaps.remove(projectId)?.recycle()
    }

    fun release() {
        bitmaps.values.forEach { it?.recycle() }
        bitmaps.clear()
        customBitmaps.values.forEach { it?.recycle() }
        customBitmaps.clear()
    }

    companion object {
        fun customBackdropFile(context: Context, projectId: String): File {
            val dir = File(context.filesDir, "stage_backdrops").apply { if (!exists()) mkdirs() }
            val safeId = projectId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return File(dir, "$safeId.jpg")
        }

        fun hasCustomBackdrop(context: Context, projectId: String): Boolean {
            return projectId.isNotBlank() && customBackdropFile(context, projectId).exists()
        }

        fun saveCustomBackdropFromUri(context: Context, projectId: String, uri: Uri): Boolean {
            if (projectId.isBlank()) return false
            return try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return false
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1920 || bounds.outHeight / sample > 1080) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return false
                val outFile = customBackdropFile(context, projectId)
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                bmp.recycle()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun clearCustomBackdrop(context: Context, projectId: String) {
            if (projectId.isBlank()) return
            val file = customBackdropFile(context, projectId)
            if (file.exists()) file.delete()
        }
    }
}

object StageRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    fun drawStageFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        state: StageRenderState,
        backdropCache: StageBackdropCache?,
    ) {
        if (width <= 0f || height <= 0f) return

        val activeLine = state.activeLine
        val activeSpeakerId = activeLine?.characterId
        val cast = state.characters.take(6)
        val slotAssignments = resolveCharacterPositions(cast, activeLine)
        val isPortrait = height > width

        fun slotX(slot: StageSlot): Float = when (slot) {
            StageSlot.LEFT -> if (isPortrait) width * 0.28f else width * 0.26f
            StageSlot.CENTER -> width * 0.50f
            StageSlot.RIGHT -> if (isPortrait) width * 0.72f else width * 0.74f
        }

        val scale = if (isPortrait) {
            minOf(width / 235f, height / 390f).coerceIn(0.65f, 4.8f)
        } else {
            minOf(width / 410f, height / 285f).coerceIn(0.60f, 4.2f)
        }
        val groundY = height * state.stageTheme.floorFraction

        val speakerSlot = if (activeSpeakerId != null) slotAssignments[activeSpeakerId] ?: StageSlot.CENTER else StageSlot.CENTER
        val speakerAnchorX = if (activeLine != null) slotX(speakerSlot) else width * 0.5f
        val speakerAction = activeLine?.resolvedAction() ?: StageAction.TALK
        val speakerEmotion = activeLine?.resolvedEmotion() ?: Emotion.NEUTRAL

        // Movie Director Shot Selection:
        // Wide grounded establishing shots for walking/dancing/jumping; Medium shots for dialogue;
        // Dramatic Pixar Close-Ups on comedy/emotion beats (LAUGH, SHOCK, ANGRY_POINT, CRY).
        val targetShotZoom: Float
        val worldFocusX: Float
        val worldFocusY: Float
        val screenTargetY: Float
        if (activeLine == null) {
            targetShotZoom = 1.0f
            worldFocusX = width * 0.5f
            worldFocusY = groundY * 0.84f
            screenTargetY = groundY * 0.84f
        } else {
            when {
                speakerAction == StageAction.WALK_IN || speakerAction == StageAction.JUMP || speakerAction == StageAction.DANCE -> {
                    targetShotZoom = 1.035f
                    worldFocusX = width * 0.5f + (speakerAnchorX - width * 0.5f) * 0.25f
                    worldFocusY = groundY * 0.84f
                    screenTargetY = groundY * 0.84f
                }
                speakerAction == StageAction.LAUGH ||
                    speakerAction == StageAction.SHOCK ||
                    speakerAction == StageAction.ANGRY_POINT ||
                    speakerAction == StageAction.CRY ||
                    speakerEmotion == Emotion.SURPRISED ||
                    speakerEmotion == Emotion.ANGRY -> {
                    targetShotZoom = if (isPortrait) 1.38f else 1.44f
                    worldFocusX = speakerAnchorX
                    worldFocusY = groundY - 148f * scale
                    screenTargetY = height * 0.44f
                }
                else -> {
                    targetShotZoom = if (isPortrait) 1.20f else 1.24f
                    worldFocusX = width * 0.5f + (speakerAnchorX - width * 0.5f) * 0.65f
                    worldFocusY = groundY - 120f * scale
                    screenTargetY = height * 0.50f
                }
            }
        }

        val lineSec = state.lineElapsedMs / 1000f
        val camEase = ((lineSec / 0.42f).coerceIn(0f, 1f)).let { t -> t * t * (3f - 2f * t) }
        val baseZoom = if (activeLine != null) 1.02f else 1.0f
        val camZoom = baseZoom + (targetShotZoom - baseZoom) * camEase

        val minTx = width * (1f - camZoom)
        val minTy = height * (1f - camZoom)
        val rawTx = width * 0.5f - worldFocusX * camZoom
        val rawTy = screenTargetY - worldFocusY * camZoom

        val maxShakeX = ((camZoom - 1f) * width * 0.35f).coerceAtMost(5.5f)
        val maxShakeY = ((camZoom - 1f) * height * 0.35f).coerceAtMost(3.5f)
        val shakeFactor = if (
            activeLine != null &&
            state.lineElapsedMs < 320L &&
            (speakerAction == StageAction.SHOCK || speakerAction == StageAction.ANGRY_POINT || speakerAction == StageAction.JUMP)
        ) {
            val decay = 1f - (state.lineElapsedMs / 320f)
            (sin(state.lineElapsedMs * 0.068) * decay).toFloat()
        } else {
            0f
        }

        val tx = (rawTx.coerceIn(minTx, 0f) + shakeFactor * maxShakeX).coerceIn(minTx, 0f)
        val ty = (rawTy.coerceIn(minTy, 0f) + shakeFactor * maxShakeY).coerceIn(minTy, 0f)

        canvas.save()
        canvas.translate(tx, ty)
        canvas.scale(camZoom, camZoom)

        drawBackdrop(canvas, width, height, state.stageTheme, state.projectId, backdropCache)

        val lighting = MovieRigHelper.resolveSceneLighting(state.stageTheme)
        drawVolumetricLightBeams(canvas, width, height, lighting)

        fillPaint.shader = LinearGradient(
            0f,
            height * 0.78f,
            0f,
            height,
            Color.argb(0, 10, 8, 22),
            Color.argb(145, 10, 8, 22),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.78f, width, height, fillPaint)
        fillPaint.shader = null

        // Draw non-speaking characters first so the active speaker cleanly stands slightly in front
        val orderedCast = cast.sortedBy { if (it.id == activeSpeakerId) 1 else 0 }
        orderedCast.forEach { character ->
            val slot = slotAssignments[character.id] ?: StageSlot.CENTER
            val isSpeaking = activeLine != null && character.id == activeSpeakerId
            val emotion = if (isSpeaking) activeLine.resolvedEmotion() else Emotion.NEUTRAL
            val action = if (isSpeaking) speakerAction else StageAction.TALK
            val baseX = slotX(slot)

            val faceRight = when {
                !isSpeaking && activeLine != null && baseX < speakerAnchorX - 10f -> true
                !isSpeaking && activeLine != null && baseX > speakerAnchorX + 10f -> false
                else -> slot == StageSlot.LEFT
            }

            CharacterRenderer.drawCharacter(
                canvas = canvas,
                character = character,
                style = state.animationStyle,
                anchorX = baseX,
                groundY = groundY,
                scale = scale,
                isSpeaking = isSpeaking,
                mouthOpen = if (isSpeaking) state.mouthOpen else 0f,
                emotion = emotion,
                action = action,
                lineElapsedMs = state.lineElapsedMs,
                totalElapsedMs = state.totalElapsedMs,
                faceRight = faceRight,
                speakerAnchorX = speakerAnchorX,
                speakerAction = speakerAction,
                stageTheme = state.stageTheme,
                activeDialogue = if (isSpeaking) activeLine.dialogue else "",
            )

            if (state.showSpeechBubbles && isSpeaking && activeLine.dialogue.isNotBlank()) {
                drawSpeechBubble(
                    canvas = canvas,
                    anchorX = baseX,
                    headTopY = groundY - 226f * scale,
                    stageWidth = width,
                    stageHeight = height,
                    speakerName = character.name,
                    dialogue = activeLine.dialogue,
                    accentColor = parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A")),
                    scale = scale,
                )
            }
        }

        drawDriftingBokehMotes(canvas, width, height, state.totalElapsedMs, lighting)
        canvas.restore()

        // Subtle cinema edge vignette for animated movie polish
        drawCinemaVignette(canvas, width, height)

        if (state.showSubtitles && activeLine != null && activeLine.dialogue.isNotBlank()) {
            val speakerName = cast.firstOrNull { it.id == activeSpeakerId }?.name ?: ""
            drawOutlinedCaptions(canvas, width, height, speakerName, activeLine.dialogue, isPortrait)
        }

        val banner = state.chapterBanner
        if (!banner.isNullOrBlank()) {
            drawChapterBanner(canvas, width, height, banner)
        }
    }

    private fun drawVolumetricLightBeams(
        canvas: Canvas,
        width: Float,
        height: Float,
        lighting: SceneLighting,
    ) {
        val beamAlpha = Color.alpha(lighting.beamColor)
        val r = Color.red(lighting.beamColor)
        val g = Color.green(lighting.beamColor)
        val b = Color.blue(lighting.beamColor)

        val beam1 = Path().apply {
            moveTo(width * 0.08f, 0f)
            lineTo(width * 0.34f, 0f)
            lineTo(width * 0.68f, height * 0.85f)
            lineTo(width * 0.22f, height * 0.85f)
            close()
        }
        fillPaint.shader = LinearGradient(
            width * 0.20f, 0f, width * 0.45f, height * 0.85f,
            Color.argb(beamAlpha, r, g, b),
            Color.argb(0, r, g, b),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(beam1, fillPaint)

        val beam2 = Path().apply {
            moveTo(width * 0.70f, 0f)
            lineTo(width * 0.90f, 0f)
            lineTo(width * 0.98f, height * 0.72f)
            lineTo(width * 0.56f, height * 0.72f)
            close()
        }
        fillPaint.shader = LinearGradient(
            width * 0.80f, 0f, width * 0.76f, height * 0.72f,
            Color.argb((beamAlpha * 0.75f).toInt(), r, g, b),
            Color.argb(0, r, g, b),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(beam2, fillPaint)
        fillPaint.shader = null
    }

    private fun drawDriftingBokehMotes(
        canvas: Canvas,
        width: Float,
        height: Float,
        totalElapsedMs: Long,
        lighting: SceneLighting,
    ) {
        val t = totalElapsedMs / 1000f
        val baseColor = lighting.bokehColor
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)
        val maxAlpha = Color.alpha(baseColor)
        val minDim = minOf(width, height)

        for (i in 0 until 12) {
            val seed = i * 1.618f
            val baseX = ((i * 0.19f + 0.07f) % 0.92f) + 0.04f
            val baseY = ((i * 0.29f + 0.11f) % 0.82f) + 0.06f
            val cx = (baseX + sin(t * (0.35f + (i % 3) * 0.12f) + seed).toFloat() * 0.035f) * width
            val cy = (baseY + cos(t * (0.28f + (i % 4) * 0.09f) + seed * 1.7f).toFloat() * 0.03f) * height
            val radius = minDim * (0.0045f + (i % 4) * 0.0032f)
            val pulseAlpha = ((0.35f + 0.65f * (0.5f + 0.5f * sin(t * 1.4f + seed).toFloat())) * maxAlpha * 0.45f).toInt()

            fillPaint.shader = RadialGradient(
                cx, cy, radius * 2.2f,
                Color.argb(pulseAlpha.coerceIn(10, 120), r, g, b),
                Color.argb(0, r, g, b),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, radius * 2.2f, fillPaint)
        }
        fillPaint.shader = null
    }

    private fun drawCinemaVignette(
        canvas: Canvas,
        width: Float,
        height: Float,
    ) {
        val radius = maxOf(width, height) * 0.78f
        fillPaint.shader = RadialGradient(
            width * 0.5f,
            height * 0.48f,
            radius,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(26, 6, 8, 18), Color.argb(95, 5, 6, 16)),
            floatArrayOf(0.55f, 0.82f, 1.0f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.shader = null
    }

    private fun resolveCharacterPositions(
        cast: List<ScriptCharacter>,
        activeLine: ScriptLine?,
    ): Map<String, StageSlot> {
        val map = mutableMapOf<String, StageSlot>()
        val fallbackSlots = listOf(StageSlot.LEFT, StageSlot.RIGHT, StageSlot.CENTER)
        cast.forEachIndexed { idx, char ->
            map[char.id] = fallbackSlots[idx % fallbackSlots.size]
        }
        if (activeLine != null) {
            val desiredSlot = activeLine.resolvedSlot()
            val occupant = map.entries.firstOrNull { it.value == desiredSlot && it.key != activeLine.characterId }?.key
            val currentSpeakerSlot = map[activeLine.characterId]
            map[activeLine.characterId] = desiredSlot
            if (occupant != null && currentSpeakerSlot != null) {
                map[occupant] = currentSpeakerSlot
            }
        }
        return map
    }

    private fun drawBackdrop(
        canvas: Canvas,
        width: Float,
        height: Float,
        theme: StageTheme,
        projectId: String,
        cache: StageBackdropCache?,
    ) {
        val bmp = cache?.getBackdrop(theme, projectId)
        if (bmp != null) {
            val srcRatio = bmp.width.toFloat() / bmp.height.toFloat()
            val dstRatio = width / height
            val srcRect = if (srcRatio > dstRatio) {
                val cropW = (bmp.height * dstRatio).toInt()
                val left = ((bmp.width - cropW) / 2).coerceAtLeast(0)
                Rect(left, 0, left + cropW, bmp.height)
            } else {
                val cropH = (bmp.width / dstRatio).toInt()
                val top = ((bmp.height - cropH) / 2).coerceAtLeast(0)
                Rect(0, top, bmp.width, top + cropH)
            }
            val dstRect = RectF(0f, 0f, width, height)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
            return
        }

        // Smooth atmospheric gradient fallback if bitmap decoding unavailable
        fillPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            height,
            Color.parseColor("#1E293B"),
            Color.parseColor("#0F172A"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.shader = null
    }

    private fun drawSpeechBubble(
        canvas: Canvas,
        anchorX: Float,
        headTopY: Float,
        stageWidth: Float,
        stageHeight: Float,
        speakerName: String,
        dialogue: String,
        accentColor: Int,
        scale: Float,
    ) {
        val bubbleW = (stageWidth * 0.48f).coerceIn(170f * scale, stageWidth * 0.82f)
        textPaint.textSize = (13.5f * scale).coerceIn(14f, 34f)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textPaint.color = Color.parseColor("#1A1528")
        textPaint.textAlign = Paint.Align.LEFT

        val innerW = (bubbleW - 24f * scale).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder.obtain(dialogue, 0, dialogue.length, textPaint, innerW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.05f)
            .setMaxLines(4)
            .build()

        val bubbleH = layout.height + 30f * scale
        val margin = 14f * scale
        val left = (anchorX - bubbleW / 2f).coerceIn(margin, (stageWidth - bubbleW - margin).coerceAtLeast(margin))
        val top = (headTopY - bubbleH).coerceIn(margin, stageHeight * 0.40f)
        val rect = RectF(left, top, left + bubbleW, top + bubbleH)

        fillPaint.color = Color.argb(55, 0, 0, 0)
        canvas.drawRoundRect(RectF(rect.left, rect.top + 4f, rect.right, rect.bottom + 4f), 16f * scale, 16f * scale, fillPaint)

        fillPaint.color = Color.argb(246, 255, 255, 255)
        canvas.drawRoundRect(rect, 16f * scale, 16f * scale, fillPaint)

        strokePaint.color = accentColor
        strokePaint.strokeWidth = 2.5f * scale
        canvas.drawRoundRect(rect, 16f * scale, 16f * scale, strokePaint)

        val pointerX = anchorX.coerceIn(rect.left + 20f * scale, rect.right - 20f * scale)
        val pointer = Path().apply {
            moveTo(pointerX - 8f * scale, rect.bottom - 1f)
            lineTo(pointerX, rect.bottom + 11f * scale)
            lineTo(pointerX + 8f * scale, rect.bottom - 1f)
            close()
        }
        fillPaint.color = Color.argb(246, 255, 255, 255)
        canvas.drawPath(pointer, fillPaint)

        val labelPaint = TextPaint(textPaint).apply {
            color = accentColor
            textSize = (11f * scale).coerceIn(11f, 26f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(speakerName.uppercase(), rect.left + 12f * scale, rect.top + 16f * scale, labelPaint)

        canvas.save()
        canvas.translate(rect.left + 12f * scale, rect.top + 22f * scale)
        layout.draw(canvas)
        canvas.restore()
    }

    /**
     * Viral TikTok / Cinema Outlined Captions: crisp white bold text with heavy black outline stroke,
     * keeping characters and 3D environment cleanly visible behind it.
     */
    private fun drawOutlinedCaptions(
        canvas: Canvas,
        width: Float,
        height: Float,
        speakerName: String,
        dialogue: String,
        isPortrait: Boolean,
    ) {
        val textSizePx = if (isPortrait) {
            (width * 0.044f).coerceIn(14f, 44f)
        } else {
            (height * 0.038f).coerceIn(13f, 36f)
        }
        val content = if (speakerName.isNotBlank() && !speakerName.equals("Msimulizi", ignoreCase = true)) {
            "$speakerName: $dialogue"
        } else {
            dialogue
        }
        val maxWidthPx = (width * 0.90f).toInt().coerceAtLeast(120)

        val outlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (textSizePx * 0.22f).coerceAtLeast(3.2f)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val captionFillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val strokeLayout = StaticLayout.Builder.obtain(content, 0, content.length, outlinePaint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f, 1.06f)
            .setMaxLines(2)
            .build()

        val fillLayout = StaticLayout.Builder.obtain(content, 0, content.length, captionFillPaint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f, 1.06f)
            .setMaxLines(2)
            .build()

        val left = (width - maxWidthPx) / 2f
        val top = (height - fillLayout.height - height * 0.018f)
            .coerceIn(height * 0.72f, height - fillLayout.height - height * 0.015f)

        canvas.save()
        canvas.translate(left, top)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawChapterBanner(
        canvas: Canvas,
        width: Float,
        height: Float,
        bannerText: String,
    ) {
        val label = bannerText.take(44)
        textPaint.textSize = (minOf(width, height) * 0.036f).coerceIn(12f, 30f)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textAlign = Paint.Align.CENTER
        val textW = textPaint.measureText(label)
        val pillW = (textW + width * 0.08f).coerceAtMost(width * 0.86f)
        val pillH = (height * 0.058f).coerceIn(24f, 62f)
        val top = height * 0.025f
        val rect = RectF((width - pillW) / 2f, top, (width + pillW) / 2f, top + pillH)
        fillPaint.color = Color.argb(180, 18, 14, 34)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, fillPaint)
        strokePaint.color = Color.argb(140, 255, 184, 48)
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)
        textPaint.color = Color.parseColor("#FFE49E")
        canvas.drawText(label, width * 0.5f, top + pillH * 0.68f, textPaint)
    }

    fun parseColorSafe(hex: String, fallback: Int): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }
}
