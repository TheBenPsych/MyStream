@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.services

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.session.MediaSession
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AssPlaybackMode
import com.github.damontecres.wholphin.preferences.MediaExtensionStatus
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.get
import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.ui.playback.OwnDolbyDecoder
import com.github.damontecres.wholphin.ui.playback.StereoMixdown
import com.github.damontecres.wholphin.ui.touch.isTvDevice
import com.github.damontecres.wholphin.util.BitstreamFilter
import com.github.damontecres.wholphin.util.BitstreamFilteringCodecAdapterFactory
import com.github.damontecres.wholphin.util.DolbyVisionProfile7Conversion
import com.github.damontecres.wholphin.util.DolbyVisionProfile7ExtractorsFactory
import com.github.damontecres.wholphin.util.DolbyVisionProfile7Filter
import com.github.damontecres.wholphin.util.Hdr10PlusMaskingFilter
import com.github.damontecres.wholphin.util.SkipDamagedMkvExtractorsFactory
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.factory.AssRenderersFactory
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.render.AssRenderer
import io.github.peerless2012.ass.media.type.AssRenderType
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.lang.reflect.Constructor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Constructs a [Player] instance for video playback
 */
@Singleton
class PlayerFactory
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:AuthOkHttpClient private val authOkHttpClient: OkHttpClient,
        private val deviceProfileService: DeviceProfileService,
    ) {
        @Volatile
        var currentPlayer: Player? = null
            private set

        suspend fun createVideoPlayer(
            backend: PlayerBackend,
            appPreferences: AppPreferences,
        ): PlayerCreation {
            val prefs = appPreferences.playbackPreferences
            withContext(WholphinDispatchers.Main) {
                // Benflix: trailers let go of the TV's video decoder first, so the movie gets it
                PreviewPlayers.freeAll()
                if (currentPlayer?.isReleased == false) {
                    Timber.w("Player was not released before trying to create a new one!")
                    currentPlayer?.release()
                }
            }
            var assHandler: AssHandler? = null
            val newPlayer =
                when (backend) {
                    PlayerBackend.PREFER_MPV,
                    PlayerBackend.MPV,
                    -> {
                        val enableHardwareDecoding = prefs.mpvOptions.enableHardwareDecoding
                        val useGpuNext = prefs.mpvOptions.useGpuNext
                        MpvPlayer(context, enableHardwareDecoding, useGpuNext)
                    }

                    PlayerBackend.EXO_PLAYER,
                    PlayerBackend.UNRECOGNIZED,
                    -> {
                        val extensions = prefs.overrides.mediaExtensionsEnabled
                        val useLibAss =
                            prefs.overrides.assPlaybackMode == AssPlaybackMode.ASS_LIBASS
                        val decodeAv1 = prefs.overrides.decodeAv1
                        val preferDolbyVision =
                            appPreferences.experimentalPreferences
                                .get { preferDolbyVisionOverHdr10Plus } ?: false
                        val convertDolbyVisionProfile7 =
                            DolbyVisionProfile7Conversion.isWanted(
                                appPreferences.experimentalPreferences,
                                deviceProfileService.mediaCodecCapabilitiesTest,
                            )
                        Timber.v(
                            "extensions=%s, assPlaybackMode=%s, convertDolbyVisionProfile7=%s",
                            extensions,
                            prefs.overrides.assPlaybackMode,
                            convertDolbyVisionProfile7,
                        )
                        val rendererMode =
                            when (extensions) {
                                MediaExtensionStatus.MES_FALLBACK -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                                MediaExtensionStatus.MES_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                                MediaExtensionStatus.MES_DISABLED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                                else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                            }
                        // Benflix Live TV: Tower's channel address (http at home) can send the player on to the
                        // free service's https stream, which the player refuses unless told it's fine
                        val dataSourceFactory =
                            DefaultDataSource.Factory(
                                context,
                                androidx.media3.datasource.DefaultHttpDataSource
                                    .Factory()
                                    .setAllowCrossProtocolRedirects(true),
                            )
                        val extractorsFactory = createExtractorsFactory()

                        // Applied outermost so that a profile 7 track is advertised as 8.1, and a damaged spot in an
                        // MKV is stepped over, whichever extractor, media3's own or libass's Matroska replacement, reads it
                        fun ExtractorsFactory.outerLayers(): ExtractorsFactory =
                            SkipDamagedMkvExtractorsFactory(
                                if (convertDolbyVisionProfile7) DolbyVisionProfile7ExtractorsFactory(this) else this,
                                onHop = ::noteDamagedSpotHopped,
                            )
                        var renderersFactory: RenderersFactory =
                            WholphinRenderersFactory(
                                context,
                                decodeAv1,
                                preferDolbyVision,
                                convertDolbyVisionProfile7,
                            ).setEnableDecoderFallback(true)
                                .setExtensionRendererMode(rendererMode)

                        val mediaSourceFactory =
                            if (useLibAss) {
                                val renderType =
                                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                                        AssRenderType.OVERLAY_CANVAS
                                    } else {
                                        AssRenderType.OVERLAY_OPEN_GL
                                    }
                                assHandler = AssHandler(renderType)
                                val assSubtitleParserFactory = AssSubtitleParserFactory(assHandler)
                                // Glowfin: the anime (ASS) words come from their own part of the player, which the subtitle
                                // timing buttons didn't reach (Ben 2026-12-15, One Pace). It is told the moved time too.
                                renderersFactory = DelayedAssRenderersFactory(AssRenderersFactory(assHandler, renderersFactory))
                                DefaultMediaSourceFactory(
                                    dataSourceFactory,
                                    extractorsFactory
                                        .withAssMkvSupport(
                                            assSubtitleParserFactory,
                                            assHandler,
                                        ).outerLayers(),
                                ).setSubtitleParserFactory(assSubtitleParserFactory)
                            } else {
                                DefaultMediaSourceFactory(
                                    dataSourceFactory,
                                    extractorsFactory.outerLayers(),
                                )
                            }
                        val disableAudioOffload =
                            appPreferences.experimentalPreferences.get { disableAudioOffload } ?: false
                        val tunneling =
                            appPreferences.experimentalPreferences.get { videoTunnelingEnabled }
                        val trackSelector =
                            createTrackSelector(
                                tunneling = tunneling,
                                disableAudioOffload = disableAudioOffload,
                            )

                        ExoPlayer
                            .Builder(context)
                            .setMediaSourceFactory(mediaSourceFactory)
                            .setRenderersFactory(renderersFactory)
                            .setTrackSelector(trackSelector)
                            // Speed batch 2 (B1): start after 1 s of picture, carry on 2 s after a jump
                            .setLoadControl(QuickStartLoadControl.create())
                            // Glowfin: slow TVs get longer to let go of the video decoder before the next
                            // video asks for it (the player's own wait is half a second, then it moves on
                            // regardless, and an older TCL's decoder stopped answering altogether)
                            .setReleaseTimeoutMs(DECODER_LET_GO_MS)
                            .build()
                            .apply {
                                assHandler?.init(this)
                                withContext(WholphinDispatchers.Main) {
                                    setAudioAttributes(
                                        AudioAttributes
                                            .Builder()
                                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                                            .setUsage(C.USAGE_MEDIA)
                                            .build(),
                                        true,
                                    )
                                }
                            }
                    }

                    PlayerBackend.EXTERNAL_PLAYER -> {
                        throw IllegalArgumentException("Cannot create a player for external playback")
                    }
                }
            currentPlayer = newPlayer
            return PlayerCreation(newPlayer, assHandler)
        }

        fun createAudioPlayer(
            disableAudioOffload: Boolean,
            extensions: MediaExtensionStatus = MediaExtensionStatus.MES_FALLBACK,
        ): ExoPlayer {
            val rendererMode =
                when (extensions) {
                    MediaExtensionStatus.MES_FALLBACK -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                    MediaExtensionStatus.MES_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    MediaExtensionStatus.MES_DISABLED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                    else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                }
            // Batch list 1 (B1): no "always constant bitrate" for songs, so MP3s keep the gapless notes in their
            // header (how much silence the encoder added) and albums play with no gaps between tracks
            val extractorsFactory = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
            val renderersFactory: RenderersFactory =
                WholphinRenderersFactory(context, false, musicTap = MusicSpectrum)
                    .setEnableDecoderFallback(true)
                    .setExtensionRendererMode(rendererMode)
            val mediaSourceFactory =
                DefaultMediaSourceFactory(
                    MusicConnection.dataSourceFactory(context, authOkHttpClient),
                    extractorsFactory,
                ).setLoadErrorHandlingPolicy(MusicLoadErrors())
            // Benflix: the music bars listen to the sound as it plays, which only works when Android isn't
            // handed the song to play by itself (audio offload), so music always plays the normal way
            val trackSelector = createTrackSelector(disableAudioOffload = true)
            return ExoPlayer
                .Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .setRenderersFactory(renderersFactory)
                .setTrackSelector(trackSelector)
                // Locked phone (Ben 2026-12-22): the default only keeps the phone awake, not its Wi-Fi
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setLoadControl(MusicConnection.loadControl(isTvDevice(context)))
                .setStuckBufferingDetectionTimeoutMs(MusicConnection.WAIT_FOR_CONNECTION_MS)
                .build()
                .also {
                    it.setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        true,
                    )
                }
        }

        @Volatile private var lastHopNotedAt = 0L

        /**
         * Glowfin: the MKV reader stepped over a damaged spot in the file (called on the loading thread). Server >
         * Health > Glowfin problems lists it, at most once a minute, so a badly damaged file doesn't flood it
         */
        private fun noteDamagedSpotHopped() {
            val now = android.os.SystemClock.elapsedRealtime()
            if (lastHopNotedAt != 0L && now - lastHopNotedAt < 60_000L) return
            lastHopNotedAt = now
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                AutoProblems.note(
                    AutoProblems.FIXER,
                    "Skipped a damaged spot in the video file and kept playing it straight (file may need a new copy)",
                )
            }
        }

        private fun createExtractorsFactory() =
            DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setConstantBitrateSeekingAlwaysEnabled(true)

        private fun createTrackSelector(
            tunneling: Boolean? = null,
            disableAudioOffload: Boolean = false,
        ) = glowfinTrackSelector(context, tunneling, disableAudioOffload)

        fun createMediaSession(player: Player) =
            MediaSession
                .Builder(context, player)
                .setCallback(TrustAllControllersCallback)
                .build()
    }

