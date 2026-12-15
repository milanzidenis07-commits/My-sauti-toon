package com.example.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.model.AnimationStyle
import com.example.data.model.AvatarStyle
import com.example.data.model.Emotion
import com.example.data.model.ScriptCharacter
import com.example.data.model.StageAction
import com.example.data.model.StageTheme
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object CharacterRenderer {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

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
        stageTheme: StageTheme = StageTheme.LIVING_ROOM,
        activeDialogue: String = "",
    ) {
        val accentColor = StageRenderer.parseColorSafe(character.colorHex, Color.parseColor("#FF5E3A"))
        val tSec = totalElapsedMs / 1000f
        val lineSec = lineElapsedMs / 1000f
        val lookDir = if (faceRight) 1f else -1f
        val avatar = character.resolvedAvatar()
        val lighting = MovieRigHelper.resolveSceneLighting(stageTheme)
        val activeProp = if (isSpeaking) {
            MovieRigHelper.inferProp(activeDialogue, stageTheme, action, avatar)
        } else {
            StageProp.NONE
        }

        val pose = MovieRigHelper.computeHumanPose(
            action = action,
            emotion = emotion,
            mouthOpen = mouthOpen,
            isSpeaking = isSpeaking,
            faceRight = faceRight,
            anchorX = anchorX,
            speakerAnchorX = speakerAnchorX,
            speakerAction = speakerAction,
            activeProp = activeProp,
            lineSec = lineSec,
            tSec = tSec,
            scale = scale,
        )

        val cx = anchorX + pose.offsetX
        val toonOutline = style == AnimationStyle.STORY_CARTOON
        val outlineColor = Color.parseColor("#1B1622")
        val outlineW = (1.6f * scale).coerceIn(1.2f, 3.8f)

        // Exact 2-bone leg kinematics anchored flush on groundY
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

        val lowestRawSoleY = max(lAnkle.y, rAnkle.y) + soleDrop
        val groundingShiftY = (groundY - lowestRawSoleY) - pose.hopLiftY

        val gLHip = Point2D(lHip.x, lHip.y + groundingShiftY)
        val gLKnee = Point2D(lKnee.x, lKnee.y + groundingShiftY)
        val gLAnkle = Point2D(lAnkle.x, lAnkle.y + groundingShiftY)
        val gRHip = Point2D(rHip.x, rHip.y + groundingShiftY)
        val gRKnee = Point2D(rKnee.x, rKnee.y + groundingShiftY)
        val gRAnkle = Point2D(rAnkle.x, rAnkle.y + groundingShiftY)
        val gPelvisY = rawPelvisY + groundingShiftY

        MoviePropRenderer.drawGroundedFloorShadows(
            canvas = canvas,
            cx = cx,
            groundY = groundY,
            lFootX = gLAnkle.x,
            rFootX = gRAnkle.x,
            hopLiftY = pose.hopLiftY,
            scale = scale,
            isSpeaking = isSpeaking,
        )

        if (isSpeaking) {
            fillPaint.shader = RadialGradient(
                cx,
                gPelvisY - 56f * scale,
                98f * scale,
                MovieRigHelper.blendWithAlpha(lighting.rimColor, 48),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, gPelvisY - 56f * scale, 98f * scale, fillPaint)
            fillPaint.shader = null
        }

        val pantColor = resolveTrouserColor(avatar)
        val shoeColor = resolveShoeColor(avatar, accentColor)
        MoviePropRenderer.drawArticulatedLeg(canvas, gLHip, gLKnee, gLAnkle, scale, pantColor, shoeColor, pose.eyeLookX >= 0f, toonOutline, outlineColor, outlineW)
        MoviePropRenderer.drawArticulatedLeg(canvas, gRHip, gRKnee, gRAnkle, scale, pantColor, shoeColor, pose.eyeLookX >= 0f, toonOutline, outlineColor, outlineW)

        val skinTone = resolveSkinTone(avatar)
        val sleeveColor = resolveJacketColor(avatar, accentColor)
        val hairColor = resolveHairColor(avatar)

        canvas.save()
        canvas.rotate(pose.torsoLeanDeg, cx, gPelvisY)

        val shoulderY = gPelvisY - 54f * scale
        val shoulderHalfW = if (avatar == AvatarStyle.HERO_GIRL) 21f * scale else 25f * scale
        val lShoulder = Point2D(cx - shoulderHalfW, shoulderY)
        val rShoulder = Point2D(cx + shoulderHalfW, shoulderY)

        MoviePropRenderer.drawArticulatedArm(
            canvas = canvas,
            shoulder = lShoulder,
            shoulderDeg = pose.lShoulderDeg,
            elbowDeg = pose.lElbowDeg,
            scale = scale,
            sleeveColor = sleeveColor,
            skinColor = skinTone,
            lighting = lighting,
            handPose = pose.lHand,
            prop = StageProp.NONE,
            tSec = tSec,
            isLeft = true,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        MoviePropRenderer.drawTailoredTorso(
            canvas = canvas,
            cx = cx,
            pelvisY = gPelvisY,
            shoulderY = shoulderY,
            scale = scale,
            avatar = avatar,
            stageTheme = stageTheme,
            jacketColor = sleeveColor,
            accentColor = accentColor,
            skinColor = skinTone,
            lighting = lighting,
            mouthOpen = mouthOpen,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        // Sculpted neck + jawline contact shadow
        val neckBottomY = shoulderY + 4f * scale
        val neckTopY = shoulderY - 16f * scale
        val neckHalfW = if (avatar == AvatarStyle.HERO_GIRL) 7.5f * scale else 9.2f * scale
        val neckRect = RectF(cx - neckHalfW, neckTopY, cx + neckHalfW, neckBottomY)
        fillPaint.shader = LinearGradient(
            neckRect.left, neckTopY, neckRect.right, neckBottomY,
            MovieRigHelper.tintColor(skinTone, 0.86f),
            MovieRigHelper.tintColor(skinTone, 1.04f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(neckRect, 5f * scale, 5f * scale, fillPaint)
        fillPaint.shader = null
        fillPaint.color = Color.argb(68, 30, 12, 8)
        canvas.drawOval(RectF(cx - neckHalfW * 1.15f, neckTopY - 2f * scale, cx + neckHalfW * 1.15f, neckTopY + 8.5f * scale), fillPaint)

        val headCenterY = shoulderY - 43f * scale + pose.headNodY
        val isBlinking = ((totalElapsedMs + (anchorX.toLong() * 7L)) % 3400L) < 125L

        canvas.save()
        canvas.rotate(pose.headTiltDeg, cx, shoulderY - 12f * scale)
        MovieFaceRenderer.drawSculptedHumanHead(
            canvas = canvas,
            avatar = avatar,
            cx = cx,
            cy = headCenterY,
            scale = scale,
            skinColor = skinTone,
            hairColor = hairColor,
            accentColor = accentColor,
            lighting = lighting,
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

        MoviePropRenderer.drawArticulatedArm(
            canvas = canvas,
            shoulder = rShoulder,
            shoulderDeg = pose.rShoulderDeg,
            elbowDeg = pose.rElbowDeg,
            scale = scale,
            sleeveColor = sleeveColor,
            skinColor = skinTone,
            lighting = lighting,
            handPose = pose.rHand,
            prop = activeProp,
            tSec = tSec,
            isLeft = false,
            toonOutline = toonOutline,
            outlineColor = outlineColor,
            outlineW = outlineW,
        )

        canvas.restore()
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

    private fun resolveTrouserColor(avatar: AvatarStyle): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#1E293B")
        AvatarStyle.HERO_GIRL -> Color.parseColor("#273043")
        AvatarStyle.ROBOT -> Color.parseColor("#334155")
        else -> Color.parseColor("#1F2937")
    }

    private fun resolveShoeColor(avatar: AvatarStyle, accentColor: Int): Int = when (avatar) {
        AvatarStyle.ELDER -> Color.parseColor("#4B2E1E")
        else -> accentColor
    }
}
