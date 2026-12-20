package logcatx

import java.io.DataInputStream
import java.io.IOException
import org.bytedeco.ffmpeg.avcodec.AVCodecContext.FF_THREAD_SLICE
import org.bytedeco.ffmpeg.global.avcodec.*
import org.bytedeco.ffmpeg.global.avutil.*
import org.bytedeco.ffmpeg.global.swscale.*

internal data class VideoFrame(val size: ScreenSize, val pixels: ByteArray, val stride: Int)

// scrcpy 5.1 sends a codec id followed by 12-byte session or packet headers.
// A new session on rotation supersedes any pending codec configuration.
internal fun DataInputStream.readVideo(decode: (ByteArray) -> Unit) {
    if (readInt() != 0x68323634) throw IOException("Expected H.264")
    var config = byteArrayOf()
    while (true) {
        val flags = readInt()
        val low = readInt()
        val length = readInt()
        if (flags < 0) {
            if (low !in 1..4096 || length !in 1..4096) throw IOException("Invalid video dimensions")
            config = byteArrayOf()
            continue
        }
        if (length !in 1..(8 * 1024 * 1024 - config.size)) throw IOException("Invalid video packet")
        val packet = config.copyOf(config.size + length)
        readFully(packet, config.size, length)
        if (flags and 0x40000000 != 0) {
            config = packet
        } else {
            decode(packet)
            config = byteArrayOf()
        }
    }
}

internal class VideoDecoder : AutoCloseable {
    private val codec = checkNotNull(avcodec_find_decoder(AV_CODEC_ID_H264))
    private val context = checkNotNull(avcodec_alloc_context3(codec))
    private val packet = checkNotNull(av_packet_alloc())
    private val frame = checkNotNull(av_frame_alloc())
    private val output = checkNotNull(av_frame_alloc())
    private val scaler = checkNotNull(sws_alloc_context())

    init {
        // Frame threading adds a frame of latency per worker. Use slice threading only.
        context.thread_count(2).thread_type(FF_THREAD_SLICE).flags(AV_CODEC_FLAG_LOW_DELAY)
        context.max_pixels(4096L * 4096)
        if (avcodec_open2(context, codec, null as org.bytedeco.ffmpeg.avutil.AVDictionary?) < 0) {
            close()
            throw IOException("Could not open H.264 decoder")
        }
    }

    fun decode(data: ByteArray, publish: (VideoFrame) -> Unit) {
        check(av_new_packet(packet, data.size) >= 0)
        try {
            packet.data().put(data, 0, data.size)
            if (avcodec_send_packet(context, packet) < 0) throw IOException("Invalid H.264 data")
        } finally {
            av_packet_unref(packet)
        }
        while (avcodec_receive_frame(context, frame) >= 0) {
            val size = ScreenSize(frame.width(), frame.height())
            if (output.width() != size.width || output.height() != size.height) {
                av_frame_unref(output)
                output.width(size.width).height(size.height).format(AV_PIX_FMT_BGRA)
                check(av_frame_get_buffer(output, 32) >= 0)
            }
            check(sws_scale_frame(scaler, output, frame) >= 0)
            val stride = output.linesize(0)
            val pixels = ByteArray(stride * size.height)
            output.data(0).get(pixels, 0, pixels.size)
            publish(VideoFrame(size, pixels, stride))
        }
    }

    override fun close() {
        sws_freeContext(scaler)
        av_frame_free(output)
        av_frame_free(frame)
        av_packet_free(packet)
        avcodec_free_context(context)
    }
}