/**
 * The part of the player that picks which picture, sound and subtitles play.
 *
 * Glowfin (Ben 2026-12-15, "make it work consistently like Jellyfin does"): like Jellyfin's own app, it picks
 * the sound again when what the TV or soundbar can play changes (a soundbar switched on or off, or dropping
 * out of Dolby mode after a pause). Without this the player kept sending Dolby to something that no longer
 * took it, which is silence.
 */
@OptIn(UnstableApi::class)
internal fun glowfinTrackSelector(
    context: Context,
    tunneling: Boolean? = null,
    disableAudioOffload: Boolean = false,
) = DefaultTrackSelector(context).apply {
    val offloadMode =
        if (disableAudioOffload) {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        } else {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        }
    setParameters(
        buildUponParameters()
            .apply {
                tunneling?.let { setTunnelingEnabled(tunneling) }
            }.setAudioOffloadPreferences(
                AudioOffloadPreferences
                    .Builder()
                    .setAudioOffloadMode(offloadMode)
                    .build(),
            ).setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true),
    )
}

/**
 * Since media3 1.11, untrusted controllers (e.g. Google Home's Cast bridge, `com.google.android.apps.mediashell`)
 * only get read-only player commands by default, so play/pause from them is silently dropped.
 * Restore the pre-1.11 behavior of granting all player commands to every controller.
 */
