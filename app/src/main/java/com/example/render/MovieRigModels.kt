package com.example.render

import android.graphics.Color
import com.example.data.model.AvatarStyle
import com.example.data.model.Emotion
import com.example.data.model.StageAction
import com.example.data.model.StageTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class HandPose {
    RELAXED,
    OPEN_PALM,
    POINTING,
    WAVE_PALM,
    FIST,
    CHIN_THINK,
    FACE_SHOCK,
    HOLD_PROP,
}

internal enum class StageProp {
    NONE,
    GOLD_COIN,
    PHONE,
    MUG,
    MEDICAL_CLIPBOARD,
    KEY,
    BOOK,
}

internal data class Point2D(val x: Float, val y: Float)

internal data class SceneLighting(
    val rimColor: Int,
    val rimAlpha: Int,
    val keyTint: Int,
    val shadowTint: Int,
    val beamColor: Int,
    val bokehColor: Int,
)

internal data class HumanPose(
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
    val asymmetricBrow: Float = 0f,
    val laughBounce: Float = 0f,
    val showShockLines: Boolean = false,
    val showTears: Boolean = false,
)

internal object MovieRigHelper {
    fun resolveSceneLighting(theme: StageTheme): SceneLighting = when (theme) {
        StageTheme.CITY -> SceneLighting(
            rimColor = Color.parseColor("#FFB84D"),
            rimAlpha = 185,
            keyTint = Color.parseColor("#FFE4B8"),
            shadowTint = Color.parseColor("#13203B"),
            beamColor = Color.argb(38, 255, 198, 105),
            bokehColor = Color.argb(135, 255, 196, 92),
        )
        StageTheme.SUNSET -> SceneLighting(
            rimColor = Color.parseColor("#FF8F45"),
            rimAlpha = 195,
            keyTint = Color.parseColor("#FFD9B3"),
            shadowTint = Color.parseColor("#2A1633"),
            beamColor = Color.argb(42, 255, 148, 82),
            bokehColor = Color.argb(130, 255, 178, 102),
        )
        StageTheme.HOSPITAL -> SceneLighting(
            rimColor = Color.parseColor("#5EEAD4"),
            rimAlpha = 165,
            keyTint = Color.parseColor("#FFF5EC"),
            shadowTint = Color.parseColor("#132E3C"),
            beamColor = Color.argb(32, 125, 226, 232),
            bokehColor = Color.argb(105, 94, 234, 212),
        )
        StageTheme.SPACE -> SceneLighting(
            rimColor = Color.parseColor("#38BDF8"),
            rimAlpha = 200,
            keyTint = Color.parseColor("#E0F2FE"),
            shadowTint = Color.parseColor("#0D1230"),
            beamColor = Color.argb(40, 56, 189, 248),
            bokehColor = Color.argb(145, 125, 211, 252),
        )
        StageTheme.LIVING_ROOM -> SceneLighting(
            rimColor = Color.parseColor("#FCD34D"),
            rimAlpha = 175,
            keyTint = Color.parseColor("#FFEDD5"),
            shadowTint = Color.parseColor("#24192C"),
            beamColor = Color.argb(34, 253, 224, 130),
            bokehColor = Color.argb(115, 253, 214, 125),
        )
        StageTheme.PARK, StageTheme.VILLAGE, StageTheme.CLASSROOM -> SceneLighting(
            rimColor = Color.parseColor("#FDE68A"),
            rimAlpha = 170,
            keyTint = Color.parseColor("#FFF4DF"),
            shadowTint = Color.parseColor("#1D2432"),
            beamColor = Color.argb(34, 255, 240, 184),
            bokehColor = Color.argb(110, 254, 232, 154),
        )
    }

    fun inferProp(
        dialogue: String,
        theme: StageTheme,
        action: StageAction,
        avatar: AvatarStyle,
    ): StageProp {
        if (action == StageAction.SHOCK || action == StageAction.CRY || action == StageAction.THINK || action == StageAction.DANCE) {
            return StageProp.NONE
        }
        val lower = dialogue.lowercase()
        return when {
            containsAny(lower, "funguo", "ufunguo", "mlango", "kufuli", "key") -> StageProp.KEY
            containsAny(lower, "pesa", "shilingi", "coin", "dhahabu", "bahati", "tajiri", "sarafu", "wish", "bilioni") -> StageProp.GOLD_COIN
            containsAny(lower, "simu", "piga", "whatsapp", "tiktok", "ujumbe", "picha", "video", "phone", "call") -> StageProp.PHONE
            containsAny(lower, "chai", "kahawa", "maji", "kikombe", "kunywa", "coffee", "tea", "mug") -> StageProp.MUG
            containsAny(lower, "vipimo", "dawa", "sindano", "mgonjwa", "daktari", "dokta", "clinic") ||
                (theme == StageTheme.HOSPITAL && avatar == AvatarStyle.ELDER) -> StageProp.MEDICAL_CLIPBOARD
            containsAny(lower, "kitabu", "mtihani", "shule", "darasa", "kusoma", "book", "exam") ||
                (theme == StageTheme.CLASSROOM && action == StageAction.TALK) -> StageProp.BOOK
            else -> StageProp.NONE
        }
    }

