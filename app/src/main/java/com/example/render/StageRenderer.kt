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
import com.example.data.model.AvatarStyle
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageAction
import com.example.data.model.StageSlot
import com.example.data.model.StageTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class StageRenderState(
    val projectId: String = "",
    val projectTitle: String,
    val stageTheme: StageTheme,
    val characters: List<ScriptCharacter>,
    val activeLine: ScriptLine?,
    val lineElapsedMs: Long,
    val totalElapsedMs: Long,
    val mouthOpen: Float,
    val showSubtitles: Boolean = true,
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

        drawBackdrop(canvas, width, height, state.stageTheme, state.projectId, backdropCache, state.totalElapsedMs)

        // Cinematic atmospheric depth: soft upper light bloom + floor contact grounding
        fillPaint.shader = RadialGradient(
            width * 0.5f,
            height * 0.15f,
            width * 0.65f,
            Color.argb(38, 255, 244, 214),
            Color.argb(0, 255, 244, 214),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.7f, fillPaint)

        fillPaint.shader = LinearGradient(
            0f,
            height * 0.66f,
            0f,
            height,
            Color.argb(0, 10, 8, 22),
            Color.argb(140, 10, 8, 22),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.66f, width, height, fillPaint)
        fillPaint.shader = null

        val activeLine = state.activeLine
        val activeSpeakerId = activeLine?.characterId

        val cast = state.characters.take(6)
        val slotAssignments = resolveCharacterPositions(cast, activeLine)

        cast.forEach { character ->
            val slot = slotAssignments[character.id] ?: StageSlot.CENTER
            val isSpeaking = character.id == activeSpeakerId
            val emotion = if (isSpeaking && activeLine != null) activeLine.resolvedEmotion() else Emotion.NEUTRAL
            val action = if (isSpeaking && activeLine != null) activeLine.resolvedAction() else StageAction.TALK

            val baseX = when (slot) {
                StageSlot.LEFT -> width * 0.24f
                StageSlot.CENTER -> width * 0.50f
                StageSlot.RIGHT -> width * 0.76f
            }
            val groundY = height * 0.85f
            val scale = (minOf(width, height) / 420f).coerceIn(0.55f, 3.0f)

            drawAnimatedCharacter(
                canvas = canvas,
                character = character,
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

            if (isSpeaking && activeLine != null && activeLine.dialogue.isNotBlank()) {
                drawSpeechBubble(
                    canvas = canvas,
                    anchorX = baseX,
                    headTopY = groundY - 190f * scale,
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
            drawSubtitleBar(canvas, width, height, speakerName, activeLine.dialogue)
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
        elapsedMs: Long,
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

        when (theme) {
            StageTheme.CLASSROOM -> drawClassroomBackdrop(canvas, width, height)
            StageTheme.SUNSET -> drawSunsetBackdrop(canvas, width, height, elapsedMs)
            StageTheme.LIVING_ROOM -> drawLivingRoomBackdrop(canvas, width, height)
            StageTheme.VILLAGE -> drawVillageBackdrop(canvas, width, height, elapsedMs)
            else -> {
                fillPaint.color = Color.parseColor("#231D42")
                canvas.drawRect(0f, 0f, width, height, fillPaint)
            }
        }
    }

    private fun drawClassroomBackdrop(canvas: Canvas, width: Float, height: Float) {
        // Depth-shaded wall gradient
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.72f,
            Color.parseColor("#FFF8EB"),
            Color.parseColor("#EAD9BF"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.72f, fillPaint)

        // Realistic wood paneling & polished floor perspective
        fillPaint.shader = LinearGradient(
            0f, height * 0.62f, 0f, height * 0.72f,
            Color.parseColor("#B97E49"),
            Color.parseColor("#8D5A2E"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.62f, width, height * 0.72f, fillPaint)

        fillPaint.shader = LinearGradient(
            0f, height * 0.72f, 0f, height,
            Color.parseColor("#A46D3C"),
            Color.parseColor("#6E4420"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.72f, width, height, fillPaint)
        fillPaint.shader = null

        // Floor plank perspective lines
        strokePaint.color = Color.argb(45, 50, 25, 10)
        strokePaint.strokeWidth = 2f
        for (i in 1..6) {
            val topX = width * (i / 7f)
            val bottomX = width * 0.5f + (topX - width * 0.5f) * 1.45f
            canvas.drawLine(topX, height * 0.72f, bottomX, height, strokePaint)
        }

        // Framed chalkboard with depth shadow
        val boardRect = RectF(width * 0.24f, height * 0.12f, width * 0.76f, height * 0.55f)
        fillPaint.color = Color.argb(55, 0, 0, 0)
        canvas.drawRoundRect(
            RectF(boardRect.left - 8f, boardRect.top - 4f, boardRect.right + 14f, boardRect.bottom + 18f),
            16f, 16f, fillPaint,
        )
        fillPaint.color = Color.parseColor("#6D4223")
        canvas.drawRoundRect(
            RectF(boardRect.left - 10f, boardRect.top - 10f, boardRect.right + 10f, boardRect.bottom + 10f),
            14f, 14f, fillPaint,
        )
        fillPaint.shader = LinearGradient(
            boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
            Color.parseColor("#1D5B43"),
            Color.parseColor("#144230"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(boardRect, 8f, 8f, fillPaint)
        fillPaint.shader = null

        textPaint.color = Color.argb(190, 255, 255, 255)
        textPaint.textSize = height * 0.058f
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("SAUTITOON STUDIO", width * 0.5f, height * 0.33f, textPaint)

        // Sunlit window with diagonal light shaft
        val winRect = RectF(width * 0.05f, height * 0.12f, width * 0.19f, height * 0.48f)
        fillPaint.shader = LinearGradient(
            winRect.left, winRect.top, winRect.right, winRect.bottom,
            Color.parseColor("#CBEFFF"),
            Color.parseColor("#7BC9F5"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(winRect, 10f, 10f, fillPaint)
        fillPaint.shader = null
        strokePaint.color = Color.parseColor("#FFFFFF")
        strokePaint.strokeWidth = 5f
        canvas.drawRoundRect(winRect, 10f, 10f, strokePaint)
        canvas.drawLine(winRect.centerX(), winRect.top, winRect.centerX(), winRect.bottom, strokePaint)
        canvas.drawLine(winRect.left, winRect.centerY(), winRect.right, winRect.centerY(), strokePaint)
    }

    private fun drawSunsetBackdrop(canvas: Canvas, width: Float, height: Float, elapsedMs: Long) {
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.62f,
            intArrayOf(
                Color.parseColor("#1D1138"),
                Color.parseColor("#742859"),
                Color.parseColor("#E85A3C"),
                Color.parseColor("#FFC55A"),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.62f, fillPaint)

        // Atmospheric sun glow & sun disc
        val sunX = width * 0.5f
        val sunY = height * 0.45f
        fillPaint.shader = RadialGradient(
            sunX, sunY, height * 0.36f,
            Color.argb(160, 255, 224, 130),
            Color.argb(0, 255, 160, 80),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sunX, sunY, height * 0.36f, fillPaint)
        fillPaint.shader = null
        fillPaint.color = Color.parseColor("#FFF0A6")
        canvas.drawCircle(sunX, sunY, height * 0.11f, fillPaint)

        // Ocean with realistic horizon depth & shimmering sun path
        fillPaint.shader = LinearGradient(
            0f, height * 0.56f, 0f, height * 0.74f,
            Color.parseColor("#114E5F"),
            Color.parseColor("#1C7C8C"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.56f, width, height * 0.74f, fillPaint)
        fillPaint.shader = null

        for (i in 0..5) {
            val y = height * (0.58f + i * 0.025f)
            val w = width * (0.18f - i * 0.02f)
            val shift = sin(elapsedMs * 0.003 + i).toFloat() * 10f
            fillPaint.color = Color.argb(105 - i * 12, 255, 228, 140)
            canvas.drawRoundRect(
                RectF(sunX - w / 2f + shift, y, sunX + w / 2f + shift, y + height * 0.012f),
                6f, 6f, fillPaint,
            )
        }

        // Warm textured sandy foreground
        fillPaint.shader = LinearGradient(
            0f, height * 0.73f, 0f, height,
            Color.parseColor("#D9A871"),
            Color.parseColor("#A87544"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.73f, width, height, fillPaint)
        fillPaint.shader = null
    }

    private fun drawLivingRoomBackdrop(canvas: Canvas, width: Float, height: Float) {
        // Warm cream & terracotta accent living room wall
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.72f,
            Color.parseColor("#FDF2E3"),
            Color.parseColor("#E9D1B3"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.72f, fillPaint)
        fillPaint.shader = null

        // Baseboard & rich hardwood floor
        fillPaint.color = Color.parseColor("#6B4226")
        canvas.drawRect(0f, height * 0.69f, width, height * 0.72f, fillPaint)

        fillPaint.shader = LinearGradient(
            0f, height * 0.72f, 0f, height,
            Color.parseColor("#9B6339"),
            Color.parseColor("#5A351B"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.72f, width, height, fillPaint)
        fillPaint.shader = null

        // Floor perspective lines
        strokePaint.color = Color.argb(42, 40, 20, 8)
        strokePaint.strokeWidth = 2f
        for (i in 1..6) {
            val topX = width * (i / 7f)
            val bottomX = width * 0.5f + (topX - width * 0.5f) * 1.4f
            canvas.drawLine(topX, height * 0.72f, bottomX, height, strokePaint)
        }

        // Woven rug in center foreground
        fillPaint.color = Color.parseColor("#B94A34")
        canvas.drawOval(RectF(width * 0.22f, height * 0.78f, width * 0.78f, height * 0.94f), fillPaint)
        fillPaint.color = Color.parseColor("#D89B4C")
        canvas.drawOval(RectF(width * 0.27f, height * 0.80f, width * 0.73f, height * 0.92f), fillPaint)

        // Sunlit window with curtains (left)
        val winRect = RectF(width * 0.08f, height * 0.12f, width * 0.26f, height * 0.46f)
        fillPaint.shader = LinearGradient(
            winRect.left, winRect.top, winRect.right, winRect.bottom,
            Color.parseColor("#CFEFFF"),
            Color.parseColor("#86CEFA"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(winRect, 10f, 10f, fillPaint)
        fillPaint.shader = null
        strokePaint.color = Color.parseColor("#6D4223")
        strokePaint.strokeWidth = 5f
        canvas.drawRoundRect(winRect, 10f, 10f, strokePaint)
        canvas.drawLine(winRect.centerX(), winRect.top, winRect.centerX(), winRect.bottom, strokePaint)
        canvas.drawLine(winRect.left, winRect.centerY(), winRect.right, winRect.centerY(), strokePaint)

        // Curtains framing window
        fillPaint.color = Color.parseColor("#2A7B76")
        canvas.drawRoundRect(RectF(winRect.left - width * 0.025f, winRect.top - 8f, winRect.left + width * 0.03f, winRect.bottom + 24f), 8f, 8f, fillPaint)
        canvas.drawRoundRect(RectF(winRect.right - width * 0.03f, winRect.top - 8f, winRect.right + width * 0.025f, winRect.bottom + 24f), 8f, 8f, fillPaint)

        // Framed wall painting
        val frameRect = RectF(width * 0.40f, height * 0.13f, width * 0.60f, height * 0.34f)
        fillPaint.color = Color.parseColor("#5B371E")
        canvas.drawRoundRect(frameRect, 8f, 8f, fillPaint)
        fillPaint.shader = LinearGradient(
            frameRect.left + 8f, frameRect.top + 8f, frameRect.right - 8f, frameRect.bottom - 8f,
            Color.parseColor("#F59E0B"),
            Color.parseColor("#0D9488"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(RectF(frameRect.left + 8f, frameRect.top + 8f, frameRect.right - 8f, frameRect.bottom - 8f), 4f, 4f, fillPaint)
        fillPaint.shader = null

        // Plush sofa
        val sofaLeft = width * 0.30f
        val sofaRight = width * 0.70f
        val sofaBottom = height * 0.74f
        fillPaint.color = Color.parseColor("#256B67")
        canvas.drawRoundRect(RectF(sofaLeft, height * 0.48f, sofaRight, sofaBottom - 16f), 22f, 22f, fillPaint)
        fillPaint.color = Color.parseColor("#318A84")
        canvas.drawRoundRect(RectF(sofaLeft - 14f, height * 0.56f, sofaLeft + 18f, sofaBottom - 8f), 14f, 14f, fillPaint)
        canvas.drawRoundRect(RectF(sofaRight - 18f, height * 0.56f, sofaRight + 14f, sofaBottom - 8f), 14f, 14f, fillPaint)
        canvas.drawRoundRect(RectF(sofaLeft + 12f, height * 0.60f, sofaRight - 12f, sofaBottom - 6f), 12f, 12f, fillPaint)
        // Throw pillows
        fillPaint.color = Color.parseColor("#F4A261")
        canvas.drawRoundRect(RectF(sofaLeft + 24f, height * 0.53f, sofaLeft + 74f, height * 0.61f), 10f, 10f, fillPaint)
        fillPaint.color = Color.parseColor("#E76F51")
        canvas.drawRoundRect(RectF(sofaRight - 74f, height * 0.53f, sofaRight - 24f, height * 0.61f), 10f, 10f, fillPaint)

        // Bookshelf & warm standing lamp (right)
        val shelfRect = RectF(width * 0.78f, height * 0.24f, width * 0.94f, height * 0.72f)
        fillPaint.color = Color.parseColor("#6E4425")
        canvas.drawRoundRect(shelfRect, 8f, 8f, fillPaint)
        fillPaint.color = Color.parseColor("#4A2C17")
        for (row in 0..2) {
            val y = shelfRect.top + height * (0.04f + row * 0.14f)
            canvas.drawRect(shelfRect.left + 8f, y, shelfRect.right - 8f, y + height * 0.10f, fillPaint)
            fillPaint.color = Color.parseColor("#F59E0B")
            canvas.drawRect(shelfRect.left + 14f, y + 8f, shelfRect.left + 26f, y + height * 0.10f, fillPaint)
            fillPaint.color = Color.parseColor("#3B82F6")
            canvas.drawRect(shelfRect.left + 28f, y + 12f, shelfRect.left + 40f, y + height * 0.10f, fillPaint)
            fillPaint.color = Color.parseColor("#EC4899")
            canvas.drawRect(shelfRect.left + 42f, y + 6f, shelfRect.left + 54f, y + height * 0.10f, fillPaint)
            fillPaint.color = Color.parseColor("#4A2C17")
        }

        // Standing lamp warm light bloom
        val lampX = width * 0.28f
        val lampTop = height * 0.30f
        fillPaint.shader = RadialGradient(
            lampX, lampTop, width * 0.16f,
            Color.argb(95, 255, 226, 150),
            Color.argb(0, 255, 226, 150),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(lampX, lampTop, width * 0.16f, fillPaint)
        fillPaint.shader = null
        strokePaint.color = Color.parseColor("#3A2A20")
        strokePaint.strokeWidth = 5f
        canvas.drawLine(lampX, lampTop + 14f, lampX, height * 0.72f, strokePaint)
        fillPaint.color = Color.parseColor("#FFE49E")
        val shade = Path().apply {
            moveTo(lampX - 20f, lampTop - 16f)
            lineTo(lampX + 20f, lampTop - 16f)
            lineTo(lampX + 30f, lampTop + 18f)
            lineTo(lampX - 30f, lampTop + 18f)
            close()
        }
        canvas.drawPath(shade, fillPaint)
    }

    private fun drawVillageBackdrop(canvas: Canvas, width: Float, height: Float, elapsedMs: Long) {
        // Warm sunlit East African sky gradient
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.65f,
            intArrayOf(
                Color.parseColor("#2A77B8"),
                Color.parseColor("#6CC1E3"),
                Color.parseColor("#FFE6A7"),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height * 0.65f, fillPaint)
        fillPaint.shader = null

        // Sun glow
        val sunX = width * 0.82f
        val sunY = height * 0.18f
        fillPaint.shader = RadialGradient(
            sunX, sunY, height * 0.25f,
            Color.argb(145, 255, 240, 175),
            Color.argb(0, 255, 240, 175),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sunX, sunY, height * 0.25f, fillPaint)
        fillPaint.shader = null
        fillPaint.color = Color.parseColor("#FFF4B8")
        canvas.drawCircle(sunX, sunY, height * 0.075f, fillPaint)

        // Drifting soft clouds
        val cloudDrift = ((elapsedMs * 0.01f) % (width * 0.35f))
        fillPaint.color = Color.argb(180, 255, 255, 255)
        canvas.drawOval(RectF(width * 0.12f + cloudDrift * 0.2f, height * 0.10f, width * 0.28f + cloudDrift * 0.2f, height * 0.17f), fillPaint)
        canvas.drawOval(RectF(width * 0.45f - cloudDrift * 0.15f, height * 0.14f, width * 0.62f - cloudDrift * 0.15f, height * 0.21f), fillPaint)

        // Rolling savanna hills
        val hills = Path().apply {
            moveTo(0f, height * 0.58f)
            quadTo(width * 0.25f, height * 0.45f, width * 0.52f, height * 0.56f)
            quadTo(width * 0.78f, height * 0.44f, width, height * 0.57f)
            lineTo(width, height * 0.72f)
            lineTo(0f, height * 0.72f)
            close()
        }
        fillPaint.color = Color.parseColor("#4A8B4B")
        canvas.drawPath(hills, fillPaint)

        // Warm earthy village square foreground
        fillPaint.shader = LinearGradient(
            0f, height * 0.66f, 0f, height,
            Color.parseColor("#DFAD74"),
            Color.parseColor("#B57A42"),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, height * 0.66f, width, height, fillPaint)
        fillPaint.shader = null

        // Acacia tree silhouette on left
        val treeX = width * 0.14f
        fillPaint.color = Color.parseColor("#5B3A21")
        canvas.drawRect(treeX - 10f, height * 0.42f, treeX + 10f, height * 0.68f, fillPaint)
        fillPaint.color = Color.parseColor("#2F6D36")
        canvas.drawOval(RectF(treeX - width * 0.12f, height * 0.28f, treeX + width * 0.13f, height * 0.44f), fillPaint)
        fillPaint.color = Color.parseColor("#3E8845")
        canvas.drawOval(RectF(treeX - width * 0.08f, height * 0.24f, treeX + width * 0.09f, height * 0.37f), fillPaint)

        // Traditional cozy earth-toned thatched hut (center-left)
        val hutX = width * 0.38f
        val hutBaseY = height * 0.68f
        fillPaint.color = Color.parseColor("#D8A473")
        canvas.drawRoundRect(RectF(hutX - width * 0.08f, height * 0.49f, hutX + width * 0.08f, hutBaseY), 10f, 10f, fillPaint)
        fillPaint.color = Color.parseColor("#4F301C")
        canvas.drawRoundRect(RectF(hutX - width * 0.025f, height * 0.56f, hutX + width * 0.025f, hutBaseY), 8f, 8f, fillPaint)
        val roof = Path().apply {
            moveTo(hutX - width * 0.11f, height * 0.51f)
            lineTo(hutX, height * 0.34f)
            lineTo(hutX + width * 0.11f, height * 0.51f)
            close()
        }
        fillPaint.color = Color.parseColor("#9B7237")
        canvas.drawPath(roof, fillPaint)

        // Vibrant market stall with striped awning (right)
        val stallLeft = width * 0.66f
        val stallRight = width * 0.90f
        fillPaint.color = Color.parseColor("#6B4223")
        canvas.drawRect(stallLeft + 8f, height * 0.44f, stallLeft + 18f, height * 0.69f, fillPaint)
        canvas.drawRect(stallRight - 18f, height * 0.44f, stallRight - 8f, height * 0.69f, fillPaint)
        fillPaint.color = Color.parseColor("#8D5A32")
        canvas.drawRoundRect(RectF(stallLeft, height * 0.60f, stallRight, height * 0.69f), 6f, 6f, fillPaint)
        val awning = Path().apply {
            moveTo(stallLeft - 10f, height * 0.46f)
            lineTo(stallLeft + 12f, height * 0.37f)
            lineTo(stallRight - 12f, height * 0.37f)
            lineTo(stallRight + 10f, height * 0.46f)
            close()
        }
        fillPaint.color = Color.parseColor("#E76F51")
        canvas.drawPath(awning, fillPaint)
        fillPaint.color = Color.parseColor("#FFE8C2")
        canvas.drawRect(stallLeft + width * 0.04f, height * 0.39f, stallLeft + width * 0.08f, height * 0.46f, fillPaint)
        canvas.drawRect(stallLeft + width * 0.13f, height * 0.39f, stallLeft + width * 0.17f, height * 0.46f, fillPaint)
    }

    private fun drawAnimatedCharacter(
        canvas: Canvas,
        character: ScriptCharacter,
        anchorX: Float,
        groundY: Float,
        scale: Float,
        isSpeaking: Boolean,
        mouthOpen: Float,
        emotion: Emotion,
        action: StageAction,
        lineElapsedMs: Long,
        totalElapsedMs: Long,
        faceRight: Boolean,
    ) {
        val accentColor = parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A"))
        val tSec = totalElapsedMs / 1000f
        val lineSec = lineElapsedMs / 1000f

        var offsetX = 0f
        var offsetY = 0f
        var bodyTiltDeg = 0f
        var leftArmAngle = 15f
        var rightArmAngle = -15f
        var headNodY = 0f

        if (isSpeaking) {
            when (action) {
                StageAction.WALK_IN -> {
                    val progress = (lineSec / 0.75f).coerceIn(0f, 1f)
                    val dir = if (faceRight) -1f else 1f
                    offsetX = dir * (1f - progress) * 140f * scale
                    offsetY = -abs(sin(progress * PI * 4)).toFloat() * 14f * scale
                }
                StageAction.JUMP -> {
                    offsetY = -abs(sin(lineSec * PI * 2.4)).toFloat() * 34f * scale
                    leftArmAngle = -130f
                    rightArmAngle = 130f
                }
                StageAction.WAVE -> {
                    rightArmAngle = -125f + sin(lineSec * 12f) * 28f
                    offsetY = -abs(sin(lineSec * 4f)) * 5f * scale
                }
                StageAction.NOD -> {
                    headNodY = sin(lineSec * 9f) * 6f * scale
                    offsetY = sin(lineSec * 4f) * 3f * scale
                }
                StageAction.DANCE -> {
                    bodyTiltDeg = sin(lineSec * 7f) * 8f
                    offsetY = -abs(sin(lineSec * 7f)) * 16f * scale
                    leftArmAngle = -60f + sin(lineSec * 7f) * 45f
                    rightArmAngle = 60f + sin(lineSec * 7f) * 45f
                }
                StageAction.TALK -> {
                    offsetY = -abs(sin(lineSec * 5f)) * 4f * scale
                    leftArmAngle = 20f + sin(lineSec * 8f) * 18f
                    rightArmAngle = -20f - cos(lineSec * 8f) * 18f
                }
            }
        } else {
            offsetY = sin(tSec * 2.5f + anchorX) * 2.5f * scale
        }

        val cx = anchorX + offsetX
        val cy = groundY + offsetY

        // Soft ambient contact shadow
        val shadowScale = (1f - (-offsetY / (80f * scale))).coerceIn(0.55f, 1.05f)
        fillPaint.shader = RadialGradient(
            cx, groundY + 2f * scale, 46f * scale * shadowScale,
            Color.argb(if (isSpeaking) 140 else 95, 8, 6, 20),
            Color.argb(0, 8, 6, 20),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(
            RectF(
                cx - 46f * scale * shadowScale,
                groundY - 12f * scale,
                cx + 46f * scale * shadowScale,
                groundY + 16f * scale,
            ),
            fillPaint,
        )
        fillPaint.shader = null

        // Subtle rim-light spotlight behind speaking character
        if (isSpeaking) {
            fillPaint.shader = RadialGradient(
                cx, cy - 82f * scale, 74f * scale,
                Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.argb(0, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy - 82f * scale, 74f * scale, fillPaint)
            fillPaint.shader = null
        }

        canvas.save()
        canvas.rotate(bodyTiltDeg, cx, cy - 30f * scale)

        val avatar = character.resolvedAvatar()
        val skinColor = when (avatar) {
            AvatarStyle.ROBOT -> Color.parseColor("#CFD8DC")
            AvatarStyle.CAT -> Color.parseColor("#F5CBA7")
            AvatarStyle.STAR -> Color.parseColor("#FFD166")
            AvatarStyle.ELDER -> Color.parseColor("#C68642")
            AvatarStyle.HERO_GIRL -> Color.parseColor("#8D5524")
            AvatarStyle.HERO_BOY -> Color.parseColor("#A5694F")
        }

        // Legs & shaded shoes
        val legColor = Color.parseColor("#252038")
        fillPaint.color = legColor
        canvas.drawRoundRect(
            RectF(cx - 22f * scale, cy - 42f * scale, cx - 6f * scale, cy - 6f * scale),
            6f * scale, 6f * scale, fillPaint,
        )
        canvas.drawRoundRect(
            RectF(cx + 6f * scale, cy - 42f * scale, cx + 22f * scale, cy - 6f * scale),
            6f * scale, 6f * scale, fillPaint,
        )
        fillPaint.color = Color.parseColor("#F8FAFC")
        canvas.drawOval(RectF(cx - 26f * scale, cy - 11f * scale, cx - 4f * scale, cy + 1f * scale), fillPaint)
        canvas.drawOval(RectF(cx + 4f * scale, cy - 11f * scale, cx + 26f * scale, cy + 1f * scale), fillPaint)

        // Arms
        drawArm(canvas, cx - 26f * scale, cy - 88f * scale, leftArmAngle, scale, accentColor, skinColor)
        drawArm(canvas, cx + 26f * scale, cy - 88f * scale, rightArmAngle, scale, accentColor, skinColor)

        // 3D-shaded Torso
        val torsoRect = RectF(cx - 27f * scale, cy - 94f * scale, cx + 27f * scale, cy - 38f * scale)
        fillPaint.shader = LinearGradient(
            torsoRect.left, torsoRect.top, torsoRect.right, torsoRect.bottom,
            tintColor(accentColor, 1.18f),
            tintColor(accentColor, 0.72f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(torsoRect, 16f * scale, 16f * scale, fillPaint)
        fillPaint.shader = null

        if (avatar == AvatarStyle.ROBOT) {
            fillPaint.color = Color.parseColor("#1D1B30")
            canvas.drawRoundRect(
                RectF(cx - 16f * scale, cy - 82f * scale, cx + 16f * scale, cy - 54f * scale),
                6f * scale, 6f * scale, fillPaint,
            )
            fillPaint.color = Color.parseColor("#2ED3C6")
            val eqHeight = (6f + mouthOpen * 14f) * scale
            canvas.drawRect(cx - 10f * scale, cy - 60f * scale - eqHeight, cx - 4f * scale, cy - 58f * scale, fillPaint)
            canvas.drawRect(cx - 2f * scale, cy - 60f * scale - eqHeight * 1.2f, cx + 4f * scale, cy - 58f * scale, fillPaint)
            canvas.drawRect(cx + 6f * scale, cy - 60f * scale - eqHeight * 0.8f, cx + 12f * scale, cy - 58f * scale, fillPaint)
        } else {
            fillPaint.color = Color.argb(65, 255, 255, 255)
            canvas.drawCircle(cx, cy - 72f * scale, 7f * scale, fillPaint)
        }

        // Head
        val headCy = cy - 128f * scale + headNodY
        drawHead(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            cy = headCy,
            scale = scale,
            skinColor = skinColor,
            accentColor = accentColor,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isBlinking = ((totalElapsedMs % 3400L) < 130L),
            isSpeaking = isSpeaking,
        )

        canvas.restore()

        // Nameplate pill below character
        val nameText = character.name.take(16)
        textPaint.textSize = 12f * scale
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textAlign = Paint.Align.CENTER
        val textW = textPaint.measureText(nameText)
        val pillW = textW + 20f * scale
        val pillH = 22f * scale
        val pillTop = groundY + 12f * scale
        fillPaint.color = if (isSpeaking) accentColor else Color.argb(195, 20, 16, 38)
        canvas.drawRoundRect(
            RectF(cx - pillW / 2f, pillTop, cx + pillW / 2f, pillTop + pillH),
            pillH / 2f, pillH / 2f, fillPaint,
        )
        textPaint.color = Color.WHITE
        canvas.drawText(nameText, cx, pillTop + pillH * 0.72f, textPaint)
    }

    private fun drawArm(
        canvas: Canvas,
        shoulderX: Float,
        shoulderY: Float,
        angleDeg: Float,
        scale: Float,
        sleeveColor: Int,
        skinColor: Int,
    ) {
        canvas.save()
        canvas.rotate(angleDeg, shoulderX, shoulderY)
        fillPaint.shader = LinearGradient(
            shoulderX - 7f * scale, shoulderY,
            shoulderX + 7f * scale, shoulderY + 34f * scale,
            tintColor(sleeveColor, 1.15f),
            tintColor(sleeveColor, 0.78f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(
            RectF(shoulderX - 7f * scale, shoulderY, shoulderX + 7f * scale, shoulderY + 34f * scale),
            7f * scale, 7f * scale, fillPaint,
        )
        fillPaint.shader = null
        fillPaint.color = skinColor
        canvas.drawCircle(shoulderX, shoulderY + 36f * scale, 7.5f * scale, fillPaint)
        canvas.restore()
    }

    private fun drawHead(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        skinColor: Int,
        accentColor: Int,
        emotion: Emotion,
        mouthOpen: Float,
        isBlinking: Boolean,
        isSpeaking: Boolean,
    ) {
        val headR = 34f * scale

        when (avatar) {
            AvatarStyle.ROBOT -> {
                strokePaint.color = Color.parseColor("#90A4AE")
                strokePaint.strokeWidth = 4f * scale
                canvas.drawLine(cx, cy - headR, cx, cy - headR - 16f * scale, strokePaint)
                fillPaint.color = if (isSpeaking) Color.parseColor("#FF5E3A") else Color.parseColor("#2ED3C6")
                canvas.drawCircle(cx, cy - headR - 18f * scale, 6f * scale, fillPaint)
            }
            AvatarStyle.CAT -> {
                fillPaint.color = skinColor
                val leftEar = Path().apply {
                    moveTo(cx - 28f * scale, cy - 12f * scale)
                    lineTo(cx - 32f * scale, cy - 46f * scale)
                    lineTo(cx - 8f * scale, cy - 28f * scale)
                    close()
                }
                val rightEar = Path().apply {
                    moveTo(cx + 28f * scale, cy - 12f * scale)
                    lineTo(cx + 32f * scale, cy - 46f * scale)
                    lineTo(cx + 8f * scale, cy - 28f * scale)
                    close()
                }
                canvas.drawPath(leftEar, fillPaint)
                canvas.drawPath(rightEar, fillPaint)
            }
            AvatarStyle.HERO_GIRL -> {
                fillPaint.color = Color.parseColor("#2B1D1A")
                canvas.drawCircle(cx - 30f * scale, cy - 10f * scale, 14f * scale, fillPaint)
                canvas.drawCircle(cx + 30f * scale, cy - 10f * scale, 14f * scale, fillPaint)
                fillPaint.color = accentColor
                canvas.drawCircle(cx - 24f * scale, cy - 18f * scale, 5f * scale, fillPaint)
                canvas.drawCircle(cx + 24f * scale, cy - 18f * scale, 5f * scale, fillPaint)
            }
            AvatarStyle.STAR -> {
                fillPaint.color = Color.argb(75, 255, 224, 102)
                canvas.drawCircle(cx, cy, headR + 10f * scale, fillPaint)
            }
            else -> Unit
        }

        // 3D-shaded head sphere
        fillPaint.shader = RadialGradient(
            cx - headR * 0.28f, cy - headR * 0.32f, headR * 1.35f,
            tintColor(skinColor, 1.16f),
            tintColor(skinColor, 0.78f),
            Shader.TileMode.CLAMP,
        )
        if (avatar == AvatarStyle.ROBOT) {
            canvas.drawRoundRect(
                RectF(cx - headR, cy - headR * 0.9f, cx + headR, cy + headR * 0.9f),
                14f * scale, 14f * scale, fillPaint,
            )
            fillPaint.shader = null
            fillPaint.color = Color.parseColor("#1B2236")
            canvas.drawRoundRect(
                RectF(cx - headR * 0.78f, cy - headR * 0.48f, cx + headR * 0.78f, cy + headR * 0.14f),
                8f * scale, 8f * scale, fillPaint,
            )
        } else {
            canvas.drawCircle(cx, cy, headR, fillPaint)
            fillPaint.shader = null
        }

        // Subtle rosy cheek warmth
        if (avatar != AvatarStyle.ROBOT) {
            fillPaint.color = Color.argb(38, 255, 110, 110)
            canvas.drawOval(RectF(cx - 24f * scale, cy + 2f * scale, cx - 12f * scale, cy + 9f * scale), fillPaint)
            canvas.drawOval(RectF(cx + 12f * scale, cy + 2f * scale, cx + 24f * scale, cy + 9f * scale), fillPaint)
        }

        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                fillPaint.color = Color.parseColor("#221C2B")
                canvas.drawArc(
                    RectF(cx - headR, cy - headR - 4f * scale, cx + headR, cy + 4f * scale),
                    180f, 180f, true, fillPaint,
                )
            }
            AvatarStyle.HERO_GIRL -> {
                fillPaint.color = Color.parseColor("#2B1D1A")
                canvas.drawArc(
                    RectF(cx - headR, cy - headR - 3f * scale, cx + headR, cy + 6f * scale),
                    175f, 190f, true, fillPaint,
                )
            }
            AvatarStyle.ELDER -> {
                fillPaint.color = Color.parseColor("#E5E7EB")
                canvas.drawArc(
                    RectF(cx - headR, cy - headR, cx + headR, cy),
                    180f, 180f, true, fillPaint,
                )
                canvas.drawArc(
                    RectF(cx - 20f * scale, cy + 4f * scale, cx + 20f * scale, cy + 34f * scale),
                    0f, 180f, true, fillPaint,
                )
            }
            else -> Unit
        }

        val eyeY = cy - 6f * scale
        val eyeXOffset = 12f * scale
        val eyeColor = if (avatar == AvatarStyle.ROBOT) Color.parseColor("#2ED3C6") else Color.parseColor("#1A1528")
        if (isBlinking) {
            strokePaint.color = eyeColor
            strokePaint.strokeWidth = 2.8f * scale
            canvas.drawLine(cx - eyeXOffset - 5f * scale, eyeY, cx - eyeXOffset + 5f * scale, eyeY, strokePaint)
            canvas.drawLine(cx + eyeXOffset - 5f * scale, eyeY, cx + eyeXOffset + 5f * scale, eyeY, strokePaint)
        } else {
            val eyeR = if (emotion == Emotion.SURPRISED) 5.8f * scale else 4.8f * scale
            fillPaint.color = Color.WHITE
            if (avatar != AvatarStyle.ROBOT) {
                canvas.drawCircle(cx - eyeXOffset, eyeY, eyeR + 2f * scale, fillPaint)
                canvas.drawCircle(cx + eyeXOffset, eyeY, eyeR + 2f * scale, fillPaint)
            }
            fillPaint.color = eyeColor
            canvas.drawCircle(cx - eyeXOffset, eyeY, eyeR, fillPaint)
            canvas.drawCircle(cx + eyeXOffset, eyeY, eyeR, fillPaint)
            fillPaint.color = Color.WHITE
            canvas.drawCircle(cx - eyeXOffset - 1.5f * scale, eyeY - 1.6f * scale, 1.8f * scale, fillPaint)
            canvas.drawCircle(cx + eyeXOffset - 1.5f * scale, eyeY - 1.6f * scale, 1.8f * scale, fillPaint)
            canvas.drawCircle(cx - eyeXOffset + 1.4f * scale, eyeY + 1.5f * scale, 0.9f * scale, fillPaint)
            canvas.drawCircle(cx + eyeXOffset + 1.4f * scale, eyeY + 1.5f * scale, 0.9f * scale, fillPaint)
        }

        if (avatar != AvatarStyle.ROBOT) {
            strokePaint.color = if (avatar == AvatarStyle.ELDER) Color.parseColor("#D1D5DB") else Color.parseColor("#2B1D1A")
            strokePaint.strokeWidth = 2.6f * scale
            val browY = eyeY - 9f * scale
            when (emotion) {
                Emotion.ANGRY -> {
                    canvas.drawLine(cx - 18f * scale, browY - 3f * scale, cx - 7f * scale, browY + 2f * scale, strokePaint)
                    canvas.drawLine(cx + 7f * scale, browY + 2f * scale, cx + 18f * scale, browY - 3f * scale, strokePaint)
                }
                Emotion.SAD -> {
                    canvas.drawLine(cx - 18f * scale, browY + 2f * scale, cx - 7f * scale, browY - 3f * scale, strokePaint)
                    canvas.drawLine(cx + 7f * scale, browY - 3f * scale, cx + 18f * scale, browY + 2f * scale, strokePaint)
                }
                Emotion.SURPRISED, Emotion.EXCITED -> {
                    canvas.drawLine(cx - 18f * scale, browY - 4f * scale, cx - 7f * scale, browY - 4f * scale, strokePaint)
                    canvas.drawLine(cx + 7f * scale, browY - 4f * scale, cx + 18f * scale, browY - 4f * scale, strokePaint)
                }
                else -> Unit
            }
        }

        if (avatar == AvatarStyle.ELDER) {
            strokePaint.color = Color.parseColor("#FFB830")
            strokePaint.strokeWidth = 2f * scale
            canvas.drawCircle(cx - eyeXOffset, eyeY, 8.5f * scale, strokePaint)
            canvas.drawCircle(cx + eyeXOffset, eyeY, 8.5f * scale, strokePaint)
            canvas.drawLine(cx - 3.5f * scale, eyeY, cx + 3.5f * scale, eyeY, strokePaint)
        }

        if (avatar == AvatarStyle.CAT) {
            strokePaint.color = Color.parseColor("#5C4033")
            strokePaint.strokeWidth = 1.6f * scale
            canvas.drawLine(cx - 14f * scale, cy + 4f * scale, cx - 30f * scale, cy + 1f * scale, strokePaint)
            canvas.drawLine(cx - 14f * scale, cy + 8f * scale, cx - 30f * scale, cy + 10f * scale, strokePaint)
            canvas.drawLine(cx + 14f * scale, cy + 4f * scale, cx + 30f * scale, cy + 1f * scale, strokePaint)
            canvas.drawLine(cx + 14f * scale, cy + 8f * scale, cx + 30f * scale, cy + 10f * scale, strokePaint)
        }

        val mouthY = cy + 14f * scale
        val openAmount = mouthOpen.coerceIn(0f, 1f)
        if (openAmount > 0.08f) {
            fillPaint.color = Color.parseColor("#4A1022")
            val rx = (8f + openAmount * 4f) * scale
            val ry = (2.5f + openAmount * 8.5f) * scale
            canvas.drawOval(RectF(cx - rx, mouthY - ry, cx + rx, mouthY + ry), fillPaint)
            if (openAmount > 0.35f) {
                fillPaint.color = Color.parseColor("#FF7A8A")
                canvas.drawOval(RectF(cx - rx * 0.55f, mouthY, cx + rx * 0.55f, mouthY + ry * 0.85f), fillPaint)
            }
        } else {
            strokePaint.color = Color.parseColor("#3A1A26")
            strokePaint.strokeWidth = 2.6f * scale
            when (emotion) {
                Emotion.HAPPY, Emotion.EXCITED -> {
                    canvas.drawArc(
                        RectF(cx - 10f * scale, mouthY - 6f * scale, cx + 10f * scale, mouthY + 6f * scale),
                        10f, 160f, false, strokePaint,
                    )
                }
                Emotion.SAD -> {
                    canvas.drawArc(
                        RectF(cx - 9f * scale, mouthY, cx + 9f * scale, mouthY + 10f * scale),
                        190f, 160f, false, strokePaint,
                    )
                }
                Emotion.SURPRISED -> {
                    fillPaint.color = Color.parseColor("#4A1022")
                    canvas.drawCircle(cx, mouthY + 1f * scale, 4.5f * scale, fillPaint)
                }
                else -> {
                    canvas.drawLine(cx - 8f * scale, mouthY, cx + 8f * scale, mouthY, strokePaint)
                }
            }
        }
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
        val bubbleW = (stageWidth * 0.44f).coerceIn(190f * scale, 560f * scale)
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
        val left = (anchorX - bubbleW / 2f).coerceIn(margin, stageWidth - bubbleW - margin)
        val top = (headTopY - bubbleH).coerceIn(margin, stageHeight * 0.45f)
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

    private fun drawSubtitleBar(
        canvas: Canvas,
        width: Float,
        height: Float,
        speakerName: String,
        dialogue: String,
    ) {
        val barTop = height * 0.89f
        fillPaint.color = Color.argb(185, 14, 10, 28)
        canvas.drawRoundRect(
            RectF(width * 0.08f, barTop, width * 0.92f, height * 0.975f),
            12f, 12f, fillPaint,
        )
        val line = if (speakerName.isNotBlank()) "$speakerName: $dialogue" else dialogue
        val truncated = if (line.length > 74) line.take(71) + "..." else line
        textPaint.color = Color.WHITE
        textPaint.textSize = (height * 0.036f).coerceIn(12f, 34f)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(truncated, width * 0.5f, barTop + (height * 0.056f), textPaint)
    }

    private fun drawChapterBanner(
        canvas: Canvas,
        width: Float,
        height: Float,
        bannerText: String,
    ) {
        val label = bannerText.take(44)
        textPaint.textSize = (height * 0.034f).coerceIn(12f, 30f)
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textAlign = Paint.Align.CENTER
        val textW = textPaint.measureText(label)
        val pillW = (textW + width * 0.06f).coerceAtMost(width * 0.84f)
        val pillH = (height * 0.068f).coerceIn(22f, 64f)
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

    private fun tintColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun parseColorSafe(hex: String, fallback: Int): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }
}
