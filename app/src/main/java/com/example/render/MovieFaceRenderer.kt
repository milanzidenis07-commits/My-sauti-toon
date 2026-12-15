package com.example.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.model.AvatarStyle
import com.example.data.model.Emotion
import kotlin.math.abs
import kotlin.math.max

internal object MovieFaceRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun drawSculptedHumanHead(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        skinColor: Int,
        hairColor: Int,
        accentColor: Int,
        lighting: SceneLighting,
        emotion: Emotion,
        mouthOpen: Float,
        isBlinking: Boolean,
        isSpeaking: Boolean,
        lookDir: Float,
        pose: HumanPose,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        val headRx = when (avatar) {
            AvatarStyle.HERO_GIRL -> 23.8f * scale
            AvatarStyle.ELDER -> 25.5f * scale
            else -> 24.8f * scale
        }
        val headRy = 29.5f * scale

        // Back Hair / Ears / Halo behind head
        when (avatar) {
            AvatarStyle.HERO_GIRL -> {
                fillPaint.shader = RadialGradient(
                    cx - 6f * scale, cy - 10f * scale, headRy * 1.9f,
                    MovieRigHelper.tintColor(hairColor, 1.38f),
                    MovieRigHelper.tintColor(hairColor, 0.52f),
                    Shader.TileMode.CLAMP,
                )
                val backHair = Path().apply {
                    moveTo(cx - headRx - 6f * scale, cy - 8f * scale)
                    cubicTo(
                        cx - headRx - 14f * scale, cy + 18f * scale,
                        cx - headRx - 10f * scale, cy + 44f * scale,
                        cx - headRx + 4f * scale, cy + 48f * scale,
                    )
                    lineTo(cx + headRx - 4f * scale, cy + 48f * scale)
                    cubicTo(
                        cx + headRx + 10f * scale, cy + 44f * scale,
                        cx + headRx + 14f * scale, cy + 18f * scale,
                        cx + headRx + 6f * scale, cy - 8f * scale,
                    )
                    arcTo(
                        RectF(cx - headRx - 6f * scale, cy - headRy - 9f * scale, cx + headRx + 6f * scale, cy + 8f * scale),
                        0f, -180f, false,
                    )
                    close()
                }
                canvas.drawPath(backHair, fillPaint)
                fillPaint.shader = null
            }
            AvatarStyle.CAT -> {
                fillPaint.color = skinColor
                val lEar = Path().apply {
                    moveTo(cx - 21f * scale, cy - 12f * scale)
                    lineTo(cx - 28f * scale, cy - 42f * scale)
                    lineTo(cx - 7f * scale, cy - 26f * scale)
                    close()
                }
                val rEar = Path().apply {
                    moveTo(cx + 21f * scale, cy - 12f * scale)
                    lineTo(cx + 28f * scale, cy - 42f * scale)
                    lineTo(cx + 7f * scale, cy - 26f * scale)
                    close()
                }
                canvas.drawPath(lEar, fillPaint)
                canvas.drawPath(rEar, fillPaint)
            }
            AvatarStyle.ROBOT -> {
                strokePaint.color = Color.parseColor("#94A3B8")
                strokePaint.strokeWidth = 3f * scale
                canvas.drawLine(cx, cy - headRy, cx, cy - headRy - 13f * scale, strokePaint)
                fillPaint.color = if (isSpeaking) Color.parseColor("#FF5E3A") else Color.parseColor("#2ED3C6")
                canvas.drawCircle(cx, cy - headRy - 14f * scale, 4.5f * scale, fillPaint)
            }
            AvatarStyle.STAR -> {
                fillPaint.shader = RadialGradient(
                    cx, cy, headRy + 16f * scale,
                    Color.argb(105, 255, 220, 100), Color.argb(0, 255, 220, 100), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx, cy, headRy + 16f * scale, fillPaint)
                fillPaint.shader = null
            }
            else -> Unit
        }

        // Anatomically proportioned 3D Human Ears
        if (avatar != AvatarStyle.ROBOT) {
            listOf(-1f, 1f).forEach { side ->
                val ex = cx + side * (headRx - 1f * scale)
                val earRect = RectF(ex - 4.4f * scale, cy - 4f * scale, ex + 4.4f * scale, cy + 9.2f * scale)
                fillPaint.color = MovieRigHelper.tintColor(skinColor, 0.88f)
                canvas.drawOval(earRect, fillPaint)
                fillPaint.color = MovieRigHelper.tintColor(skinColor, 0.62f)
                canvas.drawOval(RectF(ex - 1.9f * scale, cy - 1f * scale, ex + 1.9f * scale, cy + 5.5f * scale), fillPaint)
                if (avatar == AvatarStyle.HERO_GIRL) {
                    fillPaint.color = Color.parseColor("#FBBF24")
                    canvas.drawCircle(ex + side * 1f * scale, cy + 8.8f * scale, 2.3f * scale, fillPaint)
                }
            }
        }

        // Sculpted 3D Head Contour (cranium + cheekbones + jawline + chin)
        val facePath = if (avatar == AvatarStyle.ROBOT) {
            Path().apply {
                addRoundRect(
                    RectF(cx - headRx, cy - headRy * 0.94f, cx + headRx, cy + headRy * 0.92f),
                    13f * scale, 13f * scale, Path.Direction.CW,
                )
            }
        } else {
            val chinW = if (avatar == AvatarStyle.HERO_GIRL) 8f * scale else 10.8f * scale
            Path().apply {
                moveTo(cx, cy - headRy)
                cubicTo(
                    cx + headRx * 0.88f, cy - headRy,
                    cx + headRx * 1.05f, cy - headRy * 0.35f,
                    cx + headRx * 0.98f, cy + 2f * scale,
                )
                cubicTo(
                    cx + headRx * 0.92f, cy + headRy * 0.56f,
                    cx + chinW * 1.45f, cy + headRy * 0.95f,
                    cx, cy + headRy,
                )
                cubicTo(
                    cx - chinW * 1.45f, cy + headRy * 0.95f,
                    cx - headRx * 0.92f, cy + headRy * 0.56f,
                    cx - headRx * 0.98f, cy + 2f * scale,
                )
                cubicTo(
                    cx - headRx * 1.05f, cy - headRy * 0.35f,
                    cx - headRx * 0.88f, cy - headRy,
                    cx, cy - headRy,
                )
                close()
            }
        }

        // Multi-stop Pixar 3D subsurface face shader
        fillPaint.shader = RadialGradient(
            cx - headRx * 0.28f,
            cy - headRy * 0.28f,
            headRy * 1.48f,
            intArrayOf(
                MovieRigHelper.tintColor(skinColor, 1.24f),
                skinColor,
                MovieRigHelper.tintColor(skinColor, 0.68f),
            ),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(facePath, fillPaint)
        fillPaint.shader = null

        // Scene-matched 3D Rim Light along cheekbone/temple silhouette (Pixar signature!)
        strokePaint.color = MovieRigHelper.blendWithAlpha(lighting.rimColor, lighting.rimAlpha)
        strokePaint.strokeWidth = 2.4f * scale
        canvas.drawArc(
            RectF(cx - headRx + 1f * scale, cy - headRy + 3f * scale, cx + headRx - 1f * scale, cy + headRy * 0.72f),
            -42f, 84f, false, strokePaint,
        )

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.9f
            canvas.drawPath(facePath, strokePaint)
        }

        val eyeY = cy - 6.5f * scale
        val eyeOffset = 10.6f * scale

        if (avatar == AvatarStyle.ROBOT) {
            fillPaint.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(
                RectF(cx - headRx * 0.82f, cy - 14f * scale, cx + headRx * 0.82f, cy + 3f * scale),
                8f * scale, 8f * scale, fillPaint,
            )
        } else {
            // Soft 3D eye socket ambient occlusion behind eyes for real Pixar skull depth
            listOf(-1f, 1f).forEach { side ->
                val sx = cx + side * eyeOffset
                fillPaint.shader = RadialGradient(
                    sx, eyeY - 1f * scale, 10.5f * scale,
                    Color.argb(48, 28, 12, 8),
                    Color.argb(0, 28, 12, 8),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawOval(RectF(sx - 9.8f * scale, eyeY - 8.5f * scale, sx + 9.8f * scale, eyeY + 7.5f * scale), fillPaint)
            }

            // Warm cheek subsurface blush + smile lift
            val cheekAlpha = if (pose.laughBounce > 0.1f || emotion == Emotion.HAPPY) 64 else 44
            listOf(-1f, 1f).forEach { side ->
                val bx = cx + side * 13.8f * scale
                val by = cy + (if (pose.laughBounce > 0.1f) 4.2f else 6.0f) * scale
                fillPaint.shader = RadialGradient(
                    bx, by, 8.8f * scale,
                    Color.argb(cheekAlpha, 238, 92, 82),
                    Color.argb(0, 238, 92, 82),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(bx, by, 8.8f * scale, fillPaint)
            }
            fillPaint.shader = null

            // Sculpted Pixar 3D Nose with soft subsurface tip glow
            fillPaint.shader = LinearGradient(
                cx - 2f * scale, cy - 4f * scale,
                cx + 3f * scale, cy + 7.5f * scale,
                MovieRigHelper.tintColor(skinColor, 1.22f),
                MovieRigHelper.tintColor(skinColor, 0.80f),
                Shader.TileMode.CLAMP,
            )
            val noseBridge = Path().apply {
                moveTo(cx - 1.6f * scale, cy - 4f * scale)
                lineTo(cx + 1.6f * scale, cy - 4f * scale)
                quadTo(cx + 4.8f * scale, cy + 5.8f * scale, cx, cy + 7.4f * scale)
                quadTo(cx - 4.8f * scale, cy + 5.8f * scale, cx - 1.6f * scale, cy - 4f * scale)
                close()
            }
            canvas.drawPath(noseBridge, fillPaint)
            fillPaint.shader = RadialGradient(
                cx - 0.8f * scale, cy + 4.5f * scale, 4.5f * scale,
                Color.argb(50, 255, 130, 110),
                Color.argb(0, 255, 130, 110),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy + 4.8f * scale, 4.5f * scale, fillPaint)
            fillPaint.shader = null

            strokePaint.color = MovieRigHelper.tintColor(skinColor, 0.56f)
            strokePaint.strokeWidth = 1.4f * scale
            canvas.drawArc(
                RectF(cx - 4.4f * scale, cy + 4.6f * scale, cx + 4.4f * scale, cy + 8.8f * scale),
                15f, 150f, false, strokePaint,
            )
        }

        // Front 3D Hair Crown with rim highlight
        drawHumanHairCrown(canvas, avatar, cx, cy, headRx, headRy, scale, hairColor, accentColor, lighting, lookDir, toonOutline, outlineColor, outlineW)

        // Almond-Shaped Expressive 3D Eyes with Wrapping Eyelids & Asymmetric Comedy Brows
        drawExpressiveHumanEyes(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            eyeY = eyeY,
            eyeOffset = eyeOffset,
            scale = scale,
            skinColor = skinColor,
            hairColor = hairColor,
            emotion = emotion,
            isBlinking = isBlinking,
            pose = pose,
        )

        if (pose.showTears) {
            fillPaint.shader = LinearGradient(
                cx, eyeY + 4f * scale, cx, eyeY + 18f * scale,
                Color.argb(225, 125, 211, 252), Color.argb(130, 56, 189, 248), Shader.TileMode.CLAMP,
            )
            canvas.drawOval(RectF(cx - eyeOffset - 3.2f * scale, eyeY + 4f * scale, cx - eyeOffset, eyeY + 13.5f * scale), fillPaint)
            canvas.drawOval(RectF(cx + eyeOffset, eyeY + 4f * scale, cx + eyeOffset + 3.2f * scale, eyeY + 13.5f * scale), fillPaint)
            fillPaint.shader = null
        }

        if (pose.showShockLines) {
            strokePaint.color = Color.parseColor("#FACC15")
            strokePaint.strokeWidth = 2.3f * scale
            canvas.drawLine(cx - headRx - 5f * scale, cy - headRy * 0.7f, cx - headRx - 14f * scale, cy - headRy * 0.95f, strokePaint)
            canvas.drawLine(cx - headRx - 7f * scale, cy - headRy * 0.3f, cx - headRx - 16f * scale, cy - headRy * 0.35f, strokePaint)
            canvas.drawLine(cx + headRx + 5f * scale, cy - headRy * 0.7f, cx + headRx + 14f * scale, cy - headRy * 0.95f, strokePaint)
            canvas.drawLine(cx + headRx + 7f * scale, cy - headRy * 0.3f, cx + headRx + 16f * scale, cy - headRy * 0.35f, strokePaint)
        }

        if (avatar == AvatarStyle.ELDER) {
            strokePaint.color = Color.parseColor("#D97706")
            strokePaint.strokeWidth = 1.8f * scale
            canvas.drawRoundRect(
                RectF(cx - eyeOffset - 7.5f * scale, eyeY - 5.2f * scale, cx - eyeOffset + 7.5f * scale, eyeY + 5.5f * scale),
                4f * scale, 4f * scale, strokePaint,
            )
            canvas.drawRoundRect(
                RectF(cx + eyeOffset - 7.5f * scale, eyeY - 5.2f * scale, cx + eyeOffset + 7.5f * scale, eyeY + 5.5f * scale),
                4f * scale, 4f * scale, strokePaint,
            )
            canvas.drawLine(cx - eyeOffset + 7.5f * scale, eyeY - 0.5f * scale, cx + eyeOffset - 7.5f * scale, eyeY - 0.5f * scale, strokePaint)
        }

        if (avatar == AvatarStyle.CAT) {
            strokePaint.color = Color.parseColor("#5C4033")
            strokePaint.strokeWidth = 1.4f * scale
            canvas.drawLine(cx - 10f * scale, cy + 5f * scale, cx - 23f * scale, cy + 3f * scale, strokePaint)
            canvas.drawLine(cx - 10f * scale, cy + 8f * scale, cx - 23f * scale, cy + 10f * scale, strokePaint)
            canvas.drawLine(cx + 10f * scale, cy + 5f * scale, cx + 23f * scale, cy + 3f * scale, strokePaint)
            canvas.drawLine(cx + 10f * scale, cy + 8f * scale, cx + 23f * scale, cy + 10f * scale, strokePaint)
        }

        drawNaturalHumanMouth(
            canvas = canvas,
            cx = cx,
            mouthY = cy + 16.5f * scale,
            scale = scale,
            avatar = avatar,
            skinColor = skinColor,
            emotion = emotion,
            mouthOpen = mouthOpen,
            laughBounce = pose.laughBounce,
        )
    }

    private fun drawHumanHairCrown(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        headRx: Float,
        headRy: Float,
        scale: Float,
        hairColor: Int,
        accentColor: Int,
        lighting: SceneLighting,
        lookDir: Float,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                fillPaint.shader = RadialGradient(
                    cx - 6f * scale, cy - headRy * 0.72f, headRy * 1.25f,
                    MovieRigHelper.tintColor(hairColor, 1.48f),
                    hairColor,
                    Shader.TileMode.CLAMP,
                )
                val hairTop = Path().apply {
                    moveTo(cx - headRx + 1f * scale, cy - 9f * scale)
                    cubicTo(
                        cx - headRx - 2f * scale, cy - headRy * 0.92f,
                        cx - 10f * scale, cy - headRy - 9f * scale,
                        cx + 2f * scale, cy - headRy - 8f * scale,
                    )
                    cubicTo(
                        cx + 16f * scale, cy - headRy - 9f * scale,
                        cx + headRx + 2f * scale, cy - headRy * 0.85f,
                        cx + headRx - 1f * scale, cy - 9f * scale,
                    )
                    quadTo(cx + 14f * scale, cy - 22f * scale, cx, cy - 20f * scale)
                    quadTo(cx - 14f * scale, cy - 22f * scale, cx - headRx + 1f * scale, cy - 9f * scale)
                    close()
                }
                canvas.drawPath(hairTop, fillPaint)
                fillPaint.shader = null
                fillPaint.color = MovieRigHelper.tintColor(hairColor, 1.22f)
                for (i in -2..2) {
                    val curlX = cx + i * 7.5f * scale
                    val curlY = cy - headRy - 2.5f * scale + abs(i) * 1.6f * scale
                    canvas.drawCircle(curlX, curlY, 5.2f * scale, fillPaint)
                }
                // Warm Pixar rim highlight on hair crown
                strokePaint.color = MovieRigHelper.blendWithAlpha(lighting.rimColor, 165)
                strokePaint.strokeWidth = 2.2f * scale
                canvas.drawArc(
                    RectF(cx - headRx, cy - headRy - 8f * scale, cx + headRx, cy),
                    -100f, 82f, false, strokePaint,
                )
                if (toonOutline) {
                    strokePaint.color = outlineColor
                    strokePaint.strokeWidth = outlineW * 0.75f
                    canvas.drawPath(hairTop, strokePaint)
                }
            }

            AvatarStyle.HERO_GIRL -> {
                fillPaint.shader = RadialGradient(
                    cx - 7f * scale, cy - headRy * 0.65f, headRy * 1.2f,
                    MovieRigHelper.tintColor(hairColor, 1.50f),
                    MovieRigHelper.tintColor(hairColor, 0.62f),
                    Shader.TileMode.CLAMP,
                )
                val frontSweep = Path().apply {
                    moveTo(cx - headRx - 2f * scale, cy - 4f * scale)
                    cubicTo(
                        cx - headRx - 3f * scale, cy - headRy - 6f * scale,
                        cx + headRx + 3f * scale, cy - headRy - 6f * scale,
                        cx + headRx + 2f * scale, cy - 4f * scale,
                    )
                    cubicTo(
                        cx + headRx * 0.7f, cy - 18f * scale,
                        cx + 6f * scale, cy - 22f * scale,
                        cx + lookDir * 2f * scale, cy - 19f * scale,
                    )
                    cubicTo(
                        cx - 8f * scale, cy - 22f * scale,
                        cx - headRx * 0.7f, cy - 16f * scale,
                        cx - headRx - 2f * scale, cy - 4f * scale,
                    )
                    close()
                }
                canvas.drawPath(frontSweep, fillPaint)
                fillPaint.shader = null

                strokePaint.color = MovieRigHelper.blendWithAlpha(lighting.rimColor, 145)
                strokePaint.strokeWidth = 2.4f * scale
                canvas.drawArc(
                    RectF(cx - 16f * scale, cy - headRy + 3f * scale, cx + headRx, cy - 4f * scale),
                    240f, 105f, false, strokePaint,
                )
                fillPaint.color = accentColor
                canvas.drawRoundRect(
                    RectF(cx + 12f * scale, cy - 21f * scale, cx + 20f * scale, cy - 17.5f * scale),
                    2f * scale, 2f * scale, fillPaint,
                )
            }

            AvatarStyle.ELDER -> {
                fillPaint.shader = LinearGradient(
                    cx - headRx, cy - headRy, cx + headRx, cy,
                    Color.parseColor("#F1F5F9"), Color.parseColor("#94A3B8"), Shader.TileMode.CLAMP,
                )
                val elderHair = Path().apply {
                    moveTo(cx - headRx + 1f * scale, cy - 8f * scale)
                    arcTo(
                        RectF(cx - headRx - 1f * scale, cy - headRy - 3f * scale, cx + headRx + 1f * scale, cy - 4f * scale),
                        180f, 180f, false,
                    )
                    quadTo(cx, cy - 21f * scale, cx - headRx + 1f * scale, cy - 8f * scale)
                    close()
                }
                canvas.drawPath(elderHair, fillPaint)

                val beard = Path().apply {
                    moveTo(cx - headRx * 0.78f, cy + 8f * scale)
                    cubicTo(
                        cx - headRx * 0.72f, cy + headRy * 0.96f,
                        cx + headRx * 0.72f, cy + headRy * 0.96f,
                        cx + headRx * 0.78f, cy + 8f * scale,
                    )
                    quadTo(cx, cy + 28f * scale, cx - headRx * 0.78f, cy + 8f * scale)
                    close()
                }
                canvas.drawPath(beard, fillPaint)
                fillPaint.shader = null
            }

            else -> Unit
        }
    }

    private fun drawExpressiveHumanEyes(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        eyeY: Float,
        eyeOffset: Float,
        scale: Float,
        skinColor: Int,
        hairColor: Int,
        emotion: Emotion,
        isBlinking: Boolean,
        pose: HumanPose,
    ) {
        val eyeW = 6.8f * scale
        val eyeH = when {
            emotion == Emotion.SURPRISED || pose.showShockLines -> 7.1f * scale
            else -> (5.6f * scale) * (1f - pose.eyeSquint * 0.48f).coerceIn(0.45f, 1f)
        }

        if (isBlinking || pose.eyeSquint > 0.74f) {
            strokePaint.color = Color.parseColor("#1E1418")
            strokePaint.strokeWidth = 2.2f * scale
            val sweepDir = if (pose.eyeSquint > 0.6f) 180f else 10f
            val sweepY = if (pose.eyeSquint > 0.6f) eyeY - 1f * scale else eyeY
            canvas.drawArc(
                RectF(cx - eyeOffset - eyeW, sweepY - 3f * scale, cx - eyeOffset + eyeW, sweepY + 4f * scale),
                sweepDir, 160f, false, strokePaint,
            )
            canvas.drawArc(
                RectF(cx + eyeOffset - eyeW, sweepY - 3f * scale, cx + eyeOffset + eyeW, sweepY + 4f * scale),
                sweepDir, 160f, false, strokePaint,
            )
        } else {
            val irisColor = when (avatar) {
                AvatarStyle.ROBOT -> Color.parseColor("#2ED3C6")
                AvatarStyle.CAT -> Color.parseColor("#16A34A")
                else -> Color.parseColor("#3B2314")
            }

            listOf(-1f, 1f).forEach { side ->
                val ex = cx + side * eyeOffset
                val eyeRect = RectF(ex - eyeW, eyeY - eyeH, ex + eyeW, eyeY + eyeH)

                if (avatar != AvatarStyle.ROBOT) {
                    fillPaint.shader = LinearGradient(
                        ex, eyeY - eyeH, ex, eyeY + eyeH,
                        Color.parseColor("#D6DEE8"), Color.parseColor("#FFFFFF"), Shader.TileMode.CLAMP,
                    )
                    canvas.drawOval(eyeRect, fillPaint)
                    fillPaint.shader = null
                }

                val shiftX = pose.eyeLookX.coerceIn(-1f, 1f) * 1.9f * scale
                val shiftY = pose.eyeLookY.coerceIn(-1f, 1f) * 1.4f * scale
                val irisR = (3.9f * scale).coerceAtMost(eyeH * 0.92f)

                fillPaint.shader = RadialGradient(
                    ex + shiftX, eyeY + shiftY + 0.8f * scale, irisR,
                    MovieRigHelper.tintColor(irisColor, 1.42f),
                    MovieRigHelper.tintColor(irisColor, 0.52f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(ex + shiftX, eyeY + shiftY, irisR, fillPaint)
                fillPaint.shader = null

                fillPaint.color = Color.parseColor("#0B0910")
                canvas.drawCircle(ex + shiftX, eyeY + shiftY, irisR * 0.54f, fillPaint)

                // Twin crisp Pixar specular catchlights
                fillPaint.color = Color.WHITE
                canvas.drawCircle(ex + shiftX - 1.3f * scale, eyeY + shiftY - 1.3f * scale, 1.35f * scale, fillPaint)
                canvas.drawCircle(ex + shiftX + 1.1f * scale, eyeY + shiftY + 1.1f * scale, 0.7f * scale, fillPaint)

                // Expressive upper/lower eyelids
                if (avatar != AvatarStyle.ROBOT) {
                    if (emotion == Emotion.SAD || pose.showTears || pose.asymmetricBrow > 0.5f) {
                        fillPaint.color = MovieRigHelper.tintColor(skinColor, 0.92f)
                        canvas.drawArc(eyeRect, 190f, 160f, true, fillPaint)
                    }
                    if (pose.eyeSquint in 0.25f..0.74f) {
                        fillPaint.color = skinColor
                        canvas.drawArc(eyeRect, 15f, 150f, true, fillPaint)
                    }
                    strokePaint.color = Color.parseColor("#1D1214")
                    strokePaint.strokeWidth = if (avatar == AvatarStyle.HERO_GIRL) 2.2f * scale else 1.7f * scale
                    canvas.drawArc(eyeRect, 190f, 160f, false, strokePaint)
                }
            }
        }

        // Organic Sculpted Comedy Eyebrows (including DreamWorks/Pixar asymmetric raise!)
        if (avatar != AvatarStyle.ROBOT) {
            strokePaint.color = if (avatar == AvatarStyle.ELDER) Color.parseColor("#CBD5E1") else hairColor
            strokePaint.strokeWidth = if (avatar == AvatarStyle.HERO_GIRL) 2.1f * scale else 2.7f * scale
            val browY = eyeY - 9.4f * scale
            when {
                emotion == Emotion.ANGRY -> {
                    canvas.drawLine(cx - eyeOffset - 6f * scale, browY - 2f * scale, cx - eyeOffset + 5.5f * scale, browY + 2.8f * scale, strokePaint)
                    canvas.drawLine(cx + eyeOffset - 5.5f * scale, browY + 2.8f * scale, cx + eyeOffset + 6f * scale, browY - 2f * scale, strokePaint)
                }
                emotion == Emotion.SAD -> {
                    canvas.drawLine(cx - eyeOffset - 6f * scale, browY + 2.6f * scale, cx - eyeOffset + 5.5f * scale, browY - 2.2f * scale, strokePaint)
                    canvas.drawLine(cx + eyeOffset - 5.5f * scale, browY - 2.2f * scale, cx + eyeOffset + 6f * scale, browY + 2.6f * scale, strokePaint)
                }
                emotion == Emotion.SURPRISED || emotion == Emotion.EXCITED -> {
                    canvas.drawArc(RectF(cx - eyeOffset - 6.5f * scale, browY - 5.2f * scale, cx - eyeOffset + 6.5f * scale, browY + 1f * scale), 195f, 150f, false, strokePaint)
                    canvas.drawArc(RectF(cx + eyeOffset - 6.5f * scale, browY - 5.2f * scale, cx + eyeOffset + 6.5f * scale, browY + 1f * scale), 195f, 150f, false, strokePaint)
                }
                pose.asymmetricBrow > 0.2f -> {
                    val lift = pose.asymmetricBrow * 3.8f * scale
                    canvas.drawArc(RectF(cx - eyeOffset - 6.5f * scale, browY - 1f * scale, cx - eyeOffset + 6.5f * scale, browY + 3f * scale), 195f, 150f, false, strokePaint)
                    canvas.drawArc(RectF(cx + eyeOffset - 6.5f * scale, browY - 3f * scale - lift, cx + eyeOffset + 6.5f * scale, browY + 1f * scale - lift), 195f, 150f, false, strokePaint)
                }
                else -> {
                    canvas.drawArc(RectF(cx - eyeOffset - 6.5f * scale, browY - 2f * scale, cx - eyeOffset + 6.5f * scale, browY + 3f * scale), 195f, 150f, false, strokePaint)
                    canvas.drawArc(RectF(cx + eyeOffset - 6.5f * scale, browY - 2f * scale, cx + eyeOffset + 6.5f * scale, browY + 3f * scale), 195f, 150f, false, strokePaint)
                }
            }
        }
    }

    private fun drawNaturalHumanMouth(
        canvas: Canvas,
        cx: Float,
        mouthY: Float,
        scale: Float,
        avatar: AvatarStyle,
        skinColor: Int,
        emotion: Emotion,
        mouthOpen: Float,
        laughBounce: Float,
    ) {
        val openAmount = max(mouthOpen, if (laughBounce > 0.1f) 0.55f + laughBounce * 0.45f else 0f).coerceIn(0f, 1f)
        val lipTone = when (avatar) {
            AvatarStyle.HERO_GIRL -> Color.parseColor("#9E444D")
            AvatarStyle.ROBOT -> Color.parseColor("#2ED3C6")
            else -> MovieRigHelper.tintColor(skinColor, 0.56f)
        }

        if (openAmount > 0.08f) {
            val rx = (6.8f + openAmount * 3.8f) * scale
            val ry = (2.2f + openAmount * 5.6f) * scale
            val mouthOval = RectF(cx - rx, mouthY - ry, cx + rx, mouthY + ry)

            fillPaint.color = Color.parseColor("#470F1C")
            canvas.drawOval(mouthOval, fillPaint)

            if (openAmount > 0.22f) {
                fillPaint.color = Color.parseColor("#FFFDF9")
                canvas.drawArc(
                    RectF(cx - rx * 0.78f, mouthY - ry * 0.92f, cx + rx * 0.78f, mouthY - ry * 0.06f),
                    180f, 180f, true, fillPaint,
                )
            }
            if (openAmount > 0.35f) {
                fillPaint.color = Color.parseColor("#E06D7E")
                canvas.drawOval(
                    RectF(cx - rx * 0.55f, mouthY + ry * 0.08f, cx + rx * 0.55f, mouthY + ry * 0.88f),
                    fillPaint,
                )
            }
            strokePaint.color = lipTone
            strokePaint.strokeWidth = 1.8f * scale
            canvas.drawOval(mouthOval, strokePaint)
        } else {
            strokePaint.color = lipTone
            strokePaint.strokeWidth = if (avatar == AvatarStyle.HERO_GIRL) 2.2f * scale else 1.8f * scale
            when (emotion) {
                Emotion.HAPPY, Emotion.EXCITED -> {
                    fillPaint.color = Color.parseColor("#FFFDF9")
                    canvas.drawArc(
                        RectF(cx - 8f * scale, mouthY - 3.5f * scale, cx + 8f * scale, mouthY + 4.5f * scale),
                        8f, 164f, true, fillPaint,
                    )
                    canvas.drawArc(
                        RectF(cx - 8.5f * scale, mouthY - 4f * scale, cx + 8.5f * scale, mouthY + 4.5f * scale),
                        8f, 164f, false, strokePaint,
                    )
                }
                Emotion.SAD, Emotion.ANGRY -> {
                    canvas.drawArc(
                        RectF(cx - 7.5f * scale, mouthY, cx + 7.5f * scale, mouthY + 7.5f * scale),
                        195f, 150f, false, strokePaint,
                    )
                }
                Emotion.SURPRISED -> {
                    fillPaint.color = Color.parseColor("#470F1C")
                    canvas.drawOval(RectF(cx - 3.8f * scale, mouthY - 3f * scale, cx + 3.8f * scale, mouthY + 4.5f * scale), fillPaint)
                    canvas.drawOval(RectF(cx - 3.8f * scale, mouthY - 3f * scale, cx + 3.8f * scale, mouthY + 4.5f * scale), strokePaint)
                }
                else -> {
                    val cupidsBow = Path().apply {
                        moveTo(cx - 7.2f * scale, mouthY + 0.5f * scale)
                        quadTo(cx - 3f * scale, mouthY - 1.5f * scale, cx, mouthY - 0.5f * scale)
                        quadTo(cx + 3f * scale, mouthY - 1.5f * scale, cx + 7.2f * scale, mouthY + 0.5f * scale)
                    }
                    canvas.drawPath(cupidsBow, strokePaint)
                }
            }
        }
    }
}
