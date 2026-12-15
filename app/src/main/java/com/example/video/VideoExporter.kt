package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.core.content.FileProvider
import com.example.audio.ScriptVoicePlayer
import com.example.data.model.AnimationProject
import com.example.data.model.AnimationStyle
import com.example.data.model.DramaChapter
import com.example.data.model.ScriptCharacter
import com.example.data.model.ScriptLine
import com.example.data.model.StageTheme
import com.example.render.StageBackdropCache
import com.example.render.StageRenderState
import com.example.render.StageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

data class ExportedVideo(
    val file: File,
    val title: String,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val durationMs: Long,
)

enum class ExportQuality(
    val shortSide: Int,
    val longSide: Int,
    val fps: Int,
    val bitrate: Int,
    val label: String,
) {
    HD_720P(720, 1280, 30, 4_500_000, "720p HD"),
    FULL_HD_1080P(1080, 1920, 30, 7_500_000, "1080p Full HD"),
}

enum class ExportAspectRatio(val label: String) {
    PORTRAIT_9_16("9:16 TikTok"),
    LANDSCAPE_16_9("16:9 YouTube"),
    ;

    fun dimensions(quality: ExportQuality): Pair<Int, Int> = when (this) {
        PORTRAIT_9_16 -> quality.shortSide to quality.longSide
        LANDSCAPE_16_9 -> quality.longSide to quality.shortSide
    }
}

sealed interface ExportProgress {
    data class Running(val stepLabel: String, val progress: Float) : ExportProgress
    data class Success(val video: ExportedVideo) : ExportProgress
    data class Error(val message: String) : ExportProgress
}

private data class RenderedLineSegment(
    val line: ScriptLine,
    val sceneTheme: StageTheme,
    val chapterBanner: String?,
    val pcmSamples: ShortArray,
    val speechDurationMs: Long,
    val totalDurationMs: Long,
)

object VideoExporter {
    private const val TAG = "VideoExporter"
    private const val AUDIO_SAMPLE_RATE = 22050
    private const val AUDIO_BITRATE = 96_000

