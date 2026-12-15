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
import com.example.data.model.StageTheme
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal object MoviePropRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun drawGroundedFloorShadows(
        canvas: Canvas,
        cx: Float,
        groundY: Float,
        lFootX: Float,
        rFootX: Float,
        hopLiftY: Float,
        scale: Float,
        isSpeaking: Boolean,
    ) {
        val airFactor = (1f - hopLiftY / (90f * scale)).coerceIn(0.45f, 1f)
        val castW = 46f * scale * airFactor
        val castH = 12f * scale * airFactor
        fillPaint.shader = RadialGradient(
            cx + 4f * scale,
            groundY + 2f * scale,
            castW,
            Color.argb(((if (isSpeaking) 122 else 85) * airFactor).toInt(), 8, 6, 18),
            Color.argb(0, 8, 6, 18),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(
            RectF(cx - castW + 4f * scale, groundY - castH * 0.6f, cx + castW + 4f * scale, groundY + castH),
            fillPaint,
        )

        val aoAlpha = (155 * airFactor * airFactor).toInt()
        val aoRx = 14f * scale * airFactor
        val aoRy = 4.6f * scale * airFactor
        listOf(lFootX, rFootX).forEach { footX ->
            fillPaint.shader = RadialGradient(
                footX,
                groundY + 0.5f * scale,
                aoRx,
                Color.argb(aoAlpha, 4, 4, 12),
                Color.argb(0, 4, 4, 12),
                Shader.TileMode.CLAMP,
            )
            canvas.drawOval(
                RectF(footX - aoRx, groundY - aoRy * 0.7f, footX + aoRx, groundY + aoRy),
                fillPaint,
            )
        }
        fillPaint.shader = null
    }

    fun drawArticulatedLeg(
        canvas: Canvas,
        hip: Point2D,
        knee: Point2D,
        ankle: Point2D,
        scale: Float,
        pantColor: Int,
        shoeColor: Int,
        faceRight: Boolean,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        drawTaperedLimbSegment(canvas, hip, knee, 9.5f * scale, 7.4f * scale, pantColor, toonOutline, outlineColor, outlineW)
        drawTaperedLimbSegment(canvas, knee, ankle, 7.3f * scale, 5.6f * scale, pantColor, toonOutline, outlineColor, outlineW)

        fillPaint.color = MovieRigHelper.tintColor(pantColor, 0.72f)
        canvas.drawRoundRect(
            RectF(ankle.x - 6.2f * scale, ankle.y - 3f * scale, ankle.x + 6.2f * scale, ankle.y + 2f * scale),
            2.5f * scale, 2.5f * scale, fillPaint,
        )

        val dir = if (faceRight) 1f else -1f
        val shoeTop = ankle.y - 1f * scale
        val shoeBottom = ankle.y + 9.5f * scale
        val heelX = ankle.x - dir * 7.5f * scale
        val toeX = ankle.x + dir * 15f * scale
        val leftX = minOf(heelX, toeX)
        val rightX = maxOf(heelX, toeX)

        val upperRect = RectF(leftX, shoeTop, rightX, shoeBottom - 2f * scale)
        fillPaint.shader = LinearGradient(
            leftX, shoeTop, rightX, shoeBottom,
            MovieRigHelper.tintColor(shoeColor, 1.20f),
            MovieRigHelper.tintColor(shoeColor, 0.70f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(upperRect, 5.5f * scale, 5.5f * scale, fillPaint)
        fillPaint.shader = null
        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.85f
            canvas.drawRoundRect(upperRect, 5.5f * scale, 5.5f * scale, strokePaint)
        }

        val soleRect = RectF(leftX - 0.8f * scale, shoeBottom - 4f * scale, rightX + 0.8f * scale, shoeBottom)
        fillPaint.color = Color.parseColor("#F1F5F9")
        canvas.drawRoundRect(soleRect, 2.2f * scale, 2.2f * scale, fillPaint)
        fillPaint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(
            RectF(soleRect.left, shoeBottom - 1.4f * scale, soleRect.right, shoeBottom),
            1f * scale, 1f * scale, fillPaint,
        )
    }

    fun drawArticulatedArm(
        canvas: Canvas,
        shoulder: Point2D,
        shoulderDeg: Float,
        elbowDeg: Float,
        scale: Float,
        sleeveColor: Int,
        skinColor: Int,
        lighting: SceneLighting,
        handPose: HandPose,
        prop: StageProp,
        tSec: Float,
        isLeft: Boolean,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        val upperArmLen = 28f * scale
        val forearmLen = 25f * scale

        val upperRad = Math.toRadians(shoulderDeg.toDouble())
        val elbow = Point2D(
            shoulder.x + sin(upperRad).toFloat() * upperArmLen,
            shoulder.y + cos(upperRad).toFloat() * upperArmLen,
        )
        val forearmDeg = shoulderDeg + elbowDeg
        val foreRad = Math.toRadians(forearmDeg.toDouble())
        val wrist = Point2D(
            elbow.x + sin(foreRad).toFloat() * forearmLen,
            elbow.y + cos(foreRad).toFloat() * forearmLen,
        )

        drawTaperedLimbSegment(canvas, shoulder, elbow, 8.0f * scale, 6.4f * scale, sleeveColor, toonOutline, outlineColor, outlineW)

        // Subtle scene-matched rim highlight on outer upper arm
        strokePaint.color = MovieRigHelper.blendWithAlpha(lighting.rimColor, 125)
        strokePaint.strokeWidth = 1.6f * scale
        val rimShiftX = if (isLeft) -5.5f * scale else 5.5f * scale
        canvas.drawLine(shoulder.x + rimShiftX, shoulder.y, elbow.x + rimShiftX * 0.7f, elbow.y, strokePaint)

        val cuffPoint = Point2D(
            elbow.x + (wrist.x - elbow.x) * 0.34f,
            elbow.y + (wrist.y - elbow.y) * 0.34f,
        )
        drawTaperedLimbSegment(canvas, elbow, cuffPoint, 6.4f * scale, 5.9f * scale, MovieRigHelper.tintColor(sleeveColor, 0.94f), toonOutline, outlineColor, outlineW)
        drawTaperedLimbSegment(canvas, cuffPoint, wrist, 5.4f * scale, 4.2f * scale, skinColor, toonOutline, outlineColor, outlineW)

        drawSculptedHandAndProp(
            canvas = canvas,
            wrist = wrist,
            forearmDeg = forearmDeg,
            handPose = handPose,
            prop = prop,
            tSec = tSec,
            isLeft = isLeft,
            scale = scale,
            skinColor = skinColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
    }

    private fun drawSculptedHandAndProp(
        canvas: Canvas,
        wrist: Point2D,
        forearmDeg: Float,
        handPose: HandPose,
        prop: StageProp,
        tSec: Float,
        isLeft: Boolean,
        scale: Float,
        skinColor: Int,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        val side = if (isLeft) -1f else 1f
        canvas.save()
        canvas.translate(wrist.x, wrist.y)
        canvas.rotate(-forearmDeg)

        fillPaint.shader = RadialGradient(
            -1.5f * scale, 3f * scale, 10f * scale,
            MovieRigHelper.tintColor(skinColor, 1.14f),
            MovieRigHelper.tintColor(skinColor, 0.78f),
            Shader.TileMode.CLAMP,
        )

        when (handPose) {
            HandPose.POINTING -> {
                canvas.drawRoundRect(RectF(-4.8f * scale, -1f * scale, 4.8f * scale, 8.5f * scale), 3.6f * scale, 3.6f * scale, fillPaint)
                canvas.drawRoundRect(RectF(-2.2f * scale, 6f * scale, 1.8f * scale, 17f * scale), 1.8f * scale, 1.8f * scale, fillPaint)
                canvas.drawRoundRect(RectF(side * 2.5f * scale - 2f * scale, 1.5f * scale, side * 2.5f * scale + 2.5f * scale, 7.5f * scale), 1.8f * scale, 1.8f * scale, fillPaint)
            }
            HandPose.WAVE_PALM, HandPose.OPEN_PALM, HandPose.FACE_SHOCK -> {
                canvas.drawRoundRect(RectF(-5.2f * scale, -1f * scale, 5.2f * scale, 8.2f * scale), 4f * scale, 4f * scale, fillPaint)
                for (i in 0..3) {
                    val fx = (-3.6f + i * 2.4f) * scale
                    val fLen = if (i == 1 || i == 2) 14.5f * scale else 12.2f * scale
                    canvas.drawRoundRect(RectF(fx - 1.15f * scale, 5.5f * scale, fx + 1.15f * scale, fLen), 1.15f * scale, 1.15f * scale, fillPaint)
                }
                canvas.save()
                canvas.rotate(side * 34f, side * 4.5f * scale, 2.5f * scale)
                canvas.drawRoundRect(RectF(side * 4.5f * scale - 1.3f * scale, 1.5f * scale, side * 4.5f * scale + 1.3f * scale, 8.8f * scale), 1.3f * scale, 1.3f * scale, fillPaint)
                canvas.restore()
            }
            HandPose.CHIN_THINK -> {
                canvas.drawRoundRect(RectF(-4.6f * scale, -1f * scale, 4.6f * scale, 8.5f * scale), 3.8f * scale, 3.8f * scale, fillPaint)
                canvas.drawRoundRect(RectF(-2.5f * scale, 5.5f * scale, 0.5f * scale, 14f * scale), 1.4f * scale, 1.4f * scale, fillPaint)
                canvas.drawRoundRect(RectF(side * 3.5f * scale - 1.5f * scale, 2f * scale, side * 3.5f * scale + 1.5f * scale, 10.5f * scale), 1.4f * scale, 1.4f * scale, fillPaint)
            }
            HandPose.FIST, HandPose.HOLD_PROP -> {
                canvas.drawRoundRect(RectF(-5.5f * scale, -0.5f * scale, 5.5f * scale, 9.5f * scale), 4.2f * scale, 4.2f * scale, fillPaint)
            }
            HandPose.RELAXED -> {
                canvas.drawRoundRect(RectF(-4.6f * scale, -1f * scale, 4.6f * scale, 8.2f * scale), 3.6f * scale, 3.6f * scale, fillPaint)
                for (i in 0..2) {
                    val fx = (-2.6f + i * 2.6f) * scale
                    canvas.drawRoundRect(RectF(fx - 1.2f * scale, 5.5f * scale, fx + 1.2f * scale, 12.2f * scale), 1.2f * scale, 1.2f * scale, fillPaint)
                }
            }
        }
        fillPaint.shader = null
        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.7f
            canvas.drawOval(RectF(-4.8f * scale, 0f, 4.8f * scale, 9.2f * scale), strokePaint)
        }

        // Draw vivid 3D prop held naturally in hand!
        if (!isLeft && handPose == HandPose.HOLD_PROP && prop != StageProp.NONE) {
            draw3DHeldProp(canvas, prop, tSec, scale)
        }
        canvas.restore()
    }

    private fun draw3DHeldProp(
        canvas: Canvas,
        prop: StageProp,
        tSec: Float,
        scale: Float,
    ) {
        when (prop) {
            StageProp.GOLD_COIN -> {
                val spinWidth = (0.55f + 0.45f * kotlin.math.abs(cos(tSec * 2.4f))) * 8.5f * scale
                val cy = 11f * scale
                // Soft golden glow around coin
                fillPaint.shader = RadialGradient(
                    0f, cy, 15f * scale,
                    Color.argb(95, 255, 215, 64), Color.argb(0, 255, 215, 64), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(0f, cy, 15f * scale, fillPaint)
                // 3D rim + gleaming coin face
                fillPaint.shader = LinearGradient(
                    -spinWidth, cy - 8f * scale, spinWidth, cy + 8f * scale,
                    Color.parseColor("#FEF08A"), Color.parseColor("#D97706"), Shader.TileMode.CLAMP,
                )
                canvas.drawOval(RectF(-spinWidth, cy - 8.5f * scale, spinWidth, cy + 8.5f * scale), fillPaint)
                fillPaint.shader = null
                strokePaint.color = Color.parseColor("#92400E")
                strokePaint.strokeWidth = 1.4f * scale
                canvas.drawOval(RectF(-spinWidth, cy - 8.5f * scale, spinWidth, cy + 8.5f * scale), strokePaint)
            }
            StageProp.PHONE -> {
                val r = RectF(-6.5f * scale, 4f * scale, 6.5f * scale, 22f * scale)
                fillPaint.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(r, 2.5f * scale, 2.5f * scale, fillPaint)
                fillPaint.shader = LinearGradient(
                    r.left, r.top, r.right, r.bottom,
                    Color.parseColor("#38BDF8"), Color.parseColor("#818CF8"), Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(RectF(r.left + 1.4f * scale, r.top + 1.8f * scale, r.right - 1.4f * scale, r.bottom - 1.8f * scale), 1.6f * scale, 1.6f * scale, fillPaint)
                fillPaint.shader = null
            }
            StageProp.MUG -> {
                val mug = RectF(-6f * scale, 5f * scale, 6f * scale, 17f * scale)
                fillPaint.shader = LinearGradient(
                    mug.left, mug.top, mug.right, mug.bottom,
                    Color.parseColor("#FFFBEB"), Color.parseColor("#D6D3D1"), Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(mug, 2.4f * scale, 2.4f * scale, fillPaint)
                fillPaint.shader = null
                strokePaint.color = Color.parseColor("#E7E5E4")
                strokePaint.strokeWidth = 2f * scale
                canvas.drawArc(RectF(4f * scale, 7f * scale, 9.5f * scale, 14.5f * scale), -90f, 180f, false, strokePaint)
                // Animated curling steam
                val steamShift = sin(tSec * 3.5f) * 2.2f * scale
                strokePaint.color = Color.argb(145, 255, 255, 255)
                strokePaint.strokeWidth = 1.6f * scale
                canvas.drawLine(-2f * scale, 4f * scale, -2f * scale + steamShift, -4f * scale, strokePaint)
                canvas.drawLine(2f * scale, 3f * scale, 2f * scale - steamShift, -5f * scale, strokePaint)
            }
            StageProp.MEDICAL_CLIPBOARD -> {
                val board = RectF(-9.5f * scale, 3f * scale, 9.5f * scale, 24f * scale)
                fillPaint.color = Color.parseColor("#334155")
                canvas.drawRoundRect(board, 2.5f * scale, 2.5f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#F8FAFC")
                canvas.drawRoundRect(RectF(board.left + 2f * scale, board.top + 3.5f * scale, board.right - 2f * scale, board.bottom - 2f * scale), 1.5f * scale, 1.5f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#EF4444")
                canvas.drawRect(-1.2f * scale, 9f * scale, 1.2f * scale, 15f * scale, fillPaint)
                canvas.drawRect(-3f * scale, 10.8f * scale, 3f * scale, 13.2f * scale, fillPaint)
            }
            StageProp.KEY -> {
                fillPaint.shader = LinearGradient(-4f * scale, 6f * scale, 4f * scale, 22f * scale, Color.parseColor("#FDE047"), Color.parseColor("#CA8A04"), Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, 8.5f * scale, 4.2f * scale, fillPaint)
                canvas.drawRoundRect(RectF(-1.4f * scale, 11f * scale, 1.4f * scale, 22f * scale), 1f * scale, 1f * scale, fillPaint)
                canvas.drawRect(1.2f * scale, 17f * scale, 4.2f * scale, 19f * scale, fillPaint)
                canvas.drawRect(1.2f * scale, 20f * scale, 3.6f * scale, 21.8f * scale, fillPaint)
                fillPaint.shader = null
            }
            StageProp.BOOK -> {
                val book = RectF(-8.5f * scale, 4f * scale, 8.5f * scale, 22f * scale)
                fillPaint.color = Color.parseColor("#1D4ED8")
                canvas.drawRoundRect(book, 2f * scale, 2f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#FEF3C7")
                canvas.drawRect(book.right - 2.6f * scale, book.top + 1.5f * scale, book.right - 0.6f * scale, book.bottom - 1.5f * scale, fillPaint)
            }
            StageProp.NONE -> Unit
        }
    }

    private fun drawTaperedLimbSegment(
        canvas: Canvas,
        start: Point2D,
        end: Point2D,
        rStart: Float,
        rEnd: Float,
        baseColor: Int,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len

        val path = Path().apply {
            moveTo(start.x + nx * rStart, start.y + ny * rStart)
            lineTo(end.x + nx * rEnd, end.y + ny * rEnd)
            lineTo(end.x - nx * rEnd, end.y - ny * rEnd)
            lineTo(start.x - nx * rStart, start.y - ny * rStart)
            close()
        }

        fillPaint.shader = LinearGradient(
            start.x + nx * rStart,
            start.y + ny * rStart,
            start.x - nx * rStart,
            start.y - ny * rStart,
            MovieRigHelper.tintColor(baseColor, 1.18f),
            MovieRigHelper.tintColor(baseColor, 0.70f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fillPaint)
        canvas.drawCircle(start.x, start.y, rStart, fillPaint)
        canvas.drawCircle(end.x, end.y, rEnd, fillPaint)
        fillPaint.shader = null

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.85f
            canvas.drawLine(start.x + nx * rStart, start.y + ny * rStart, end.x + nx * rEnd, end.y + ny * rEnd, strokePaint)
            canvas.drawLine(start.x - nx * rStart, start.y - ny * rStart, end.x - nx * rEnd, end.y - ny * rEnd, strokePaint)
        }
    }

    fun drawTailoredTorso(
        canvas: Canvas,
        cx: Float,
        pelvisY: Float,
        shoulderY: Float,
        scale: Float,
        avatar: AvatarStyle,
        stageTheme: StageTheme,
        jacketColor: Int,
        accentColor: Int,
        skinColor: Int,
        lighting: SceneLighting,
        mouthOpen: Float,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        val shoulderW = when (avatar) {
            AvatarStyle.HERO_GIRL -> 23f * scale
            AvatarStyle.ELDER -> 27f * scale
            else -> 26f * scale
        }
        val waistW = if (avatar == AvatarStyle.HERO_GIRL) 16.5f * scale else 20.5f * scale
        val hipW = if (avatar == AvatarStyle.HERO_GIRL) 22.5f * scale else 21.5f * scale

        val torsoPath = Path().apply {
            moveTo(cx - 10f * scale, shoulderY - 5f * scale)
            quadTo(cx - shoulderW, shoulderY - 3f * scale, cx - shoulderW, shoulderY + 10f * scale)
            cubicTo(cx - waistW, shoulderY + 28f * scale, cx - hipW, pelvisY - 12f * scale, cx - hipW + 2f * scale, pelvisY + 4f * scale)
            quadTo(cx, pelvisY + 9f * scale, cx + hipW - 2f * scale, pelvisY + 4f * scale)
            cubicTo(cx + hipW, pelvisY - 12f * scale, cx + waistW, shoulderY + 28f * scale, cx + shoulderW, shoulderY + 10f * scale)
            quadTo(cx + shoulderW, shoulderY - 3f * scale, cx + 10f * scale, shoulderY - 5f * scale)
            close()
        }

        fillPaint.shader = LinearGradient(
            cx - shoulderW, shoulderY, cx + shoulderW, pelvisY,
            MovieRigHelper.tintColor(jacketColor, 1.20f),
            MovieRigHelper.tintColor(jacketColor, 0.68f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(torsoPath, fillPaint)
        fillPaint.shader = null

        // Scene-matched 3D shoulder & ribcage rim light
        strokePaint.color = MovieRigHelper.blendWithAlpha(lighting.rimColor, 155)
        strokePaint.strokeWidth = 2.2f * scale
        canvas.drawLine(cx + 12f * scale, shoulderY - 4f * scale, cx + shoulderW - 1f * scale, shoulderY + 6f * scale, strokePaint)

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW
            canvas.drawPath(torsoPath, strokePaint)
        }

        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                fillPaint.color = Color.parseColor("#F1F5F9")
                val teeV = Path().apply {
                    moveTo(cx - 10.5f * scale, shoulderY - 4f * scale)
                    quadTo(cx, shoulderY + 13f * scale, cx + 10.5f * scale, shoulderY - 4f * scale)
                    close()
                }
                canvas.drawPath(teeV, fillPaint)
                fillPaint.color = MovieRigHelper.tintColor(jacketColor, 0.78f)
                canvas.drawPath(Path().apply {
                    moveTo(cx - 12f * scale, shoulderY - 4f * scale)
                    lineTo(cx - 16f * scale, shoulderY + 11f * scale)
                    lineTo(cx - 4f * scale, shoulderY + 9f * scale)
                    close()
                }, fillPaint)
                canvas.drawPath(Path().apply {
                    moveTo(cx + 12f * scale, shoulderY - 4f * scale)
                    lineTo(cx + 16f * scale, shoulderY + 11f * scale)
                    lineTo(cx + 4f * scale, shoulderY + 9f * scale)
                    close()
                }, fillPaint)
                strokePaint.color = MovieRigHelper.tintColor(jacketColor, 0.45f)
                strokePaint.strokeWidth = 1.6f * scale
                canvas.drawLine(cx, shoulderY + 10f * scale, cx, pelvisY + 4f * scale, strokePaint)
            }

            AvatarStyle.HERO_GIRL -> {
                fillPaint.color = Color.parseColor("#FFF8F2")
                canvas.drawPath(Path().apply {
                    moveTo(cx - 9.5f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 16f * scale)
                    lineTo(cx + 9.5f * scale, shoulderY - 4f * scale)
                    close()
                }, fillPaint)
                fillPaint.color = MovieRigHelper.tintColor(skinColor, 0.96f)
                canvas.drawPath(Path().apply {
                    moveTo(cx - 7.5f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 5f * scale)
                    lineTo(cx + 7.5f * scale, shoulderY - 4f * scale)
                    close()
                }, fillPaint)
                fillPaint.color = MovieRigHelper.tintColor(accentColor, 0.65f)
                canvas.drawRoundRect(
                    RectF(cx - waistW - 1f * scale, shoulderY + 34f * scale, cx + waistW + 1f * scale, shoulderY + 39f * scale),
                    2f * scale, 2f * scale, fillPaint,
                )
            }

            AvatarStyle.ELDER -> {
                fillPaint.color = Color.parseColor("#F8FAFC")
                canvas.drawPath(Path().apply {
                    moveTo(cx - 10f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 24f * scale)
                    lineTo(cx + 10f * scale, shoulderY - 4f * scale)
                    close()
                }, fillPaint)
                fillPaint.color = accentColor
                canvas.drawPath(Path().apply {
                    moveTo(cx - 2.6f * scale, shoulderY + 1f * scale)
                    lineTo(cx + 2.6f * scale, shoulderY + 1f * scale)
                    lineTo(cx + 3.4f * scale, shoulderY + 25f * scale)
                    lineTo(cx, shoulderY + 29f * scale)
                    lineTo(cx - 3.4f * scale, shoulderY + 25f * scale)
                    close()
                }, fillPaint)

                // Doctor stethoscope automatically worn when in Hospital!
                if (stageTheme == StageTheme.HOSPITAL) {
                    strokePaint.color = Color.parseColor("#0F172A")
                    strokePaint.strokeWidth = 2.4f * scale
                    canvas.drawArc(
                        RectF(cx - 13f * scale, shoulderY - 6f * scale, cx + 13f * scale, shoulderY + 22f * scale),
                        10f, 160f, false, strokePaint,
                    )
                    fillPaint.color = Color.parseColor("#94A3B8")
                    canvas.drawCircle(cx + 11f * scale, shoulderY + 18f * scale, 3.2f * scale, fillPaint)
                }
            }

            AvatarStyle.ROBOT -> {
                fillPaint.color = Color.parseColor("#1E293B")
                canvas.drawRoundRect(RectF(cx - 14f * scale, shoulderY + 12f * scale, cx + 14f * scale, shoulderY + 36f * scale), 5f * scale, 5f * scale, fillPaint)
                fillPaint.color = Color.parseColor("#2ED3C6")
                val eqH = (4f + mouthOpen * 12f) * scale
                canvas.drawRect(cx - 8f * scale, shoulderY + 30f * scale - eqH, cx - 3f * scale, shoulderY + 32f * scale, fillPaint)
                canvas.drawRect(cx - 1f * scale, shoulderY + 30f * scale - eqH * 1.15f, cx + 4f * scale, shoulderY + 32f * scale, fillPaint)
                canvas.drawRect(cx + 6f * scale, shoulderY + 30f * scale - eqH * 0.8f, cx + 11f * scale, shoulderY + 32f * scale, fillPaint)
            }

            else -> {
                fillPaint.color = MovieRigHelper.tintColor(accentColor, 0.72f)
                canvas.drawArc(RectF(cx - 12f * scale, shoulderY - 8f * scale, cx + 12f * scale, shoulderY + 8f * scale), 0f, 180f, true, fillPaint)
            }
        }
    }
}
