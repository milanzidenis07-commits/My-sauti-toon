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

        drawBackdrop(canvas, width, height, state.stageTheme, state.projectId, backdropCache)

        // Atmospheric warm light bloom & soft bottom contrast for outlined captions
        fillPaint.shader = RadialGradient(
            width * 0.5f,
            height * 0.14f,
            width * 0.65f,
            Color.argb(32, 255, 244, 214),
            Color.argb(0, 255, 244, 214),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.65f, fillPaint)

        fillPaint.shader = LinearGradient(
            0f,
            height * 0.72f,
            0f,
            height,
            Color.argb(0, 10, 8, 22),
            Color.argb(120, 10, 8, 22),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.72f, width, height, fillPaint)
        fillPaint.shader = null

        val activeLine = state.activeLine
        val activeSpeakerId = activeLine?.characterId

        val cast = state.characters.take(6)
        val slotAssignments = resolveCharacterPositions(cast, activeLine)
        val isPortrait = height > width

        // Larger, bold character scale tailored for both 9:16 TikTok & 16:9 Landscape
        val scale = if (isPortrait) {
            (width / 290f).coerceIn(0.65f, 3.6f)
        } else {
            (height / 320f).coerceIn(0.60f, 3.4f)
        }
        val groundY = if (isPortrait) height * 0.78f else height * 0.84f

        // Draw non-speaking characters first so the active speaker cleanly stands slightly in front
        val orderedCast = cast.sortedBy { if (it.id == activeSpeakerId) 1 else 0 }
        orderedCast.forEach { character ->
            val slot = slotAssignments[character.id] ?: StageSlot.CENTER
            val isSpeaking = activeLine != null && character.id == activeSpeakerId
            val emotion = if (isSpeaking) activeLine.resolvedEmotion() else Emotion.NEUTRAL
            val action = if (isSpeaking) activeLine.resolvedAction() else StageAction.TALK

            val baseX = when (slot) {
                StageSlot.LEFT -> if (isPortrait) width * 0.27f else width * 0.25f
                StageSlot.CENTER -> width * 0.50f
                StageSlot.RIGHT -> if (isPortrait) width * 0.73f else width * 0.75f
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
                faceRight = slot == StageSlot.LEFT,
            )

            if (state.showSpeechBubbles && isSpeaking && activeLine.dialogue.isNotBlank()) {
                drawSpeechBubble(
                    canvas = canvas,
                    anchorX = baseX,
                    headTopY = groundY - 210f * scale,
                    stageWidth = width,
                    stageHeight = height,
                    speakerName = character.name,
                    dialogue = activeLine.dialogue,
                    accentColor = parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A")),
                    scale = scale,
                )
            }
        }

        if (state.showSubtitles && activeLine != null && activeLine.dialogue.isNotBlank()) {
            val speakerName = cast.firstOrNull { it.id == activeSpeakerId }?.name ?: ""
            drawOutlinedCaptions(canvas, width, height, speakerName, activeLine.dialogue, isPortrait)
        }

        val banner = state.chapterBanner
        if (!banner.isNullOrBlank()) {
            drawChapterBanner(canvas, width, height, banner)
        }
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
            (width * 0.052f).coerceIn(15f, 52f)
        } else {
            (height * 0.048f).coerceIn(14f, 44f)
        }
        val content = if (speakerName.isNotBlank() && !speakerName.equals("Msimulizi", ignoreCase = true)) {
            "$speakerName: $dialogue"
        } else {
            dialogue
        }
        val maxWidthPx = (width * 0.88f).toInt().coerceAtLeast(120)

        val outlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (textSizePx * 0.22f).coerceAtLeast(3.5f)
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
            .setLineSpacing(2f, 1.08f)
            .setMaxLines(3)
            .build()

        val fillLayout = StaticLayout.Builder.obtain(content, 0, content.length, captionFillPaint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f, 1.08f)
            .setMaxLines(3)
            .build()

        val left = (width - maxWidthPx) / 2f
        val top = (height * (if (isPortrait) 0.84f else 0.85f) - fillLayout.height * 0.2f)
            .coerceIn(height * 0.55f, height - fillLayout.height - height * 0.04f)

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
