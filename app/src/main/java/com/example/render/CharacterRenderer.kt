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
import kotlin.math.max
import kotlin.math.sin

object CharacterRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private enum class HandPose {
        RELAXED,
        OPEN_PALM,
        POINTING,
        WAVE_PALM,
        FIST,
        CHIN_THINK,
        FACE_SHOCK,
    }

    private data class HumanPose(
        val offsetX: Float = 0f,
        val hopLiftY: Float = 0f,
        val torsoLeanDeg: Float = 0f,
        val headNodY: Float = 0f,
        val headTiltDeg: Float = 0f,
        val lShoulderDeg: Float = 14f,
        val lElbowDeg: Float = -18f,
        val rShoulderDeg: Float = -14f,
        val rElbowDeg: Float = 18f,
        val lHipDeg: Float = 4f,
        val lKneeDeg: Float = 0f,
        val rHipDeg: Float = -4f,
        val rKneeDeg: Float = 0f,
        val lHand: HandPose = HandPose.RELAXED,
        val rHand: HandPose = HandPose.RELAXED,
        val eyeLookX: Float = 0f,
        val eyeLookY: Float = 0f,
        val eyeSquint: Float = 0f,
        val laughBounce: Float = 0f,
        val showShockLines: Boolean = false,
        val showTears: Boolean = false,
    )

    private data class Point2D(val x: Float, val y: Float)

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
        speakerAnchorX: Float = anchorX,
        speakerAction: StageAction = action,
    ) {
        val accentColor = StageRenderer.parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A"))
        val tSec = totalElapsedMs / 1000f
        val lineSec = lineElapsedMs / 1000f
        val lookDir = if (faceRight) 1f else -1f
        val avatar = character.resolvedAvatar()

        val pose = computeHumanPose(
            action = action,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isSpeaking = isSpeaking,
            faceRight = faceRight,
            anchorX = anchorX,
            speakerAnchorX = speakerAnchorX,
            speakerAction = speakerAction,
            lineSec = lineSec,
            tSec = tSec,
            scale = scale,
        )

        val cx = anchorX + pose.offsetX
        val toonOutline = style == AnimationStyle.STORY_CARTOON
        val outlineColor = Color.parseColor("#1B1622")
        val outlineW = (1.6f * scale).coerceIn(1.2f, 3.8f)

        // Compute kinematic leg joints in local space first so lowest shoe sole touches groundY cleanly
        val thighLen = 40f * scale
        val calfLen = 39f * scale
        val soleDrop = 9.5f * scale

        val hipSpreadX = 11f * scale
        val rawPelvisY = groundY - 88.5f * scale

        val lHip = Point2D(cx - hipSpreadX, rawPelvisY)
        val rHip = Point2D(cx + hipSpreadX, rawPelvisY)

        val lThighRad = Math.toRadians(pose.lHipDeg.toDouble())
        val lKnee = Point2D(
            lHip.x + sin(lThighRad).toFloat() * thighLen,
            lHip.y + cos(lThighRad).toFloat() * thighLen,
        )
        val lCalfRad = Math.toRadians((pose.lHipDeg + pose.lKneeDeg).toDouble())
        val lAnkle = Point2D(
            lKnee.x + sin(lCalfRad).toFloat() * calfLen,
            lKnee.y + cos(lCalfRad).toFloat() * calfLen,
        )

        val rThighRad = Math.toRadians(pose.rHipDeg.toDouble())
        val rKnee = Point2D(
            rHip.x + sin(rThighRad).toFloat() * thighLen,
            rHip.y + cos(rThighRad).toFloat() * thighLen,
        )
        val rCalfRad = Math.toRadians((pose.rHipDeg + pose.rKneeDeg).toDouble())
        val rAnkle = Point2D(
            rKnee.x + sin(rCalfRad).toFloat() * calfLen,
            rKnee.y + cos(rCalfRad).toFloat() * calfLen,
        )

        // Exact grounding offset guarantees soles sit squarely on groundY (no floating!)
        val lowestRawSoleY = max(lAnkle.y, rAnkle.y) + soleDrop
        val groundingShiftY = (groundY - lowestRawSoleY) - pose.hopLiftY

        val gLHip = Point2D(lHip.x, lHip.y + groundingShiftY)
        val gLKnee = Point2D(lKnee.x, lKnee.y + groundingShiftY)
        val gLAnkle = Point2D(lAnkle.x, lAnkle.y + groundingShiftY)
        val gRHip = Point2D(rHip.x, rHip.y + groundingShiftY)
        val gRKnee = Point2D(rKnee.x, rKnee.y + groundingShiftY)
        val gRAnkle = Point2D(rAnkle.x, rAnkle.y + groundingShiftY)
        val gPelvisY = rawPelvisY + groundingShiftY

        // 1. Grounded Dual Floor Shadows (tight contact AO under each sole + elongated cast shadow)
        drawGroundedFloorShadows(
            canvas = canvas,
            cx = cx,
            groundY = groundY,
            lFootX = gLAnkle.x,
            rFootX = gRAnkle.x,
            hopLiftY = pose.hopLiftY,
            scale = scale,
            isSpeaking = isSpeaking,
        )

        // Subtle warm rim spotlight behind active speaker
        if (isSpeaking) {
            fillPaint.shader = RadialGradient(
                cx,
                gPelvisY - 48f * scale,
                92f * scale,
                Color.argb(42, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.argb(0, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, gPelvisY - 48f * scale, 92f * scale, fillPaint)
            fillPaint.shader = null
        }

        // 2. Draw 2-bone Articulated Legs & 3D Sneakers/Shoes
        val pantColor = resolveTrouserColor(avatar, accentColor)
        val shoeColor = resolveShoeColor(avatar, accentColor)

        drawArticulatedLeg(
            canvas = canvas,
            hip = gLHip,
            knee = gLKnee,
            ankle = gLAnkle,
            scale = scale,
            pantColor = pantColor,
            shoeColor = shoeColor,
            faceRight = pose.eyeLookX >= 0f,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
        drawArticulatedLeg(
            canvas = canvas,
            hip = gRHip,
            knee = gRKnee,
            ankle = gRAnkle,
            scale = scale,
            pantColor = pantColor,
            shoeColor = shoeColor,
            faceRight = pose.eyeLookX >= 0f,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // 3. Upper Body & Head pivoted cleanly from the pelvis
        val skinTone = resolveSkinTone(avatar)
        val sleeveColor = resolveJacketColor(avatar, accentColor)
        val hairColor = resolveHairColor(avatar)

        canvas.save()
        canvas.rotate(pose.torsoLeanDeg, cx, gPelvisY)

        val shoulderY = gPelvisY - 54f * scale
        val shoulderHalfW = if (avatar == AvatarStyle.HERO_GIRL) 21f * scale else 25f * scale
        val lShoulder = Point2D(cx - shoulderHalfW, shoulderY)
        val rShoulder = Point2D(cx + shoulderHalfW, shoulderY)

        // Back arm slightly behind torso when reaching inward/across
        drawArticulatedArm(
            canvas = canvas,
            shoulder = lShoulder,
            shoulderDeg = pose.lShoulderDeg,
            elbowDeg = pose.lElbowDeg,
            scale = scale,
            sleeveColor = sleeveColor,
            skinColor = skinTone,
            handPose = pose.lHand,
            isLeft = true,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // Tailored 3D Human Torso & Outfit
        drawTailoredTorso(
            canvas = canvas,
            cx = cx,
            pelvisY = gPelvisY,
            shoulderY = shoulderY,
            scale = scale,
            avatar = avatar,
            jacketColor = sleeveColor,
            accentColor = accentColor,
            skinColor = skinTone,
            mouthOpen = mouthOpen,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // Sculpted Neck with subtle jawline ambient occlusion shadow
        val neckBottomY = shoulderY + 4f * scale
        val neckTopY = shoulderY - 16f * scale
        val neckHalfW = if (avatar == AvatarStyle.HERO_GIRL) 7.5f * scale else 9.2f * scale
        val neckRect = RectF(cx - neckHalfW, neckTopY, cx + neckHalfW, neckBottomY)
        fillPaint.shader = LinearGradient(
            neckRect.left, neckTopY, neckRect.right, neckBottomY,
            tintColor(skinTone, 0.86f),
            tintColor(skinTone, 1.04f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(neckRect, 5f * scale, 5f * scale, fillPaint)
        fillPaint.shader = null
        // Jawline shadow cast onto neck
        fillPaint.color = Color.argb(65, 30, 12, 8)
        canvas.drawOval(
            RectF(cx - neckHalfW * 1.15f, neckTopY - 2f * scale, cx + neckHalfW * 1.15f, neckTopY + 8.5f * scale),
            fillPaint,
        )

        // 4. Sculpted Semi-Realistic 3D Human Head
        val headCenterY = shoulderY - 43f * scale + pose.headNodY
        val isBlinking = ((totalElapsedMs + (anchorX.toLong() * 7L)) % 3400L) < 125L

        canvas.save()
        canvas.rotate(pose.headTiltDeg, cx, shoulderY - 12f * scale)
        drawSculptedHumanHead(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            cy = headCenterY,
            scale = scale,
            skinColor = skinTone,
            hairColor = hairColor,
            accentColor = accentColor,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isBlinking = isBlinking,
            isSpeaking = isSpeaking,
            lookDir = lookDir,
            pose = pose,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
        canvas.restore()

        // Front / gesturing right arm drawn cleanly above torso collar/lapel when gesturing across chest
        drawArticulatedArm(
            canvas = canvas,
            shoulder = rShoulder,
            shoulderDeg = pose.rShoulderDeg,
            elbowDeg = pose.rElbowDeg,
            scale = scale,
            sleeveColor = sleeveColor,
            skinColor = skinTone,
            handPose = pose.rHand,
            isLeft = false,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        canvas.restore()
    }

    private fun computeHumanPose(
        action: StageAction,
        emotion: Emotion,
        mouthOpen: Float,
        isSpeaking: Boolean,
        faceRight: Boolean,
        anchorX: Float,
        speakerAnchorX: Float,
        speakerAction: StageAction,
        lineSec: Float,
        tSec: Float,
        scale: Float,
    ): HumanPose {
        val dirToSpeaker = when {
            speakerAnchorX > anchorX + 10f -> 1f
            speakerAnchorX < anchorX - 10f -> -1f
            else -> if (faceRight) 1f else -1f
        }

        if (!isSpeaking) {
            // Lively cinematic listener acting! Never frozen like mannequins
            val breath = sin(tSec * 2.3f + anchorX * 0.01f)
            val reactNod = if (speakerAction == StageAction.TALK || speakerAction == StageAction.NOD) {
                sin(tSec * 3.1f + 0.7f).coerceAtLeast(0f) * 2.2f * scale
            } else {
                0f
            }

            return when (speakerAction) {
                StageAction.ANGRY_POINT -> {
                    // Defensive lean back while speaker points angrily
                    HumanPose(
                        torsoLeanDeg = -dirToSpeaker * 6.5f,
                        headTiltDeg = -dirToSpeaker * 4f,
                        headNodY = breath * 1.5f * scale,
                        lShoulderDeg = 22f,
                        lElbowDeg = -64f,
                        rShoulderDeg = -28f,
                        rElbowDeg = 72f,
                        lHipDeg = 7f,
                        lKneeDeg = 6f,
                        rHipDeg = -8f,
                        rKneeDeg = 8f,
                        lHand = HandPose.OPEN_PALM,
                        rHand = HandPose.OPEN_PALM,
                        eyeLookX = dirToSpeaker,
                        eyeSquint = 0.1f,
                    )
                }
                StageAction.LAUGH -> {
                    // Chuckling sympathetically with speaker
                    HumanPose(
                        torsoLeanDeg = dirToSpeaker * 2f,
                        headTiltDeg = dirToSpeaker * 4f + sin(tSec * 7f) * 2.5f,
                        headNodY = abs(sin(tSec * 7f)) * 2f * scale,
                        lShoulderDeg = 18f,
                        lElbowDeg = -48f,
                        rShoulderDeg = -18f,
                        rElbowDeg = 42f,
                        lHipDeg = 4f,
                        lKneeDeg = 6f,
                        rHipDeg = -5f,
                        rKneeDeg = 4f,
                        lHand = HandPose.OPEN_PALM,
                        rHand = HandPose.RELAXED,
                        eyeLookX = dirToSpeaker,
                        eyeSquint = 0.45f,
                    )
                }
                StageAction.SHOCK -> {
                    // Startled listener widening eyes & stepping slightly back
                    HumanPose(
                        torsoLeanDeg = -dirToSpeaker * 4.5f,
                        headTiltDeg = -dirToSpeaker * 3f,
                        lShoulderDeg = 26f,
                        lElbowDeg = -86f,
                        rShoulderDeg = -22f,
                        rElbowDeg = 68f,
                        lHipDeg = 6f,
                        lKneeDeg = 6f,
                        rHipDeg = -6f,
                        rKneeDeg = 6f,
                        lHand = HandPose.OPEN_PALM,
                        rHand = HandPose.OPEN_PALM,
                        eyeLookX = dirToSpeaker,
                    )
                }
                StageAction.CRY -> {
                    // Empathetic tilted listening pose
                    HumanPose(
                        torsoLeanDeg = dirToSpeaker * 4.5f,
                        headTiltDeg = dirToSpeaker * 6.5f,
                        headNodY = breath * 1.4f * scale,
                        lShoulderDeg = 16f,
                        lElbowDeg = -55f,
                        rShoulderDeg = -16f,
                        rElbowDeg = 24f,
                        lHipDeg = 4f,
                        lKneeDeg = 2f,
                        rHipDeg = -4f,
                        rKneeDeg = 2f,
                        lHand = HandPose.OPEN_PALM,
                        rHand = HandPose.RELAXED,
                        eyeLookX = dirToSpeaker,
                    )
                }
                else -> {
                    // Relaxed natural weight shift & attentive eye gaze toward speaker
                    HumanPose(
                        torsoLeanDeg = dirToSpeaker * 2.5f + breath * 1.1f,
                        headTiltDeg = dirToSpeaker * 3.5f + breath * 1.4f,
                        headNodY = reactNod + breath * 1.2f * scale,
                        lShoulderDeg = 12f + breath * 2f,
                        lElbowDeg = -28f,
                        rShoulderDeg = -13f - breath * 2f,
                        rElbowDeg = 22f,
                        lHipDeg = 5f,
                        lKneeDeg = 2f,
                        rHipDeg = -5f,
                        rKneeDeg = 0f,
                        eyeLookX = dirToSpeaker,
                    )
                }
            }
        }

        val look = if (faceRight) 1f else -1f
        val speechPulse = 0.45f + mouthOpen * 0.55f

        return when (action) {
            StageAction.WALK_IN -> {
                val p = (lineSec / 0.88f).coerceIn(0f, 1f)
                val smoothRemain = (1f - p) * (1f - p)
                val enterDir = if (faceRight) -1f else 1f
                val stride = if (p < 0.96f) sin(p * PI * 4.5).toFloat() else 0f
                val stepHop = if (p < 0.96f) abs(stride) * 7f * scale else 0f
                HumanPose(
                    offsetX = enterDir * smoothRemain * 130f * scale,
                    hopLiftY = stepHop,
                    torsoLeanDeg = look * 6f * (1f - p * 0.6f),
                    headNodY = abs(stride) * 2f * scale,
                    headTiltDeg = look * 2.5f,
                    lShoulderDeg = -stride * 30f,
                    lElbowDeg = -28f,
                    rShoulderDeg = stride * 30f,
                    rElbowDeg = 28f,
                    lHipDeg = stride * 24f,
                    lKneeDeg = (stride * 18f).coerceAtLeast(0f),
                    rHipDeg = -stride * 24f,
                    rKneeDeg = (-stride * 18f).coerceAtLeast(0f),
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                )
            }

            StageAction.WAVE -> {
                val waveSwing = sin(lineSec * 10.5f) * 26f
                HumanPose(
                    torsoLeanDeg = -look * 4f,
                    headTiltDeg = look * 5f + sin(lineSec * 5f) * 2.5f,
                    headNodY = sin(lineSec * 5f) * 1.8f * scale,
                    lShoulderDeg = 18f,
                    lElbowDeg = -52f,
                    rShoulderDeg = -132f + sin(lineSec * 5f) * 8f,
                    rElbowDeg = -24f + waveSwing,
                    lHipDeg = 6f,
                    lKneeDeg = 2f,
                    rHipDeg = -6f,
                    rKneeDeg = 4f,
                    lHand = HandPose.RELAXED,
                    rHand = HandPose.WAVE_PALM,
                    eyeLookX = look,
                    eyeSquint = 0.25f,
                )
            }

            StageAction.LAUGH -> {
                val bellyShake = sin(lineSec * 15f)
                val kneePump = 14f + abs(bellyShake) * 14f
                HumanPose(
                    torsoLeanDeg = -look * 9f + bellyShake * 3.5f,
                    headTiltDeg = -look * 10f + bellyShake * 5f,
                    headNodY = abs(bellyShake) * 4.5f * scale,
                    lShoulderDeg = 22f + bellyShake * 6f,
                    lElbowDeg = -96f,
                    rShoulderDeg = -26f - bellyShake * 8f,
                    rElbowDeg = 88f,
                    lHipDeg = -12f,
                    lKneeDeg = kneePump,
                    rHipDeg = 10f,
                    rKneeDeg = kneePump,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = 0.78f,
                    laughBounce = abs(bellyShake),
                )
            }

            StageAction.CRY -> {
                val sob = sin(lineSec * 7.5f)
                HumanPose(
                    torsoLeanDeg = look * 7f,
                    headTiltDeg = look * 6f + sob * 2.5f,
                    headNodY = 6.5f * scale + abs(sob) * 3f * scale,
                    lShoulderDeg = 24f,
                    lElbowDeg = -112f + sob * 8f,
                    rShoulderDeg = -24f,
                    rElbowDeg = 112f - sob * 8f,
                    lHipDeg = 5f,
                    lKneeDeg = 8f,
                    rHipDeg = -5f,
                    rKneeDeg = 8f,
                    lHand = HandPose.FIST,
                    rHand = HandPose.FIST,
                    eyeLookX = look,
                    eyeLookY = 0.35f,
                    eyeSquint = 0.52f,
                    showTears = true,
                )
            }

            StageAction.ANGRY_POINT -> {
                val jab = sin(lineSec * 11f) * 8f
                val pointDir = if (faceRight) -86f else 86f
                val offHandDeg = if (faceRight) 28f else -28f
                HumanPose(
                    torsoLeanDeg = look * 12f,
                    headTiltDeg = -look * 4f + sin(lineSec * 9f) * 2.5f,
                    headNodY = 2.5f * scale,
                    lShoulderDeg = if (faceRight) offHandDeg else pointDir + jab,
                    lElbowDeg = if (faceRight) -76f else 18f,
                    rShoulderDeg = if (faceRight) pointDir - jab else offHandDeg,
                    rElbowDeg = if (faceRight) -18f else 76f,
                    lHipDeg = 12f,
                    lKneeDeg = 10f,
                    rHipDeg = -14f,
                    rKneeDeg = 8f,
                    lHand = if (faceRight) HandPose.FIST else HandPose.POINTING,
                    rHand = if (faceRight) HandPose.POINTING else HandPose.FIST,
                    eyeLookX = look,
                    eyeSquint = 0.25f,
                )
            }

            StageAction.THINK -> {
                val ponder = sin(lineSec * 2.6f)
                HumanPose(
                    torsoLeanDeg = -look * 4f,
                    headTiltDeg = -look * 9f + ponder * 2.5f,
                    headNodY = -1.5f * scale,
                    lShoulderDeg = 20f,
                    lElbowDeg = -84f,
                    rShoulderDeg = -28f,
                    rElbowDeg = 122f + ponder * 5f,
                    lHipDeg = 6f,
                    lKneeDeg = 4f,
                    rHipDeg = -5f,
                    rKneeDeg = 10f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.CHIN_THINK,
                    eyeLookX = look * 0.5f,
                    eyeLookY = -0.65f,
                    eyeSquint = 0.15f,
                )
            }

            StageAction.SHOCK -> {
                val gaspBounce = (1f - (lineSec / 0.35f).coerceIn(0f, 1f))
                HumanPose(
                    hopLiftY = gaspBounce * 12f * scale,
                    torsoLeanDeg = -look * 10f,
                    headTiltDeg = -look * 5f,
                    headNodY = -3f * scale,
                    lShoulderDeg = 54f,
                    lElbowDeg = -132f,
                    rShoulderDeg = -54f,
                    rElbowDeg = 132f,
                    lHipDeg = 10f,
                    lKneeDeg = 16f,
                    rHipDeg = -10f,
                    rKneeDeg = 16f,
                    lHand = HandPose.FACE_SHOCK,
                    rHand = HandPose.FACE_SHOCK,
                    eyeLookX = look,
                    showShockLines = true,
                )
            }

            StageAction.JUMP -> {
                val jumpPhase = abs(sin(lineSec * PI * 2.2)).toFloat()
                HumanPose(
                    hopLiftY = jumpPhase * 34f * scale,
                    torsoLeanDeg = sin(lineSec * 6f) * 4f,
                    headTiltDeg = -look * 4f,
                    lShoulderDeg = 138f,
                    lElbowDeg = -22f,
                    rShoulderDeg = -138f,
                    rElbowDeg = 22f,
                    lHipDeg = 12f * jumpPhase + 4f,
                    lKneeDeg = 28f * jumpPhase,
                    rHipDeg = -12f * jumpPhase - 4f,
                    rKneeDeg = 28f * jumpPhase,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = 0.3f,
                )
            }

            StageAction.NOD -> {
                val nod = sin(lineSec * 7.5f)
                HumanPose(
                    torsoLeanDeg = look * 3f,
                    headNodY = nod * 5.2f * scale,
                    headTiltDeg = look * 2f,
                    lShoulderDeg = 15f,
                    lElbowDeg = -46f,
                    rShoulderDeg = -20f,
                    rElbowDeg = 54f,
                    lHipDeg = 5f,
                    lKneeDeg = 2f,
                    rHipDeg = -5f,
                    rKneeDeg = 2f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                )
            }

            StageAction.DANCE -> {
                val beat = sin(lineSec * 7.2f)
                val bounce = abs(beat)
                HumanPose(
                    hopLiftY = bounce * 11f * scale,
                    torsoLeanDeg = beat * 11f,
                    headTiltDeg = -beat * 8f,
                    headNodY = bounce * 3f * scale,
                    lShoulderDeg = 72f + beat * 45f,
                    lElbowDeg = -64f + cos(lineSec * 7.2f) * 28f,
                    rShoulderDeg = -72f + beat * 45f,
                    rElbowDeg = 64f - cos(lineSec * 7.2f) * 28f,
                    lHipDeg = 10f + beat * 12f,
                    lKneeDeg = 12f + bounce * 14f,
                    rHipDeg = -10f + beat * 12f,
                    rKneeDeg = 12f + bounce * 14f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = 0.35f,
                )
            }

            StageAction.TALK -> {
                val gesture1 = sin(lineSec * 6.2f) * speechPulse
                val gesture2 = cos(lineSec * 4.8f) * speechPulse
                val emotionSquint = if (emotion == Emotion.HAPPY || emotion == Emotion.EXCITED) 0.25f else 0f
                HumanPose(
                    torsoLeanDeg = look * 3.5f + gesture2 * 2.5f,
                    headTiltDeg = look * 2.5f + sin(lineSec * 3.6f) * 4f,
                    headNodY = abs(sin(lineSec * 5.2f)) * 2.2f * scale * speechPulse,
                    lShoulderDeg = 16f + gesture1 * 20f,
                    lElbowDeg = -56f - abs(gesture2) * 26f,
                    rShoulderDeg = -22f - gesture2 * 26f,
                    rElbowDeg = 64f + abs(gesture1) * 28f,
                    lHipDeg = 5f,
                    lKneeDeg = 4f * abs(gesture2),
                    rHipDeg = -6f,
                    rKneeDeg = 4f * abs(gesture1),
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = emotionSquint,
                )
            }
        }
    }

    private fun drawGroundedFloorShadows(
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

        // Broad directional floor shadow cast across ground plane
        val castW = 46f * scale * airFactor
        val castH = 12f * scale * airFactor
        fillPaint.shader = RadialGradient(
            cx + 4f * scale,
            groundY + 2f * scale,
            castW,
            Color.argb(((if (isSpeaking) 115 else 82) * airFactor).toInt(), 8, 6, 18),
            Color.argb(0, 8, 6, 18),
            Shader.TileMode.CLAMP,
        )
        canvas.drawOval(
            RectF(cx - castW + 4f * scale, groundY - castH * 0.6f, cx + castW + 4f * scale, groundY + castH),
            fillPaint,
        )

        // Tight ambient occlusion contact ovals directly beneath left and right shoe soles
        val aoAlpha = (145 * airFactor * airFactor).toInt()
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

    private fun drawArticulatedLeg(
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
        // Thigh segment
        drawTaperedLimbSegment(
            canvas = canvas,
            start = hip,
            end = knee,
            rStart = 9.5f * scale,
            rEnd = 7.4f * scale,
            baseColor = pantColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
        // Calf segment
        drawTaperedLimbSegment(
            canvas = canvas,
            start = knee,
            end = ankle,
            rStart = 7.3f * scale,
            rEnd = 5.6f * scale,
            baseColor = pantColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
        // Trouser cuff rim
        fillPaint.color = tintColor(pantColor, 0.72f)
        canvas.drawRoundRect(
            RectF(ankle.x - 6.2f * scale, ankle.y - 3f * scale, ankle.x + 6.2f * scale, ankle.y + 2f * scale),
            2.5f * scale, 2.5f * scale, fillPaint,
        )

        // Detailed 3D Sneaker / Shoe touching sole right at ankle.y + 9.5f * scale
        val dir = if (faceRight) 1f else -1f
        val shoeTop = ankle.y - 1f * scale
        val shoeBottom = ankle.y + 9.5f * scale
        val heelX = ankle.x - dir * 7.5f * scale
        val toeX = ankle.x + dir * 15f * scale
        val leftX = minOf(heelX, toeX)
        val rightX = maxOf(heelX, toeX)

        // Upper shoe body
        val upperRect = RectF(leftX, shoeTop, rightX, shoeBottom - 2f * scale)
        fillPaint.shader = LinearGradient(
            leftX, shoeTop, rightX, shoeBottom,
            tintColor(shoeColor, 1.18f),
            tintColor(shoeColor, 0.72f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(upperRect, 5.5f * scale, 5.5f * scale, fillPaint)
        fillPaint.shader = null
        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.85f
            canvas.drawRoundRect(upperRect, 5.5f * scale, 5.5f * scale, strokePaint)
        }

        // Crisp white 3D sneaker midsole & rubber outsole
        val soleRect = RectF(leftX - 0.8f * scale, shoeBottom - 4f * scale, rightX + 0.8f * scale, shoeBottom)
        fillPaint.color = Color.parseColor("#F1F5F9")
        canvas.drawRoundRect(soleRect, 2.2f * scale, 2.2f * scale, fillPaint)
        fillPaint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(
            RectF(soleRect.left, shoeBottom - 1.4f * scale, soleRect.right, shoeBottom),
            1f * scale, 1f * scale, fillPaint,
        )
    }

    private fun drawArticulatedArm(
        canvas: Canvas,
        shoulder: Point2D,
        shoulderDeg: Float,
        elbowDeg: Float,
        scale: Float,
        sleeveColor: Int,
        skinColor: Int,
        handPose: HandPose,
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

        // Upper arm sleeve
        drawTaperedLimbSegment(
            canvas = canvas,
            start = shoulder,
            end = elbow,
            rStart = 8.0f * scale,
            rEnd = 6.4f * scale,
            baseColor = sleeveColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // Forearm (rolled sleeve cuff + warm human skin forearm)
        val cuffPoint = Point2D(
            elbow.x + (wrist.x - elbow.x) * 0.34f,
            elbow.y + (wrist.y - elbow.y) * 0.34f,
        )
        drawTaperedLimbSegment(
            canvas = canvas,
            start = elbow,
            end = cuffPoint,
            rStart = 6.4f * scale,
            rEnd = 5.9f * scale,
            baseColor = tintColor(sleeveColor, 0.94f),
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
        drawTaperedLimbSegment(
            canvas = canvas,
            start = cuffPoint,
            end = wrist,
            rStart = 5.4f * scale,
            rEnd = 4.2f * scale,
            baseColor = skinColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // Expressive Sculpted Human Hand (with thumb & fingers)
        drawSculptedHand(
            canvas = canvas,
            wrist = wrist,
            forearmDeg = forearmDeg,
            handPose = handPose,
            isLeft = isLeft,
            scale = scale,
            skinColor = skinColor,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )
    }

    private fun drawSculptedHand(
        canvas: Canvas,
        wrist: Point2D,
        forearmDeg: Float,
        handPose: HandPose,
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
            tintColor(skinColor, 1.12f),
            tintColor(skinColor, 0.80f),
            Shader.TileMode.CLAMP,
        )

        when (handPose) {
            HandPose.POINTING -> {
                // Palm + curled fingers + extended pointing index finger!
                val palm = RectF(-4.8f * scale, -1f * scale, 4.8f * scale, 8.5f * scale)
                canvas.drawRoundRect(palm, 3.6f * scale, 3.6f * scale, fillPaint)
                // Extended index finger
                canvas.drawRoundRect(
                    RectF(-2.2f * scale, 6f * scale, 1.8f * scale, 17f * scale),
                    1.8f * scale, 1.8f * scale, fillPaint,
                )
                // Thumb tucked outward
                canvas.drawRoundRect(
                    RectF(side * 2.5f * scale - 2f * scale, 1.5f * scale, side * 2.5f * scale + 2.5f * scale, 7.5f * scale),
                    1.8f * scale, 1.8f * scale, fillPaint,
                )
            }
            HandPose.WAVE_PALM, HandPose.OPEN_PALM, HandPose.FACE_SHOCK -> {
                // Open sculpted palm with 4 slightly fanned fingers + natural thumb
                val palm = RectF(-5.2f * scale, -1f * scale, 5.2f * scale, 8.2f * scale)
                canvas.drawRoundRect(palm, 4f * scale, 4f * scale, fillPaint)
                for (i in 0..3) {
                    val fx = (-3.6f + i * 2.4f) * scale
                    val fLen = when (i) {
                        1, 2 -> 14.5f * scale
                        0 -> 12.6f * scale
                        else -> 11.8f * scale
                    }
                    canvas.drawRoundRect(
                        RectF(fx - 1.15f * scale, 5.5f * scale, fx + 1.15f * scale, fLen),
                        1.15f * scale, 1.15f * scale, fillPaint,
                    )
                }
                // Thumb angled naturally
                canvas.save()
                canvas.rotate(side * 34f, side * 4.5f * scale, 2.5f * scale)
                canvas.drawRoundRect(
                    RectF(side * 4.5f * scale - 1.3f * scale, 1.5f * scale, side * 4.5f * scale + 1.3f * scale, 8.8f * scale),
                    1.3f * scale, 1.3f * scale, fillPaint,
                )
                canvas.restore()
            }
            HandPose.CHIN_THINK -> {
                // Gentle thinking fingers resting smoothly
                val palm = RectF(-4.6f * scale, -1f * scale, 4.6f * scale, 8.5f * scale)
                canvas.drawRoundRect(palm, 3.8f * scale, 3.8f * scale, fillPaint)
                canvas.drawRoundRect(
                    RectF(-2.5f * scale, 5.5f * scale, 0.5f * scale, 14f * scale),
                    1.4f * scale, 1.4f * scale, fillPaint,
                )
                canvas.drawRoundRect(
                    RectF(side * 3.5f * scale - 1.5f * scale, 2f * scale, side * 3.5f * scale + 1.5f * scale, 10.5f * scale),
                    1.4f * scale, 1.4f * scale, fillPaint,
                )
            }
            HandPose.FIST -> {
                val fist = RectF(-5.5f * scale, -0.5f * scale, 5.5f * scale, 9.5f * scale)
                canvas.drawRoundRect(fist, 4.2f * scale, 4.2f * scale, fillPaint)
            }
            HandPose.RELAXED -> {
                val palm = RectF(-4.6f * scale, -1f * scale, 4.6f * scale, 8.2f * scale)
                canvas.drawRoundRect(palm, 3.6f * scale, 3.6f * scale, fillPaint)
                for (i in 0..2) {
                    val fx = (-2.6f + i * 2.6f) * scale
                    canvas.drawRoundRect(
                        RectF(fx - 1.2f * scale, 5.5f * scale, fx + 1.2f * scale, 12.2f * scale),
                        1.2f * scale, 1.2f * scale, fillPaint,
                    )
                }
            }
        }
        fillPaint.shader = null
        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.7f
            canvas.drawOval(RectF(-4.8f * scale, 0f, 4.8f * scale, 9.2f * scale), strokePaint)
        }
        canvas.restore()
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
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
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
            tintColor(baseColor, 1.16f),
            tintColor(baseColor, 0.72f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, fillPaint)
        canvas.drawCircle(start.x, start.y, rStart, fillPaint)
        canvas.drawCircle(end.x, end.y, rEnd, fillPaint)
        fillPaint.shader = null

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.85f
            canvas.drawLine(
                start.x + nx * rStart, start.y + ny * rStart,
                end.x + nx * rEnd, end.y + ny * rEnd,
                strokePaint,
            )
            canvas.drawLine(
                start.x - nx * rStart, start.y - ny * rStart,
                end.x - nx * rEnd, end.y - ny * rEnd,
                strokePaint,
            )
        }
    }

    private fun drawTailoredTorso(
        canvas: Canvas,
        cx: Float,
        pelvisY: Float,
        shoulderY: Float,
        scale: Float,
        avatar: AvatarStyle,
        jacketColor: Int,
        accentColor: Int,
        skinColor: Int,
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
        val waistW = when (avatar) {
            AvatarStyle.HERO_GIRL -> 16.5f * scale
            else -> 20.5f * scale
        }
        val hipW = when (avatar) {
            AvatarStyle.HERO_GIRL -> 22.5f * scale
            else -> 21.5f * scale
        }

        val torsoPath = Path().apply {
            moveTo(cx - 10f * scale, shoulderY - 5f * scale)
            quadTo(cx - shoulderW, shoulderY - 3f * scale, cx - shoulderW, shoulderY + 10f * scale)
            cubicTo(
                cx - waistW, shoulderY + 28f * scale,
                cx - hipW, pelvisY - 12f * scale,
                cx - hipW + 2f * scale, pelvisY + 4f * scale,
            )
            quadTo(cx, pelvisY + 9f * scale, cx + hipW - 2f * scale, pelvisY + 4f * scale)
            cubicTo(
                cx + hipW, pelvisY - 12f * scale,
                cx + waistW, shoulderY + 28f * scale,
                cx + shoulderW, shoulderY + 10f * scale,
            )
            quadTo(cx + shoulderW, shoulderY - 3f * scale, cx + 10f * scale, shoulderY - 5f * scale)
            close()
        }

        fillPaint.shader = LinearGradient(
            cx - shoulderW, shoulderY,
            cx + shoulderW, pelvisY,
            tintColor(jacketColor, 1.18f),
            tintColor(jacketColor, 0.70f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(torsoPath, fillPaint)
        fillPaint.shader = null

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW
            canvas.drawPath(torsoPath, strokePaint)
        }

        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                // Crisp inner white tee at neckline + jacket collar & zip seam
                fillPaint.color = Color.parseColor("#F1F5F9")
                val teeV = Path().apply {
                    moveTo(cx - 10.5f * scale, shoulderY - 4f * scale)
                    quadTo(cx, shoulderY + 13f * scale, cx + 10.5f * scale, shoulderY - 4f * scale)
                    close()
                }
                canvas.drawPath(teeV, fillPaint)

                // Raised jacket collar folds
                fillPaint.color = tintColor(jacketColor, 0.78f)
                val collarL = Path().apply {
                    moveTo(cx - 12f * scale, shoulderY - 4f * scale)
                    lineTo(cx - 16f * scale, shoulderY + 11f * scale)
                    lineTo(cx - 4f * scale, shoulderY + 9f * scale)
                    close()
                }
                val collarR = Path().apply {
                    moveTo(cx + 12f * scale, shoulderY - 4f * scale)
                    lineTo(cx + 16f * scale, shoulderY + 11f * scale)
                    lineTo(cx + 4f * scale, shoulderY + 9f * scale)
                    close()
                }
                canvas.drawPath(collarL, fillPaint)
                canvas.drawPath(collarR, fillPaint)

                // Jacket zipper & hoodie cords
                strokePaint.color = tintColor(jacketColor, 0.45f)
                strokePaint.strokeWidth = 1.6f * scale
                canvas.drawLine(cx, shoulderY + 10f * scale, cx, pelvisY + 4f * scale, strokePaint)
            }

            AvatarStyle.HERO_GIRL -> {
                // Soft inner blouse V-neck + warm necklace/collar highlight
                fillPaint.color = Color.parseColor("#FFF8F2")
                val vBlouse = Path().apply {
                    moveTo(cx - 9.5f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 16f * scale)
                    lineTo(cx + 9.5f * scale, shoulderY - 4f * scale)
                    close()
                }
                canvas.drawPath(vBlouse, fillPaint)

                // Subtle skin collarbone triangle
                fillPaint.color = tintColor(skinColor, 0.96f)
                val collarSkin = Path().apply {
                    moveTo(cx - 7.5f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 5f * scale)
                    lineTo(cx + 7.5f * scale, shoulderY - 4f * scale)
                    close()
                }
                canvas.drawPath(collarSkin, fillPaint)

                // Waistline belt/sash highlight
                fillPaint.color = tintColor(accentColor, 0.65f)
                canvas.drawRoundRect(
                    RectF(cx - waistW - 1f * scale, shoulderY + 34f * scale, cx + waistW + 1f * scale, shoulderY + 39f * scale),
                    2f * scale, 2f * scale, fillPaint,
                )
            }

            AvatarStyle.ELDER -> {
                // Crisp collared dress shirt + tie + tailored coat lapels
                fillPaint.color = Color.parseColor("#F8FAFC")
                val shirt = Path().apply {
                    moveTo(cx - 10f * scale, shoulderY - 4f * scale)
                    lineTo(cx, shoulderY + 24f * scale)
                    lineTo(cx + 10f * scale, shoulderY - 4f * scale)
                    close()
                }
                canvas.drawPath(shirt, fillPaint)
                fillPaint.color = accentColor
                val tie = Path().apply {
                    moveTo(cx - 2.6f * scale, shoulderY + 1f * scale)
                    lineTo(cx + 2.6f * scale, shoulderY + 1f * scale)
                    lineTo(cx + 3.4f * scale, shoulderY + 25f * scale)
                    lineTo(cx, shoulderY + 29f * scale)
                    lineTo(cx - 3.4f * scale, shoulderY + 25f * scale)
                    close()
                }
                canvas.drawPath(tie, fillPaint)
            }

            AvatarStyle.ROBOT -> {
                fillPaint.color = Color.parseColor("#1E293B")
                canvas.drawRoundRect(
                    RectF(cx - 14f * scale, shoulderY + 12f * scale, cx + 14f * scale, shoulderY + 36f * scale),
                    5f * scale, 5f * scale, fillPaint,
                )
                fillPaint.color = Color.parseColor("#2ED3C6")
                val eqH = (4f + mouthOpen * 12f) * scale
                canvas.drawRect(cx - 8f * scale, shoulderY + 30f * scale - eqH, cx - 3f * scale, shoulderY + 32f * scale, fillPaint)
                canvas.drawRect(cx - 1f * scale, shoulderY + 30f * scale - eqH * 1.15f, cx + 4f * scale, shoulderY + 32f * scale, fillPaint)
                canvas.drawRect(cx + 6f * scale, shoulderY + 30f * scale - eqH * 0.8f, cx + 11f * scale, shoulderY + 32f * scale, fillPaint)
            }

            else -> {
                fillPaint.color = tintColor(accentColor, 0.72f)
                canvas.drawArc(
                    RectF(cx - 12f * scale, shoulderY - 8f * scale, cx + 12f * scale, shoulderY + 8f * scale),
                    0f, 180f, true, fillPaint,
                )
            }
        }
    }

    private fun drawSculptedHumanHead(
        canvas: Canvas,
        avatar: AvatarStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        skinColor: Int,
        hairColor: Int,
        accentColor: Int,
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
            AvatarStyle.HERO_GIRL -> 23.5f * scale
            AvatarStyle.ELDER -> 25f * scale
            else -> 24.5f * scale
        }
        val headRy = 29f * scale

        // Back Hair / Ears / Halo behind head
        when (avatar) {
            AvatarStyle.HERO_GIRL -> {
                // Lush layered dark espresso waves flowing around neck and shoulders
                fillPaint.shader = RadialGradient(
                    cx - 6f * scale, cy - 10f * scale, headRy * 1.9f,
                    tintColor(hairColor, 1.35f),
                    tintColor(hairColor, 0.55f),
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
                    Color.argb(95, 255, 220, 100), Color.argb(0, 255, 220, 100), Shader.TileMode.CLAMP,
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
                val earRect = RectF(ex - 4.2f * scale, cy - 4f * scale, ex + 4.2f * scale, cy + 9f * scale)
                fillPaint.color = tintColor(skinColor, 0.88f)
                canvas.drawOval(earRect, fillPaint)
                fillPaint.color = tintColor(skinColor, 0.65f)
                canvas.drawOval(RectF(ex - 1.8f * scale, cy - 1f * scale, ex + 1.8f * scale, cy + 5.5f * scale), fillPaint)
                // Gold stud earring for HERO_GIRL
                if (avatar == AvatarStyle.HERO_GIRL) {
                    fillPaint.color = Color.parseColor("#FBBF24")
                    canvas.drawCircle(ex + side * 1f * scale, cy + 8.5f * scale, 2.2f * scale, fillPaint)
                }
            }
        }

        // Sculpted Human Head Contour (Oval cranium + Cheekbones + Tapering Jawline & Chin — NOT a plain circle!)
        val facePath = if (avatar == AvatarStyle.ROBOT) {
            Path().apply {
                addRoundRect(
                    RectF(cx - headRx, cy - headRy * 0.94f, cx + headRx, cy + headRy * 0.92f),
                    13f * scale, 13f * scale, Path.Direction.CW,
                )
            }
        } else {
            val chinW = if (avatar == AvatarStyle.HERO_GIRL) 8f * scale else 10.5f * scale
            Path().apply {
                moveTo(cx, cy - headRy)
                // Right cranium & temple
                cubicTo(
                    cx + headRx * 0.88f, cy - headRy,
                    cx + headRx * 1.04f, cy - headRy * 0.35f,
                    cx + headRx * 0.98f, cy + 2f * scale,
                )
                // Right cheekbone & jawline down to chin
                cubicTo(
                    cx + headRx * 0.92f, cy + headRy * 0.56f,
                    cx + chinW * 1.45f, cy + headRy * 0.95f,
                    cx, cy + headRy,
                )
                // Left chin & jawline up to left cheekbone
                cubicTo(
                    cx - chinW * 1.45f, cy + headRy * 0.95f,
                    cx - headRx * 0.92f, cy + headRy * 0.56f,
                    cx - headRx * 0.98f, cy + 2f * scale,
                )
                // Left temple & cranium
                cubicTo(
                    cx - headRx * 1.04f, cy - headRy * 0.35f,
                    cx - headRx * 0.88f, cy - headRy,
                    cx, cy - headRy,
                )
                close()
            }
        }

        // Multi-stop subsurface 3D facial lighting gradient
        fillPaint.shader = RadialGradient(
            cx - headRx * 0.24f,
            cy - headRy * 0.25f,
            headRy * 1.45f,
            intArrayOf(
                tintColor(skinColor, 1.22f),
                skinColor,
                tintColor(skinColor, 0.72f),
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(facePath, fillPaint)
        fillPaint.shader = null

        if (toonOutline) {
            strokePaint.color = outlineColor
            strokePaint.strokeWidth = outlineW * 0.9f
            canvas.drawPath(facePath, strokePaint)
        }

        if (avatar == AvatarStyle.ROBOT) {
            fillPaint.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(
                RectF(cx - headRx * 0.82f, cy - 14f * scale, cx + headRx * 0.82f, cy + 3f * scale),
                8f * scale, 8f * scale, fillPaint,
            )
        } else {
            // Subtle warm cheek blush for life-like warmth
            listOf(-1f, 1f).forEach { side ->
                val bx = cx + side * 13.5f * scale
                val by = cy + 6f * scale
                fillPaint.shader = RadialGradient(
                    bx, by, 8.5f * scale,
                    Color.argb(46, 235, 95, 85),
                    Color.argb(0, 235, 95, 85),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(bx, by, 8.5f * scale, fillPaint)
            }
            fillPaint.shader = null

            // Sculpted 3D Human Nose (soft bridge highlight + rounded tip + subtle nostril shadow)
            fillPaint.shader = LinearGradient(
                cx - 2f * scale, cy - 4f * scale,
                cx + 3f * scale, cy + 7f * scale,
                tintColor(skinColor, 1.20f),
                tintColor(skinColor, 0.84f),
                Shader.TileMode.CLAMP,
            )
            val noseBridge = Path().apply {
                moveTo(cx - 1.5f * scale, cy - 4f * scale)
                lineTo(cx + 1.6f * scale, cy - 4f * scale)
                quadTo(cx + 4.4f * scale, cy + 5.5f * scale, cx, cy + 7f * scale)
                quadTo(cx - 4.4f * scale, cy + 5.5f * scale, cx - 1.5f * scale, cy - 4f * scale)
                close()
            }
            canvas.drawPath(noseBridge, fillPaint)
            fillPaint.shader = null
            // Subtle shadow under nose tip
            strokePaint.color = tintColor(skinColor, 0.58f)
            strokePaint.strokeWidth = 1.4f * scale
            canvas.drawArc(
                RectF(cx - 4.2f * scale, cy + 4.5f * scale, cx + 4.2f * scale, cy + 8.5f * scale),
                15f, 150f, false, strokePaint,
            )
        }

        // Front 3D Hair Crown / Beard / Styling
        drawHumanHairCrown(canvas, avatar, cx, cy, headRx, headRy, scale, hairColor, accentColor, lookDir, toonOutline, outlineColor, outlineW)

        // Almond-Shaped Expressive 3D Eyes & Gaze Tracking
        val eyeY = cy - 6.5f * scale
        val eyeOffset = 10.5f * scale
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

        // Tears if CRY action
        if (pose.showTears) {
            fillPaint.shader = LinearGradient(
                cx, eyeY + 4f * scale, cx, eyeY + 18f * scale,
                Color.argb(215, 125, 211, 252), Color.argb(120, 56, 189, 248), Shader.TileMode.CLAMP,
            )
            canvas.drawOval(RectF(cx - eyeOffset - 3f * scale, eyeY + 4f * scale, cx - eyeOffset, eyeY + 13f * scale), fillPaint)
            canvas.drawOval(RectF(cx + eyeOffset, eyeY + 4f * scale, cx + eyeOffset + 3f * scale, eyeY + 13f * scale), fillPaint)
            fillPaint.shader = null
        }

        // Comic 3D Shock lines on SHOCK action
        if (pose.showShockLines) {
            strokePaint.color = Color.parseColor("#FACC15")
            strokePaint.strokeWidth = 2.2f * scale
            canvas.drawLine(cx - headRx - 5f * scale, cy - headRy * 0.7f, cx - headRx - 14f * scale, cy - headRy * 0.95f, strokePaint)
            canvas.drawLine(cx - headRx - 7f * scale, cy - headRy * 0.3f, cx - headRx - 16f * scale, cy - headRy * 0.35f, strokePaint)
            canvas.drawLine(cx + headRx + 5f * scale, cy - headRy * 0.7f, cx + headRx + 14f * scale, cy - headRy * 0.95f, strokePaint)
            canvas.drawLine(cx + headRx + 7f * scale, cy - headRy * 0.3f, cx + headRx + 16f * scale, cy - headRy * 0.35f, strokePaint)
        }

        // Wise glasses on ELDER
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

        // Cupid's-Bow Natural Lips & Animated 3D Mouth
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
        lookDir: Float,
        toonOutline: Boolean,
        outlineColor: Int,
        outlineW: Float,
    ) {
        when (avatar) {
            AvatarStyle.HERO_BOY -> {
                // Modern tapered curly/wavy fade hairstyle (textured 3D crown volume + clean hairline)
                fillPaint.shader = RadialGradient(
                    cx - 6f * scale, cy - headRy * 0.72f, headRy * 1.25f,
                    tintColor(hairColor, 1.45f),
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
                    // Tapered hairline across forehead
                    quadTo(cx + 14f * scale, cy - 22f * scale, cx, cy - 20f * scale)
                    quadTo(cx - 14f * scale, cy - 22f * scale, cx - headRx + 1f * scale, cy - 9f * scale)
                    close()
                }
                canvas.drawPath(hairTop, fillPaint)
                fillPaint.shader = null
                // Textured curls on top
                fillPaint.color = tintColor(hairColor, 1.18f)
                for (i in -2..2) {
                    val curlX = cx + i * 7.5f * scale
                    val curlY = cy - headRy - 2.5f * scale + abs(i) * 1.6f * scale
                    canvas.drawCircle(curlX, curlY, 5.2f * scale, fillPaint)
                }
                if (toonOutline) {
                    strokePaint.color = outlineColor
                    strokePaint.strokeWidth = outlineW * 0.75f
                    canvas.drawPath(hairTop, strokePaint)
                }
            }

            AvatarStyle.HERO_GIRL -> {
                // Glossy parted bangs sweeping softly across temples
                fillPaint.shader = RadialGradient(
                    cx - 7f * scale, cy - headRy * 0.65f, headRy * 1.2f,
                    tintColor(hairColor, 1.48f),
                    tintColor(hairColor, 0.65f),
                    Shader.TileMode.CLAMP,
                )
                val frontSweep = Path().apply {
                    moveTo(cx - headRx - 2f * scale, cy - 4f * scale)
                    cubicTo(
                        cx - headRx - 3f * scale, cy - headRy - 6f * scale,
                        cx + headRx + 3f * scale, cy - headRy - 6f * scale,
                        cx + headRx + 2f * scale, cy - 4f * scale,
                    )
                    // Soft parted face-framing swoop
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

                // Specular hair gloss arc
                strokePaint.color = Color.argb(90, 255, 255, 255)
                strokePaint.strokeWidth = 2.4f * scale
                canvas.drawArc(
                    RectF(cx - 16f * scale, cy - headRy + 3f * scale, cx + 10f * scale, cy - 12f * scale),
                    200f, 75f, false, strokePaint,
                )
                // Stylish hair clip accent
                fillPaint.color = accentColor
                canvas.drawRoundRect(
                    RectF(cx + 12f * scale, cy - 21f * scale, cx + 20f * scale, cy - 17.5f * scale),
                    2f * scale, 2f * scale, fillPaint,
                )
            }

            AvatarStyle.ELDER -> {
                // Distinguished silver-grey hair & neatly trimmed beard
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

                // Neatly sculpted silver beard along lower jaw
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
        val eyeW = 6.6f * scale
        val eyeH = when {
            emotion == Emotion.SURPRISED || pose.showShockLines -> 6.8f * scale
            else -> (5.4f * scale) * (1f - pose.eyeSquint * 0.52f).coerceIn(0.45f, 1f)
        }

        if (isBlinking || pose.eyeSquint > 0.72f) {
            // Happy / blinking curved eyelid arc
            strokePaint.color = Color.parseColor("#1E1418")
            strokePaint.strokeWidth = 2.1f * scale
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
                    // Warm natural sclera with subtle top shadow
                    fillPaint.shader = LinearGradient(
                        ex, eyeY - eyeH, ex, eyeY + eyeH,
                        Color.parseColor("#DCE3EE"), Color.parseColor("#FFFFFF"), Shader.TileMode.CLAMP,
                    )
                    canvas.drawOval(eyeRect, fillPaint)
                    fillPaint.shader = null
                }

                // Gaze-tracked Iris & Pupil
                val shiftX = pose.eyeLookX.coerceIn(-1f, 1f) * 1.8f * scale
                val shiftY = pose.eyeLookY.coerceIn(-1f, 1f) * 1.4f * scale
                val irisR = (3.8f * scale).coerceAtMost(eyeH * 0.92f)

                fillPaint.shader = RadialGradient(
                    ex + shiftX, eyeY + shiftY + 0.8f * scale, irisR,
                    tintColor(irisColor, 1.38f), tintColor(irisColor, 0.55f), Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(ex + shiftX, eyeY + shiftY, irisR, fillPaint)
                fillPaint.shader = null

                fillPaint.color = Color.parseColor("#0B0910")
                canvas.drawCircle(ex + shiftX, eyeY + shiftY, irisR * 0.54f, fillPaint)

                // Twin crisp Pixar specular catchlights
                fillPaint.color = Color.WHITE
                canvas.drawCircle(ex + shiftX - 1.3f * scale, eyeY + shiftY - 1.3f * scale, 1.3f * scale, fillPaint)
                canvas.drawCircle(ex + shiftX + 1.1f * scale, eyeY + shiftY + 1.1f * scale, 0.65f * scale, fillPaint)

                // Expressive upper eyelids for SAD / CRY
                if (avatar != AvatarStyle.ROBOT && (emotion == Emotion.SAD || pose.showTears)) {
                    fillPaint.color = skinColor
                    canvas.drawArc(eyeRect, 190f, 160f, true, fillPaint)
                }

                // Natural upper lash contour
                if (avatar != AvatarStyle.ROBOT) {
                    strokePaint.color = Color.parseColor("#1D1214")
                    strokePaint.strokeWidth = if (avatar == AvatarStyle.HERO_GIRL) 2.2f * scale else 1.7f * scale
                    canvas.drawArc(eyeRect, 190f, 160f, false, strokePaint)
                }
            }
        }

        // Organic Sculpted Eyebrows
        if (avatar != AvatarStyle.ROBOT) {
            strokePaint.color = if (avatar == AvatarStyle.ELDER) Color.parseColor("#CBD5E1") else hairColor
            strokePaint.strokeWidth = if (avatar == AvatarStyle.HERO_GIRL) 2.0f * scale else 2.6f * scale
            val browY = eyeY - 9.2f * scale
            when (emotion) {
                Emotion.ANGRY -> {
                    canvas.drawLine(cx - eyeOffset - 6f * scale, browY - 2f * scale, cx - eyeOffset + 5.5f * scale, browY + 2.5f * scale, strokePaint)
                    canvas.drawLine(cx + eyeOffset - 5.5f * scale, browY + 2.5f * scale, cx + eyeOffset + 6f * scale, browY - 2f * scale, strokePaint)
                }
                Emotion.SAD -> {
                    canvas.drawLine(cx - eyeOffset - 6f * scale, browY + 2.5f * scale, cx - eyeOffset + 5.5f * scale, browY - 2f * scale, strokePaint)
                    canvas.drawLine(cx + eyeOffset - 5.5f * scale, browY - 2f * scale, cx + eyeOffset + 6f * scale, browY + 2.5f * scale, strokePaint)
                }
                Emotion.SURPRISED, Emotion.EXCITED -> {
                    canvas.drawArc(
                        RectF(cx - eyeOffset - 6.5f * scale, browY - 5f * scale, cx - eyeOffset + 6.5f * scale, browY + 1f * scale),
                        195f, 150f, false, strokePaint,
                    )
                    canvas.drawArc(
                        RectF(cx + eyeOffset - 6.5f * scale, browY - 5f * scale, cx + eyeOffset + 6.5f * scale, browY + 1f * scale),
                        195f, 150f, false, strokePaint,
                    )
                }
                else -> {
                    canvas.drawArc(
                        RectF(cx - eyeOffset - 6.5f * scale, browY - 2f * scale, cx - eyeOffset + 6.5f * scale, browY + 3f * scale),
                        195f, 150f, false, strokePaint,
                    )
                    canvas.drawArc(
                        RectF(cx + eyeOffset - 6.5f * scale, browY - 2f * scale, cx + eyeOffset + 6.5f * scale, browY + 3f * scale),
                        195f, 150f, false, strokePaint,
                    )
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
            else -> tintColor(skinColor, 0.56f)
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
                    // Warm smile showing subtle teeth gleam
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
                    // Natural sculpted Cupid's-bow resting lips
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

    private fun resolveSkinTone(avatar: AvatarStyle): Int = when (avatar) {
        AvatarStyle.ROBOT -> Color.parseColor("#CBD5E1")
        AvatarStyle.CAT -> Color.parseColor("#F5CBA7")
        AvatarStyle.STAR -> Color.parseColor("#FFD166")
        AvatarStyle.ELDER -> Color.parseColor("#9C6344")
        AvatarStyle.HERO_GIRL -> Color.parseColor("#985D41")
        AvatarStyle.HERO_BOY -> Color.parseColor("#A66948")
    }

    private fun resolveHairColor(avatar: AvatarStyle): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#CBD5E1")
        AvatarStyle.HERO_GIRL -> Color.parseColor("#241512")
        AvatarStyle.HERO_BOY -> Color.parseColor("#1D161A")
        else -> Color.parseColor("#291E19")
    }

    private fun resolveJacketColor(avatar: AvatarStyle, accentColor: Int): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#E2E8F0")
        AvatarStyle.ROBOT -> Color.parseColor("#64748B")
        else -> accentColor
    }

    private fun resolveTrouserColor(avatar: AvatarStyle, accentColor: Int): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#1E293B")
        AvatarStyle.HERO_GIRL -> Color.parseColor("#273043")
        AvatarStyle.ROBOT -> Color.parseColor("#334155")
        else -> tintColor(Color.parseColor("#1F2937"), 0.96f)
    }

    private fun resolveShoeColor(avatar: AvatarStyle, accentColor: Int): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#4B2E1E")
        else -> accentColor
    }

    private fun tintColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