    fun computeHumanPose(
        action: StageAction,
        emotion: Emotion,
        mouthOpen: Float,
        isSpeaking: Boolean,
        faceRight: Boolean,
        anchorX: Float,
        speakerAnchorX: Float,
        speakerAction: StageAction,
        activeProp: StageProp,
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
            val breath = sin(tSec * 2.3f + anchorX * 0.01f)
            val reactNod = if (speakerAction == StageAction.TALK || speakerAction == StageAction.NOD) {
                sin(tSec * 3.1f + 0.7f).coerceAtLeast(0f) * 2.2f * scale
            } else {
                0f
            }

            return when (speakerAction) {
                StageAction.ANGRY_POINT -> HumanPose(
                    torsoLeanDeg = -dirToSpeaker * 7f,
                    headTiltDeg = -dirToSpeaker * 4.5f,
                    headNodY = breath * 1.5f * scale,
                    lShoulderDeg = 24f,
                    lElbowDeg = -68f,
                    rShoulderDeg = -30f,
                    rElbowDeg = 76f,
                    lHipDeg = 7f,
                    lKneeDeg = 6f,
                    rHipDeg = -8f,
                    rKneeDeg = 8f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = dirToSpeaker,
                    eyeSquint = 0.14f,
                )
                StageAction.LAUGH -> HumanPose(
                    torsoLeanDeg = dirToSpeaker * 2.5f,
                    headTiltDeg = dirToSpeaker * 4.5f + sin(tSec * 7f) * 2.8f,
                    headNodY = abs(sin(tSec * 7f)) * 2.4f * scale,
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
                    eyeSquint = 0.48f,
                )
                StageAction.SHOCK -> HumanPose(
                    torsoLeanDeg = -dirToSpeaker * 5f,
                    headTiltDeg = -dirToSpeaker * 3.5f,
                    lShoulderDeg = 28f,
                    lElbowDeg = -88f,
                    rShoulderDeg = -24f,
                    rElbowDeg = 72f,
                    lHipDeg = 6f,
                    lKneeDeg = 6f,
                    rHipDeg = -6f,
                    rKneeDeg = 6f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = dirToSpeaker,
                )
                StageAction.CRY -> HumanPose(
                    torsoLeanDeg = dirToSpeaker * 5f,
                    headTiltDeg = dirToSpeaker * 7f,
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
                else -> HumanPose(
                    torsoLeanDeg = dirToSpeaker * 2.5f + breath * 1.1f,
                    headTiltDeg = dirToSpeaker * 3.8f + breath * 1.4f,
                    headNodY = reactNod + breath * 1.2f * scale,
                    lShoulderDeg = 12f + breath * 2f,
                    lElbowDeg = -28f,
                    rShoulderDeg = -14f - breath * 2f,
                    rElbowDeg = 24f,
                    lHipDeg = 5f,
                    lKneeDeg = 2f,
                    rHipDeg = -5f,
                    rKneeDeg = 0f,
                    eyeLookX = dirToSpeaker,
                    asymmetricBrow = if ((tSec.toInt() % 5) == 0) 0.45f else 0f,
                )
            }
        }

        val look = if (faceRight) 1f else -1f
        val speechPulse = 0.45f + mouthOpen * 0.55f
        val hasProp = activeProp != StageProp.NONE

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
                    rShoulderDeg = if (hasProp) -34f else stride * 30f,
                    rElbowDeg = if (hasProp) 68f else 28f,
                    lHipDeg = stride * 24f,
                    lKneeDeg = (stride * 18f).coerceAtLeast(0f),
                    rHipDeg = -stride * 24f,
                    rKneeDeg = (-stride * 18f).coerceAtLeast(0f),
                    lHand = HandPose.OPEN_PALM,
                    rHand = if (hasProp) HandPose.HOLD_PROP else HandPose.OPEN_PALM,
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
                    eyeSquint = 0.28f,
                )
            }

            StageAction.LAUGH -> {
                val bellyShake = sin(lineSec * 15f)
                val kneePump = 14f + abs(bellyShake) * 14f
                HumanPose(
                    torsoLeanDeg = -look * 10f + bellyShake * 3.8f,
                    headTiltDeg = -look * 11f + bellyShake * 5.2f,
                    headNodY = abs(bellyShake) * 4.8f * scale,
                    lShoulderDeg = 22f + bellyShake * 6f,
                    lElbowDeg = -98f,
                    rShoulderDeg = -28f - bellyShake * 8f,
                    rElbowDeg = 92f,
                    lHipDeg = -12f,
                    lKneeDeg = kneePump,
                    rHipDeg = 10f,
                    rKneeDeg = kneePump,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = 0.82f,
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
                    eyeSquint = 0.56f,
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
                    eyeSquint = 0.30f,
                )
            }

            StageAction.THINK -> {
                val ponder = sin(lineSec * 2.6f)
                HumanPose(
                    torsoLeanDeg = -look * 4.5f,
                    headTiltDeg = -look * 9.5f + ponder * 2.5f,
                    headNodY = -1.5f * scale,
                    lShoulderDeg = 20f,
                    lElbowDeg = -84f,
                    rShoulderDeg = -28f,
                    rElbowDeg = 124f + ponder * 5f,
                    lHipDeg = 6f,
                    lKneeDeg = 4f,
                    rHipDeg = -5f,
                    rKneeDeg = 10f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = HandPose.CHIN_THINK,
                    eyeLookX = look * 0.55f,
                    eyeLookY = -0.7f,
                    eyeSquint = 0.22f,
                    asymmetricBrow = 0.85f,
                )
            }

            StageAction.SHOCK -> {
                val gaspBounce = (1f - (lineSec / 0.35f).coerceIn(0f, 1f))
                HumanPose(
                    hopLiftY = gaspBounce * 12f * scale,
                    torsoLeanDeg = -look * 10.5f,
                    headTiltDeg = -look * 5.5f,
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
                    eyeSquint = 0.32f,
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
                    rShoulderDeg = if (hasProp) -38f else -20f,
                    rElbowDeg = if (hasProp) 82f else 54f,
                    lHipDeg = 5f,
                    lKneeDeg = 2f,
                    rHipDeg = -5f,
                    rKneeDeg = 2f,
                    lHand = HandPose.OPEN_PALM,
                    rHand = if (hasProp) HandPose.HOLD_PROP else HandPose.OPEN_PALM,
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
                    eyeSquint = 0.38f,
                )
            }

            StageAction.TALK -> {
                val gesture1 = sin(lineSec * 6.2f) * speechPulse
                val gesture2 = cos(lineSec * 4.8f) * speechPulse
                val emotionSquint = if (emotion == Emotion.HAPPY || emotion == Emotion.EXCITED) 0.28f else 0f
                HumanPose(
                    torsoLeanDeg = look * 3.5f + gesture2 * 2.5f,
                    headTiltDeg = look * 2.5f + sin(lineSec * 3.6f) * 4f,
                    headNodY = abs(sin(lineSec * 5.2f)) * 2.2f * scale * speechPulse,
                    lShoulderDeg = 16f + gesture1 * 20f,
                    lElbowDeg = -56f - abs(gesture2) * 26f,
                    rShoulderDeg = if (hasProp) -42f + gesture1 * 10f else -22f - gesture2 * 26f,
                    rElbowDeg = if (hasProp) 86f + gesture2 * 10f else 64f + abs(gesture1) * 28f,
                    lHipDeg = 5f,
                    lKneeDeg = 4f * abs(gesture2),
                    rHipDeg = -6f,
                    rKneeDeg = 4f * abs(gesture1),
                    lHand = HandPose.OPEN_PALM,
                    rHand = if (hasProp) HandPose.HOLD_PROP else HandPose.OPEN_PALM,
                    eyeLookX = look,
                    eyeSquint = emotionSquint,
                    asymmetricBrow = if (emotion == Emotion.NEUTRAL && !hasProp && lineSec > 1.2f) 0.4f else 0f,
                )
            }
        }
    }

    private fun containsAny(text: String, vararg terms: String): Boolean = terms.any { text.contains(it) }

    fun tintColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun blendWithAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
