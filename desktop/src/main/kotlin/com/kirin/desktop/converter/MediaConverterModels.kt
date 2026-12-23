package com.kirin.desktop.converter

import kotlinx.serialization.Serializable

@Serializable
enum class MediaOutputType(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
}

@Serializable
enum class VideoContainer(val label: String, val extension: String) {
    MP4("MP4", "mp4"),
    MKV("MKV", "mkv"),
    WEBM("WebM", "webm"),
    MOV("MOV", "mov"),
    AVI("AVI", "avi"),
    FLV("FLV", "flv"),
}

@Serializable
enum class AudioContainer(val label: String, val extension: String) {
    MP3("MP3", "mp3"),
    M4A("M4A / AAC", "m4a"),
    OPUS("Opus", "opus"),
    OGG("Ogg Vorbis", "ogg"),
    FLAC("FLAC", "flac"),
    WAV("WAV", "wav"),
}

@Serializable
enum class VideoCodec(val label: String, val ffmpegName: String?) {
    AUTO("Auto", null),
    COPY("Copy / Remux", "copy"),
    H264("H.264 / AVC", "libx264"),
    HEVC("H.265 / HEVC", "libx265"),
    VP9("VP9", "libvpx-vp9"),
    AV1("AV1", "libaom-av1"),
}

@Serializable
enum class AudioCodec(val label: String, val ffmpegName: String?) {
    AUTO("Auto", null),
    COPY("Copy", "copy"),
    AAC("AAC", "aac"),
    MP3("MP3", "libmp3lame"),
    OPUS("Opus", "libopus"),
    VORBIS("Vorbis", "libvorbis"),
    FLAC("FLAC", "flac"),
    PCM("PCM", "pcm_s16le"),
}

@Serializable
data class MediaConverterSettings(
    val outputType: MediaOutputType = MediaOutputType.VIDEO,
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioContainer: AudioContainer = AudioContainer.MP3,
    val videoCodec: VideoCodec = VideoCodec.H264,
    val audioCodec: AudioCodec = AudioCodec.AAC,
    val videoBitrateKbps: Int? = null,
    val audioBitrateKbps: Int? = 192,
    val resolutionHeight: Int? = null,
    val fps: Int? = null,
    val crf: Int? = 23,
    val sampleRate: Int? = null,
    val audioChannels: Int? = null,
    val trimStartSeconds: Double? = null,
    val trimEndSeconds: Double? = null,
    val keepMetadata: Boolean = true,
    val keepSubtitles: Boolean = true,
    val removeAudio: Boolean = false,
    val fastRemux: Boolean = false,
) {
    val outputExtension: String
        get() = if (outputType == MediaOutputType.VIDEO) videoContainer.extension
        else audioContainer.extension
}

@Serializable
enum class MediaConverterPreset(val label: String, val description: String) {
    ORIGINAL("Original", "Keep source dimensions with a normal-quality encode."),
    HIGH_QUALITY("High Quality", "Prioritize visual and audio quality."),
    BALANCED("Balanced", "Balance output quality and file size."),
    SMALL_SIZE("Small Size", "Reduce resolution and bitrate to save space."),
    AUDIO_ONLY("Audio Only", "Extract or convert the audio track."),
    FAST_REMUX("Fast Remux", "Copy compatible streams without re-encoding."),
}

fun MediaConverterPreset.applyTo(current: MediaConverterSettings): MediaConverterSettings =
    when (this) {
        MediaConverterPreset.ORIGINAL -> current.copy(
            outputType = MediaOutputType.VIDEO,
            videoCodec = VideoCodec.H264,
            audioCodec = AudioCodec.AAC,
            videoBitrateKbps = null,
            resolutionHeight = null,
            fps = null,
            crf = 20,
            fastRemux = false,
        )
        MediaConverterPreset.HIGH_QUALITY -> current.copy(
            outputType = MediaOutputType.VIDEO,
            videoCodec = VideoCodec.H264,
            audioCodec = AudioCodec.AAC,
            videoBitrateKbps = null,
            resolutionHeight = null,
            fps = null,
            crf = 18,
            audioBitrateKbps = 256,
            fastRemux = false,
        )
        MediaConverterPreset.BALANCED -> current.copy(
            outputType = MediaOutputType.VIDEO,
            videoCodec = VideoCodec.H264,
            audioCodec = AudioCodec.AAC,
            videoBitrateKbps = null,
            resolutionHeight = null,
            fps = null,
            crf = 23,
            audioBitrateKbps = 192,
            fastRemux = false,
        )
        MediaConverterPreset.SMALL_SIZE -> current.copy(
            outputType = MediaOutputType.VIDEO,
            videoCodec = VideoCodec.H264,
            audioCodec = AudioCodec.AAC,
            videoBitrateKbps = null,
            resolutionHeight = 720,
            fps = null,
            crf = 28,
            audioBitrateKbps = 128,
            fastRemux = false,
        )
        MediaConverterPreset.AUDIO_ONLY -> current.copy(
            outputType = MediaOutputType.AUDIO,
            audioContainer = AudioContainer.MP3,
            audioCodec = AudioCodec.MP3,
            audioBitrateKbps = 192,
            fastRemux = false,
        )
        MediaConverterPreset.FAST_REMUX -> current.copy(
            outputType = MediaOutputType.VIDEO,
            videoCodec = VideoCodec.COPY,
            audioCodec = AudioCodec.COPY,
            videoBitrateKbps = null,
            audioBitrateKbps = null,
            resolutionHeight = null,
            fps = null,
            crf = null,
            fastRemux = true,
        )
    }

data class MediaConversionProgress(
    val stage: String,
    val fraction: Float?,
    val detail: String = "",
)

data class MediaConversionResult(
    val sourceName: String,
    val outputPath: String,
)