@OptIn(UnstableApi::class)
object TrustAllControllersCallback : MediaSession.Callback {
    override fun onConnectAsync(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.ConnectionResult> =
        Futures.immediateFuture(
            MediaSession.ConnectionResult
                .AcceptedResultBuilder(session, controller)
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                .build(),
        )
}

val Player.isReleased: Boolean
    get() {
        return when (this) {
            is ExoPlayer -> isReleased
            is MpvPlayer -> isReleased
            else -> throw IllegalStateException("Unknown Player type: ${this::class.qualifiedName}")
        }
    }

/** How long a video player may take to let go of the TV's decoder when it closes */
private const val DECODER_LET_GO_MS = 2_000L

data class PlayerCreation(
    val player: Player,
    val assHandler: AssHandler? = null,
)

/**
 * Glowfin: wraps the anime (ASS/SSA) subtitle part of the player in [DelayedTextRenderer], so
 * "Subtitle timing" moves those words too. The libass renderer is added after the normal ones, so
 * WholphinRenderersFactory's own text wrapping never saw it.
 */
class DelayedAssRenderersFactory(
    private val inner: RenderersFactory,
) : RenderersFactory {
    // Written out by hand, not with Kotlin `by`: `by` skips the player's own default methods (the
    // 1.0.790 black screen came from that), and createSecondaryRenderer must reach the inner factory
    override fun createSecondaryRenderer(
        renderer: Renderer,
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Renderer? =
        inner.createSecondaryRenderer(
            renderer,
            eventHandler,
            videoRendererEventListener,
            audioRendererEventListener,
            textRendererOutput,
            metadataRendererOutput,
        )

    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> =
        inner
            .createRenderers(
                eventHandler,
                videoRendererEventListener,
                audioRendererEventListener,
                textRendererOutput,
                metadataRendererOutput,
            ).map { if (it is AssRenderer) DelayedTextRenderer(it) else it }
            .toTypedArray()
}

// Code is adapted from https://github.com/androidx/media/blob/release/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/DefaultRenderersFactory.java#L436
class WholphinRenderersFactory(
    context: Context,
    private val av1Enabled: Boolean,
    private val preferDolbyVisionOverHdr10Plus: Boolean = false,
    private val convertDolbyVisionProfile7: Boolean = false,
    private val musicTap: TeeAudioProcessor.AudioBufferSink? = null,
) : DefaultRenderersFactory(context) {
    /** Benflix: the words can be moved earlier or later by hand (see [SubtitleTiming]) */
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val start = out.size
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        for (i in start until out.size) out[i] = DelayedTextRenderer(out[i])
    }

    /**
     * Glowfin: the sound output is set up the way Jellyfin's app does it (see SurroundPassthrough): it asks the
     * TV what it can play directly and hands Dolby/DTS over untouched when it can. With "Surround to soundbar"
     * switched off, the sound output is told it can only play plain sound, so Dolby/DTS is always turned into
     * plain sound by Glowfin's own decoder (see [OwnDolbyDecoder]) and mixed to two speakers.
     */
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink? {
        if (musicTap != null) {
            // The music player: the same sound output, with the music bars listening along the way
            val surround =
                com.github.damontecres.wholphin.ui.playback.SurroundPassthrough
                    .isOn(context)
            val builder =
                if (surround) {
                    DefaultAudioSink.Builder(context)
                } else {
                    @Suppress("DEPRECATION")
                    DefaultAudioSink.Builder()
                }
            return builder
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioProcessors(
                    if (surround) {
                        arrayOf(TeeAudioProcessor(musicTap))
                    } else {
                        arrayOf(StereoMixdown(), TeeAudioProcessor(musicTap))
                    },
                ).build()
        }
        if (com.github.damontecres.wholphin.ui.playback.SurroundPassthrough
                .isOn(context)
        ) {
            return super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
        }
        Timber.i("Surround passthrough off: Dolby/DTS sound is decoded on this device")
        // The builder without a context uses the default capabilities: plain sound only
        @Suppress("DEPRECATION")
        return DefaultAudioSink
            .Builder()
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            // Surround is mixed to two speakers here, not left to the TV or soundbar
            .setAudioProcessors(StereoMixdown.processors())
            .build()
    }

    /**
     * Glowfin: Dolby sound that has to be turned into plain sound on this device goes through Glowfin's own
     * decoder, not the device's (see [OwnDolbyDecoder]: one TV's Dolby decoder gave slow, deep, robotic sound).
     * Sending Dolby untouched to a soundbar (Surround to soundbar on) needs no decoder and works as before, and so
     * does everything when Glowfin's own decoder isn't there (extra decoders switched off in Settings).
     */
    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        val ownDolby = OwnDolbyDecoder()
        val start = out.size
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            ownDolby.selector(mediaCodecSelector),
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out,
        )
        // Only remembered here. Asking the sound parts anything on this thread stops every video (1.0.879)
        ownDolby.built(out.subList(start, out.size))
    }

    /**
     * Sound and lips don't match (see [LipSync]): when this TV or phone has a nudge saved, the video
     * goes through [DelayedVideoRenderer]. With nothing saved the player is built exactly as before.
     */
    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        val start = out.size
        buildPlainVideoRenderers(
            context,
            extensionRendererMode,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out,
        )
        val nudgeMs = LipSync.savedMs(context)
        LipSync.videoDelayUs = nudgeMs * 1000L
        LipSync.live = nudgeMs != 0
        if (nudgeMs != 0) {
            for (i in start until out.size) out[i] = DelayedVideoRenderer(out[i])
        }
    }

    @OptIn(ExperimentalApi::class)
    private fun buildPlainVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        // The conversion goes first: it may shorten the access unit, and the masking then only
        // has to walk what is left of it
        val bitstreamFilters =
            buildList<BitstreamFilter> {
                if (convertDolbyVisionProfile7) add(DolbyVisionProfile7Filter())
                if (preferDolbyVisionOverHdr10Plus) add(Hdr10PlusMaskingFilter())
            }
        val videoCodecAdapterFactory =
            if (bitstreamFilters.isNotEmpty()) {
                BitstreamFilteringCodecAdapterFactory(codecAdapterFactory, bitstreamFilters)
            } else {
                codecAdapterFactory
            }
        var videoRendererBuilder =
            MediaCodecVideoRenderer
                .Builder(context)
                .setCodecAdapterFactory(videoCodecAdapterFactory)
                .setMediaCodecSelector(mediaCodecSelector)
                .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                .setEnableDecoderFallback(enableDecoderFallback)
                .setEventHandler(eventHandler)
                .setEventListener(eventListener)
                .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)
                .experimentalSetParseAv1SampleDependencies(false)
                .experimentalSetLateThresholdToDropDecoderInputUs(C.TIME_UNSET)
        if (Build.VERSION.SDK_INT >= 34) {
            videoRendererBuilder =
                videoRendererBuilder.experimentalSetEnableMediaCodecBufferDecodeOnlyFlag(
                    false,
                )
        }
        out.add(videoRendererBuilder.build())

        if (extensionRendererMode == EXTENSION_RENDERER_MODE_OFF) {
            return
        }
        var extensionRendererIndex = out.size
        if (extensionRendererMode == EXTENSION_RENDERER_MODE_PREFER) {
            extensionRendererIndex--
        }

        if (av1Enabled) {
            try {
                val clazz = Class.forName("androidx.media3.decoder.av1.Libdav1dVideoRenderer")
                val constructor: Constructor<*> =
                    clazz.getConstructor(
                        Long::class.javaPrimitiveType,
                        Handler::class.java,
                        VideoRendererEventListener::class.java,
                        Int::class.javaPrimitiveType,
                    )
                val renderer =
                    constructor.newInstance(
                        allowedVideoJoiningTimeMs,
                        eventHandler,
                        eventListener,
                        MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
                    ) as Renderer
                out.add(extensionRendererIndex++, renderer)
                Timber.i("Loaded Libdav1dVideoRenderer.")
            } catch (e: Exception) {
                // The extension is present, but instantiation failed.
                throw java.lang.IllegalStateException("Error instantiating AV1 extension", e)
            }
        }
    }
}