    fun videosDir(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(base, "SautiToon").apply { if (!exists()) mkdirs() }
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun listExportedVideos(context: Context): List<ExportedVideo> {
        val dir = videosDir(context)
        val files = dir.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
            ?: return emptyList()
        return files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                ExportedVideo(
                    file = file,
                    title = file.nameWithoutExtension.replace('_', ' '),
                    sizeBytes = file.length(),
                    createdAtMs = file.lastModified(),
                    durationMs = readDurationMs(file),
                )
            }
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun exportProjectToMp4(
        context: Context,
        project: AnimationProject,
        chapters: List<DramaChapter> = emptyList(),
        voicePlayer: ScriptVoicePlayer,
        quality: ExportQuality = ExportQuality.HD_720P,
        aspectRatio: ExportAspectRatio = ExportAspectRatio.PORTRAIT_9_16,
        animationStyle: AnimationStyle = project.resolvedAnimationStyle(),
        showSubtitles: Boolean = true,
        showSpeechBubbles: Boolean = false,
        exportTitle: String = project.title,
        onProgress: (String, Float) -> Unit,
    ): Result<ExportedVideo> = withContext(Dispatchers.Default) {
        val tempFiles = mutableListOf<File>()
        val backdropCache = StageBackdropCache(context)
        try {
            val activeChapters = if (chapters.isNotEmpty()) {
                chapters.sortedBy { it.chapterNumber }.filter { it.lines.isNotEmpty() }
            } else if (project.lines.isNotEmpty()) {
                listOf(
                    DramaChapter(
                        id = "legacy",
                        projectId = project.id,
                        chapterNumber = 1L,
                        title = project.title.ifBlank { "Sura ya 1" },
                        stageTheme = project.stageTheme,
                        lines = project.lines,
                    )
                )
            } else {
                emptyList()
            }

            val totalLines = activeChapters.sumOf { it.lines.size }
            if (totalLines == 0) {
                return@withContext Result.failure(IllegalArgumentException("Hakuna mistari ya script ya kutengeneza video."))
            }
            val charMap = project.characters.associateBy { it.id }
            val fallbackChar = project.characters.firstOrNull() ?: ScriptCharacter(id = "default", name = "Msimulizi")

            // 1. Synthesize each line's voice to WAV across selected chapters
            val segments = mutableListOf<RenderedLineSegment>()
            var globalIdx = 0
            activeChapters.forEach { chapter ->
                val chapterTitle = chapter.title.ifBlank { "Sura ya ${chapter.chapterNumber}" }
                chapter.lines.forEachIndexed { lineIdxInChapter, line ->
                    coroutineContext.ensureActive()
                    onProgress("Kuandaa sauti (${globalIdx + 1}/$totalLines)...", (globalIdx.toFloat() / totalLines) * 0.30f)

                    val character = charMap[line.characterId] ?: fallbackChar
                    val wavFile = File(context.cacheDir, "sautitoon_tts_${System.currentTimeMillis()}_$globalIdx.wav")
                    tempFiles.add(wavFile)

                    val synthesized = voicePlayer.synthesizeLineToWav(line.dialogue, character, wavFile)
                    val speechPcm = if (synthesized) {
                        readWavAsMonoPcm(wavFile, AUDIO_SAMPLE_RATE)
                    } else {
                        ShortArray(0)
                    }

                    val effectiveSpeechPcm = if (speechPcm.isNotEmpty()) {
                        speechPcm
                    } else {
                        val estMs = ScriptVoicePlayer.estimateDurationMs(line.dialogue, character.voiceRate)
                        ShortArray(((estMs * AUDIO_SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(AUDIO_SAMPLE_RATE))
                    }

                    val speechDurationMs = (effectiveSpeechPcm.size * 1000L) / AUDIO_SAMPLE_RATE
                    val pauseSamples = ((line.pauseAfterMs.coerceIn(150L, 3000L) * AUDIO_SAMPLE_RATE) / 1000L).toInt()
                    val combinedPcm = ShortArray(effectiveSpeechPcm.size + pauseSamples)
                    effectiveSpeechPcm.copyInto(combinedPcm, 0)

                    segments.add(
                        RenderedLineSegment(
                            line = line,
                            sceneTheme = line.resolvedSceneOverride() ?: chapter.resolvedStageTheme(),
                            chapterBanner = if (lineIdxInChapter == 0) chapterTitle else null,
                            pcmSamples = combinedPcm,
                            speechDurationMs = speechDurationMs,
                            totalDurationMs = (combinedPcm.size * 1000L) / AUDIO_SAMPLE_RATE,
                        )
                    )
                    globalIdx++
                }
            }

            // Merge full audio PCM buffer
            val totalAudioSamples = segments.sumOf { it.pcmSamples.size }
            val fullPcm = ShortArray(totalAudioSamples)
            var audioOffset = 0
            segments.forEach { seg ->
                seg.pcmSamples.copyInto(fullPcm, audioOffset)
                audioOffset += seg.pcmSamples.size
            }

            val totalDurationMs = (totalAudioSamples * 1000L) / AUDIO_SAMPLE_RATE
            val totalFrames = ((totalDurationMs * quality.fps) / 1000L).toInt().coerceAtLeast(quality.fps)

            val safeName = exportTitle
                .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                .trim()
                .replace(' ', '_')
                .ifBlank { "SautiToon_Video" }
                .take(36)
            val outputFile = File(videosDir(context), "${safeName}_${System.currentTimeMillis()}.mp4")

            // 2. Encode Video & Audio into MP4
            encodeMp4(
                outputFile = outputFile,
                project = project,
                quality = quality,
                aspectRatio = aspectRatio,
                animationStyle = animationStyle,
                showSubtitles = showSubtitles,
                showSpeechBubbles = showSpeechBubbles,
                segments = segments,
                fullPcm = fullPcm,
                totalFrames = totalFrames,
                backdropCache = backdropCache,
                onProgress = onProgress,
            )

            val video = ExportedVideo(
                file = outputFile,
                title = exportTitle.ifBlank { safeName },
                sizeBytes = outputFile.length(),
                createdAtMs = outputFile.lastModified(),
                durationMs = readDurationMs(outputFile).takeIf { it > 0L } ?: totalDurationMs,
            )
            Result.success(video)
        } catch (e: Exception) {
            Log.e(TAG, "MP4 export failed", e)
            Result.failure(e)
        } finally {
            backdropCache.release()
            tempFiles.forEach { file ->
                try {
                    if (file.exists()) file.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun encodeMp4(
        outputFile: File,
        project: AnimationProject,
        quality: ExportQuality,
        aspectRatio: ExportAspectRatio,
        animationStyle: AnimationStyle,
        showSubtitles: Boolean,
        showSpeechBubbles: Boolean,
        segments: List<RenderedLineSegment>,
        fullPcm: ShortArray,
        totalFrames: Int,
        backdropCache: StageBackdropCache,
        onProgress: (String, Float) -> Unit,
    ) {
        val (videoWidth, videoHeight) = aspectRatio.dimensions(quality)
        val videoFps = quality.fps

        val videoCodecInfo = findEncoderInfo("video/avc")
            ?: throw IllegalStateException("Kifaa hakina H.264 video encoder.")
        val colorFormat = pickYuvColorFormat(videoCodecInfo)
        val isSemiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar

        val videoFormat = MediaFormat.createVideoFormat("video/avc", videoWidth, videoHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, quality.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, videoFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createByCodecName(videoCodecInfo.name)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        videoEncoder.start()

        val audioEncoder: MediaCodec? = try {
            val audioFormat = MediaFormat.createAudioFormat("audio/mp4a-latm", AUDIO_SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            MediaCodec.createEncoderByType("audio/mp4a-latm").apply {
                configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "AAC encoder unavailable, exporting video-only MP4", e)
            null
        }

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var muxerStarted = false

        val bitmap = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val argbPixels = IntArray(videoWidth * videoHeight)
        val yuvBuffer = ByteArray(videoWidth * videoHeight * 3 / 2)

        try {
            val videoBufferInfo = MediaCodec.BufferInfo()
            val audioBufferInfo = MediaCodec.BufferInfo()

            var segmentIdx = 0
            var segmentStartMs = 0L

            // Helper to drain output buffers
            fun drainEncoder(
                encoder: MediaCodec,
                bufferInfo: MediaCodec.BufferInfo,
                isVideo: Boolean,
                endOfStream: Boolean,
            ): Boolean {
                var sawEos = false
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val newFormat = encoder.outputFormat
                        if (isVideo) {
                            videoTrackIndex = muxer.addTrack(newFormat)
                        } else {
                            audioTrackIndex = muxer.addTrack(newFormat)
                        }
                        val audioReady = audioEncoder == null || audioTrackIndex >= 0
                        if (!muxerStarted && videoTrackIndex >= 0 && audioReady) {
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val encodedData = encoder.getOutputBuffer(outIdx)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && encodedData != null && muxerStarted) {
                            val trackIdx = if (isVideo) videoTrackIndex else audioTrackIndex
                            if (trackIdx >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIdx, encodedData, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawEos = true
                            break
                        }
                    }
                }
                return sawEos
            }

            // Pre-queue audio if available while waiting for both tracks to register format
            var audioSamplePos = 0
            val chunkSamples = 1024
            var audioInputDone = audioEncoder == null
            var audioOutputDone = audioEncoder == null

            fun feedAudioChunk() {
                val aEnc = audioEncoder ?: return
                if (audioInputDone) return
                val inIdx = aEnc.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val inputBuf = aEnc.getInputBuffer(inIdx) ?: return
                    inputBuf.clear()
                    if (audioSamplePos >= fullPcm.size) {
                        val ptsUs = (audioSamplePos * 1_000_000L) / AUDIO_SAMPLE_RATE
                        aEnc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        audioInputDone = true
                    } else {
                        val count = min(chunkSamples, fullPcm.size - audioSamplePos)
                        val byteBuf = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until count) {
                            byteBuf.putShort(fullPcm[audioSamplePos + i])
                        }
                        inputBuf.put(byteBuf.array())
                        val ptsUs = (audioSamplePos * 1_000_000L) / AUDIO_SAMPLE_RATE
                        aEnc.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                        audioSamplePos += count
                    }
                }
            }

            // Encode video frames
            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeMs = (frameIdx * 1000L) / videoFps

                while (segmentIdx < segments.size - 1 && timeMs >= segmentStartMs + segments[segmentIdx].totalDurationMs) {
                    segmentStartMs += segments[segmentIdx].totalDurationMs
                    segmentIdx++
                }

                val currentSeg = segments[segmentIdx]
                val lineElapsedMs = (timeMs - segmentStartMs).coerceAtLeast(0L)
                val isSpeakingInSegment = lineElapsedMs <= currentSeg.speechDurationMs
                val mouthOpen = if (isSpeakingInSegment) {
                    sampleEnvelope(fullPcm, timeMs, AUDIO_SAMPLE_RATE)
                } else {
                    0f
                }

                StageRenderer.drawStageFrame(
                    canvas = canvas,
                    width = videoWidth.toFloat(),
                    height = videoHeight.toFloat(),
                    state = StageRenderState(
                        projectId = project.id,
                        projectTitle = project.title,
                        stageTheme = currentSeg.sceneTheme,
                        animationStyle = animationStyle,
                        characters = project.characters,
                        activeLine = currentSeg.line,
                        lineElapsedMs = lineElapsedMs,
                        totalElapsedMs = timeMs,
                        mouthOpen = mouthOpen,
                        showSubtitles = showSubtitles,
                        showSpeechBubbles = showSpeechBubbles,
                        chapterBanner = if (lineElapsedMs < 2400L) currentSeg.chapterBanner else null,
                    ),
                    backdropCache = backdropCache,
                )

                bitmap.getPixels(argbPixels, 0, videoWidth, 0, 0, videoWidth, videoHeight)
                argbToYuv420(argbPixels, videoWidth, videoHeight, yuvBuffer, isSemiPlanar)

                val inIdx = videoEncoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inputBuf = videoEncoder.getInputBuffer(inIdx)
                    if (inputBuf != null) {
                        inputBuf.clear()
                        inputBuf.put(yuvBuffer)
                        val ptsUs = (frameIdx * 1_000_000L) / videoFps
                        videoEncoder.queueInputBuffer(inIdx, 0, yuvBuffer.size, ptsUs, 0)
                    }
                }

                // Feed audio progressively so muxer can start once both formats emit
                if (!audioInputDone) {
                    repeat(2) {
                        feedAudioChunk()
                        if (audioEncoder != null && !audioOutputDone) {
                            audioOutputDone = drainEncoder(audioEncoder, audioBufferInfo, isVideo = false, endOfStream = false)
                        }
                    }
                }
                drainEncoder(videoEncoder, videoBufferInfo, isVideo = true, endOfStream = false)

                if (frameIdx % 4 == 0) {
                    val progress = 0.30f + (frameIdx.toFloat() / totalFrames) * 0.65f
                    onProgress("Kutengeneza video (${(progress * 100).toInt()}%)...", progress)
                }
            }

            // Signal video EOS
            val eosIdx = videoEncoder.dequeueInputBuffer(10_000L)
            if (eosIdx >= 0) {
                val ptsUs = (totalFrames * 1_000_000L) / videoFps
                videoEncoder.queueInputBuffer(eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }

            // Drain remaining audio & video
            while (!audioInputDone) {
                feedAudioChunk()
                if (audioEncoder != null && !audioOutputDone) {
                    audioOutputDone = drainEncoder(audioEncoder, audioBufferInfo, isVideo = false, endOfStream = false)
                }
            }
            if (audioEncoder != null && !audioOutputDone) {
                drainEncoder(audioEncoder, audioBufferInfo, isVideo = false, endOfStream = true)
            }
            drainEncoder(videoEncoder, videoBufferInfo, isVideo = true, endOfStream = true)
            onProgress("Kukamilisha MP4...", 0.99f)
        } finally {
            bitmap.recycle()
            try {
                videoEncoder.stop()
                videoEncoder.release()
            } catch (_: Exception) {
            }
            try {
                audioEncoder?.stop()
                audioEncoder?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun sampleEnvelope(pcm: ShortArray, timeMs: Long, sampleRate: Int): Float {
        if (pcm.isEmpty()) return 0f
        val center = ((timeMs * sampleRate) / 1000L).toInt().coerceIn(0, pcm.lastIndex)
        val window = (sampleRate / 25).coerceAtLeast(64)
        val start = (center - window / 2).coerceAtLeast(0)
        val end = (center + window / 2).coerceAtMost(pcm.lastIndex)
        var sumSq = 0.0
        var count = 0
        for (i in start..end) {
            val s = pcm[i].toDouble() / 32768.0
            sumSq += s * s
            count++
        }
        val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
        // Boost vocal RMS into a snappy 0..1 mouth opening
        return (rms * 4.5f).coerceIn(0f, 1f)
    }

    private fun readWavAsMonoPcm(file: File, targetRate: Int): ShortArray {
        val bytes = try {
            file.readBytes()
        } catch (_: Exception) {
            return ShortArray(0)
        }
        if (bytes.size < 44) return ShortArray(0)

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var srcRate = targetRate
        var channels = 1
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            pos += 8
            if (chunkId == "fmt " && pos + 16 <= bytes.size) {
                channels = buf.getShort(pos + 2).toInt().coerceAtLeast(1)
                srcRate = buf.getInt(pos + 4).coerceAtLeast(8000)
                bitsPerSample = buf.getShort(pos + 14).toInt().coerceAtLeast(8)
            } else if (chunkId == "data") {
                dataOffset = pos
                dataSize = chunkSize.coerceAtMost(bytes.size - pos).coerceAtLeast(0)
                break
            }
            pos += chunkSize
            if (chunkSize % 2 != 0) pos++
        }

        if (dataOffset < 0 || dataSize <= 0 || bitsPerSample != 16) return ShortArray(0)
        val frameBytes = channels * 2
        val frameCount = dataSize / frameBytes
        if (frameCount <= 0) return ShortArray(0)

        val mono = ShortArray(frameCount)
        for (i in 0 until frameCount) {
            var sum = 0
            for (c in 0 until channels) {
                sum += buf.getShort(dataOffset + i * frameBytes + c * 2).toInt()
            }
            mono[i] = (sum / channels).toShort()
        }

        if (srcRate == targetRate) return mono

        // Linear resample to targetRate
        val targetCount = ((frameCount.toLong() * targetRate) / srcRate).toInt().coerceAtLeast(1)
        val resampled = ShortArray(targetCount)
        val ratio = (frameCount - 1).toDouble() / (targetCount - 1).coerceAtLeast(1)
        for (i in 0 until targetCount) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, frameCount - 1)
            val idx1 = (idx0 + 1).coerceAtMost(frameCount - 1)
            val frac = srcPos - idx0
            val v = mono[idx0] * (1.0 - frac) + mono[idx1] * frac
            resampled[i] = v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return resampled
    }

    private fun findEncoderInfo(mimeType: String): MediaCodecInfo? {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        return list.codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
    }

    private fun pickYuvColorFormat(codecInfo: MediaCodecInfo): Int {
        val caps = codecInfo.getCapabilitiesForType("video/avc")
        val supported = caps.colorFormats.toSet()
        return when {
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar in supported ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar in supported ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
            else -> MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        }
    }

    private fun argbToYuv420(
        argb: IntArray,
        width: Int,
        height: Int,
        yuv: ByteArray,
        semiPlanar: Boolean,
    ) {
        val frameSize = width * height
        var yIdx = 0
        var uvIdx = frameSize
        val uStart = frameSize
        val vStart = frameSize + frameSize / 4

        for (j in 0 until height) {
            for (i in 0 until width) {
                val pixel = argb[j * width + i]
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIdx++] = y.coerceIn(0, 255).toByte()

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (semiPlanar) {
                        yuv[uvIdx++] = u.coerceIn(0, 255).toByte()
                        yuv[uvIdx++] = v.coerceIn(0, 255).toByte()
                    } else {
                        val subIdx = (j / 2) * (width / 2) + (i / 2)
                        yuv[uStart + subIdx] = u.coerceIn(0, 255).toByte()
                        yuv[vStart + subIdx] = v.coerceIn(0, 255).toByte()
                    }
                }
            }
        }
    }
}
