package io.github.grzesiekkedzior.tunescape.playback

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Opt-in fixture generation with the already installed Android platform encoder. */
internal fun generateSyntheticAacFixtures(context: Context) {
    val directory = File(context.cacheDir, "synthetic-aac").apply { mkdirs() }
    val specs = listOf(
        AacFixture("he-v1", CodecProfileLevel.AACObjectHE, 48_000, 2),
        AacFixture("he-v2", CodecProfileLevel.AACObjectHE_PS, 32_000, 1),
    )
    specs.forEach { spec ->
        File(directory, "${spec.name}.aac").writeBytes(encodeSyntheticAac(spec))
    }
}

private data class AacFixture(val name: String, val profile: Int, val bitrate: Int, val coreChannels: Int)

private fun encodeSyntheticAac(spec: AacFixture): ByteArray {
    val sampleRate = 44_100
    val frames = sampleRate * 6
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
        setInteger(MediaFormat.KEY_BIT_RATE, spec.bitrate)
        setInteger(MediaFormat.KEY_AAC_PROFILE, spec.profile)
    }
    val name = checkNotNull(MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)) {
        "No platform encoder for profile ${spec.profile}."
    }
    val codec = MediaCodec.createByCodecName(name)
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val output = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        val deadline = SystemClock.elapsedRealtime() + 15_000
        var framesSent = 0
        var sentEos = false
        while (SystemClock.elapsedRealtime() < deadline) {
            if (!sentEos) {
                val slot = codec.dequeueInputBuffer(5_000)
                if (slot >= 0) {
                    val pcm = checkNotNull(codec.getInputBuffer(slot)).order(ByteOrder.nativeOrder())
                    val count = minOf(pcm.remaining() / 4, frames - framesSent, 1024)
                    repeat(count) { index ->
                        val phase = 2 * PI * (framesSent + index) / sampleRate
                        pcm.putShort((3200 * sin(523.25 * phase)).toInt().toShort())
                        pcm.putShort((2800 * sin(659.25 * phase)).toInt().toShort())
                    }
                    sentEos = count == 0
                    codec.queueInputBuffer(slot, 0, count * 4, framesSent * 1_000_000L / sampleRate,
                        if (sentEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    framesSent += count
                }
            }
            val slot = codec.dequeueOutputBuffer(info, 5_000)
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val csd = codec.outputFormat.getByteBuffer("csd-0")?.duplicate()
                val config = csd?.let { ByteArray(it.remaining()).also(it::get) }
                Log.i(PROGRESSIVE_TEST_TAG, "generator=${spec.name} encoder=$name " +
                    "requested_aot=${spec.profile} csd=${config?.joinToString("") { "%02x".format(it) }}")
            }
            if (slot >= 0) {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val buffer = checkNotNull(codec.getOutputBuffer(slot)).apply {
                        limit(info.offset + info.size)
                        position(info.offset)
                    }
                    output.write(adtsHeader(info.size, spec.coreChannels))
                    output.write(ByteArray(info.size).also(buffer::get))
                }
                codec.releaseOutputBuffer(slot, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    check(output.size() > 0)
                    return output.toByteArray()
                }
            }
        }
        error("Platform AAC fixture encoding did not finish in time.")
    } finally {
        codec.release()
    }
}

// ADTS signals the 22.05 kHz AAC-LC core. SBR and PS remain in the encoded access units.
private fun adtsHeader(payloadLength: Int, channels: Int): ByteArray {
    val length = payloadLength + 7
    require(length in 8..8191)
    val samplingIndex = 7
    return byteArrayOf(0xff.toByte(), 0xf1.toByte(), ((1 shl 6) or (samplingIndex shl 2) or (channels shr 2)).toByte(),
        (((channels and 3) shl 6) or (length shr 11)).toByte(), (length shr 3).toByte(),
        (((length and 7) shl 5) or 31).toByte(), 0xfc.toByte())
}
