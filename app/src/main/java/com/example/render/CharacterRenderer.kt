package com.example.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.model.AnimationStyle
import com.example.data.model.AvatarStyle
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.StageAction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CharacterRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun drawCharacter(
        canvas: Canvas,
        character: ScriptCharacter,
        style: AnimationStyle,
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
        val accentColor = StageRenderer.parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A"))
        val tSec = totalElapsedMs / 1000f
        val lineSec = lineElapsedMs / 1000f

        var offsetX = 0f
        var offsetY = 0f
        var bodyTiltDeg = 0f
        var leftArmAngle = 14f
        var rightArmAngle = -14f
        var headNodY = 0f
        var headTiltDeg = 0f

        if (isSpeaking) {
            when (action) {
                StageAction.WALK_IN -> {
                    val progress = (lineSec / 0.72f).coerceIn(0f, 1f)
                    val dir = if (faceRight) -1f else 1f
                    offsetX = dir * (1f - progress) * 120f * scale
                    offsetY = -abs(sin(progress * PI * 4)).toFloat() * 14f * scale
                    leftArmAngle = sin(progress * PI * 4).toFloat() * 26f
                    rightArmAngle = -leftArmAngle
                }
                StageAction.JUMP -> {
                    offsetY = -abs(sin(lineSec * PI * 2.4)).toFloat() * 32f * scale
                    leftArmAngle = -128f
                    rightArmAngle = 128f
                }
                StageAction.WAVE -> {
                    rightArmAngle = -124f + sin(lineSec * 12f) * 28f
                    offsetY = -abs(sin(lineSec * 4f)) * 5f * scale
                    headTiltDeg = sin(lineSec * 5f) * 4f
                }
                StageAction.NOD -> {
                    headNodY = sin(lineSec * 9f) * 6f * scale
                    offsetY = sin(lineSec * 4f) * 3f * scale
                }
                StageAction.DANCE -> {
                    bodyTiltDeg = sin(lineSec * 7f) * 8f
                    offsetY = -abs(sin(lineSec * 7f)) * 16f * scale
                    leftArmAngle = -65f + sin(lineSec * 7f) * 42f
                    rightArmAngle = 65f + sin(lineSec * 7f) * 42f
                    headTiltDeg = -sin(lineSec * 7f) * 5f
                }
                StageAction.TALK -> {
                    offsetY = -abs(sin(lineSec * 5f)) * 4f * scale
                    leftArmAngle = 18f + sin(lineSec * 8f) * 18f
                    rightArmAngle = -18f - cos(lineSec * 8f) * 18f
                    headTiltDeg = sin(lineSec * 3.5f) * 3.2f
                }
            }
        } else {
            // Subtle breathing & attentive tilt
            offsetY = sin(tSec * 2.4f + anchorX) * 2.2f * scale
            headTiltDeg = if (faceRight) 2.5f else -2.5f
        }

        val cx = anchorX + offsetX
        val cy = groundY + offsetY

        // Contact ground shadow
        val shadowScale = (1f - (-offsetY / (85f * scale))).coerceIn(0.55f, 1.05f)
        fillPaint.shader = RadialGradient(
            cx,
            groundY + 2f * scale,
            50f * scale * shadowScale,
            Color.argb(if (isSpeaking) 145 else 92, 8, 6, 20),
            Color.argb(0, 8, 6, 20),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(
            RectF(
                cx - 50f * scale * shadowScale,
                groundY - 12f * scale,
                cx + 50f * scale * shadowScale,
                groundY + 16f * scale,
            ),
            fillPaint,
        )
        fillPaint.shader = null

        // Subtle spotlight halo behind speaker
        if (isSpeaking) {
            fillPaint.shader = RadialGradient(
                cx,
                cy - 98f * scale,
                84f * scale,
                Color.argb(56, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.argb(0, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy - 98f * scale, 84f * scale, fillPaint)
            fillPaint.shader = null
        }

        canvas.save()
        canvas.rotate(bodyTiltDeg, cx, cy - 30f * scale)

        val lookDir = if (faceRight) 1f else -1f
        val isBlinking = (totalElapsedMs % 3300L) < 135L
        val avatar = character.resolvedAvatar()

        when (style) {
            AnimationStyle.STORY_CARTOON -> drawStoryCartoonCharacter(
                canvas = canvas,
                avatar = avatar,
                cx = cx,
                cy = cy,
                scale = scale,
                accentColor = accentColor,
                leftArmAngle = leftArmAngle,
                rightArmAngle = rightArmAngle,
                headNodY = headNodY,
                headTiltDeg = headTiltDeg,
                emotion = emotion,
                mouthOpen = mouthOpen,
                isBlinking = isBlinking,
                isSpeaking = isSpeaking,
                lookDir = lookDir,
            )
            AnimationStyle.PIXAR_3D -> drawPixar3DCharacter(
                canvas = canvas,
                avatar = avatar,
                cx = cx,
                cy = cy,
                scale = scale,
                accentColor = accentColor,
                leftArmAngle = leftArmAngle,
                rightArmAngle = rightArmAngle,
                headNodY = headNodY,
                headTiltDeg = headTiltDeg,
                emotion = emotion,
                mouthOpen = mouthOpen,
                isBlinking = isBlinking,
                isSpeaking = isSpeaking,
                lookDir = lookDir,
            )
        }

        canvas.restore()
    }

    /**
     * TikTok / Storytime Viral Cartoon Style:
     * Bold crisp ink outlines, expressive stylized round faces, backwards caps/hoodies/bob cuts,
     * classic white cartoon gloves, and lively expressive pupils & eyelids.
     */
    private fun drawStoryCartoonCharacter(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        accentColor: Int,
        leftArmAngle: Float,
        rightArmAngle: Float,
        headNodY: Float,
        headTiltDeg: Float,
        emotion: Emotion,
        mouthOpen: Float,
        isBlinking: Boolean,
        isSpeaking: Boolean,
        lookDir: Float,
    ) {
        val ink = Color.parseColor("#141219")
        val outlineW = (2.8f * scale).coerceAtLeast(2.2f)

        // Slim cartoon legs & shoes
        fillPaint.color = Color.parseColor("#1D1A26")
        canvas.drawRoundRect(RectF(cx - 17f * scale, cy - 46f * scale, cx - 7f * scale, cy - 7f * scale), 5f * scale, 5f * scale, fillPaint)
        canvas.drawRoundRect(RectF(cx + 7f * scale, cy - 46f * scale, cx + 17f * scale, cy - 7f * scale), 5f * scale, 5f * scale, fillPaint)

        // Crisp outlined shoes
        fillPaint.color = Color.parseColor("#F8FAFC")
        val lShoe = RectF(cx - 22f * scale, cy - 12f * scale, cx - 5f * scale, cy + 1f * scale)
        val rShoe = RectF(cx + 5f * scale, cy - 12f * scale, cx + 22f * scale, cy + 1f * scale)
        canvas.drawOval(lShoe, fillPaint)
        canvas.drawOval(rShoe, fillPaint)
        strokePaint.color = ink
        strokePaint.strokeWidth = outlineW
        canvas.drawOval(lShoe, strokePaint)
        canvas.drawOval(rShoe, strokePaint)

        // Arms (dark cartoon limbs with classic puffy white cartoon gloves)
        drawCartoonArm(canvas, cx - 26f * scale, cy - 92f * scale, leftArmAngle, scale, ink, outlineW)
        drawCartoonArm(canvas, cx + 26f * scale, cy - 92f * scale, rightArmAngle, scale, ink, outlineW)

        // Hoodie / Dress / Jacket Torso with crisp black ink outline
        val torsoRect = RectF(cx - 28f * scale, cy - 102f * scale, cx + 28f * scale, cy - 40f * scale)
        fillPaint.shader = LinearGradient(
            torsoRect.left, torsoRect.top, torsoRect.right, torsoRect.bottom,
            tintColor(accentColor, 1.12f),
            tintColor(accentColor, 0.86f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(torsoRect, 15f * scale, 15f * scale, fillPaint)
        fillPaint.shader = null
        strokePaint.color = ink
        strokePaint.strokeWidth = outlineW
        canvas.drawRoundRect(torsoRect, 15f * scale, 15f * scale, strokePaint)

        // Outfit details matching TikTok screenshot
        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                // Hoodie collar, drawstrings & front kangaroo pocket
                fillPaint.color = tintColor(accentColor, 0.78f)
                canvas.drawArc(RectF(cx - 20f * scale, cy - 108f * scale, cx + 20f * scale, cy - 86f * scale), 0f, 180f, true, fillPaint)
                canvas.drawArc(RectF(cx - 20f * scale, cy - 108f * scale, cx + 20f * scale, cy - 86f * scale), 0f, 180f, false, strokePaint)

                // Drawstrings
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = 2.2f * scale
                canvas.drawLine(cx - 7f * scale, cy - 92f * scale, cx - 9f * scale, cy - 72f * scale, strokePaint)
                canvas.drawLine(cx + 7f * scale, cy - 92f * scale, cx + 9f * scale, cy - 72f * scale, strokePaint)

                // Kangaroo pocket
                val pocket = RectF(cx - 18f * scale, cy - 66f * scale, cx + 18f * scale, cy - 46f * scale)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW * 0.85f
                canvas.drawRoundRect(pocket, 7f * scale, 7f * scale, strokePaint)
            }
            AvatarStyle.HERO_GIRL -> {
                // V-neckline collar + clean trim
                fillPaint.color = Color.parseColor("#E0F2FE")
                val vNeck = Path().apply {
                    moveTo(cx - 13f * scale, cy - 102f * scale)
                    lineTo(cx, cy - 85f * scale)
                    lineTo(cx + 13f * scale, cy - 102f * scale)
                    close()
                }
                canvas.drawPath(vNeck, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW * 0.8f
                canvas.drawPath(vNeck, strokePaint)
            }
            AvatarStyle.ELDER -> {
                // Coat lapels & tie/stethoscope hint
                fillPaint.color = Color.parseColor("#F8FAFC")
                canvas.drawRoundRect(RectF(cx - 26f * scale, cy - 100f * scale, cx + 26f * scale, cy - 42f * scale), 12f * scale, 12f * scale, fillPaint)
                canvas.drawRoundRect(RectF(cx - 26f * scale, cy - 100f * scale, cx + 26f * scale, cy - 42f * scale), 12f * scale, 12f * scale, strokePaint)
                fillPaint.color = accentColor
                canvas.drawRect(cx - 4f * scale, cy - 96f * scale, cx + 4f * scale, cy - 58f * scale, fillPaint)
            }
            AvatarStyle.ROBOT -> {
                fillPaint.color = Color.parseColor("#1E293B")
                canvas.drawRoundRect(RectF(cx - 17f * scale, cy - 86f * scale, cx + 17f * scale, cy - 56f * scale), 6f * scale, 6f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#2ED3C6")
                val eqH = (6f + mouthOpen * 14f) * scale
                canvas.drawRect(cx - 10f * scale, cy - 62f * scale - eqH, cx - 4f * scale, cy - 60f * scale, fillPaint)
                canvas.drawRect(cx - 2f * scale, cy - 62f * scale - eqH * 1.2f, cx + 4f * scale, cy - 60f * scale, fillPaint)
                canvas.drawRect(cx + 6f * scale, cy - 62f * scale - eqH * 0.8f, cx + 12f * scale, cy - 60f * scale, fillPaint)
            }
            else -> Unit
        }

        // Big expressive Cartoon Head
        val headCy = cy - 144f * scale + headNodY
        canvas.save()
        canvas.rotate(headTiltDeg, cx, headCy + 20f * scale)
        drawCartoonHead(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            cy = headCy,
            scale = scale,
            accentColor = accentColor,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isBlinking = isBlinking,
            isSpeaking = isSpeaking,
            lookDir = lookDir,
            ink = ink,
            outlineW = outlineW,
        )
        canvas.restore()
    }

    private fun drawCartoonArm(
        canvas: Canvas,
        shoulderX: Float,
        shoulderY: Float,
        angleDeg: Float,
        scale: Float,
        ink: Int,
        outlineW: Float,
    ) {
        canvas.save()
        canvas.rotate(angleDeg, shoulderX, shoulderY)
        strokePaint.color = ink
        strokePaint.strokeWidth = 5.5f * scale
        canvas.drawLine(shoulderX, shoulderY, shoulderX, shoulderY + 34f * scale, strokePaint)

        // Classic puffy white cartoon glove with ink outline
        val gloveRect = RectF(shoulderX - 8.5f * scale, shoulderY + 31f * scale, shoulderX + 8.5f * scale, shoulderY + 47f * scale)
        fillPaint.color = Color.parseColor("#FFFFFF")
        canvas.drawOval(gloveRect, fillPaint)
        strokePaint.strokeWidth = outlineW * 0.9f
        canvas.drawOval(gloveRect, strokePaint)
        canvas.restore()
    }

    private fun drawCartoonHead(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        accentColor: Int,
        emotion: Emotion,
        mouthOpen: Float,
        isBlinking: Boolean,
        isSpeaking: Boolean,
        lookDir: Float,
        ink: Int,
        outlineW: Float,
    ) {
        val headR = 40f * scale

        // Back hair / ears behind head
        when (avatar) {
            AvatarStyle.HERO_GIRL -> {
                // Sleek glossy dark bob cut silhouette
                val bobBack = Path().apply {
                    moveTo(cx - headR - 5f * scale, cy - 6f * scale)
                    quadTo(cx - headR - 10f * scale, cy + 36f * scale, cx - headR + 10f * scale, cy + 44f * scale)
                    lineTo(cx + headR - 10f * scale, cy + 44f * scale)
                    quadTo(cx + headR + 10f * scale, cy + 36f * scale, cx + headR + 5f * scale, cy - 6f * scale)
                    arcTo(RectF(cx - headR - 4f * scale, cy - headR - 8f * scale, cx + headR + 4f * scale, cy + 6f * scale), 0f, -180f, false)
                    close()
                }
                fillPaint.color = Color.parseColor("#181820")
                canvas.drawPath(bobBack, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawPath(bobBack, strokePaint)
            }
            AvatarStyle.CAT -> {
                fillPaint.color = Color.parseColor("#FDE6C4")
                val lEar = Path().apply {
                    moveTo(cx - 32f * scale, cy - 14f * scale)
                    lineTo(cx - 38f * scale, cy - 54f * scale)
                    lineTo(cx - 10f * scale, cy - 32f * scale)
                    close()
                }
                val rEar = Path().apply {
                    moveTo(cx + 32f * scale, cy - 14f * scale)
                    lineTo(cx + 38f * scale, cy - 54f * scale)
                    lineTo(cx + 10f * scale, cy - 32f * scale)
                    close()
                }
                canvas.drawPath(lEar, fillPaint)
                canvas.drawPath(rEar, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawPath(lEar, strokePaint)
                canvas.drawPath(rEar, strokePaint)
            }
            AvatarStyle.ROBOT -> {
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawLine(cx, cy - headR * 0.9f, cx, cy - headR - 16f * scale, strokePaint)
                fillPaint.color = if (isSpeaking) Color.parseColor("#FF5E3A") else Color.parseColor("#2ED3C6")
                canvas.drawCircle(cx, cy - headR - 18f * scale, 6f * scale, fillPaint)
                canvas.drawCircle(cx, cy - headR - 18f * scale, 6f * scale, strokePaint)
            }
            else -> Unit
        }

        // Stylized crisp round face (bright clean paper-white / warm ivory cartoon look from TikTok screenshot)
        val faceColor = when (avatar) {
            AvatarStyle.ROBOT -> Color.parseColor("#E2E8F0")
            AvatarStyle.STAR -> Color.parseColor("#FFE082")
            AvatarStyle.CAT -> Color.parseColor("#FFF2DE")
            else -> Color.parseColor("#FAFBFF")
        }
        val shadowTone = when (avatar) {
            AvatarStyle.ROBOT -> Color.parseColor("#CBD5E1")
            AvatarStyle.STAR -> Color.parseColor("#F6BD41")
            AvatarStyle.CAT -> Color.parseColor("#F5DFC0")
            else -> Color.parseColor("#E5E9F5")
        }

        fillPaint.shader = RadialGradient(
            cx - headR * 0.22f,
            cy - headR * 0.25f,
            headR * 1.4f,
            faceColor,
            shadowTone,
            Shader.TileMode.CLAMP,
        )
        if (avatar == AvatarStyle.ROBOT) {
            val headRect = RectF(cx - headR, cy - headR * 0.9f, cx + headR, cy + headR * 0.85f)
            canvas.drawRoundRect(headRect, 14f * scale, 14f * scale, fillPaint)
            fillPaint.shader = null
            strokePaint.color = ink
            strokePaint.strokeWidth = outlineW
            canvas.drawRoundRect(headRect, 14f * scale, 14f * scale, strokePaint)
        } else {
            canvas.drawCircle(cx, cy, headR, fillPaint)
            fillPaint.shader = null
            strokePaint.color = ink
            strokePaint.strokeWidth = outlineW
            canvas.drawCircle(cx, cy, headR, strokePaint)
        }

        // Forehead Hair / Cap overlays
        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                // Backwards baseball cap (in character's accentColor or vibrant red)
                val capColor = if (accentColor == Color.parseColor("#181820")) Color.parseColor("#EF4444") else accentColor
                val capRect = RectF(cx - headR - 1f * scale, cy - headR - 10f * scale, cx + headR + 1f * scale, cy - 8f * scale)
                fillPaint.color = capColor
                canvas.drawArc(capRect, 182f, 176f, true, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawArc(capRect, 182f, 176f, true, strokePaint)

                // Backwards visor extending behind
                val visorDir = if (lookDir >= 0f) -1f else 1f
                val visor = RectF(
                    cx + visorDir * 12f * scale - 22f * scale,
                    cy - 20f * scale,
                    cx + visorDir * 12f * scale + 22f * scale,
                    cy - 10f * scale,
                )
                fillPaint.color = tintColor(capColor, 0.72f)
                canvas.drawOval(visor, fillPaint)
                canvas.drawOval(visor, strokePaint)

                // Snapback cutout & spiky hair tufts
                fillPaint.color = Color.parseColor("#2A211F")
                canvas.drawArc(RectF(cx - 18f * scale, cy - 30f * scale, cx + 18f * scale, cy - 12f * scale), 180f, 180f, true, fillPaint)
                fillPaint.color = Color.parseColor("#5C3D2E")
                val tuft = Path().apply {
                    moveTo(cx - 16f * scale, cy - 18f * scale)
                    lineTo(cx - 9f * scale, cy - 28f * scale)
                    lineTo(cx - 3f * scale, cy - 20f * scale)
                    lineTo(cx + 4f * scale, cy - 30f * scale)
                    lineTo(cx + 11f * scale, cy - 20f * scale)
                    lineTo(cx + 17f * scale, cy - 26f * scale)
                    lineTo(cx + 18f * scale, cy - 16f * scale)
                    close()
                }
                canvas.drawPath(tuft, fillPaint)
                canvas.drawPath(tuft, strokePaint)
            }
            AvatarStyle.HERO_GIRL -> {
                // Sleek bangs with cartoon white shine streaks
                fillPaint.color = Color.parseColor("#181820")
                val bangs = Path().apply {
                    moveTo(cx - headR, cy - 6f * scale)
                    arcTo(RectF(cx - headR, cy - headR - 2f * scale, cx + headR, cy + 4f * scale), 180f, 180f, false)
                    quadTo(cx + 16f * scale, cy - 18f * scale, cx + 2f * scale, cy - 12f * scale)
                    quadTo(cx - 18f * scale, cy - 20f * scale, cx - headR, cy - 6f * scale)
                    close()
                }
                canvas.drawPath(bangs, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawPath(bangs, strokePaint)

                // Glossy white hair highlight streak
                strokePaint.color = Color.argb(215, 255, 255, 255)
                strokePaint.strokeWidth = 2.1f * scale
                canvas.drawArc(RectF(cx - 22f * scale, cy - headR + 4f * scale, cx + 6f * scale, cy - 18f * scale), 205f, 65f, false, strokePaint)
            }
            AvatarStyle.ELDER -> {
                fillPaint.color = Color.parseColor("#E2E8F0")
                canvas.drawArc(RectF(cx - headR, cy - headR - 2f * scale, cx + headR, cy - 4f * scale), 180f, 180f, true, fillPaint)
                strokePaint.color = ink
                strokePaint.strokeWidth = outlineW
                canvas.drawArc(RectF(cx - headR, cy - headR - 2f * scale, cx + headR, cy - 4f * scale), 180f, 180f, true, strokePaint)
            }
            else -> Unit
        }

        // Large expressive TikTok Cartoon Eyes
        val eyeY = cy - 4f * scale
        val eyeOffset = 14f * scale
        val eyeRx = 9.2f * scale
        val eyeRy = if (emotion == Emotion.SURPRISED) 11f * scale else 9.8f * scale

        if (isBlinking) {
            strokePaint.color = ink
            strokePaint.strokeWidth = 2.8f * scale
            canvas.drawArc(RectF(cx - eyeOffset - eyeRx, eyeY - 3f * scale, cx - eyeOffset + eyeRx, eyeY + 5f * scale), 10f, 160f, false, strokePaint)
            canvas.drawArc(RectF(cx + eyeOffset - eyeRx, eyeY - 3f * scale, cx + eyeOffset + eyeRx, eyeY + 5f * scale), 10f, 160f, false, strokePaint)
        } else {
            // Eye whites with crisp ink border
            fillPaint.color = Color.WHITE
            val lEye = RectF(cx - eyeOffset - eyeRx, eyeY - eyeRy, cx - eyeOffset + eyeRx, eyeY + eyeRy)
            val rEye = RectF(cx + eyeOffset - eyeRx, eyeY - eyeRy, cx + eyeOffset + eyeRx, eyeY + eyeRy)
            canvas.drawOval(lEye, fillPaint)
            canvas.drawOval(rEye, fillPaint)
            strokePaint.color = ink
            strokePaint.strokeWidth = outlineW * 0.85f
            canvas.drawOval(lEye, strokePaint)
            canvas.drawOval(rEye, strokePaint)

            // Pupils shifted slightly in lookDir for lively connection
            val pupilShiftX = lookDir * 2.2f * scale
            val pupilShiftY = if (emotion == Emotion.SAD) -1.2f * scale else 0f
            val pupilR = 3.8f * scale
            fillPaint.color = ink
            canvas.drawCircle(cx - eyeOffset + pupilShiftX, eyeY + pupilShiftY, pupilR, fillPaint)
            canvas.drawCircle(cx + eyeOffset + pupilShiftX, eyeY + pupilShiftY, pupilR, fillPaint)

            // Crisp eye glint
            fillPaint.color = Color.WHITE
            canvas.drawCircle(cx - eyeOffset + pupilShiftX - 1.3f * scale, eyeY + pupilShiftY - 1.4f * scale, 1.3f * scale, fillPaint)
            canvas.drawCircle(cx + eyeOffset + pupilShiftX - 1.3f * scale, eyeY + pupilShiftY - 1.4f * scale, 1.3f * scale, fillPaint)

            // Expressive eyelids on SAD / ANGRY / tired
            if (emotion == Emotion.SAD || emotion == Emotion.ANGRY) {
                fillPaint.color = faceColor
                canvas.drawArc(lEye, 185f, 170f, true, fillPaint)
                canvas.drawArc(rEye, 185f, 170f, true, fillPaint)
                canvas.drawArc(lEye, 185f, 170f, true, strokePaint)
                canvas.drawArc(rEye, 185f, 170f, true, strokePaint)
            }

            // Subtle under-eye bags/lashes for HERO_GIRL & SAD emotion
            if (avatar == AvatarStyle.HERO_GIRL || emotion == Emotion.SAD) {
                strokePaint.color = Color.argb(135, 30, 30, 45)
                strokePaint.strokeWidth = 1.6f * scale
                canvas.drawArc(RectF(cx - eyeOffset - 6f * scale, eyeY + 9f * scale, cx - eyeOffset + 6f * scale, eyeY + 14f * scale), 15f, 150f, false, strokePaint)
                canvas.drawArc(RectF(cx + eyeOffset - 6f * scale, eyeY + 9f * scale, cx + eyeOffset + 6f * scale, eyeY + 14f * scale), 15f, 150f, false, strokePaint)
            }
        }

        // Expressive Brows
        strokePaint.color = ink
        strokePaint.strokeWidth = 2.8f * scale
        val browY = eyeY - 13.5f * scale
        when (emotion) {
            Emotion.SAD -> {
                canvas.drawLine(cx - 22f * scale, browY + 3f * scale, cx - 8f * scale, browY - 3f * scale, strokePaint)
                canvas.drawLine(cx + 8f * scale, browY - 3f * scale, cx + 22f * scale, browY + 3f * scale, strokePaint)
            }
            Emotion.ANGRY -> {
                canvas.drawLine(cx - 22f * scale, browY - 3f * scale, cx - 8f * scale, browY + 4f * scale, strokePaint)
                canvas.drawLine(cx + 8f * scale, browY + 4f * scale, cx + 22f * scale, browY - 3f * scale, strokePaint)
            }
            Emotion.SURPRISED, Emotion.EXCITED -> {
                canvas.drawArc(RectF(cx - 22f * scale, browY - 7f * scale, cx - 7f * scale, browY + 1f * scale), 190f, 160f, false, strokePaint)
                canvas.drawArc(RectF(cx + 7f * scale, browY - 7f * scale, cx + 22f * scale, browY + 1f * scale), 190f, 160f, false, strokePaint)
            }
            else -> {
                canvas.drawArc(RectF(cx - 21f * scale, browY - 3f * scale, cx - 8f * scale, browY + 3f * scale), 190f, 160f, false, strokePaint)
                canvas.drawArc(RectF(cx + 8f * scale, browY - 3f * scale, cx + 21f * scale, browY + 3f * scale), 190f, 160f, false, strokePaint)
            }
        }

        if (avatar == AvatarStyle.ELDER) {
            strokePaint.color = Color.parseColor("#D97706")
            strokePaint.strokeWidth = 2.2f * scale
            canvas.drawCircle(cx - eyeOffset, eyeY, 11f * scale, strokePaint)
            canvas.drawCircle(cx + eyeOffset, eyeY, 11f * scale, strokePaint)
            canvas.drawLine(cx - 3f * scale, eyeY, cx + 3f * scale, eyeY, strokePaint)
        }

        drawExpressiveMouth(canvas, cx, cy + 19f * scale, scale, emotion, mouthOpen, ink, outlineW * 0.75f)
    }

    /**
     * Pixar-inspired 3D Animated Film Style:
     * Rich multi-stop radial 3D sphere shading, sculpted nose bridge, glowing multi-layer irises
     * with dual white catchlights, soft 3D sculpted clothing & hair volumes, and rim highlights.
     */
    private fun drawPixar3DCharacter(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        accentColor: Int,
        leftArmAngle: Float,
        rightArmAngle: Float,
        headNodY: Float,
        headTiltDeg: Float,
        emotion: Emotion,
        mouthOpen: Float,
        isBlinking: Boolean,
        isSpeaking: Boolean,
        lookDir: Float,
    ) {
        val skinBase = when (avatar) {
            AvatarStyle.ROBOT -> Color.parseColor("#CFD8DC")
            AvatarStyle.CAT -> Color.parseColor("#F5CBA7")
            AvatarStyle.STAR -> Color.parseColor("#FFD166")
            AvatarStyle.ELDER -> Color.parseColor("#C68642")
            AvatarStyle.HERO_GIRL -> Color.parseColor("#8D5524")
            AvatarStyle.HERO_BOY -> Color.parseColor("#9C6344")
        }

        // 3D Shaded Trousers & Sneakers
        val pantRectL = RectF(cx - 24f * scale, cy - 46f * scale, cx - 5f * scale, cy - 8f * scale)
        val pantRectR = RectF(cx + 5f * scale, cy - 46f * scale, cx + 24f * scale, cy - 8f * scale)
        fillPaint.shader = LinearGradient(
            pantRectL.left, pantRectL.top, pantRectR.right, pantRectR.bottom,
            Color.parseColor("#2B314A"), Color.parseColor("#141726"), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(pantRectL, 8f * scale, 8f * scale, fillPaint)
        canvas.drawRoundRect(pantRectR, 8f * scale, 8f * scale, fillPaint)
        fillPaint.shader = null

        // Sculpted 3D sneakers with soles
        fillPaint.color = Color.parseColor("#E2E8F0")
        canvas.drawOval(RectF(cx - 29f * scale, cy - 13f * scale, cx - 3f * scale, cy + 2f * scale), fillPaint)
        canvas.drawOval(RectF(cx + 3f * scale, cy - 13f * scale, cx + 29f * scale, cy + 2f * scale), fillPaint)
        fillPaint.color = accentColor
        canvas.drawArc(RectF(cx - 27f * scale, cy - 13f * scale, cx - 5f * scale, cy - 1f * scale), 180f, 180f, true, fillPaint)
        canvas.drawArc(RectF(cx + 5f * scale, cy - 13f * scale, cx + 27f * scale, cy - 1f * scale), 180f, 180f, true, fillPaint)

        // 3D Shaded Arms
        drawPixarArm(canvas, cx - 29f * scale, cy - 96f * scale, leftArmAngle, scale, accentColor, skinBase)
        drawPixarArm(canvas, cx + 29f * scale, cy - 96f * scale, rightArmAngle, scale, accentColor, skinBase)

        // Volumetric 3D Torso / Jacket / Hoodie
        val torsoRect = RectF(cx - 31f * scale, cy - 104f * scale, cx + 31f * scale, cy - 40f * scale)
        fillPaint.shader = RadialGradient(
            cx - 12f * scale, cy - 90f * scale, 65f * scale,
            tintColor(accentColor, 1.24f),
            tintColor(accentColor, 0.62f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(torsoRect, 20f * scale, 20f * scale, fillPaint)
        fillPaint.shader = null

        // Subtle collar & rim highlight on torso
        fillPaint.color = Color.argb(46, 255, 255, 255)
        canvas.drawRoundRect(RectF(cx - 22f * scale, cy - 101f * scale, cx + 8f * scale, cy - 86f * scale), 10f * scale, 10f * scale, fillPaint)

        if (avatar == AvatarStyle.ROBOT) {
            fillPaint.color = Color.parseColor("#1D1B30")
            canvas.drawRoundRect(RectF(cx - 17f * scale, cy - 84f * scale, cx + 17f * scale, cy - 54f * scale), 7f * scale, 7f * scale, fillPaint)
            fillPaint.color = Color.parseColor("#2ED3C6")
            val eqHeight = (6f + mouthOpen * 14f) * scale
            canvas.drawRect(cx - 10f * scale, cy - 60f * scale - eqHeight, cx - 4f * scale, cy - 58f * scale, fillPaint)
            canvas.drawRect(cx - 2f * scale, cy - 60f * scale - eqHeight * 1.2f, cx + 4f * scale, cy - 58f * scale, fillPaint)
            canvas.drawRect(cx + 6f * scale, cy - 60f * scale - eqHeight * 0.8f, cx + 12f * scale, cy - 58f * scale, fillPaint)
        } else {
            // Soft collar / hoodie neckline
            fillPaint.color = tintColor(accentColor, 0.56f)
            canvas.drawArc(RectF(cx - 18f * scale, cy - 110f * scale, cx + 18f * scale, cy - 90f * scale), 0f, 180f, true, fillPaint)
        }

        // Ambient occlusion neck shadow + sculpted 3D neck
        fillPaint.color = tintColor(skinBase, 0.72f)
        canvas.drawRoundRect(RectF(cx - 10f * scale, cy - 114f * scale, cx + 10f * scale, cy - 98f * scale), 6f * scale, 6f * scale, fillPaint)

        // Lush 3D Pixar Head
        val headCy = cy - 144f * scale + headNodY
        canvas.save()
        canvas.rotate(headTiltDeg, cx, headCy + 22f * scale)
        drawPixarHead(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            cy = headCy,
            scale = scale,
            skinColor = skinBase,
            accentColor = accentColor,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isBlinking = isBlinking,
            isSpeaking = isSpeaking,
            lookDir = lookDir,
        )
        canvas.restore()
    }

    private fun drawPixarArm(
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
            shoulderX - 8f * scale, shoulderY,
            shoulderX + 8f * scale, shoulderY + 38f * scale,
            tintColor(sleeveColor, 1.18f),
            tintColor(sleeveColor, 0.70f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(
            RectF(shoulderX - 8f * scale, shoulderY, shoulderX + 8f * scale, shoulderY + 38f * scale),
            8f * scale, 8f * scale, fillPaint,
        )
        fillPaint.shader = null

        fillPaint.shader = RadialGradient(
            shoulderX - 2f * scale, shoulderY + 39f * scale, 10f * scale,
            tintColor(skinColor, 1.16f), tintColor(skinColor, 0.78f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(shoulderX, shoulderY + 41f * scale, 8.5f * scale, fillPaint)
        fillPaint.shader = null
        canvas.restore()
    }

    private fun drawPixarHead(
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
        lookDir: Float,
    ) {
        val headR = 41f * scale

        // Back hair / ears / glow
        when (avatar) {
            AvatarStyle.ROBOT -> {
                strokePaint.color = Color.parseColor("#90A4AE")
                strokePaint.strokeWidth = 4f * scale
                canvas.drawLine(cx, cy - headR, cx, cy - headR - 17f * scale, strokePaint)
                fillPaint.color = if (isSpeaking) Color.parseColor("#FF5E3A") else Color.parseColor("#2ED3C6")
                canvas.drawCircle(cx, cy - headR - 19f * scale, 6.5f * scale, fillPaint)
            }
            AvatarStyle.CAT -> {
                fillPaint.color = skinColor
                val leftEar = Path().apply {
                    moveTo(cx - 30f * scale, cy - 12f * scale)
                    lineTo(cx - 38f * scale, cy - 52f * scale)
                    lineTo(cx - 8f * scale, cy - 30f * scale)
                    close()
                }
                val rightEar = Path().apply {
                    moveTo(cx + 30f * scale, cy - 12f * scale)
                    lineTo(cx + 38f * scale, cy - 52f * scale)
                    lineTo(cx + 8f * scale, cy - 30f * scale)
                    close()
                }
                canvas.drawPath(leftEar, fillPaint)
                canvas.drawPath(rightEar, fillPaint)
            }
            AvatarStyle.HERO_GIRL -> {
                // Lush 3D voluminous curls / buns / flowing hair back
                fillPaint.shader = RadialGradient(
                    cx - 10f * scale, cy - 16f * scale, headR * 1.4f,
                    Color.parseColor("#3B2823"), Color.parseColor("#160E0C"), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx - 34f * scale, cy + 2f * scale, 22f * scale, fillPaint)
                canvas.drawCircle(cx + 34f * scale, cy + 2f * scale, 22f * scale, fillPaint)
                canvas.drawCircle(cx - 32f * scale, cy - 18f * scale, 18f * scale, fillPaint)
                canvas.drawCircle(cx + 32f * scale, cy - 18f * scale, 18f * scale, fillPaint)
                fillPaint.shader = null
            }
            AvatarStyle.STAR -> {
                fillPaint.shader = RadialGradient(
                    cx, cy, headR + 18f * scale,
                    Color.argb(120, 255, 224, 102), Color.argb(0, 255, 224, 102), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx, cy, headR + 18f * scale, fillPaint)
                fillPaint.shader = null
            }
            else -> Unit
        }

        // Volumetric 3D Ears
        if (avatar != AvatarStyle.ROBOT) {
            fillPaint.shader = RadialGradient(
                cx - headR, cy + 2f * scale, 12f * scale,
                tintColor(skinColor, 1.06f), tintColor(skinColor, 0.72f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx - headR + 2f * scale, cy + 3f * scale, 8.5f * scale, fillPaint)
            canvas.drawCircle(cx + headR - 2f * scale, cy + 3f * scale, 8.5f * scale, fillPaint)
            fillPaint.shader = null
        }

        // Main 3D Volumetric Face Sphere (3-stop gradient for soft Pixar subsurface glow)
        fillPaint.shader = RadialGradient(
            cx - headR * 0.28f,
            cy - headR * 0.30f,
            headR * 1.42f,
            intArrayOf(
                tintColor(skinColor, 1.24f),
                skinColor,
                tintColor(skinColor, 0.70f),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        if (avatar == AvatarStyle.ROBOT) {
            canvas.drawRoundRect(
                RectF(cx - headR, cy - headR * 0.9f, cx + headR, cy + headR * 0.9f),
                16f * scale, 16f * scale, fillPaint,
            )
            fillPaint.shader = null
            fillPaint.color = Color.parseColor("#141B2D")
            canvas.drawRoundRect(
                RectF(cx - headR * 0.80f, cy - headR * 0.48f, cx + headR * 0.80f, cy + headR * 0.14f),
                10f * scale, 10f * scale, fillPaint,
            )
        } else {
            canvas.drawCircle(cx, cy, headR, fillPaint)
            fillPaint.shader = null
        }

        // Soft warm rosy 3D cheeks & nose button
        if (avatar != AvatarStyle.ROBOT) {
            fillPaint.shader = RadialGradient(
                cx - 21f * scale, cy + 7f * scale, 12f * scale,
                Color.argb(64, 255, 98, 98), Color.argb(0, 255, 98, 98), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx - 21f * scale, cy + 7f * scale, 12f * scale, fillPaint)
            fillPaint.shader = RadialGradient(
                cx + 21f * scale, cy + 7f * scale, 12f * scale,
                Color.argb(64, 255, 98, 98), Color.argb(0, 255, 98, 98), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx + 21f * scale, cy + 7f * scale, 12f * scale, fillPaint)
            fillPaint.shader = null

            // Sculpted Pixar nose
            fillPaint.shader = RadialGradient(
                cx - 1.5f * scale, cy + 4f * scale, 7f * scale,
                tintColor(skinColor, 1.25f), tintColor(skinColor, 0.74f), Shader.TileMode.CLAMP,
            )
            canvas.drawOval(RectF(cx - 6f * scale, cy + 1f * scale, cx + 6f * scale, cy + 10f * scale), fillPaint)
            fillPaint.shader = null
        }

        // Sculpted 3D Hair Crown / Beard
        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                fillPaint.shader = RadialGradient(
                    cx - 10f * scale, cy - headR * 0.7f, headR * 1.2f,
                    Color.parseColor("#3B2F4A"), Color.parseColor("#181322"), Shader.TileMode.CLAMP,
                )
                canvas.drawArc(RectF(cx - headR - 1f * scale, cy - headR - 6f * scale, cx + headR + 1f * scale, cy + 3f * scale), 178f, 184f, true, fillPaint)
                fillPaint.shader = null
                // Specular hair gloss arc
                strokePaint.color = Color.argb(68, 255, 255, 255)
                strokePaint.strokeWidth = 3.2f * scale
                canvas.drawArc(RectF(cx - 24f * scale, cy - headR + 4f * scale, cx + 8f * scale, cy - 12f * scale), 205f, 70f, false, strokePaint)
            }
            AvatarStyle.HERO_GIRL -> {
                fillPaint.shader = RadialGradient(
                    cx - 12f * scale, cy - headR * 0.6f, headR * 1.25f,
                    Color.parseColor("#3F2924"), Color.parseColor("#180F0D"), Shader.TileMode.CLAMP,
                )
                canvas.drawArc(RectF(cx - headR - 1f * scale, cy - headR - 5f * scale, cx + headR + 1f * scale, cy + 5f * scale), 174f, 192f, true, fillPaint)
                fillPaint.shader = null
                strokePaint.color = Color.argb(85, 255, 255, 255)
                strokePaint.strokeWidth = 3f * scale
                canvas.drawArc(RectF(cx - 26f * scale, cy - headR + 3f * scale, cx + 10f * scale, cy - 14f * scale), 200f, 78f, false, strokePaint)
                // Hair bow clip
                fillPaint.color = accentColor
                canvas.drawCircle(cx + 26f * scale, cy - 22f * scale, 5.5f * scale, fillPaint)
            }
            AvatarStyle.ELDER -> {
                fillPaint.shader = RadialGradient(
                    cx, cy - headR * 0.5f, headR * 1.2f,
                    Color.parseColor("#F8FAFC"), Color.parseColor("#94A3B8"), Shader.TileMode.CLAMP,
                )
                canvas.drawArc(RectF(cx - headR, cy - headR - 2f * scale, cx + headR, cy - 2f * scale), 180f, 180f, true, fillPaint)
                canvas.drawArc(RectF(cx - 22f * scale, cy + 8f * scale, cx + 22f * scale, cy + 40f * scale), 0f, 180f, true, fillPaint)
                fillPaint.shader = null
            }
            else -> Unit
        }

        // Lush Pixar Eyes with Glossy Iris & Twin Catchlights
        val eyeY = cy - 7f * scale
        val eyeOffset = 14f * scale
        val irisColor = when (avatar) {
            AvatarStyle.ROBOT -> Color.parseColor("#2ED3C6")
            AvatarStyle.HERO_GIRL -> Color.parseColor("#4E342E")
            AvatarStyle.CAT -> Color.parseColor("#16A34A")
            else -> Color.parseColor("#3E2723")
        }

        if (isBlinking) {
            strokePaint.color = Color.parseColor("#1E1826")
            strokePaint.strokeWidth = 3f * scale
            canvas.drawArc(RectF(cx - eyeOffset - 8f * scale, eyeY - 3f * scale, cx - eyeOffset + 8f * scale, eyeY + 5f * scale), 10f, 160f, false, strokePaint)
            canvas.drawArc(RectF(cx + eyeOffset - 8f * scale, eyeY - 3f * scale, cx + eyeOffset + 8f * scale, eyeY + 5f * scale), 10f, 160f, false, strokePaint)
        } else {
            val eyeW = 9.5f * scale
            val eyeH = if (emotion == Emotion.SURPRISED) 11.2f * scale else 10f * scale
            val lEye = RectF(cx - eyeOffset - eyeW, eyeY - eyeH, cx - eyeOffset + eyeW, eyeY + eyeH)
            val rEye = RectF(cx + eyeOffset - eyeW, eyeY - eyeH, cx + eyeOffset + eyeW, eyeY + eyeH)

            if (avatar != AvatarStyle.ROBOT) {
                fillPaint.shader = RadialGradient(
                    cx - eyeOffset, eyeY + 2f * scale, eyeW * 1.2f,
                    Color.parseColor("#FFFFFF"), Color.parseColor("#DCE3F0"), Shader.TileMode.CLAMP,
                )
                canvas.drawOval(lEye, fillPaint)
                fillPaint.shader = RadialGradient(
                    cx + eyeOffset, eyeY + 2f * scale, eyeW * 1.2f,
                    Color.parseColor("#FFFFFF"), Color.parseColor("#DCE3F0"), Shader.TileMode.CLAMP,
                )
                canvas.drawOval(rEye, fillPaint)
                fillPaint.shader = null
            }

            val shiftX = lookDir * 1.8f * scale
            val irisR = 6.2f * scale
            // Left & right iris gradient
            fillPaint.shader = RadialGradient(
                cx - eyeOffset + shiftX, eyeY + 1.5f * scale, irisR,
                tintColor(irisColor, 1.35f), tintColor(irisColor, 0.55f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx - eyeOffset + shiftX, eyeY, irisR, fillPaint)
            fillPaint.shader = RadialGradient(
                cx + eyeOffset + shiftX, eyeY + 1.5f * scale, irisR,
                tintColor(irisColor, 1.35f), tintColor(irisColor, 0.55f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx + eyeOffset + shiftX, eyeY, irisR, fillPaint)
            fillPaint.shader = null

            // Pupils
            fillPaint.color = Color.parseColor("#0D0A14")
            canvas.drawCircle(cx - eyeOffset + shiftX, eyeY, 3.4f * scale, fillPaint)
            canvas.drawCircle(cx + eyeOffset + shiftX, eyeY, 3.4f * scale, fillPaint)

            // Twin glossy Pixar catchlights
            fillPaint.color = Color.WHITE
            canvas.drawCircle(cx - eyeOffset + shiftX - 2.1f * scale, eyeY - 2.3f * scale, 2.2f * scale, fillPaint)
            canvas.drawCircle(cx + eyeOffset + shiftX - 2.1f * scale, eyeY - 2.3f * scale, 2.2f * scale, fillPaint)
            canvas.drawCircle(cx - eyeOffset + shiftX + 2.0f * scale, eyeY + 2.2f * scale, 1.0f * scale, fillPaint)
            canvas.drawCircle(cx + eyeOffset + shiftX + 2.0f * scale, eyeY + 2.2f * scale, 1.0f * scale, fillPaint)

            // Upper lash contour
            if (avatar != AvatarStyle.ROBOT) {
                strokePaint.color = Color.parseColor("#1D141C")
                strokePaint.strokeWidth = 2.4f * scale
                canvas.drawArc(lEye, 190f, 160f, false, strokePaint)
                canvas.drawArc(rEye, 190f, 160f, false, strokePaint)
            }
        }

        // Expressive 3D Brows
        if (avatar != AvatarStyle.ROBOT) {
            strokePaint.color = if (avatar == AvatarStyle.ELDER) Color.parseColor("#CBD5E1") else Color.parseColor("#2A1B18")
            strokePaint.strokeWidth = 3.2f * scale
            val browY = eyeY - 13.5f * scale
            when (emotion) {
                Emotion.ANGRY -> {
                    canvas.drawLine(cx - 22f * scale, browY - 3f * scale, cx - 8f * scale, browY + 3f * scale, strokePaint)
                    canvas.drawLine(cx + 8f * scale, browY + 3f * scale, cx + 22f * scale, browY - 3f * scale, strokePaint)
                }
                Emotion.SAD -> {
                    canvas.drawLine(cx - 22f * scale, browY + 3f * scale, cx - 8f * scale, browY - 3f * scale, strokePaint)
                    canvas.drawLine(cx + 8f * scale, browY - 3f * scale, cx + 22f * scale, browY + 3f * scale, strokePaint)
                }
                Emotion.SURPRISED, Emotion.EXCITED -> {
                    canvas.drawArc(RectF(cx - 22f * scale, browY - 7f * scale, cx - 7f * scale, browY), 190f, 160f, false, strokePaint)
                    canvas.drawArc(RectF(cx + 7f * scale, browY - 7f * scale, cx + 22f * scale, browY), 190f, 160f, false, strokePaint)
                }
                else -> {
                    canvas.drawArc(RectF(cx - 21f * scale, browY - 2f * scale, cx - 8f * scale, browY + 3f * scale), 190f, 160f, false, strokePaint)
                    canvas.drawArc(RectF(cx + 8f * scale, browY - 2f * scale, cx + 21f * scale, browY + 3f * scale), 190f, 160f, false, strokePaint)
                }
            }
        }

        if (avatar == AvatarStyle.ELDER) {
            strokePaint.color = Color.parseColor("#FFB830")
            strokePaint.strokeWidth = 2.2f * scale
            canvas.drawCircle(cx - eyeOffset, eyeY, 11.2f * scale, strokePaint)
            canvas.drawCircle(cx + eyeOffset, eyeY, 11.2f * scale, strokePaint)
            canvas.drawLine(cx - 3f * scale, eyeY, cx + 3f * scale, eyeY, strokePaint)
        }

        if (avatar == AvatarStyle.CAT) {
            strokePaint.color = Color.parseColor("#5C4033")
            strokePaint.strokeWidth = 1.8f * scale
            canvas.drawLine(cx - 16f * scale, cy + 5f * scale, cx - 34f * scale, cy + 2f * scale, strokePaint)
            canvas.drawLine(cx - 16f * scale, cy + 9f * scale, cx - 34f * scale, cy + 12f * scale, strokePaint)
            canvas.drawLine(cx + 16f * scale, cy + 5f * scale, cx + 34f * scale, cy + 2f * scale, strokePaint)
            canvas.drawLine(cx + 16f * scale, cy + 9f * scale, cx + 34f * scale, cy + 12f * scale, strokePaint)
        }

        drawExpressiveMouth(canvas, cx, cy + 20f * scale, scale, emotion, mouthOpen, Color.parseColor("#3A1A26"), 2.4f * scale)
    }

    private fun drawExpressiveMouth(
        canvas: Canvas,
        cx: Float,
        mouthY: Float,
        scale: Float,
        emotion: Emotion,
        mouthOpen: Float,
        lipColor: Int,
        strokeW: Float,
    ) {
        val openAmount = mouthOpen.coerceIn(0f, 1f)
        if (openAmount > 0.08f) {
            val rx = (9.5f + openAmount * 4.5f) * scale
            val ry = (3.2f + openAmount * 9.5f) * scale
            val mouthOval = RectF(cx - rx, mouthY - ry, cx + rx, mouthY + ry)
            fillPaint.color = Color.parseColor("#4A0E22")
            canvas.drawOval(mouthOval, fillPaint)

            // Upper teeth row
            if (openAmount > 0.25f) {
                fillPaint.color = Color.parseColor("#FFFDF9")
                canvas.drawArc(
                    RectF(cx - rx * 0.78f, mouthY - ry * 0.92f, cx + rx * 0.78f, mouthY - ry * 0.08f),
                    180f, 180f, true, fillPaint,
                )
            }
            // Tongue
            if (openAmount > 0.35f) {
                fillPaint.color = Color.parseColor("#FF7A8A")
                canvas.drawOval(
                    RectF(cx - rx * 0.56f, mouthY + ry * 0.05f, cx + rx * 0.56f, mouthY + ry * 0.90f),
                    fillPaint,
                )
            }
            strokePaint.color = lipColor
            strokePaint.strokeWidth = strokeW
            canvas.drawOval(mouthOval, strokePaint)
        } else {
            strokePaint.color = lipColor
            strokePaint.strokeWidth = strokeW
            when (emotion) {
                Emotion.HAPPY, Emotion.EXCITED -> {
                    canvas.drawArc(
                        RectF(cx - 12f * scale, mouthY - 7f * scale, cx + 12f * scale, mouthY + 7f * scale),
                        10f, 160f, false, strokePaint,
                    )
                }
                Emotion.SAD, Emotion.ANGRY -> {
                    canvas.drawArc(
                        RectF(cx - 10f * scale, mouthY, cx + 10f * scale, mouthY + 11f * scale),
                        192f, 156f, false, strokePaint,
                    )
                }
                Emotion.SURPRISED -> {
                    fillPaint.color = Color.parseColor("#4A0E22")
                    canvas.drawCircle(cx, mouthY + 1f * scale, 5.2f * scale, fillPaint)
                    canvas.drawCircle(cx, mouthY + 1f * scale, 5.2f * scale, strokePaint)
                }
                else -> {
                    canvas.drawLine(cx - 9f * scale, mouthY, cx + 9f * scale, mouthY, strokePaint)
                }
            }
        }
    }

    private fun tintColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
