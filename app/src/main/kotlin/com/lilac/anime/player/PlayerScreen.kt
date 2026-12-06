package com.lilac.anime.player

import android.app.Activity
import android.content.Context
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.content.pm.ActivityInfo
import android.net.Uri
import android.graphics.Typeface
import android.widget.Toast
import android.view.WindowManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lilac.anime.Anime
import com.lilac.anime.ui.navigation.tvFocusable
import com.lilac.anime.Episode
import com.lilac.anime.MainActivity
import com.lilac.anime.core.model.ChapterSkipSegment
import com.lilac.anime.core.model.StreamQuality
import com.lilac.anime.data.offline.MpvOfflineStore
import com.lilac.anime.data.offline.OfflineStore
import com.lilac.anime.data.subtitle.SubtitleStore
import com.lilac.anime.data.subtitle.SubtitleAssetUtil
import com.lilac.anime.data.subtitle.JimakuSubtitleService
import com.lilac.anime.data.subtitle.AnissiaSubtitleService
import com.lilac.anime.data.subtitle.NamuWikiTitleResolver
import com.lilac.anime.data.subtitle.SubtitleTitleResolver
import com.lilac.anime.data.subtitle.SubtitleDiscoveryService
import com.lilac.anime.data.subtitle.SubtitleSelectionStore
import com.lilac.anime.data.ReAnimeNativeTitleResolver
import com.lilac.anime.data.subtitle.StreamUrlExtractor
import com.lilac.anime.data.subtitle.SubtitleTrack
import com.lilac.anime.data.subtitle.downloadSubtitleFile
import com.lilac.anime.data.subtitle.translation.RealtimeSubtitleTranslator
import com.lilac.anime.data.subtitle.whisper.WhisperTranscriptionService
import com.lilac.anime.network.LinkkfPlayerResolver
import com.lilac.anime.data.AnimenosubClient
import com.lilac.anime.data.MiruroClient
import com.lilac.anime.data.Ohli24Client
import com.lilac.anime.network.FlixCloudHlsProxy
import com.lilac.anime.viewmodel.AnimeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * New LinkKF player.
 *
 * There is exactly one playback path:
 *   Episode -> LinkkfPlayerResolver -> captured HLS -> libmpv.
 *
 * The WebView is a resolver only; it is never the playback surface.
 */
private suspend fun savePlayerScreenshot(context: Context, engine: MpvPlayerEngine, animeTitle: String, episodeTitle: String): Boolean = withContext(Dispatchers.IO) {
    val temp = File(context.cacheDir, "screenshots/frame_${System.currentTimeMillis()}.png")
    runCatching { temp.delete() }
    engine.screenshotToFile(temp.absolutePath)
    var waited = 0
    while (waited < 4000 && (!temp.isFile || temp.length() < 256L)) {
        delay(100L)
        waited += 100
    }
    if (!temp.isFile || temp.length() < 256L) {
        temp.delete()
        throw IllegalStateException("영상 프레임을 저장하지 못했습니다.")
    }
    val safe = listOf(animeTitle, episodeTitle).joinToString("_")
        .replace(Regex("[\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ").take(100).ifBlank { "LilacAnime" }
    val filename = "${safe}_${System.currentTimeMillis()}.png"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LilacAnime")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("사진 저장 위치를 만들지 못했습니다.")
    try {
        resolver.openOutputStream(uri)?.use { output -> temp.inputStream().use { input -> input.copyTo(output) } }
            ?: throw IllegalStateException("사진 파일을 기록하지 못했습니다.")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, ready, null, null)
        }
        true
    } catch (error: Throwable) {
        resolver.delete(uri, null, null)
        throw error
    } finally {
        temp.delete()
    }
}

@Composable
fun PlayerScreen(
    anime: Anime,
    episode: Episode,
    vm: AnimeViewModel,
    back: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    // 기기 동기화 first, for a position saved on another device (see AnimeViewModel.awaitSyncForPlayback).
    LaunchedEffect(Unit) { vm.prepareSyncForPlayback(context) }
    // Foreground playback gets a fresh libmpv session on every PlayerScreen
    // entry.  The only time the process-wide instance is intentionally reused is
    // background-audio/PiP continuation.
    var engine by remember {
        mutableStateOf(MpvPlaybackManager.foregroundEngine(context))
    }

    LaunchedEffect(Unit) {
        if (!MpvPlaybackManager.isBackgroundAudio) {
            runCatching { FlixCloudHlsProxy.clearSessions() }
            runCatching { engine.prepareForNewPlayer() }
        }
    }

    var currentEpisode by remember(episode.id) { mutableStateOf(episode) }
    var streamUrl by remember { mutableStateOf<String?>(null) }
    var offlinePlaybackActive by remember(currentEpisode.id) { mutableStateOf(false) }
    var offlineResolutionComplete by remember(currentEpisode.id) { mutableStateOf(false) }
    // Invalidates late Re:ANIME/WebView callbacks when the user changes episode or stream.
    var playbackGeneration by remember { mutableStateOf(0) }
    var streamHeaders by remember { mutableStateOf<String?>(null) }
    var streamReferer by remember { mutableStateOf<String?>(null) }
    var subtitleUrl by remember { mutableStateOf<String?>(null) }
    var subtitleReferer by remember { mutableStateOf<String?>(null) }
    var reAnimeSubtitleTracks by remember { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var selectedReAnimeSubtitleUrl by remember { mutableStateOf<String?>(null) }
    var selectedReAnimeSubtitleKey by remember(anime.id) { mutableStateOf<String?>(null) }
    var localSubtitle by remember { mutableStateOf<String?>(null) }
    var resolvedVideoPageUrl by remember { mutableStateOf<String?>(null) }
    var parsedStreamingQualities by remember { mutableStateOf<List<StreamQuality>>(emptyList()) }
    var selectedStreamingQuality by remember { mutableStateOf<StreamQuality?>(null) }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // 스트림 로드 실패(만료 토큰/403/네트워크) 시 fresh watch 페이지로 1회 재시도.
    // LaunchedEffect 키에 포함되어 전체 해석-로드 과정을 다시 돈다.
    var resolveRetryAttempt by remember { mutableStateOf(0) }
    // Some Android TV boxes report UI_MODE_TYPE_NORMAL even when they are
    // running a Leanback/TV launcher. Detect both signals so the TV player UI
    // is not silently replaced by the mobile layout on those devices.
    val isTv = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
        android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature("android.software.leanback")
    var controlsVisible by rememberSaveable { mutableStateOf(isTv) }
    val tvPreviousRequester = remember { FocusRequester() }
    val tvRewindRequester = remember { FocusRequester() }
    val tvPlayRequester = remember { FocusRequester() }
    val tvForwardRequester = remember { FocusRequester() }
    val tvNextRequester = remember { FocusRequester() }
    val tvBackRequester = remember { FocusRequester() }
    val tvRootRequester = remember { FocusRequester() }
    var locked by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var reAnimeSubtitleTrackPickerOpen by remember { mutableStateOf(false) }
    var subtitleSize by rememberSaveable { mutableFloatStateOf(vm.playerSettings.subtitleSize) }
    var subtitleSyncMs by rememberSaveable { mutableLongStateOf(vm.playerSettings.syncOffsetMs) }
    var subtitlePosition by rememberSaveable { mutableFloatStateOf(vm.playerSettings.subtitleBottomPaddingFraction * 100f) }
    var vttBold by rememberSaveable { mutableStateOf(vm.playerSettings.vttBold) }
    var vttStyleEnabled by rememberSaveable { mutableStateOf(vm.playerSettings.vttStyleEnabled) }
    var subtitleSource by rememberSaveable { mutableStateOf(vm.playerSettings.subtitleSourcePreference.let { if (it == "kairan" || it == "csora") "anissia" else it }) }
    val playerScope = rememberCoroutineScope()
    var showUnlockButton by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekPreview by remember { mutableFloatStateOf(0f) }
    var volume by remember { mutableFloatStateOf(100f) }
    var speed by rememberSaveable { mutableFloatStateOf(vm.playerSettings.playbackSpeed) }
    var showSkipButton by rememberSaveable { mutableStateOf(vm.playerSettings.showChapterSkipButton) }
    var autoSkip by rememberSaveable { mutableStateOf(vm.playerSettings.autoSkip) }
    var autoPlay by rememberSaveable { mutableStateOf(vm.playerSettings.autoPlay) }
    var chapters by remember { mutableStateOf<List<ChapterSkipSegment>>(emptyList()) }
    var subtitleEnabled by rememberSaveable { mutableStateOf(true) }
    var subtitleTranslationMode by rememberSaveable { mutableStateOf("original") }
    var surfaceAttached by remember { mutableStateOf(false) }
    var vttOutlineWidth by rememberSaveable { mutableFloatStateOf(vm.playerSettings.vttOutlineWidth) }
    var customFontName by remember { mutableStateOf<String?>(null) }
    var selectedSubtitleFontPath by remember(anime.id) { mutableStateOf(vm.playerSettings.subtitleFontPath) }
    var discoveredSubtitleFonts by remember { mutableStateOf<List<SubtitleAssetUtil.FontInfo>>(emptyList()) }
    var savedSubtitles by remember { mutableStateOf<List<SubtitleStore.SavedSubtitle>>(emptyList()) }
    var userSubtitles by remember { mutableStateOf<List<SubtitleStore.SavedSubtitle>>(emptyList()) }
    var showSubtitleManager by remember { mutableStateOf(false) }
    var showUserSubtitleManager by remember { mutableStateOf(false) }
    var jimakuSubtitlePickerOpen by remember { mutableStateOf(false) }
    var jimakuSubtitleLoading by remember { mutableStateOf(false) }
    var jimakuSubtitleOptions by remember { mutableStateOf<List<JimakuSubtitleService.SubtitleOption>>(emptyList()) }
    var anissiaSubtitlePickerOpen by remember { mutableStateOf(false) }
    var anissiaSubtitleLoading by remember { mutableStateOf(false) }
    var anissiaSubtitleOptions by remember { mutableStateOf<List<AnissiaSubtitleService.SubtitleOption>>(emptyList()) }
    var initialSubtitleChoices by remember(currentEpisode.id) { mutableStateOf<List<SubtitleDiscoveryService.Choice>>(emptyList()) }
    var subtitleDiscoveryLoading by remember(currentEpisode.id) { mutableStateOf(true) }
    var subtitleSelectionOpen by remember(currentEpisode.id) { mutableStateOf(true) }
    var selectedInitialSubtitleKeys by remember(currentEpisode.id) { mutableStateOf<Set<String>>(emptySet()) }
    var selectedInitialSubtitlePath by remember(currentEpisode.id) { mutableStateOf<String?>(null) }
    var subtitleSelectionNeedsUserChoice by remember(currentEpisode.id) { mutableStateOf(true) }
    var initialTranslationMode by remember(currentEpisode.id) { mutableStateOf("original") }
    var initialSubtitleTitle by remember(currentEpisode.id) { mutableStateOf(anime.title) }
    val realtimeTranslator = remember { RealtimeSubtitleTranslator(context.applicationContext) }
    var realtimeSubtitleText by remember { mutableStateOf("") }
    var libassTranslationOverlay by remember { mutableStateOf<LibassTranslationOverlay?>(null) }
    // 앰비언트 모드가 프레임을 샘플링할 mpv 영상 뷰.
    var videoSurfaceView by remember { mutableStateOf<MpvPlayerSurfaceView?>(null) }

    fun subtitlePreferencePrefs() = context.getSharedPreferences("lilac_subtitle_preferences", Context.MODE_PRIVATE)
    fun subtitleTrackKey(track: SubtitleTrack): String = "${track.language.trim().lowercase(Locale.ROOT)}|${track.label.trim().lowercase(Locale.ROOT)}"

    fun isMultiSelectableSubtitle(choice: SubtitleDiscoveryService.Choice): Boolean =
        choice.source == SubtitleDiscoveryService.Source.JIMAKU ||
            choice.source == SubtitleDiscoveryService.Source.REANIME

    fun updateInitialSubtitleSelection(choice: SubtitleDiscoveryService.Choice) {
        if (!isMultiSelectableSubtitle(choice)) {
            selectedInitialSubtitleKeys = setOf(choice.key)
            return
        }
        val sameSource = selectedInitialSubtitleKeys.mapNotNull { key ->
            initialSubtitleChoices.firstOrNull { it.key == key }?.source
        }.all { it == choice.source }
        val base = if (sameSource) selectedInitialSubtitleKeys else emptySet()
        selectedInitialSubtitleKeys = if (choice.key in base) base - choice.key else base + choice.key
    }

    LaunchedEffect(anime.id) {
        selectedReAnimeSubtitleKey = subtitlePreferencePrefs().getString("reanime_track_${anime.id}", null)
    }

    LaunchedEffect(anime.title, subtitleSource, localSubtitle) {
        discoveredSubtitleFonts = withContext(Dispatchers.IO) {
            val source = when (subtitleSource) { "kairan" -> "kairan"; "csora" -> "csora"; else -> subtitleSource }
            if (source == "kairan" || source == "csora") SubtitleAssetUtil.listFonts(context, anime.title, source) else emptyList()
        }
    }

    LaunchedEffect(anime.id, currentEpisode.displayNumber, currentEpisode.number) {
        savedSubtitles = SubtitleStore.list(context, anime.id, currentEpisode.displayNumber, currentEpisode.number)
        userSubtitles = SubtitleStore.listUser(context, anime.id, currentEpisode.displayNumber, currentEpisode.number)
    }

    fun setSubtitleVisibleForMode(visible: Boolean) {
        // Korean translation mode is rendered exclusively by the in-memory
        // libass overlay. mpv must never display the source subtitle track.
        engine.setSubtitleVisible(if (subtitleTranslationMode == "korean") false else visible)
    }

    LaunchedEffect(vm.playerSettings.playbackAiMode, streamUrl, streamHeaders, streamReferer, currentEpisode.id, offlinePlaybackActive) {
        if (vm.playerSettings.playbackAiMode != "whisper") return@LaunchedEffect
        if (!localSubtitle.isNullOrBlank() && File(localSubtitle!!).isFile) return@LaunchedEffect
        val mediaSource = streamUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (mediaSource.startsWith("http") && (mediaSource.contains("/watch/") || mediaSource.contains("/anime/"))) return@LaunchedEffect
        val episodeKey = currentEpisode.id
        Log.i("LilacWhisper", "TRANSCRIPTION_REQUEST episode=${currentEpisode.displayNumber} source=${if (mediaSource.startsWith("/")) "offline" else "stream"}")
        val whisperHeaders = buildMap {
            val raw = streamHeaders.orEmpty()
            if (raw.trimStart().startsWith("{")) {
                runCatching {
                    val json = org.json.JSONObject(raw)
                    val keys = json.keys()
                    while (keys.hasNext()) { val key = keys.next(); val value = json.optString(key); if (value.isNotBlank()) put(key, value) }
                }
            } else raw.lineSequence().forEach { line ->
                val split = line.indexOf(':')
                if (split > 0) put(line.substring(0, split).trim(), line.substring(split + 1).trim())
            }
            streamReferer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
        }
        runCatching {
            WhisperTranscriptionService.transcribe(context, mediaSource, whisperHeaders) { stage ->
                Log.i("LilacWhisper", "TRANSCRIPTION_STAGE episode=$episodeKey stage=$stage")
            }
        }.onSuccess { subtitleFile ->
            if (currentEpisode.id != episodeKey || vm.playerSettings.playbackAiMode != "whisper") return@onSuccess
            withContext(Dispatchers.Main.immediate) {
                localSubtitle = subtitleFile.absolutePath
                subtitleSource = "user"
                engine.replaceSubtitleTrack(subtitleFile.absolutePath)
                engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
                // The generated Japanese SRT enters the same existing translation pipeline as downloaded subtitles.
                subtitleTranslationMode = "korean"
                setSubtitleVisibleForMode(false)
                Log.i("LilacWhisper", "GENERATED_SUBTITLE_ATTACHED episode=$episodeKey path=${subtitleFile.absolutePath}")
            }
        }.onFailure {
            Log.e("LilacWhisper", "TRANSCRIPTION_FAILED episode=$episodeKey source=$mediaSource", it)
            error = "Whisper 자막 생성 실패: ${it.message ?: "미디어 음성 추출 실패"}"
        }
    }

    LaunchedEffect(engine, vm.playerSettings.aiUpscalingEnabled, vm.playerSettings.aiUpscalingBackend, vm.playerSettings.aiUpscalingScale, vm.playerSettings.aiUpscalingMode) {
        engine.configureAiUpscaling(
            enabled = vm.playerSettings.aiUpscalingEnabled,
            backendPreference = vm.playerSettings.aiUpscalingBackend,
            scaleMultiplier = vm.playerSettings.aiUpscalingScale,
            anime4kMode = vm.playerSettings.aiUpscalingMode
        )
    }

    LaunchedEffect(engine, vm.playerSettings.watermarkRemovalEnabled, vm.playerSettings.watermarkRegions) {
        engine.configureWatermarkRemoval(
            enabled = vm.playerSettings.watermarkRemovalEnabled,
            regions = vm.playerSettings.watermarkRegions
        )
    }

    var watermarkFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var watermarkWasPlaying by remember { mutableStateOf(false) }
    val startWatermarkSelection: () -> Unit = {
        settingsOpen = false
        playerScope.launch {
            watermarkWasPlaying = engine.isPlaying
            engine.pause()
            engine.prepareCleanFrameCapture()
            // Give mpv a moment to redraw the frame without the filter.
            delay(500L)
            runCatching { captureVideoFrame(context, engine) }
                .onSuccess { watermarkFrame = it }
                .onFailure {
                    Toast.makeText(context, it.message ?: "영상 프레임을 가져오지 못했습니다.", Toast.LENGTH_SHORT).show()
                    engine.configureWatermarkRemoval(
                        vm.playerSettings.watermarkRemovalEnabled,
                        vm.playerSettings.watermarkRegions
                    )
                    if (watermarkWasPlaying) engine.play()
                }
        }
    }
    watermarkFrame?.let { frame ->
        WatermarkRegionPickerDialog(
            frame = frame,
            initial = WatermarkRegions.parse(vm.playerSettings.watermarkRegions),
            onConfirm = { regions ->
                vm.updatePlayerSettings(
                    context,
                    vm.playerSettings.copy(
                        watermarkRemovalEnabled = true,
                        watermarkRegions = WatermarkRegions.serialize(regions)
                    )
                )
                watermarkFrame = null
                if (watermarkWasPlaying) engine.play()
            },
            onCancel = {
                watermarkFrame = null
                engine.configureWatermarkRemoval(
                    vm.playerSettings.watermarkRemovalEnabled,
                    vm.playerSettings.watermarkRegions
                )
                if (watermarkWasPlaying) engine.play()
            }
        )
    }

    LaunchedEffect(engine, vm.playerSettings.subtitleEraseTemporal, vm.playerSettings.subtitleEraseTemporalPreset) {
        engine.setSubtitleEraseTemporal(
            vm.playerSettings.subtitleEraseTemporal,
            when (vm.playerSettings.subtitleEraseTemporalPreset) {
                "light" -> SubtitleTemporalInpaint.Preset.LIGHT
                "quality" -> SubtitleTemporalInpaint.Preset.QUALITY
                else -> SubtitleTemporalInpaint.Preset.BALANCED
            }
        )
    }

    LaunchedEffect(engine, vm.playerSettings.subtitleEraseEnabled, vm.playerSettings.subtitleEraseRegions) {
        engine.configureSubtitleErase(
            enabled = vm.playerSettings.subtitleEraseEnabled,
            regions = vm.playerSettings.subtitleEraseRegions
        )
    }

    var subtitleEraseFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var subtitleEraseWasPlaying by remember { mutableStateOf(false) }
    val startSubtitleEraseSelection: () -> Unit = {
        settingsOpen = false
        playerScope.launch {
            subtitleEraseWasPlaying = engine.isPlaying
            engine.pause()
            // 지우기를 잠시 꺼서 자막이 그대로 보이는 프레임에서 영역을 고르게 한다.
            engine.setSubtitleErasePaused(true)
            delay(700L)
            runCatching { captureVideoFrame(context, engine) }
                .onSuccess { subtitleEraseFrame = it }
                .onFailure {
                    Toast.makeText(context, it.message ?: "영상 프레임을 가져오지 못했습니다.", Toast.LENGTH_SHORT).show()
                    engine.setSubtitleErasePaused(false)
                    if (subtitleEraseWasPlaying) engine.play()
                }
        }
    }
    subtitleEraseFrame?.let { frame ->
        WatermarkRegionPickerDialog(
            frame = frame,
            initial = WatermarkRegions.parse(vm.playerSettings.subtitleEraseRegions),
            onConfirm = { regions ->
                vm.updatePlayerSettings(
                    context,
                    vm.playerSettings.copy(
                        subtitleEraseEnabled = regions.isNotEmpty(),
                        subtitleEraseRegions = WatermarkRegions.serialize(regions)
                    )
                )
                subtitleEraseFrame = null
                engine.setSubtitleErasePaused(false)
                if (subtitleEraseWasPlaying) engine.play()
            },
            onCancel = {
                subtitleEraseFrame = null
                engine.setSubtitleErasePaused(false)
                if (subtitleEraseWasPlaying) engine.play()
            }
        )
    }

    LaunchedEffect(localSubtitle, currentEpisode.id, subtitleTranslationMode, vm.playerSettings.translationProvider) {
        realtimeSubtitleText = ""
        if (subtitleTranslationMode == "korean") {
            realtimeTranslator.prepare(localSubtitle, engine.currentPosition, playerScope, vm.playerSettings.translationProvider)
            setSubtitleVisibleForMode(false)
            realtimeTranslator.updatePlaybackPosition(engine.currentPosition)
        } else {
            realtimeTranslator.clear()
            setSubtitleVisibleForMode(subtitleEnabled)
        }
    }

    LaunchedEffect(engine, currentEpisode.id, subtitleTranslationMode, vm.playerSettings.translationProvider) {
        engine.subtitleEvents.collect { text ->
            if (subtitleTranslationMode != "korean") return@collect
            val normalized = text.trim()
            if (normalized.isBlank()) {
                realtimeSubtitleText = ""
                return@collect
            }
            // Playback events only advance the background prefetch window.
            // No model call and no one-line translation happens here.
            realtimeTranslator.updatePlaybackPosition(engine.currentPosition)
        }
    }

    LaunchedEffect(currentEpisode.id, subtitleTranslationMode, vm.playerSettings.translationProvider, localSubtitle) {
        if (subtitleTranslationMode != "korean") {
            libassTranslationOverlay?.clear()
            return@LaunchedEffect
        }
        while (isActive) {
            val source = engine.currentSubtitleFilePath ?: localSubtitle
            libassTranslationOverlay?.setSource(source)
            val overlay = libassTranslationOverlay
            // SRT/VTT 처럼 자체 스타일이 없는 자막은 mpv 일반 자막과 같은 사용자 설정(색·크기·굵기·테두리·위치)으로 그린다.
            overlay?.setPlainStyle(
                vm.playerSettings.textColor,
                vm.playerSettings.strokeColor,
                subtitleSize,
                vttBold,
                vm.playerSettings.vttOutlineWidth,
                subtitlePosition / 100f,
                vm.playerSettings.subtitleOverrideEnabled,
            )
            if (overlay?.isReady() == true) {
                // 번역 대상이 아닌 원본 ASS 줄(간판·타이포·그림 효과 등)은 원본 그대로 같이 그려 연출을 유지한다.
                realtimeTranslator.consumeOriginalPassthroughEvents().forEach { event ->
                    overlay.addTranslatedEvent(event.assEventData, event.startMs, event.endMs)
                }
                realtimeTranslator.consumeReadyTranslatedEvents().forEach { event ->
                    overlay.addTranslatedEvent(event.assEventData, event.startMs, event.endMs)
                }
            }
            val videoAspect = engine.effectiveAspect.takeIf { it > 0.01 }
            if (videoAspect != null) overlay?.setVideoAspectRatio(videoAspect)
            overlay?.sync(engine.currentPosition, engine.isPlaying)
            // Korean translation mode is strictly libass-only. The source
            // subtitle track is never used as a fallback, including while a
            // translated event is still being prepared.
            setSubtitleVisibleForMode(false)
            delay(100L)
        }
    }

    suspend fun maybeTranslateSubtitle(path: String?): String? = path?.takeIf { File(it).isFile }

    fun translateSubtitleInBackground(sourcePath: String?, generation: Int) {
    }

    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        playerScope.launch(Dispatchers.IO) {
            try {
                val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT)
                val ext = if (mime == "font/otf" || uri.toString().contains(".otf", true)) "otf" else "ttf"
                val dir = File(context.filesDir, "custom_fonts").apply { mkdirs() }
                val target = File(dir, "player_custom_font.$ext")
                context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
                    ?: error("font stream null")
                customFontName = target.name
                vm.updatePlayerSettings(context, vm.playerSettings.copy(customFontPath = target.absolutePath))
                withContext(kotlinx.coroutines.Dispatchers.Main) { Toast.makeText(context, "커스텀 폰트를 적용했습니다.", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                Log.e("Subtitle", "CUSTOM_FONT_IMPORT_FAILED", e)
                withContext(kotlinx.coroutines.Dispatchers.Main) { Toast.makeText(context, "폰트를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    var watermarkShaderPresent by remember { mutableStateOf(engine.hasWatermarkShader()) }
    var watermarkPreviewOn by remember { mutableStateOf(false) }
    var watermarkTestOn by remember { mutableIntStateOf(0) }
    val watermarkShaderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        playerScope.launch(Dispatchers.IO) {
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { engine.importWatermarkShader(it).getOrThrow() }
                    ?: error("파일을 열 수 없습니다.")
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (result.isSuccess) {
                    watermarkShaderPresent = engine.hasWatermarkShader()
                    val settings = vm.playerSettings.copy(watermarkRemovalEnabled = true)
                    vm.updatePlayerSettings(context, settings)
                    engine.configureWatermarkRemoval(true, settings.watermarkRegions)
                    Toast.makeText(context, "워터마크 마스크를 적용했습니다.", Toast.LENGTH_SHORT).show()
                } else {
                    Log.e("Watermark", "WATERMARK_SHADER_IMPORT_FAILED", result.exceptionOrNull())
                    Toast.makeText(context, result.exceptionOrNull()?.message ?: "마스크를 불러오지 못했습니다.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    var watermarkLearnProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var watermarkLearnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val startWatermarkLearning: () -> Unit = {
        settingsOpen = false
        watermarkPreviewOn = false
        watermarkTestOn = 0
        watermarkLearnJob?.cancel()
        watermarkLearnJob = playerScope.launch {
            watermarkLearnProgress = 0 to 0
            val result = engine.learnWatermarkMask(72) { frames, dark -> watermarkLearnProgress = frames to dark }
            watermarkLearnProgress = null
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                result.onSuccess { r ->
                    watermarkShaderPresent = engine.hasWatermarkShader()
                    val settings = vm.playerSettings.copy(watermarkRemovalEnabled = true)
                    vm.updatePlayerSettings(context, settings)
                    engine.configureWatermarkRemoval(true, settings.watermarkRegions)
                    val quality = when {
                        r.expectedError <= 0.015f -> "정확도 좋음"
                        r.expectedError <= 0.04f -> "정확도 보통"
                        else -> "어두운 장면이 부족해 잔상이 남을 수 있어요"
                    }
                    Toast.makeText(context, "워터마크 마스크를 만들었습니다 ($quality · 장면 ${r.frames}개, 어두운 장면 ${r.darkFrames}개)", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, it.message ?: "마스크를 만들지 못했습니다.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    watermarkLearnProgress?.let { (frames, dark) ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("워터마크 마스크 학습 중") },
            text = { Text("영상을 여러 장면으로 이동하며 분석하고 있어요. 어두운 장면을 찾으면 더 정확해집니다.\n분석한 장면 ${frames}개 · 어두운 장면 ${dark}개") },
            confirmButton = { TextButton(onClick = { watermarkLearnJob?.cancel() }) { Text("취소") } }
        )
    }

    var subtitleLearnProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var subtitleLearnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var subtitleStylePresent by remember { mutableStateOf(engine.hasSubtitleStyle()) }
    var subtitlePreviewOn by remember { mutableStateOf(false) }
    val startSubtitleStyleLearning: () -> Unit = {
        settingsOpen = false
        subtitleLearnJob?.cancel()
        subtitleLearnJob = playerScope.launch {
            subtitleLearnProgress = 0 to 0
            val result = try {
                engine.learnSubtitleStyle(60) { captures, frames -> subtitleLearnProgress = captures to frames }
            } finally {
                subtitleLearnProgress = null
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                result.onSuccess { r ->
                    subtitleStylePresent = engine.hasSubtitleStyle()
                    val quality = when {
                        r.confidence >= 0.75f -> "정확도 좋음"
                        r.confidence >= 0.4f -> "정확도 보통"
                        else -> "자막이 나온 장면이 적어 정확도가 낮을 수 있어요"
                    }
                    Toast.makeText(context, "자막 스타일을 학습했습니다 ($quality · 자막 장면 ${r.subtitleFrames}개)", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, it.message ?: "자막 스타일을 학습하지 못했습니다.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    subtitleLearnProgress?.let { (captures, frames) ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("자막 스타일 학습 중") },
            text = { Text("영상을 여러 장면으로 이동하며 자막의 색과 윤곽선을 분석하고 있어요.\n확인한 장면 ${captures}개 · 자막이 보인 장면 ${frames}개") },
            confirmButton = { TextButton(onClick = { subtitleLearnJob?.cancel() }) { Text("취소") } }
        )
    }

    val subtitleFilePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        playerScope.launch(Dispatchers.IO) {
            try {
                val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "subtitle"
                val lower = name.lowercase(Locale.ROOT)
                val ext = listOf("ass","ssa","srt","vtt","smi").firstOrNull { lower.endsWith(".$it") } ?: error("unsupported")
                val dir = File(context.filesDir, "user_subtitles").apply { mkdirs() }
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val target = File(dir, "${anime.id}_${currentEpisode.displayNumber}_$safe")
                context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } } ?: error("subtitle stream null")
                SubtitleStore.save(context, anime.id, currentEpisode.displayNumber, currentEpisode.number, "user", target.absolutePath)
                userSubtitles = SubtitleStore.listUser(context, anime.id, currentEpisode.displayNumber, currentEpisode.number)
                localSubtitle = target.absolutePath
                engine.replaceSubtitleTrack(target.absolutePath)
                setSubtitleVisibleForMode(true)
                withContext(kotlinx.coroutines.Dispatchers.Main) { Toast.makeText(context, "사용자 자막을 적용했습니다.", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                Log.e("Subtitle", "USER_SUBTITLE_IMPORT_FAILED", e)
                withContext(kotlinx.coroutines.Dispatchers.Main) { Toast.makeText(context, "자막 파일을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    fun openAnissiaSubtitlePicker() {
        anissiaSubtitlePickerOpen = true
        anissiaSubtitleLoading = true
        anissiaSubtitleOptions = emptyList()
        playerScope.launch {
            val title = SubtitleTitleResolver.resolve(context, anime)
            val options = runCatching {
                AnissiaSubtitleService.listEpisodeSubtitles(
                    context, title, currentEpisode.number, currentEpisode.id, anime.seasonNumber, anime.id
                )
            }.onFailure { Log.w("SubtitleSelect", "ANISSIA_PICKER_SEARCH_FAILED", it) }
                .getOrDefault(emptyList())
            if (anissiaSubtitlePickerOpen) {
                anissiaSubtitleOptions = options
                anissiaSubtitleLoading = false
            }
        }
    }

    fun openJimakuSubtitlePicker() {
        jimakuSubtitlePickerOpen = true
        jimakuSubtitleLoading = true
        jimakuSubtitleOptions = emptyList()
        playerScope.launch(Dispatchers.IO) {
            // Jimaku cache is title-scoped by AniList ID. Do not use the generic
            // SubtitleStore index here: older saved entries can contain stale paths
            // from another title. Only files inside this title's Jimaku cache and
            // matching this exact episode are eligible.
            val cachedJimaku = JimakuSubtitleService.listCachedSubtitles(
                context = context,
                anime = anime,
                episodeNumber = currentEpisode.number,
                episodeKey = currentEpisode.id
            )

            val options = if (cachedJimaku.isNotEmpty()) {
                Log.d("SubtitleSelect", "LOCAL_JIMAKU_HIT episode=${currentEpisode.displayNumber} count=${cachedJimaku.size}; skip Jimaku network search")
                cachedJimaku
            } else {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        JimakuSubtitleService.listEpisodeSubtitles(
                            context = context,
                            anime = anime,
                            episodeNumber = currentEpisode.number,
                            episodeKey = currentEpisode.id
                        )
                    }.onFailure {
                        Log.w("SubtitleSelect", "JIMAKU_SETTINGS_SEARCH_FAILED", it)
                    }.getOrDefault(emptyList())
                }
            }
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (jimakuSubtitlePickerOpen) {
                    jimakuSubtitleOptions = options
                    jimakuSubtitleLoading = false
                }
            }
        }
    }

    val orderedEpisodes = remember(anime.episodes) {
        anime.episodes.sortedWith(compareBy<Episode> { it.number }.thenBy { it.displayNumber })
    }

    val currentEpisodeIndex = remember(currentEpisode.id, orderedEpisodes) {
        orderedEpisodes.indexOfFirst { it.id == currentEpisode.id }
    }

    val previousEpisode = orderedEpisodes.getOrNull(currentEpisodeIndex - 1)
    val nextEpisode = orderedEpisodes.getOrNull(currentEpisodeIndex + 1)

    // Persists the current watch position. Used on leave, on episode switch and
    // periodically so a crash/kill never loses more than a few seconds.
    fun saveProgressNow() {
        val total = engine.duration
        if (total <= 0L || streamUrl == null) return
        runCatching {
            vm.updateProgress(
                context,
                anime.id,
                currentEpisode.number,
                (engine.currentPosition.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f),
                currentEpisode.id
            )
        }
    }

    fun switchEpisode(target: Episode) {
        // Ignore duplicate/late remote clicks while a target is already loading.
        // The generation token prevents a slow resolver from the previous episode
        // from overwriting the newly selected episode's stream URL.
        if (target.id == currentEpisode.id) return
        // The previous episode's progress used to be lost on every switch.
        saveProgressNow()
        playbackGeneration += 1
        Log.i("MpvEpisode", "EPISODE_SWITCH_BEGIN from=${currentEpisode.displayNumber} to=${target.displayNumber} generation=$playbackGeneration")
        // Never reuse the previous foreground libmpv session for a new episode.
        // The same clean-session lifecycle that fixed offline re-entry is required
        // for auto-next/manual episode changes as well.
        val oldEngine = engine
        runCatching { oldEngine.stopForEpisodeSwitch() }
        runCatching { oldEngine.detachSurface() }
        runCatching { MpvPlaybackManager.releaseForegroundEngine(oldEngine) }
        runCatching { FlixCloudHlsProxy.clearSessions() }
        engine = MpvPlaybackManager.foregroundEngine(context)
        currentEpisode = target
        streamUrl = null
        streamHeaders = null
        streamReferer = null
        subtitleUrl = null
        subtitleReferer = null
        localSubtitle = null
        reAnimeSubtitleTracks = emptyList()
        selectedReAnimeSubtitleUrl = null
        resolvedVideoPageUrl = null
        parsedStreamingQualities = emptyList()
        selectedStreamingQuality = null
        chapters = emptyList()
        error = null
        loading = true
        controlsVisible = false
        showUnlockButton = false
    }

    fun leave() {
        saveProgressNow()
        // The other devices get where it stopped soon after leaving (see AnimeViewModel.syncSoon).
        vm.syncSoon(context, 2_000)
        if (!MainActivity.isInPictureInPicture) {
            runCatching { FlixCloudHlsProxy.clearSessions() }
            runCatching { engine.stop() }
        } else {
            runCatching { engine.pause() }
        }
        engine.detachSurface()
        MainActivity.isVideoPlaying = false
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        back()
    }

    BackHandler {
        if (isTv) {
            when {
                settingsOpen -> settingsOpen = false
                controlsVisible -> { controlsVisible = false }
                else -> leave()
            }
        } else {
            leave()
        }
    }

    // Playback is always landscape while this screen owns the player.
    // Hide the Android status/navigation bars (including the gesture handle) only
    // while the mobile player is on screen. They are restored when leaving it.
    DisposableEffect(activity, isTv, MainActivity.isInPictureInPicture) {
        val host = activity
        val hadKeepScreenOn =
            host?.window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (host != null) {
            if (!MainActivity.isInPictureInPicture) {
                host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            host.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            if (!isTv) {
                val controller = WindowCompat.getInsetsController(host.window, host.window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        onDispose {
            if (!MainActivity.isInPictureInPicture) {
                runCatching { engine.stop() }
                runCatching { engine.detachSurface() }
                runCatching { MpvPlaybackManager.releaseForegroundEngine(engine) }
                MainActivity.isVideoPlaying = false
            }
            if (host != null) {
                if (!isTv && host.isFinishing.not()) {
                    val controller = WindowCompat.getInsetsController(host.window, host.window.decorView)
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                if (host.isChangingConfigurations != true) {
                    host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                if (!hadKeepScreenOn) {
                    host.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    // Keep Compose state synchronized with libmpv without making the player itself
    // depend on Compose recomposition.
    LaunchedEffect(engine, currentEpisode.id) {
        while (isActive) {
            if (!isSeeking) {
                position = engine.currentPosition
                if (engine.duration > 0L) {
                    seekPreview = engine.currentPosition.toFloat().coerceIn(0f, engine.duration.toFloat())
                }
            }
            duration = engine.duration
            isPlaying = engine.isPlaying
            delay(100)
        }
    }

    suspend fun resolveCachedSubtitle(episode: Episode, source: String): String? {
        if (source !in setOf("linkkf", "reanime", "jimaku", "anissia", "user")) return null

        return withContext(Dispatchers.IO) {
            val exact = if (source == "user") {
                SubtitleStore.getUser(context, anime.id, episode.id, episode.number)
            } else {
                SubtitleStore.get(context, anime.id, episode.id, episode.number, source)
            }
            if (exact != null && File(exact).isFile) {
                Log.d("SubtitleSelect", "CACHE_HIT source=$source key=${episode.id} path=$exact")
                return@withContext exact
            }

            // Older downloads used display/number keys. Keep them readable when
            // the current online catalog gives this episode a different id.
            val legacyKey = episode.number.toString()
            if (legacyKey != episode.id) {
                val legacy = if (source == "user") {
                    SubtitleStore.getUser(context, anime.id, legacyKey, episode.number)
                } else {
                    SubtitleStore.get(context, anime.id, legacyKey, episode.number, source)
                }
                if (legacy != null && File(legacy).isFile) {
                    Log.d("SubtitleSelect", "CACHE_HIT_LEGACY source=$source key=$legacyKey path=$legacy")
                    return@withContext legacy
                }
            }
            null
        }
    }

    suspend fun resolvePreferredSubtitle(
        episode: Episode,
        sourceOverride: String? = null
    ): String? {
        val preferred = sourceOverride ?: vm.playerSettings.subtitleSourcePreference
        val subtitleSearchTitle = SubtitleTitleResolver.resolve(context, anime)
        Log.d(
            "SubtitleSelect",
            "REQUEST source=$preferred title=[${anime.title}] searchTitle=[$subtitleSearchTitle] episode=${episode.displayNumber}"
        )

        resolveCachedSubtitle(episode, preferred)?.let { return it }

        return when (preferred.lowercase(Locale.ROOT)) {
            "jimaku" -> null
            "anissia", "kairan", "csora" -> {
                val result = runCatching {
                    AnissiaSubtitleService.findSubtitle(
                        context, subtitleSearchTitle, episode.number, episode.displayNumber, anime.seasonNumber, anime.id
                    )
                }.onFailure { Log.w("SubtitleSelect", "SEARCH_FAILED source=anissia", it) }.getOrNull()
                result?.takeIf { File(it).isFile }
            }
            else -> null
        }
    }

    suspend fun applyInitialSubtitlePreview(choices: List<SubtitleDiscoveryService.Choice>) {
        val activePath = withContext(Dispatchers.IO) {
            choices.asSequence()
                .mapNotNull { it.path?.takeIf { path -> File(path).isFile } }
                .firstOrNull()
        }
        if (!activePath.isNullOrBlank()) {
            selectedInitialSubtitlePath = activePath
            localSubtitle = activePath
        }
    }

    suspend fun applyInitialSubtitles(choices: List<SubtitleDiscoveryService.Choice>): Boolean {
        val subtitleSearchTitle = SubtitleTitleResolver.resolve(context, anime)
        val selected = choices.filter { it.key in selectedInitialSubtitleKeys }
        if (selected.isEmpty()) return false
        val paths = mutableListOf<String>()
        for (choice in selected) {
            val path = when (choice.source) {
                SubtitleDiscoveryService.Source.ANISSIA -> choice.path?.takeIf { File(it).isFile } ?: choice.anissia?.let { option ->
                    AnissiaSubtitleService.downloadSelectedSubtitle(context, subtitleSearchTitle, currentEpisode.number, currentEpisode.id, anime.id, option)
                }
                SubtitleDiscoveryService.Source.CACHED -> choice.path?.takeIf { File(it).isFile }
                SubtitleDiscoveryService.Source.JIMAKU -> choice.path?.takeIf { File(it).isFile } ?: choice.jimaku?.let { JimakuSubtitleService.downloadSelectedSubtitle(context, anime, currentEpisode.number, currentEpisode.id, it) }
                SubtitleDiscoveryService.Source.REANIME, SubtitleDiscoveryService.Source.LINKKF -> choice.path?.takeIf { File(it).isFile } ?: downloadSubtitleFile(
                    context = context, animeId = anime.id, episodeNumber = currentEpisode.number,
                    vttUrl = choice.url, episodeKey = currentEpisode.id,
                    referer = subtitleReferer ?: streamReferer, source = choice.source.name.lowercase(Locale.ROOT)
                )
            }
            if (!path.isNullOrBlank() && File(path).isFile) {
                paths += path
                SubtitleStore.save(context, anime.id, currentEpisode.id, currentEpisode.number, choice.source.name.lowercase(Locale.ROOT), path)
            }
        }
        val activePath = paths.firstOrNull() ?: selected.firstOrNull { !it.path.isNullOrBlank() }?.path
        selectedInitialSubtitlePath = activePath
        localSubtitle = activePath
        if (activePath.isNullOrBlank()) return false
        withContext(Dispatchers.Main.immediate) {
            engine.replaceSubtitleTrack(activePath)
            engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
            setSubtitleVisibleForMode(subtitleEnabled)
        }
        subtitleSource = selected.first().source.name.lowercase(Locale.ROOT)
        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = subtitleSource))
        SubtitleSelectionStore.save(context, anime.id, selected)
        return true
    }


    LaunchedEffect(anime.id, currentEpisode.id) {
        subtitleDiscoveryLoading = true
        subtitleSelectionOpen = true
        selectedInitialSubtitleKeys = emptySet()
        selectedInitialSubtitlePath = null
        subtitleSelectionNeedsUserChoice = true
        initialTranslationMode = "original"
        val generation = playbackGeneration
        val offlineVideoExists = withContext(Dispatchers.IO) {
            MpvOfflineStore.completedPathForEpisode(context, anime.id, currentEpisode.id, currentEpisode.number)
                ?.let { File(it).isFile && File(it).length() > 0L } == true
        }
        val koreanTitle = withContext(Dispatchers.IO) { SubtitleTitleResolver.resolve(context, anime) }
        initialSubtitleTitle = koreanTitle
        val discovered = runCatching {
            if (offlineVideoExists) {
                withContext(Dispatchers.IO) {
                    SubtitleStore.list(context, anime.id, currentEpisode.displayNumber, currentEpisode.number)
                        .filter { !it.ignored && it.episodeMatch && File(it.path).isFile }
                }.map { saved ->
                    val source = when (saved.source.lowercase(Locale.ROOT)) {
                        "jimaku" -> SubtitleDiscoveryService.Source.JIMAKU
                        "reanime" -> SubtitleDiscoveryService.Source.REANIME
                        "anissia" -> SubtitleDiscoveryService.Source.ANISSIA
                        "kairan", "csora" -> SubtitleDiscoveryService.Source.CACHED
                        "linkkf" -> SubtitleDiscoveryService.Source.LINKKF
                        else -> SubtitleDiscoveryService.Source.CACHED
                    }
                    SubtitleDiscoveryService.Choice(
                        source = source,
                        label = when (source) {
                            SubtitleDiscoveryService.Source.ANISSIA -> "Anissia"
                            SubtitleDiscoveryService.Source.JIMAKU -> "Jimaku"
                            SubtitleDiscoveryService.Source.REANIME -> "Re:Anime"
                            SubtitleDiscoveryService.Source.LINKKF -> "Linkkf"
                            SubtitleDiscoveryService.Source.CACHED -> "저장됨"
                        },
                        language = if (source == SubtitleDiscoveryService.Source.ANISSIA) "한국어" else "원문",
                        title = File(saved.path).name,
                        path = saved.path
                    )
                }
            } else SubtitleDiscoveryService.discover(
                context = context,
                anime = anime,
                episode = currentEpisode,
                koreanTitle = koreanTitle,
                linkkfSubtitleUrl = subtitleUrl,
                reAnimeTracks = reAnimeSubtitleTracks
            )
        }.getOrElse {
            Log.w("SubtitleDiscovery", "DISCOVERY_FAILED", it)
            emptyList()
        }
        delay(700L)
        if (generation != playbackGeneration) return@LaunchedEffect
        initialSubtitleChoices = discovered
        subtitleDiscoveryLoading = false
        val storedProfile = withContext(Dispatchers.IO) { SubtitleSelectionStore.load(context, anime.id) }
        val matched = discovered.filter { SubtitleSelectionStore.matches(it, storedProfile) }
        selectedInitialSubtitleKeys = matched.map { it.key }.toSet()
        subtitleSelectionNeedsUserChoice = storedProfile.isNotEmpty() && matched.size < storedProfile.size
        if (matched.isEmpty()) selectedInitialSubtitleKeys = discovered.firstOrNull()?.let { setOf(it.key) }.orEmpty()
        if (discovered.isEmpty()) {
            subtitleSelectionOpen = false
            if (engine.playbackState == MpvPlayerEngine.STATE_READY) {
                engine.play()
                MainActivity.isVideoPlaying = true
            }
        } else if (storedProfile.isNotEmpty() && !subtitleSelectionNeedsUserChoice) {
            // The saved profile is an anime-wide preference. If every previously
            // selected subtitle has an episode-equivalent match (the filename
            // may differ only by the episode number), this episode needs no
            // manual selection: apply it and start immediately.
            playerScope.launch {
                if (applyInitialSubtitles(matched)) {
                    subtitleSelectionOpen = false
                    subtitleSelectionNeedsUserChoice = false
                    setSubtitleVisibleForMode(subtitleEnabled)
                    subtitleTranslationMode = if (initialTranslationMode == "korean" && matched.any { it.language != "한국어" }) "korean" else "original"
                    engine.play()
                    MainActivity.isVideoPlaying = true
                }
            }
        }
    }

    LaunchedEffect(reAnimeSubtitleTracks.size, subtitleUrl, currentEpisode.id) {
        if (!subtitleSelectionOpen) return@LaunchedEffect
        val offlineVideoExists = withContext(Dispatchers.IO) {
            MpvOfflineStore.completedPathForEpisode(context, anime.id, currentEpisode.id, currentEpisode.number)
                ?.let { File(it).isFile && File(it).length() > 0L } == true
        }
        if (offlineVideoExists) return@LaunchedEffect
        val additions = buildList {
            reAnimeSubtitleTracks.forEach { track ->
                if (track.url.isNotBlank()) add(SubtitleDiscoveryService.Choice(
                    source = SubtitleDiscoveryService.Source.REANIME,
                    label = "Re:Anime",
                    language = track.language.ifBlank { "원문" },
                    title = track.label.ifBlank { "Re:Anime 자막" },
                    url = track.url, reAnime = track
                ))
            }
            subtitleUrl?.takeIf { it.isNotBlank() }?.let { add(SubtitleDiscoveryService.Choice(
                source = SubtitleDiscoveryService.Source.LINKKF, label = "Linkkf", language = "원문", title = "기본 자막", url = it
            )) }
        }
        if (additions.isNotEmpty()) {
            val merged = (initialSubtitleChoices + additions).distinctBy { it.key }
            initialSubtitleChoices = merged
            val storedProfile = withContext(Dispatchers.IO) { SubtitleSelectionStore.load(context, anime.id) }
            if (storedProfile.isNotEmpty()) {
                val matched = merged.filter { SubtitleSelectionStore.matches(it, storedProfile) }
                if (matched.isNotEmpty()) {
                    selectedInitialSubtitleKeys = matched.map { it.key }.toSet()
                    subtitleSelectionNeedsUserChoice = matched.size < storedProfile.size
                    if (!subtitleSelectionNeedsUserChoice) {
                        playerScope.launch {
                            if (applyInitialSubtitles(matched)) {
                                subtitleSelectionOpen = false
                                subtitleSelectionNeedsUserChoice = false
                                setSubtitleVisibleForMode(subtitleEnabled)
                                subtitleTranslationMode = if (initialTranslationMode == "korean" && matched.any { it.language != "한국어" }) "korean" else "original"
                                engine.play()
                                MainActivity.isVideoPlaying = true
                            }
                        }
                    }
                }
            } else if (selectedInitialSubtitleKeys.isEmpty()) {
                selectedInitialSubtitleKeys = merged.firstOrNull()?.let { setOf(it.key) }.orEmpty()
            }
        }
    }


    // mpv 가 스트림을 아예 열지 못한 경우(FILE_LOADED 없이 END_FILE): 과거엔 아무
    // 신호 없이 멈춰 있었다. 1회는 새 토큰(=watch 페이지 재해석)으로 재시도하고,
    // 그래도 실패하면 사용자에게 안내한다.
    LaunchedEffect(engine, currentEpisode.id) {
        var retriedForThisEpisode = false
        engine.fileLoadFailedEvents.collect { failedGeneration ->
            if (offlinePlaybackActive) return@collect
            if (!retriedForThisEpisode && streamUrl != null && !subtitleSelectionOpen) {
                retriedForThisEpisode = true
                Log.w("MpvEpisode", "FILE_LOAD_FAILED_COLLECTED generation=$failedGeneration retrying with fresh resolution episode=${currentEpisode.displayNumber}")
                loading = true
                error = null
                resolveRetryAttempt += 1
            } else {
                loading = false
                error = "영상 재생에 실패했습니다. 스트림 주소가 만료되었거나 네트워크/서버 문제입니다.\n잠시 후 다시 시도하거나 설정에서 다른 화질/영상 소스를 선택해 주세요."
            }
        }
    }

    // Resolve playback in three distinct paths:
    // 1) a completed mpv-native offline file is used directly;
    // 2) Re:ANIME is resolved by the hidden WebView + FlixCloud decrypting proxy;
    // 3) LinkKF keeps its direct resolver path.
    LaunchedEffect(currentEpisode.id, currentEpisode.videoUrl, playbackGeneration, resolveRetryAttempt) {
        val generation = playbackGeneration
        val requestedEpisodeId = currentEpisode.id
        val requestedEpisodeNumber = currentEpisode.number
        Log.i("MpvEpisode", "RESOLVE_BEGIN episode=${currentEpisode.displayNumber} id=$requestedEpisodeId generation=$generation")
        loading = true
        error = null
        resolvedVideoPageUrl = null
        offlinePlaybackActive = false
        offlineResolutionComplete = false

        val offlinePath = withContext(Dispatchers.IO) {
            MpvOfflineStore.completedPathForEpisode(context, anime.id, requestedEpisodeId, requestedEpisodeNumber)
                ?.takeIf { File(it).isFile && File(it).length() > 0L }
        }
        if (generation != playbackGeneration || currentEpisode.id != requestedEpisodeId) {
            Log.w("MpvEpisode", "RESOLVE_STALE_AFTER_OFFLINE_CHECK requested=$requestedEpisodeId current=${currentEpisode.id} generation=$generation active=$playbackGeneration")
            return@LaunchedEffect
        }

        offlineResolutionComplete = true
        if (offlinePath != null) {
            offlinePlaybackActive = true
            streamUrl = offlinePath
            streamHeaders = null
            streamReferer = null
            subtitleUrl = null
            subtitleReferer = null
            val offlineSubtitleSource = resolveCachedSubtitle(
                currentEpisode,
                vm.playerSettings.subtitleSourcePreference
            ) ?: withContext(Dispatchers.IO) {
                SubtitleStore.list(
                    context, anime.id, currentEpisode.id, currentEpisode.number
                ).firstOrNull { !it.ignored }?.path
                    ?: currentEpisode.vttUrl?.takeIf { File(it).isFile }
            }
            localSubtitle = offlineSubtitleSource
            engine.configureNetworkHeaders("", null)
            engine.load(
                url = offlinePath,
                subtitlePath = localSubtitle,
                syncOffsetMs = vm.playerSettings.syncOffsetMs,
                customFontPath = vm.playerSettings.subtitleFontPath
                    ?: vm.playerSettings.customFontPath,
                autoPlay = !subtitleSelectionOpen
            )
            engine.setAssEffectsEnabled(vm.playerSettings.assEffectsEnabled, vm.playerSettings.subtitleOverrideEnabled)
            engine.setSpeed(speed)
            engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
            engine.applySubtitleStyle(
                vm.playerSettings.textColor,
                vm.playerSettings.strokeColor,
                vm.playerSettings.subtitleSize,
                vm.playerSettings.vttBold,
                vm.playerSettings.vttOutlineWidth,
                vm.playerSettings.subtitleBottomPaddingFraction,
                false
            )
            repeat(60) {
                if (engine.duration > 0L) return@repeat
                delay(100)
            }
            vm.awaitSyncForPlayback()
            val saved = vm.getProgress(anime.id, currentEpisode.id, currentEpisode.number)
            launch { resumePlayback(engine, saved?.progress) { isActive } }
            if (!subtitleSelectionOpen) {
                engine.play()
                MainActivity.isVideoPlaying = true
            }
            loading = false
            return@LaunchedEffect
        }

        val source = vm.playerSettings.videoSourcePreference
        if (source == "reanime") {
            // Re:ANIME episodes are watch references, not direct media URLs.
            // Always rebuild the canonical /watch/{slug}?ep=N target when an older
            // cached Episode has no videoUrl. This keeps playback independent of
            // stale catalog data.
            val slug = anime.detailUrl.substringAfter("/anime/").substringBefore("/")
                .ifBlank { anime.id.removePrefix("reanime:").substringBefore("/") }
            val watchUrl = currentEpisode.videoUrl?.takeIf { it.contains("/watch/") }
                ?: "https://reanime.cz/watch/$slug?ep=${currentEpisode.number}"

            // Reset every Re:ANIME stream state before mounting the hidden HAR
            // extractor. This is the same lifecycle used by the known-working
            // v8.4.0 player and prevents an old proxy URL from blocking creation
            // of the extractor for the new episode.
            streamUrl = null
            streamHeaders = null
            streamReferer = null
            subtitleUrl = null
            subtitleReferer = null
            localSubtitle = null
            parsedStreamingQualities = emptyList()
            selectedStreamingQuality = null
            reAnimeSubtitleTracks = emptyList()
            selectedReAnimeSubtitleUrl = null
            resolvedVideoPageUrl = watchUrl
            loading = true
            Log.d("ReAnimeStream", "PLAYER_TARGET episode=${currentEpisode.number} url=$watchUrl anilist=${anime.anilistId}")
            return@LaunchedEffect
        }
        if (source == "animenosub") {
            // Animenosub is an episode page whose media URL is exposed by the
            // hidden WebView network observer. Do not send this page to the
            // Linkkf resolver (which previously caused a false stream-not-found).
            streamUrl = null
            streamHeaders = null
            streamReferer = null
            subtitleUrl = null
            subtitleReferer = null
            localSubtitle = null
            parsedStreamingQualities = emptyList()
            selectedStreamingQuality = null
            reAnimeSubtitleTracks = emptyList()
            selectedReAnimeSubtitleUrl = null
            val animenosubTarget = currentEpisode.videoUrl?.takeIf { it.isNotBlank() }
                ?: withContext(Dispatchers.IO) {
                    AnimenosubClient().resolveEpisodeUrl(anime.title, currentEpisode.displayNumber)
                }
            if (animenosubTarget.isNullOrBlank()) {
                loading = false
                error = "Animenosub 회차 페이지를 찾지 못했습니다. 작품명과 회차 번호를 확인해 주세요."
                Log.e("AnimenosubStream", "PLAYER_TARGET_NOT_FOUND episode=${currentEpisode.displayNumber} title=${anime.title}")
                return@LaunchedEffect
            }
            resolvedVideoPageUrl = animenosubTarget
            loading = true
            Log.i("AnimenosubStream", "PLAYER_TARGET episode=${currentEpisode.number} url=$animenosubTarget")
            return@LaunchedEffect
        }
        resolvedVideoPageUrl = currentEpisode.videoUrl

        val episodeForResolve = currentEpisode
        var resolveThrowable: Throwable? = null
        val resolved = withContext(Dispatchers.Main.immediate) {
            runCatching {
                when (source) {
                    "miruro" -> withContext(Dispatchers.IO) { MiruroClient().resolve(episodeForResolve) }
                    "ohli24" -> withContext(Dispatchers.IO) { Ohli24Client().resolve(episodeForResolve) }
                    else -> LinkkfPlayerResolver.resolve(context, episodeForResolve)
                }
            }
                .onFailure {
                    resolveThrowable = it
                    Log.e("PlayerResolve", "RESOLVE_FAILED episode=${episodeForResolve.displayNumber}", it)
                }
                .getOrNull()
        }
        // This guard is essential: a resolver can finish after the user has
        // already selected another episode. Never publish its old M3U8 URL.
        if (generation != playbackGeneration || currentEpisode.id != requestedEpisodeId) {
            Log.w("MpvEpisode", "RESOLVE_STALE_RESULT requested=${episodeForResolve.displayNumber} current=${currentEpisode.displayNumber} generation=$generation active=$playbackGeneration")
            return@LaunchedEffect
        }

        if (resolved?.m3u8Url.isNullOrBlank()) {
            loading = false
            val resolverDetail = resolved?.error
                ?: resolveThrowable?.let { it.message ?: it.javaClass.simpleName }
            error = if (resolverDetail.isNullOrBlank()) {
                "영상 스트림을 찾지 못했습니다."
            } else {
                // 해석 실패 원인을 그대로 보여 준다(사이트 장애/인증서/Cloudflare 등).
                "영상 스트림을 찾지 못했습니다.\n$resolverDetail"
            }
            return@LaunchedEffect
        }

        streamUrl = resolved!!.m3u8Url
        streamHeaders = resolved.headers
        streamReferer = resolved.referer
        subtitleUrl = resolved.subtitleUrl
        subtitleReferer = resolved.subtitleReferer

        // Never block video startup on a remote subtitle download. Reuse an already
        // cached subtitle immediately, then download a missing one in parallel and
        // attach it to the running mpv instance when it arrives.
        val subtitleSourcePath = resolveCachedSubtitle(
            currentEpisode,
            vm.playerSettings.subtitleSourcePreference
        ) ?: if (source == "reanime") {
            resolveCachedSubtitle(currentEpisode, "reanime")
                ?: withContext(Dispatchers.IO) {
                    SubtitleStore.list(
                        context, anime.id, currentEpisode.id, currentEpisode.number
                    ).firstOrNull { !it.ignored }?.path
                }
        } else {
            withContext(Dispatchers.IO) {
                SubtitleStore.list(
                    context, anime.id, currentEpisode.id, currentEpisode.number
                ).firstOrNull { !it.ignored }?.path
            }
        }
        localSubtitle = subtitleSourcePath

        engine.configureNetworkHeaders(
            streamHeaders.orEmpty(),
            streamReferer
        )

        engine.load(
            url = resolved.m3u8Url,
            subtitlePath = localSubtitle,
            syncOffsetMs = vm.playerSettings.syncOffsetMs,
            customFontPath = vm.playerSettings.subtitleFontPath
                ?: vm.playerSettings.customFontPath,
            autoPlay = !subtitleSelectionOpen
        )
        engine.setAssEffectsEnabled(vm.playerSettings.assEffectsEnabled, vm.playerSettings.subtitleOverrideEnabled)
        engine.setSpeed(speed)
        engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
        engine.applySubtitleStyle(
            vm.playerSettings.textColor,
            vm.playerSettings.strokeColor,
            vm.playerSettings.subtitleSize,
            vm.playerSettings.vttBold,
            vm.playerSettings.vttOutlineWidth,
            vm.playerSettings.subtitleBottomPaddingFraction,
            false
        )
        repeat(60) {
            if (engine.duration > 0L) return@repeat
            delay(100)
        }
        vm.awaitSyncForPlayback()
        val saved = vm.getProgress(anime.id, currentEpisode.id, currentEpisode.number)
        launch { resumePlayback(engine, saved?.progress) { isActive } }
        if (!subtitleSelectionOpen) {
            engine.play()
            MainActivity.isVideoPlaying = true
        }
        translateSubtitleInBackground(subtitleSourcePath, generation)

        val subtitleToFetch = resolved.subtitleUrl ?: currentEpisode.vttUrl
        if (localSubtitle.isNullOrBlank() && !subtitleToFetch.isNullOrBlank()) {
            playerScope.launch(Dispatchers.IO) {
                val downloaded = runCatching {
                    downloadSubtitleFile(
                        context = context,
                        animeId = anime.id,
                        episodeNumber = currentEpisode.number,
                        vttUrl = subtitleToFetch,
                        episodeKey = currentEpisode.id,
                        referer = resolved.subtitleReferer ?: resolved.referer,
                        source = vm.playerSettings.videoSourcePreference.takeIf { it in setOf("linkkf", "linkani", "animenosub", "reanime", "miruro", "ohli24") } ?: "linkkf"
                    )
                }.getOrNull()
                if (!downloaded.isNullOrBlank() && File(downloaded).isFile) {
                    val playbackSubtitle = maybeTranslateSubtitle(downloaded) ?: downloaded
                    localSubtitle = playbackSubtitle
                    withContext(Dispatchers.Main) {
                        engine.replaceSubtitleTrack(playbackSubtitle)
                        engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
                        setSubtitleVisibleForMode(subtitleEnabled)
                    }
                }
            }
        }
    }

    // Re:ANIME/FlixCloud stream resolver. The WebView is deliberately 1dp and transparent:
    // it only observes the provider request; libmpv remains the visible playback surface.
    val extractorSource = vm.playerSettings.videoSourcePreference
    if (extractorSource in setOf("reanime", "animenosub") &&
        offlineResolutionComplete &&
        !offlinePlaybackActive &&
        !resolvedVideoPageUrl.isNullOrBlank() &&
        streamUrl == null
    ) {
        val extractorTargetUrl = resolvedVideoPageUrl.orEmpty()
        val generation = playbackGeneration
        StreamUrlExtractor(
            targetUrl = extractorTargetUrl,
            modifier = Modifier.size(1.dp),
            reAnimeAnilistId = if (extractorSource == "reanime") anime.anilistId
                ?: Regex("(?:bx|anime/)(\\d+)", RegexOption.IGNORE_CASE)
                    .find(anime.poster)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull() else null,
            reAnimeEpisodeNumber = currentEpisode.number.takeIf { extractorSource == "reanime" },
            onQualitiesFound = { qualities ->
                if (generation != playbackGeneration ||
                    resolvedVideoPageUrl != extractorTargetUrl ||
                    vm.playerSettings.videoSourcePreference != extractorSource
                ) return@StreamUrlExtractor

                parsedStreamingQualities = qualities
                val selected = qualities.firstOrNull() ?: return@StreamUrlExtractor
                selectedStreamingQuality = selected
                streamHeaders = selected.headers
                selected.referer?.let { streamReferer = it }

                val pk = selected.flixCloudPk
                streamUrl = if (extractorSource == "reanime" && !pk.isNullOrBlank() &&
                    selected.url.contains("m3u8", ignoreCase = true)
                ) {
                    FlixCloudHlsProxy.createProxyUrl(
                        upstreamUrl = selected.url,
                        pkBase64 = pk,
                        headers = selected.headers
                    ).also {
                        android.util.Log.d(
                            "LilacMpv",
                            "FLIXCLOUD_PROXY_CREATED source=$extractorSource episode=${currentEpisode.displayNumber} url=$it"
                        )
                    }
                } else {
                    selected.url
                }
                loading = true
                error = null
            },
            onSubtitleTracksFound = { tracks ->
                if (generation == playbackGeneration &&
                    resolvedVideoPageUrl == extractorTargetUrl &&
                    tracks.isNotEmpty() && extractorSource == "reanime"
                ) {
                    reAnimeSubtitleTracks = tracks
                    // Korean remains the default selection when available, but every
                    // track is exposed to the user below.
                    val saved = selectedReAnimeSubtitleKey
                    val remembered = saved?.let { key -> tracks.firstOrNull { subtitleTrackKey(it) == key } }
                    val korean = tracks.firstOrNull {
                        it.language.contains("kor", true) ||
                            it.label.contains("korean", true) ||
                            it.url.contains("_kor_", true)
                    }
                    val chosen = remembered ?: korean ?: tracks.first()
                    selectedReAnimeSubtitleUrl = chosen.url
                    selectedReAnimeSubtitleKey = subtitleTrackKey(chosen)
                    Log.d("SubtitleSelect", "REANIME_TRACK_SELECTED remembered=${remembered != null} label=${chosen.label}")
                    Log.d("SubtitleSelect", "REANIME_TRACKS_RECEIVED count=${tracks.size}")
                }
            },
            onSubtitleFound = { foundUrl ->
                if (generation == playbackGeneration &&
                    resolvedVideoPageUrl == extractorTargetUrl &&
                    foundUrl.isNotBlank() && extractorSource == "reanime"
                ) {
                    subtitleUrl = foundUrl
                    if (reAnimeSubtitleTracks.isEmpty()) {
                        selectedReAnimeSubtitleUrl = foundUrl
                    }
                    subtitleReferer = subtitleReferer ?: extractorTargetUrl
                    val subtitleGeneration = generation
                    val subtitleDownloadReferer = subtitleReferer?.takeIf { it.isNotBlank() }
                        ?: "https://flixcloud.cc/"
                    playerScope.launch(Dispatchers.IO) {
                        val downloaded = runCatching {
                            downloadSubtitleFile(
                                context = context,
                                animeId = anime.id,
                                episodeNumber = currentEpisode.number,
                                vttUrl = foundUrl,
                                episodeKey = currentEpisode.id,
                                referer = subtitleDownloadReferer,
                                source = "reanime"
                            )
                        }.getOrNull()
                        if (!downloaded.isNullOrBlank() && File(downloaded).isFile && subtitleGeneration == playbackGeneration) {
                            SubtitleStore.save(
                                context,
                                anime.id,
                                currentEpisode.id,
                                currentEpisode.number,
                                "reanime",
                                downloaded
                            )
                            withContext(Dispatchers.Main) {
                                if (subtitleGeneration == playbackGeneration && resolvedVideoPageUrl == extractorTargetUrl) {
                                    val playbackSubtitle = maybeTranslateSubtitle(downloaded) ?: downloaded
                                    localSubtitle = playbackSubtitle
                                    if (streamUrl != null) {
                                        engine.replaceSubtitleTrack(playbackSubtitle)
                                        engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
                                        setSubtitleVisibleForMode(subtitleEnabled)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            onSubtitleRefererFound = { _, referer ->
                if (generation == playbackGeneration && resolvedVideoPageUrl == extractorTargetUrl && extractorSource == "reanime") {
                    subtitleReferer = referer
                }
            },
            onRefererFound = { referer ->
                if (generation == playbackGeneration && resolvedVideoPageUrl == extractorTargetUrl) {
                    streamReferer = referer
                }
            },
            onFlixCloudPkFound = { pk ->
                if (extractorSource != "reanime") return@StreamUrlExtractor
                android.util.Log.d(
                    "ReAnimeStream",
                    "FLIXCLOUD_PK_READY episode=${currentEpisode.displayNumber} length=${pk.length}"
                )
            }
        )
    }

    // Subtitle discovery is now completed before playback. The old background Kairan/Csora
    // auto-attach path is intentionally disabled so it cannot overwrite the user's
    // source selection or cause subtitle flicker while the player is already running.

    // Re:ANIME and Animenosub resolve their media asynchronously through the hidden
    // WebView. Hand the detected URL and captured request headers to libmpv here.
    LaunchedEffect(streamUrl, currentEpisode.id, playbackGeneration) {
        val generation = playbackGeneration
        val activeSource = vm.playerSettings.videoSourcePreference
        if (activeSource !in setOf("reanime", "animenosub")) return@LaunchedEffect
        val url = streamUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (url.startsWith("/") || url.startsWith("file://")) return@LaunchedEffect

        engine.configureNetworkHeaders(
            streamHeaders.orEmpty(),
            streamReferer
        )

        vm.awaitSyncForPlayback()
        val saved = vm.getProgress(anime.id, currentEpisode.id, currentEpisode.number)
        val cachedSubtitleSource = if (activeSource == "reanime") {
            localSubtitle?.takeIf { File(it).isFile } ?: resolveCachedSubtitle(currentEpisode, "reanime")
        } else {
            localSubtitle?.takeIf { File(it).isFile }
                ?: resolveCachedSubtitle(currentEpisode, vm.playerSettings.subtitleSourcePreference)
        }
        val cachedSubtitle = maybeTranslateSubtitle(cachedSubtitleSource)
        if (!cachedSubtitle.isNullOrBlank()) {
            localSubtitle = cachedSubtitle
        }
        engine.load(
            url = url,
            subtitlePath = cachedSubtitle,
            syncOffsetMs = vm.playerSettings.syncOffsetMs,
            customFontPath = vm.playerSettings.subtitleFontPath
                ?: vm.playerSettings.customFontPath,
            autoPlay = !subtitleSelectionOpen
        )
        engine.setAssEffectsEnabled(vm.playerSettings.assEffectsEnabled, vm.playerSettings.subtitleOverrideEnabled)
        engine.setSpeed(speed)
        engine.setSubtitleDelay(vm.playerSettings.syncOffsetMs)
        engine.applySubtitleStyle(
            vm.playerSettings.textColor,
            vm.playerSettings.strokeColor,
            vm.playerSettings.subtitleSize,
            vm.playerSettings.vttBold,
            vm.playerSettings.vttOutlineWidth,
            vm.playerSettings.subtitleBottomPaddingFraction,
            false
        )

        // Do not block playback startup while waiting for STATE_READY. mpv can begin
        // buffering/decoding immediately; waiting here used to add up to ~12 seconds
        // before play() was even called. Resume seeking is applied as soon as duration
        // becomes available.
        // mpv now owns autoplay via FILE_LOADED. Calling play() immediately after
        // loadfile can race remote HLS opening and is the reason auto-next/re-entry
        // could remain paused.
        if (!subtitleSelectionOpen) {
            MainActivity.isVideoPlaying = true
        }
        resumePlayback(engine, saved?.progress) { isActive && generation == playbackGeneration }
    }

    // AniSkip timestamps are resolved the same way as the reference player:
    // 1) use a locally persisted aniskip.json when it exists;
    // 2) otherwise query AniSkip directly for streaming/older episodes.
    // The local file is checked first so an already-saved episode never needs
    // the network just to show the OP/ED button.
    LaunchedEffect(currentEpisode.id, anime.id, anime.title, anime.anilistId, anime.malId) {
        chapters = emptyList()

        val saved = withContext(Dispatchers.IO) {
            OfflineStore.getChapterSkipSegments(
                context,
                anime.id,
                currentEpisode.id
            )
        }

        if (saved.isNotEmpty()) {
            chapters = saved
            android.util.Log.d(
                "AniSkip",
                "PLAYER_LOCAL_TIMESTAMP_HIT anime=${anime.id} episode=${currentEpisode.number} segments=${saved.size}"
            )
        } else {
            android.util.Log.d(
                "AniSkip",
                "PLAYER_API_LOOKUP_START anime=${anime.id} title=\"${anime.title}\" episode=${currentEpisode.number} anilistId=${anime.anilistId}"
            )

            val online = try {
                com.lilac.anime.network.OnlineAniSkipService.getSkipSegments(
                    title = anime.title,
                    episodeNumber = currentEpisode.number,
                    episodeLengthSeconds = 0,
                    anilistId = anime.anilistId,
                    malId = anime.malId
                )
            } catch (error: kotlinx.coroutines.CancellationException) {
                // Leaving/recomposing PlayerScreen cancels this request.
                // Cancellation is expected and must not be reported as an API error.
                android.util.Log.d(
                    "AniSkip",
                    "PLAYER_API_LOOKUP_CANCELLED anime=${anime.id} episode=${currentEpisode.number}"
                )
                throw error
            } catch (error: Exception) {
                android.util.Log.w(
                    "AniSkip",
                    "PLAYER_API_LOOKUP_FAILED anime=${anime.id} episode=${currentEpisode.number} ${error.javaClass.simpleName}: ${error.message}"
                )
                emptyList()
            }

            chapters = online
            android.util.Log.d(
                "AniSkip",
                "PLAYER_API_LOOKUP_DONE anime=${anime.id} episode=${currentEpisode.number} segments=${online.size}"
            )
        }
    }

    LaunchedEffect(engine, currentEpisode.id, streamUrl) {
        if (streamUrl == null) return@LaunchedEffect
        var ready = false
        repeat(160) {
            if (engine.playbackState == MpvPlayerEngine.STATE_READY) {
                ready = true
                return@repeat
            }
            delay(100)
        }
        if (ready) {
            loading = false
            controlsVisible = true
                    }
    }

    // Automatic OP/ED skip is deliberately state-based.  Give the visible
    // skip button a short grace period before auto-skipping so that users can
    // actually see/use the button even when auto-skip is enabled.
    LaunchedEffect(currentEpisode.id, chapters, autoSkip) {
        var enteredKey: String? = null
        var enteredAtMs = 0L
        var skippedKey: String? = null
        while (isActive) {
            if (autoSkip && chapters.isNotEmpty()) {
                val seconds = engine.currentPosition / 1000.0
                val active = chapters.firstOrNull {
                    seconds >= it.startTime && seconds < it.endTime
                }
                if (active == null) {
                    enteredKey = null
                    enteredAtMs = 0L
                    skippedKey = null
                } else {
                    val key = "${active.type}:${active.startTime}:${active.endTime}"
                    if (enteredKey != key) {
                        enteredKey = key
                        enteredAtMs = System.currentTimeMillis()
                        skippedKey = null
                        android.util.Log.d(
                            "AniSkip",
                            "CHAPTER_ENTER type=${active.type} start=${active.startTime} end=${active.endTime} position=$seconds"
                        )
                    }

                    // Keep the button visible for 2.5 seconds before automatic
                    // skipping. This also makes it possible to disable/override
                    // the automatic behavior while the OP/ED button is visible.
                    val elapsed = System.currentTimeMillis() - enteredAtMs
                    if (skippedKey != key && elapsed >= 2500L) {
                        val target = active.endTime
                        if (target > seconds) {
                            engine.seekTo((target * 1000.0).toLong())
                            skippedKey = key
                            android.util.Log.d(
                                "AniSkip",
                                "AUTO_SKIP type=${active.type} position=$seconds target=$target elapsedMs=$elapsed"
                            )
                        }
                    }
                }
            }
            delay(200)
        }
    }

    // Natural end-of-file -> next episode. This uses the engine's real EOF
    // event, not a guessed percentage threshold.
    LaunchedEffect(engine, currentEpisode.id, nextEpisode) {
        // Bind EOF observation to this exact engine + episode. An EOF event from
        // the retired engine must never advance a newly selected episode.
        val observedEngine = engine
        val observedEpisodeId = currentEpisode.id
        var seenGeneration = observedEngine.endFileEventGeneration
        while (isActive) {
            val eventGeneration = observedEngine.endFileEventGeneration
            if (eventGeneration != seenGeneration) {
                seenGeneration = eventGeneration
                val stillCurrent = engine === observedEngine && currentEpisode.id == observedEpisodeId
                val hasLoadedMedia = observedEngine.loadedLoadGeneration > 0L
                Log.i("MpvEpisode", "EOF_EVENT episode=${currentEpisode.displayNumber} observed=$observedEpisodeId stillCurrent=$stillCurrent loaded=$hasLoadedMedia autoPlay=${vm.playerSettings.autoPlay} next=${nextEpisode?.displayNumber}")
                if (stillCurrent && hasLoadedMedia && vm.playerSettings.autoPlay && nextEpisode != null) {
                    switchEpisode(nextEpisode)
                    break
                }
            }
            delay(100)
        }
    }

    LaunchedEffect(anime.title, currentEpisode.id) {
        MpvPlaybackManager.updateNowPlaying(
            context,
            anime.title,
            currentEpisode.title.ifBlank { "${currentEpisode.number}화" }
        )
    }

    fun skipCurrentChapter() {
        val current = chapters.firstOrNull {
            val s = engine.currentPosition / 1000.0
            s >= it.startTime && s < it.endTime
        } ?: return
        engine.seekTo((current.endTime * 1000.0).toLong())
    }

    val currentChapter = chapters.firstOrNull {
        val s = position / 1000.0
        s >= it.startTime && s < it.endTime
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(tvRootRequester)
            .focusable(enabled = isTv && !controlsVisible && !settingsOpen)
            .onPreviewKeyEvent { event ->
                if (!isTv || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val center = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                if (event.key == Key.Back || event.key == Key.Escape) {
                    when {
                        settingsOpen -> { settingsOpen = false; true }
                        controlsVisible -> { controlsVisible = false; tvRootRequester.requestFocus(); true }
                        else -> { leave(); true }
                    }
                } else if (!controlsVisible && center) {
                    // First OK only reveals controls. Playback is changed only
                    // after the Play/Pause control receives a second OK.
                    controlsVisible = true
                    true
                } else false
            }
    ) {
        key(engine) {
            AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MpvPlayerSurfaceView(ctx, engine).apply {
                    videoSurfaceView = this
                    // On TV the video surface must not keep D-pad focus.
                    // Focus belongs to the Compose player controls instead.
                    seekSeconds = vm.playerSettings.doubleTapSeekSeconds.coerceAtLeast(0L)
                    gesturesLocked = locked
                    onSingleTap = {
                        if (locked) showUnlockButton = true
                        else controlsVisible = !controlsVisible
                    }
                    onUnlockTap = {
                        locked = false
                        showUnlockButton = false
                        controlsVisible = true
                    }
                    // MpvPlayerSurfaceView performs the actual seek exactly once.
                    // This callback is intentionally UI-only to avoid double-seeking.
                    onDoubleTap = { _ -> }
                    if (isTv) {
                        isFocusable = false
                        isFocusableInTouchMode = false
                    }
                }
            },
            update = { view ->
                view.gesturesLocked = locked
                view.seekSeconds = vm.playerSettings.doubleTapSeekSeconds.coerceAtLeast(0L)
            }
        )
        }

        // 앰비언트 모드: 영상 바깥 여백(레터박스/필러박스)에만 영상 색상이 은은하게 번진다.
        // 영상·자막·터치에는 영향을 주지 않으며, 여백이 없으면 샘플링도 하지 않는다.
        // 영상 파일에 구워진 검은 띠는 검출해서 잘라 내고(mpv video-crop), 그 자리도 앰비언트로 채운다.
        val ambientCropOn = vm.playerSettings.ambientModeEnabled && vm.playerSettings.ambientCropBlackBars
        LaunchedEffect(engine, ambientCropOn) {
            if (!ambientCropOn) engine.resetLetterboxCrop()
        }
        key(engine) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    AmbientGlowView(ctx).also { view ->
                        view.onLetterboxDetected = { bars -> engine.applyLetterboxCrop(bars) }
                    }
                },
                update = { view ->
                    val aspect = engine.effectiveAspect.takeIf { it > 0.01 }
                    view.setVideoSource(videoSurfaceView)
                    if (aspect != null) view.setVideoAspectRatio(aspect)
                    view.setPlaying(isPlaying)
                    view.setAmbientEnabled(vm.playerSettings.ambientModeEnabled)
                    view.setHeavyLoad(
                        vm.playerSettings.aiUpscalingEnabled ||
                            vm.playerSettings.watermarkRemovalEnabled ||
                            vm.playerSettings.subtitleEraseEnabled
                    )
                    view.setCropDetection(
                        enabled = ambientCropOn && engine.videoWidth > 0 && engine.videoHeight > 0,
                        sessionKey = Triple(engine.loadedLoadGeneration, engine.videoWidth, engine.videoHeight)
                    )
                }
            )
        }

        // Translated ASS events are rendered directly by libass in memory.
        // This view never becomes an mpv subtitle track and never causes
        // sub-add/sub-remove/sub-reload during translation.
        key(engine) {
            AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                LibassTranslationOverlay(ctx).also { view ->
                    libassTranslationOverlay = view
                    view.setSource(engine.currentSubtitleFilePath ?: localSubtitle)
                    val aspect = engine.effectiveAspect.takeIf { it > 0.01 }
                    if (aspect != null) view.setVideoAspectRatio(aspect)
                    view.sync(engine.currentPosition, engine.isPlaying)
                }
            },
            update = { view ->
                libassTranslationOverlay = view
                val aspect = engine.effectiveAspect.takeIf { it > 0.01 }
                if (aspect != null) view.setVideoAspectRatio(aspect)
                view.sync(engine.currentPosition, engine.isPlaying)
            }
        )
        }

        LaunchedEffect(isTv, controlsVisible, settingsOpen) {
            if (isTv) {
                if (controlsVisible && !settingsOpen) tvPlayRequester.requestFocus()
                else if (!controlsVisible) tvRootRequester.requestFocus()
            }
        }

        // TV controls should behave like an overlay, not a permanently focused
        // menu. While playback is active they disappear automatically.
        LaunchedEffect(isTv, controlsVisible, isPlaying, settingsOpen, locked) {
            if (isTv && controlsVisible && isPlaying && !settingsOpen && !locked) {
                delay(7000)
                if (isActive && isPlaying && !settingsOpen && !locked) {
                    controlsVisible = false
                                        tvRootRequester.requestFocus()
                }
            }
        }

        // Mobile controls auto-hide after 4 seconds of inactivity (2s was too short
        // to reach any button). The timer restarts on every seek-drag state change,
        // never hides while the user is dragging the slider, and stays alive while
        // the settings menu or a paused video is shown.
        LaunchedEffect(isTv, controlsVisible, settingsOpen, locked, isSeeking, isPlaying) {
            if (!isTv && controlsVisible && !settingsOpen && !locked && !isSeeking && isPlaying) {
                delay(4000)
                if (isActive && !settingsOpen && !locked && !isSeeking) {
                    controlsVisible = false
                }
            }
        }

        // Save the watch position every 15 seconds while playing.
        LaunchedEffect(engine, currentEpisode.id, streamUrl) {
            if (streamUrl == null) return@LaunchedEffect
            while (isActive) {
                delay(15_000L)
                if (engine.isPlaying) saveProgressNow()
            }
        }

        // Subtle cinematic scrims keep controls readable without permanently
        // darkening the actual video.
        if (!locked && controlsVisible) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = .72f), Color.Transparent)
                        )
                    )
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = .84f))
                        )
                    )
            )
        }

        // Large time bubble while dragging the seek bar, so the target position is
        // readable above the thumb/finger.
        if (isSeeking && duration > 0L && !locked) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = .72f)
            ) {
                Column(
                    Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(formatTime(seekPreview.toLong()), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    val delta = (seekPreview.toLong() - engine.currentPosition) / 1000L
                    Text(
                        (if (delta >= 0) "+" else "-") + formatTime(kotlin.math.abs(delta) * 1000L),
                        color = Color.White.copy(.65f),
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (loading) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = .72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .14f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("재생 준비 중", color = Color.White, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("${currentEpisode.displayNumber} · 영상 스트림을 연결하고 있습니다…", color = Color.White.copy(.65f), fontSize = 12.sp)
                }
            }
        }

        // TV-only settings use a large, category-based remote-first panel. The
        // old anchored TV dropdown is intentionally not rendered; mobile keeps
        // its existing compact menu.
        if (isTv && settingsOpen) {
            Dialog(onDismissRequest = { settingsOpen = false }) {
                var tvSettingsTab by remember { mutableStateOf("재생") }
                val tvSettingsFirstTabRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { tvSettingsFirstTabRequester.requestFocus() }
                Surface(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp).heightIn(min = 500.dp, max = 650.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xF20B0D12),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .18f)),
                    shadowElevation = 24.dp
                ) {
                    Column(Modifier.fillMaxSize().padding(30.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("플레이어 설정", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(5.dp))
                                Text("${anime.title}  ·  ${currentEpisode.displayNumber}", color = Color.White.copy(.58f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                onClick = { settingsOpen = false },
                                modifier = Modifier.focusable(),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(.08f),
                                border = BorderStroke(1.dp, Color.White.copy(.20f))
                            ) {
                                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Close, null, tint = Color.White)
                                    Spacer(Modifier.width(10.dp))
                                    Text("닫기", color = Color.White, fontSize = 16.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("재생", "자막", "화면", "정보").forEach { tab ->
                                val selected = tvSettingsTab == tab
                                Surface(
                                    onClick = { tvSettingsTab = tab },
                                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                                        .then(if (tab == "재생") Modifier.focusRequester(tvSettingsFirstTabRequester) else Modifier)
                                        .focusable(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) Color(0xFF303A25) else Color.White.copy(.055f),
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color(0xFFB6F05A) else Color.White.copy(.10f))
                                ) {
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                                        Text(tab, color = Color.White, fontSize = 18.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(.12f)))
                        Spacer(Modifier.height(20.dp))
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                            when (tvSettingsTab) {
                                "재생" -> {
                                    Text("재생 동작", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(18.dp))
                                    TvPlayerSettingSwitch("다음 화 자동재생", "현재 영상이 끝나면 다음 회차로 이동", autoPlay, { autoPlay = it; vm.updatePlayerSettings(context, vm.playerSettings.copy(autoPlay = it)) })
                                    TvPlayerSettingSwitch("OP/ED 자동 스킵", "감지된 오프닝과 엔딩을 자동으로 건너뜀", autoSkip, { autoSkip = it; vm.updatePlayerSettings(context, vm.playerSettings.copy(autoSkip = it)) })
                                    TvPlayerSettingSwitch("OP/ED 스킵 버튼", "감지된 구간에 건너뛰기 버튼 표시", showSkipButton, { showSkipButton = it; vm.updatePlayerSettings(context, vm.playerSettings.copy(showChapterSkipButton = it)) })
                                    Spacer(Modifier.height(18.dp))
                                    Text("재생 속도", color = Color.White.copy(.7f), fontSize = 14.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                                            val selected = speed == rate
                                            Surface(onClick = { speed = rate; engine.setSpeed(rate); vm.updatePlayerSettings(context, vm.playerSettings.copy(playbackSpeed = rate)) }, modifier = Modifier.focusable(), shape = RoundedCornerShape(12.dp), color = if (selected) Color(0xFF303A25) else Color.White.copy(.08f), border = BorderStroke(1.dp, if (selected) Color.White else Color.Transparent)) {
                                                Text("${"%.2f".format(Locale.US, rate)}x", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                            }
                                        }
                                    }
                                }
                                "자막" -> {
                                    Text("자막 설정", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(18.dp))
                                    TvPlayerSettingSwitch("자막 표시", "자막 트랙 표시 또는 숨기기", subtitleEnabled, { subtitleEnabled = it; setSubtitleVisibleForMode(it) })
                                    TvPlayerSettingSwitch("ASS 효과 유지", "위치·색상·테두리 효과를 유지합니다. 끄면 성능이 나아질 수 있습니다.", vm.playerSettings.assEffectsEnabled, { vm.updatePlayerSettings(context, vm.playerSettings.copy(assEffectsEnabled = it)); engine.setAssEffectsEnabled(it) })
                                    TvPlayerSettingSwitch("내 스타일로 덮어쓰기", "ASS 자막도 설정한 자막 크기·색·테두리·위치로 표시합니다.", vm.playerSettings.subtitleOverrideEnabled, { on -> vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleOverrideEnabled = on)); engine.setAssEffectsEnabled(vm.playerSettings.assEffectsEnabled, on); engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, subtitleSize, vttBold, vm.playerSettings.vttOutlineWidth, vm.playerSettings.subtitleBottomPaddingFraction, false) })
                                    Spacer(Modifier.height(18.dp))
                                    Text("자막 소스", color = Color.White.copy(.7f), fontSize = 14.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                        listOf("linkkf" to "Linkkf", "reanime" to "Re:Anime", "jimaku" to "Jimaku", "anissia" to "Anissia", "user" to "사용자").forEach { (source, label) ->
                                            val selected = subtitleSource == source
                                            Surface(onClick = { subtitleSource = source; vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = source)); if (source == "jimaku") openJimakuSubtitlePicker() else if (source == "anissia") openAnissiaSubtitlePicker() else playerScope.launch { val path = if (source == "user") resolveCachedSubtitle(currentEpisode, "user") else withContext(Dispatchers.IO) { SubtitleStore.get(context, anime.id, currentEpisode.id, currentEpisode.number, source) }; if (!path.isNullOrBlank() && File(path).isFile) { localSubtitle = path; engine.replaceSubtitleTrack(path); engine.setSubtitleDelay(subtitleSyncMs); setSubtitleVisibleForMode(subtitleEnabled) } } }, modifier = Modifier.focusable(), shape = RoundedCornerShape(12.dp), color = if (selected) Color(0xFF303A25) else Color.White.copy(.08f), border = BorderStroke(1.dp, if (selected) Color.White else Color.Transparent)) {
                                                Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(20.dp))
                                    Text("자막 크기 · ${subtitleSize.toInt()}%", color = Color.White.copy(.7f), fontSize = 14.sp)
                                    Slider(value = subtitleSize.coerceIn(50f, 200f), onValueChange = { subtitleSize = it; engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, it, vttBold, vm.playerSettings.vttOutlineWidth, vm.playerSettings.subtitleBottomPaddingFraction, false) }, valueRange = 50f..200f, modifier = Modifier.fillMaxWidth())
                                    Surface(onClick = { vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSize = subtitleSize)); settingsOpen = false }, modifier = Modifier.focusable(), shape = RoundedCornerShape(12.dp), color = Color.White.copy(.10f)) { Text("적용", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) }
                                }
                                "화면" -> {
                                    Text("화면 및 조작", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(18.dp))
                                    Text("방향키 좌우로 탐색하고 확인 버튼으로 선택합니다. 뒤로 버튼은 설정을 닫습니다.", color = Color.White.copy(.72f), fontSize = 16.sp)
                                    Spacer(Modifier.height(18.dp))
                                    TvPlayerSettingSwitch("화면 잠금", "리모컨 오입력을 방지하려면 재생 화면에서 잠금을 사용하세요.", locked, { locked = it; if (it) controlsVisible = false })
                                    TvPlayerSettingSwitch("앰비언트 모드", "영상 주변 여백에 영상 색상이 은은하게 번집니다.", vm.playerSettings.ambientModeEnabled, { vm.updatePlayerSettings(context, vm.playerSettings.copy(ambientModeEnabled = it)) })
                                    TvPlayerSettingSwitch("검은 띠 자동 크롭", "영상 파일에 박힌 검은 띠를 잘라 내고 그 자리도 앰비언트로 채웁니다. (앰비언트 모드가 켜져 있어야 해요)", vm.playerSettings.ambientCropBlackBars, { vm.updatePlayerSettings(context, vm.playerSettings.copy(ambientCropBlackBars = it)) })
                                }
                                else -> {
                                    Text("현재 재생", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(18.dp))
                                    Text(anime.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${currentEpisode.displayNumber} · ${currentEpisode.title.ifBlank { "${currentEpisode.number}화" }}", color = Color.White.copy(.72f), fontSize = 16.sp)
                                    Text(if (loading) "재생 준비 중" else if (error != null) "재생 오류" else "${formatTime(position)} / ${formatTime(duration)}", color = Color.White.copy(.55f), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (error != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = .82f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .14f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("재생할 수 없습니다", color = Color.White, fontSize = 17.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(error.orEmpty(), color = Color.White.copy(.68f), fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        onClick = {
                            // Bumping the generation re-runs the resolver effect;
                            // previously nothing observed this click, so "retry"
                            // left the player stuck on the loading card.
                            runCatching { FlixCloudHlsProxy.clearSessions() }
                            playbackGeneration += 1
                            streamUrl = null
                            streamHeaders = null
                            streamReferer = null
                            resolvedVideoPageUrl = null
                            parsedStreamingQualities = emptyList()
                            selectedStreamingQuality = null
                            error = null
                            loading = true
                            controlsVisible = false
                        },
                        modifier = Modifier.tvFocusable(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = .12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Replay10, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("다시 시도", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (locked) {
            // The locked state deliberately leaves only the unlock affordance.
            if (showUnlockButton) {
                Surface(
                    onClick = {
                        locked = false
                        showUnlockButton = false
                        controlsVisible = true
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = .68f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .22f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.LockOpen, "잠금 해제", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
            }
        } else if (isTv && controlsVisible) {
            // New 10-foot layout: title/context at the top, transport controls
            // in the visual center, and a dedicated seek/action dock at bottom.
            val tvAccent = Color(0xFFB6F05A)
            val remaining = (duration - position).coerceAtLeast(0L)
            val speedSteps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
            val nextSpeed = speedSteps[(speedSteps.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }.coerceAtLeast(0) + 1) % speedSteps.size]

            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(250.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color.Black.copy(.88f), Color.Transparent))))
                Box(Modifier.fillMaxWidth().height(360.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.97f)))))

                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = 64.dp, top = 42.dp, end = 64.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionButton(Icons.Default.ArrowBack, "플레이어 나가기", tvBackRequester, compact = true) { leave() }
                    Spacer(Modifier.width(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text(anime.title, color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(7.dp))
                        Text("${currentEpisode.displayNumber}  ·  ${currentEpisode.title.ifBlank { "${currentEpisode.number}화" }}", color = Color.White.copy(.72f), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    var settingsButtonFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { settingsOpen = true },
                        modifier = Modifier.onFocusChanged { settingsButtonFocused = it.isFocused }.focusable().padding(2.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = if (settingsButtonFocused) Color(0xFF303A25) else Color.White.copy(.10f),
                        border = BorderStroke(if (settingsButtonFocused) 3.dp else 1.dp, if (settingsButtonFocused) tvAccent else Color.White.copy(.22f))
                    ) {
                        Row(Modifier.padding(horizontal = 22.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Settings, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("설정", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(30.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionButton(Icons.Default.SkipPrevious, "이전 회차", tvPreviousRequester, enabled = previousEpisode != null) { previousEpisode?.let(::switchEpisode) }
                    TvActionButton(Icons.Default.FastRewind, "${vm.playerSettings.seekButtonSeekSeconds}초 되감기", tvRewindRequester) { engine.seekBy(-vm.playerSettings.seekButtonSeekSeconds.toDouble()) }
                    TvActionButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "일시정지" else "재생", tvPlayRequester, large = true) {
                        if (engine.isPlaying) engine.pause() else engine.play()
                        MainActivity.isVideoPlaying = engine.isPlaying
                    }
                    TvActionButton(Icons.Default.FastForward, "${vm.playerSettings.seekButtonSeekSeconds}초 빨리감기", tvForwardRequester) { engine.seekBy(vm.playerSettings.seekButtonSeekSeconds.toDouble()) }
                    TvActionButton(Icons.Default.SkipNext, "다음 회차", tvNextRequester, enabled = nextEpisode != null) { nextEpisode?.let(::switchEpisode) }
                }

                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(.86f).padding(bottom = 36.dp),
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xD914171B),
                    border = BorderStroke(1.dp, Color.White.copy(.14f)),
                    shadowElevation = 16.dp
                ) {
                    Column(Modifier.padding(horizontal = 30.dp, vertical = 20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatTime(position), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(12.dp))
                            Text("/ ${formatTime(duration)}", color = Color.White.copy(.58f), fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            Text("남은 시간  -${formatTime(remaining)}", color = Color.White.copy(.62f), fontSize = 14.sp)
                        }
                        Slider(
                            value = if (duration > 0L) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
                            onValueChange = { position = it.toLong(); isSeeking = true },
                            onValueChangeFinished = { engine.seekTo(position.coerceIn(0L, duration.coerceAtLeast(0L))); isSeeking = false },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(thumbColor = tvAccent, activeTrackColor = tvAccent, inactiveTrackColor = Color.White.copy(.28f)),
                            modifier = Modifier.fillMaxWidth().height(38.dp).focusable()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TvDockButton("자막", if (subtitleEnabled) "켜짐" else "꺼짐", Icons.Default.Subtitles, Modifier.weight(1f)) {
                                subtitleEnabled = !subtitleEnabled
                                setSubtitleVisibleForMode(subtitleEnabled)
                            }
                            TvDockButton("재생 속도", "${String.format(Locale.US, "%.2f", speed)}×", Icons.Default.Speed, Modifier.weight(1f)) {
                                speed = nextSpeed
                                engine.setSpeed(nextSpeed)
                                vm.updatePlayerSettings(context, vm.playerSettings.copy(playbackSpeed = nextSpeed))
                            }
                            TvDockButton("OP / ED", if (showSkipButton) "스킵 버튼 켜짐" else "스킵 버튼 꺼짐", Icons.Default.Forward10, Modifier.weight(1.25f)) {
                                if (currentChapter != null) skipCurrentChapter() else {
                                    showSkipButton = !showSkipButton
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(showChapterSkipButton = showSkipButton))
                                }
                            }
                            TvDockButton("화면 잠금", if (locked) "잠김" else "잠금", Icons.Default.Lock, Modifier.weight(1f)) {
                                locked = true
                                controlsVisible = false
                                tvRootRequester.requestFocus()
                            }
                        }
                    }
                }
            }
        } else if (!isTv && controlsVisible) {
            // Mobile/tablet player controls. TV uses the dedicated overlay above.
            // Top bar: back + episode context on the left, settings on the right.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { leave() },
                    modifier = Modifier.tvFocusable(),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = .48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .10f))
                ) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowBack, "뒤로", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }

                Spacer(Modifier.size(10.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = .40f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .10f))
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            anime.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                        Text(
                            currentEpisode.title.ifBlank { "${currentEpisode.number}화" },
                            color = Color.White.copy(.62f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Surface(
                    onClick = {
                        playerScope.launch {
                            runCatching { savePlayerScreenshot(context, engine, anime.title, currentEpisode.title.ifBlank { "${currentEpisode.number}화" }) }
                                .onSuccess { Toast.makeText(context, "사진 > LilacAnime에 저장했습니다.", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "스크린샷 저장 실패", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.tvFocusable(),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = .48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .10f))
                ) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PhotoCamera, "스크린샷 저장", tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                }

                Spacer(Modifier.size(8.dp))

                Box {
                    Surface(
                        onClick = { settingsOpen = !settingsOpen },
                        modifier = Modifier.tvFocusable(),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = .48f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = .10f))
                    ) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Settings, "플레이어 설정", tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                    }

                DropdownMenu(
                    expanded = settingsOpen && !isTv,
                    onDismissRequest = { settingsOpen = false },
                    offset = DpOffset((-350).dp, 8.dp),
                    modifier = Modifier
                        .widthIn(min = 340.dp, max = 390.dp)
                        .heightIn(max = 680.dp),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = Color(0xFF111116),
                    tonalElevation = 10.dp,
                    shadowElevation = 22.dp
                ) {
                    Column(
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .heightIn(max = 660.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(.10f)) {
                                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Settings, null, tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("플레이어 설정", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("재생 · 화질 · 자막", color = Color.White.copy(.50f), fontSize = 10.sp)
                            }
                            IconButton(onClick = { settingsOpen = false }) {
                                Icon(Icons.Default.ArrowBack, "닫기", tint = Color.White.copy(.75f))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(.10f)))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("다음 화 자동재생", color = Color.White, fontSize = 13.sp)
                                Text("영상이 끝나면 다음 화를 재생합니다", color = Color.White.copy(.55f), fontSize = 11.sp)
                            }
                            Switch(
                                checked = autoPlay,
                                onCheckedChange = {
                                    autoPlay = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(autoPlay = it))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("OP/ED 스킵 버튼", color = Color.White, fontSize = 13.sp)
                                Text("재생 화면에 스킵 버튼을 표시합니다", color = Color.White.copy(.55f), fontSize = 11.sp)
                            }
                            Switch(
                                checked = showSkipButton,
                                onCheckedChange = {
                                    showSkipButton = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(showChapterSkipButton = it))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("OP/ED 자동 스킵", color = Color.White, fontSize = 13.sp)
                                Text("감지된 OP/ED 구간을 자동으로 건너뜁니다", color = Color.White.copy(.55f), fontSize = 11.sp)
                            }
                            Switch(
                                checked = autoSkip,
                                onCheckedChange = {
                                    autoSkip = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(autoSkip = it))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("워터마크 제거", color = Color.White, fontSize = 13.sp)
                                Text(
                                    when {
                                        !vm.playerSettings.watermarkRemovalEnabled ->
                                            if (watermarkShaderPresent) "켜면 만들어 둔 마스크로 워터마크를 지웁니다" else "켜면 영상을 분석해 마스크를 자동으로 만듭니다"
                                        watermarkShaderPresent -> "마스크로 역합성해 실시간으로 지웁니다 (GPU)"
                                        else -> "선택한 영역을 실시간으로 지웁니다"
                                    },
                                    color = Color.White.copy(.55f),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = vm.playerSettings.watermarkRemovalEnabled,
                                onCheckedChange = { on ->
                                    if (on) {
                                        if (watermarkShaderPresent) {
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(watermarkRemovalEnabled = true))
                                        } else {
                                            startWatermarkLearning()
                                        }
                                    } else {
                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(watermarkRemovalEnabled = false))
                                    }
                                }
                            )
                        }
                        Row(Modifier.padding(horizontal = 14.dp)) {
                            TextButton(onClick = { startWatermarkLearning() }) {
                                Text(if (watermarkShaderPresent) "마스크 다시 학습" else "마스크 자동 학습", fontSize = 12.sp)
                            }
                            if (!watermarkShaderPresent) {
                                TextButton(onClick = { startWatermarkSelection() }) { Text("영역 직접 지정", fontSize = 12.sp) }
                            }
                        }
                        Row(Modifier.padding(horizontal = 14.dp)) {
                            TextButton(onClick = { watermarkShaderPickerLauncher.launch(arrayOf("*/*")) }) {
                                Text(if (watermarkShaderPresent) "파일로 교체 (.glsl)" else "파일 가져오기 (.glsl)", fontSize = 12.sp)
                            }
                            if (watermarkShaderPresent) {
                                TextButton(onClick = {
                                    engine.deleteWatermarkShader()
                                    watermarkShaderPresent = false
                                    watermarkPreviewOn = false
                                    watermarkTestOn = 0
                                }) { Text("마스크 삭제", fontSize = 12.sp) }
                            }
                        }
                        if (vm.playerSettings.watermarkRemovalEnabled) {
                            TextButton(
                                onClick = {
                                    val next = (watermarkTestOn + 1) % 4
                                    engine.setWatermarkTest(next)
                                        .onSuccess { watermarkTestOn = next }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "테스트를 켜지 못했습니다.", Toast.LENGTH_SHORT).show()
                                            if (next == 3) watermarkTestOn = 2
                                        }
                                },
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) { Text(when (watermarkTestOn) { 0 -> "셰이더 테스트 1: 화면 파랗게"; 1 -> "셰이더 테스트 2: 작은 텍스처 (화면 초록)"; 2 -> "셰이더 테스트 3: 실제 마스크 영역 초록"; else -> "셰이더 테스트 끄기" }, fontSize = 12.sp) }
                        }
                        if (vm.playerSettings.watermarkRemovalEnabled && watermarkShaderPresent) {
                            TextButton(
                                onClick = {
                                    val next = !watermarkPreviewOn
                                    engine.setWatermarkPreview(next)
                                        .onSuccess { watermarkPreviewOn = next }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "미리보기를 켜지 못했습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                },
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) { Text(if (watermarkPreviewOn) "미리보기 끄기" else "마스크 미리보기 (빨간색 표시)", fontSize = 12.sp) }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("앰비언트 모드", color = Color.White, fontSize = 13.sp)
                                Text(
                                    "영상 주변 여백에 영상 색상이 은은하게 번집니다 (여백이 있는 화면 비율에서 보여요)",
                                    color = Color.White.copy(.55f),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = vm.playerSettings.ambientModeEnabled,
                                onCheckedChange = { on ->
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(ambientModeEnabled = on))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("검은 띠 자동 크롭", color = Color.White.copy(if (vm.playerSettings.ambientModeEnabled) 1f else .5f), fontSize = 13.sp)
                                Text(
                                    "영상 파일에 박힌 검은 띠를 잘라 내고 그 자리도 앰비언트로 채웁니다 (앰비언트 모드와 함께 사용)",
                                    color = Color.White.copy(.55f),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = vm.playerSettings.ambientCropBlackBars,
                                enabled = vm.playerSettings.ambientModeEnabled,
                                onCheckedChange = { on ->
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(ambientCropBlackBars = on))
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("영상에 박힌 자막 지우기", color = Color.White, fontSize = 13.sp)
                                Text(
                                    if (vm.playerSettings.subtitleEraseRegions.isBlank()) "켜면 박힌 자막이 나오는 영역을 먼저 지정합니다"
                                    else "지정한 영역의 글자를 주변 화면으로 메웁니다 (GPU, 실험적)",
                                    color = Color.White.copy(.55f),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = vm.playerSettings.subtitleEraseEnabled,
                                onCheckedChange = { on ->
                                    if (on && vm.playerSettings.subtitleEraseRegions.isBlank()) {
                                        startSubtitleEraseSelection()
                                    } else {
                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleEraseEnabled = on))
                                    }
                                }
                            )
                        }
                        Row(Modifier.padding(horizontal = 14.dp)) {
                            TextButton(onClick = { startSubtitleEraseSelection() }) {
                                Text(if (vm.playerSettings.subtitleEraseRegions.isBlank()) "자막 영역 지정" else "자막 영역 다시 지정", fontSize = 12.sp)
                            }
                        }
                        if (vm.playerSettings.subtitleEraseRegions.isNotBlank()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("앞뒤 프레임 참조 (시공간)", fontSize = 13.sp)
                                    Text(
                                        "자막이 없는 프레임과 가려지지 않은 부분을 앞뒤 장면에서 찾아 채웁니다. 켜면 메모리·GPU를 더 씁니다.",
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = vm.playerSettings.subtitleEraseTemporal,
                                    onCheckedChange = { on ->
                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleEraseTemporal = on))
                                    }
                                )
                            }
                            if (vm.playerSettings.subtitleEraseTemporal) {
                                Row(Modifier.padding(horizontal = 14.dp)) {
                                    listOf("light" to "가볍게", "balanced" to "균형", "quality" to "고화질").forEach { (id, label) ->
                                        TextButton(onClick = {
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleEraseTemporalPreset = id))
                                        }) {
                                            Text(
                                                if (vm.playerSettings.subtitleEraseTemporalPreset == id) "● $label" else label,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                            Row(Modifier.padding(horizontal = 14.dp)) {
                                TextButton(onClick = { startSubtitleStyleLearning() }) {
                                    Text(if (subtitleStylePresent) "자막 스타일 다시 학습" else "자막 스타일 자동 학습", fontSize = 12.sp)
                                }
                                if (subtitleStylePresent) {
                                    TextButton(onClick = {
                                        engine.clearSubtitleStyle()
                                        subtitleStylePresent = false
                                    }) { Text("학습 초기화", fontSize = 12.sp) }
                                }
                            }
                            Row(Modifier.padding(horizontal = 14.dp)) {
                                TextButton(onClick = {
                                    subtitlePreviewOn = !subtitlePreviewOn
                                    engine.setSubtitleErasePreview(subtitlePreviewOn)
                                }) {
                                    Text(if (subtitlePreviewOn) "마스크 미리보기 끄기" else "마스크 미리보기 (빨강=지워질 곳, 노랑=글자 인식)", fontSize = 12.sp)
                                }
                            }
                        }

                        // 자막 관련 옵션은 이 하나의 섹션에서만 관리합니다.
                        // 표시/효과/소스/트랙/크기/위치/싱크/스타일/파일 관리까지 한 곳에 모읍니다.
                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("자막", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("표시 · 소스 · 트랙 · 크기 · 위치 · 싱크 · 스타일", color = Color.White.copy(.50f), fontSize = 10.sp)
                                }
                                Switch(
                                    checked = subtitleEnabled,
                                    onCheckedChange = {
                                        subtitleEnabled = it
                                        setSubtitleVisibleForMode(it)
                                    }
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("ASS 자막 효과", color = Color.White, fontSize = 11.sp)
                                    Text(
                                        if (vm.playerSettings.assEffectsEnabled) "원본 위치·색상·효과를 유지합니다"
                                        else "효과를 단순화해 성능을 우선합니다",
                                        color = Color.White.copy(.50f), fontSize = 9.sp
                                    )
                                }
                                Switch(
                                    checked = vm.playerSettings.assEffectsEnabled,
                                    onCheckedChange = { enabled ->
                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(assEffectsEnabled = enabled))
                                        engine.setAssEffectsEnabled(enabled)
                                    }
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("내 스타일로 덮어쓰기", color = Color.White, fontSize = 11.sp)
                                    Text(
                                        if (vm.playerSettings.subtitleOverrideEnabled) "ASS·SRT 모두 아래 설정(크기·색·테두리·위치)으로 표시합니다"
                                        else "ASS는 원본 스타일, SRT/VTT만 아래 설정을 따릅니다",
                                        color = Color.White.copy(.50f), fontSize = 9.sp
                                    )
                                }
                                Switch(
                                    checked = vm.playerSettings.subtitleOverrideEnabled,
                                    onCheckedChange = { on ->
                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleOverrideEnabled = on))
                                        engine.setAssEffectsEnabled(vm.playerSettings.assEffectsEnabled, on)
                                        engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, subtitleSize, vttBold, vttOutlineWidth, subtitlePosition / 100f, false)
                                    }
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            Text("자막 소스", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 5.dp)
                            ) {
                                listOf(
                                    "linkkf" to "Linkkf",
                                    "reanime" to "Re:Anime",
                                    "jimaku" to "Jimaku",
                                    "anissia" to "Anissia",
                                    "user" to "사용자"
                                ).forEach { (source, label) ->
                                    Surface(
                                        onClick = {
                                            subtitleSource = source
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = source))
                                            if (source == "jimaku") {
                                                openJimakuSubtitlePicker()
                                            } else if (source == "anissia") {
                                                openAnissiaSubtitlePicker()
                                            } else {
                                                playerScope.launch {
                                                    val path = if (source == "user") {
                                                        resolveCachedSubtitle(currentEpisode, "user")
                                                    } else if (source == "anissia" || source == "kairan" || source == "csora") {
                                                        resolvePreferredSubtitle(currentEpisode, "anissia")
                                                    } else {
                                                        withContext(Dispatchers.IO) {
                                                            SubtitleStore.get(context, anime.id, currentEpisode.id, currentEpisode.number, source)
                                                        }
                                                    }
                                                    if (!path.isNullOrBlank() && File(path).isFile) {
                                                        localSubtitle = path
                                                        engine.replaceSubtitleTrack(path)
                                                        engine.setSubtitleDelay(subtitleSyncMs)
                                                        setSubtitleVisibleForMode(subtitleEnabled)
                                                    } else {
                                                        Log.d("SubtitleSelect", "MANUAL_NONE source=$source episode=${currentEpisode.displayNumber}")
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (subtitleSource == source) Color.White else Color.White.copy(.10f)
                                    ) {
                                        Text(
                                            label,
                                            color = if (subtitleSource == source) Color.Black else Color.White,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("자막 언어", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
                            ) {
                                listOf("original" to "원본", "korean" to "한국어 번역").forEach { (mode, label) ->
                                    Surface(
                                        onClick = {
                                            subtitleTranslationMode = mode
                                            if (mode == "original") {
                                                realtimeSubtitleText = ""
                                                playerScope.launch { realtimeTranslator.clear() }
                                                setSubtitleVisibleForMode(subtitleEnabled)
                                            } else {
                                                // LaunchedEffect owns translator lifecycle. Do not call prepare here as
                                                // well, or the same episode starts two competing prefetch sessions.
                                                setSubtitleVisibleForMode(false)
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (subtitleTranslationMode == mode) Color.White else Color.White.copy(.10f)
                                    ) {
                                        Text(
                                            label,
                                            color = if (subtitleTranslationMode == mode) Color.Black else Color.White,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            if (vm.playerSettings.videoSourcePreference == "reanime") {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    onClick = { reAnimeSubtitleTrackPickerOpen = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(.08f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Re:Anime 자막 트랙", color = Color.White, fontSize = 12.sp)
                                            Text(
                                                when {
                                                    reAnimeSubtitleTracks.isNotEmpty() -> "${reAnimeSubtitleTracks.size}개 트랙 · ${reAnimeSubtitleTracks.firstOrNull { it.url == selectedReAnimeSubtitleUrl }?.label ?: "트랙 선택"}"
                                                    else -> "현재 회차의 자막 트랙을 불러오는 중…"
                                                },
                                                color = Color.White.copy(.50f),
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            if (reAnimeSubtitleTracks.isNotEmpty()) "선택" else "대기",
                                            color = Color.White.copy(.80f),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text("자막 크기 ${subtitleSize.toInt()}%", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Slider(
                                value = subtitleSize,
                                onValueChange = {
                                    subtitleSize = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSize = it))
                                    engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, it, vttBold, vm.playerSettings.vttOutlineWidth, subtitlePosition / 100f, false)
                                },
                                valueRange = 50f..180f,
                                steps = 25
                            )

                            Text("자막 위치 ${subtitlePosition.toInt()}%", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Slider(
                                value = subtitlePosition,
                                onValueChange = {
                                    subtitlePosition = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleBottomPaddingFraction = it / 100f))
                                    engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, subtitleSize, vttBold, vm.playerSettings.vttOutlineWidth, it / 100f, false)
                                },
                                valueRange = 3f..30f,
                                steps = 26
                            )

                            Text("자막 싱크 ${subtitleSyncMs}ms", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(-250L, 0L, 250L).forEach { delta ->
                                    Surface(
                                        onClick = {
                                            subtitleSyncMs = if (delta == 0L) 0L else subtitleSyncMs + delta
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(syncOffsetMs = subtitleSyncMs))
                                            engine.setSubtitleDelay(subtitleSyncMs)
                                        },
                                        shape = RoundedCornerShape(8.dp), color = Color.White.copy(.10f)
                                    ) {
                                        Text(
                                            if (delta == 0L) "초기화" else if (delta < 0) "-250ms" else "+250ms",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("VTT 원본 스타일", color = Color.White, fontSize = 11.sp)
                                    Text("원본 색상/스타일 유지", color = Color.White.copy(.50f), fontSize = 9.sp)
                                }
                                Switch(checked = vttStyleEnabled, onCheckedChange = {
                                    vttStyleEnabled = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(vttStyleEnabled = it))
                                })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("VTT 굵게", color = Color.White, fontSize = 11.sp)
                                    Text("자막 글자를 굵게 표시", color = Color.White.copy(.50f), fontSize = 9.sp)
                                }
                                Switch(checked = vttBold, onCheckedChange = {
                                    vttBold = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(vttBold = it))
                                    engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, subtitleSize, it, vttOutlineWidth, subtitlePosition / 100f, false)
                                })
                            }
                            Text("VTT 테두리 ${String.format(Locale.US, "%.1f", vttOutlineWidth)}dp", color = Color.White.copy(.72f), fontSize = 11.sp)
                            Slider(
                                value = vttOutlineWidth,
                                onValueChange = {
                                    vttOutlineWidth = it
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(vttOutlineWidth = it))
                                    engine.applySubtitleStyle(vm.playerSettings.textColor, vm.playerSettings.strokeColor, subtitleSize, vttBold, it, subtitlePosition / 100f, false)
                                },
                                valueRange = 0f..6f, steps = 11
                            )

                            Spacer(Modifier.height(6.dp))
                            SubtitleColorChips(
                                title = "자막 글자 색",
                                colors = SUBTITLE_TEXT_COLORS,
                                selected = vm.playerSettings.textColor,
                                onSelect = { c ->
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(textColor = c))
                                    engine.applySubtitleStyle(c, vm.playerSettings.strokeColor, subtitleSize, vttBold, vttOutlineWidth, subtitlePosition / 100f, false)
                                }
                            )
                            SubtitleColorChips(
                                title = "자막 테두리 색",
                                colors = SUBTITLE_OUTLINE_COLORS,
                                selected = vm.playerSettings.strokeColor,
                                onSelect = { c ->
                                    vm.updatePlayerSettings(context, vm.playerSettings.copy(strokeColor = c))
                                    engine.applySubtitleStyle(vm.playerSettings.textColor, c, subtitleSize, vttBold, vttOutlineWidth, subtitlePosition / 100f, false)
                                }
                            )


                            Spacer(Modifier.height(8.dp))
                            Text("자막 파일 및 폰트", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("저장된 자막, 사용자 자막, ASS 폰트를 한 곳에서 관리합니다.", color = Color.White.copy(.50f), fontSize = 9.sp)
                            Spacer(Modifier.height(6.dp))
                        if (discoveredSubtitleFonts.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                                Text("발견된 ASS 폰트", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    discoveredSubtitleFonts.forEach { font ->
                                        val selected = selectedSubtitleFontPath == font.path
                                        Surface(onClick = {
                                            selectedSubtitleFontPath = font.path
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleFontPath = font.path, subtitleFontSource = font.source))
                                            engine.replaceSubtitleTrack(localSubtitle ?: return@Surface)
                                        }, shape = RoundedCornerShape(9.dp), color = if (selected) Color.White else Color.White.copy(.08f)) {
                                            Text(font.displayName, color = if (selected) Color.Black else Color.White, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("커스텀 폰트", color = Color.White, fontSize = 13.sp)
                                Text(customFontName ?: "기본 폰트 사용 중", color = Color.White.copy(.50f), fontSize = 10.sp)
                            }
                            TextButton(onClick = { fontPickerLauncher.launch("font/*") }) { Text("불러오기", color = Color.White, fontSize = 11.sp) }
                        }

                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("사용자 자막", color = Color.White, fontSize = 13.sp)
                                Text("ASS / SSA / SRT / VTT / SMI", color = Color.White.copy(.50f), fontSize = 10.sp)
                            }
                            TextButton(onClick = { subtitleFilePickerLauncher.launch(arrayOf("text/*", "application/*")) }) { Text("추가", color = Color.White, fontSize = 11.sp) }
                        }

                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                            Text("이 회차의 저장 자막", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (savedSubtitles.isEmpty()) Text("저장된 원본 자막이 없습니다.", color = Color.White.copy(.45f), fontSize = 10.sp)
                            savedSubtitles.forEach { saved ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(saved.source.uppercase(Locale.ROOT), color = if (saved.ignored) Color.Gray else Color.White, fontSize = 9.sp)
                                        Text(saved.displayName, color = if (saved.ignored) Color.Gray else Color.White.copy(.78f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(onClick = { playerScope.launch { SubtitleStore.setIgnored(context, anime.id, currentEpisode.displayNumber, currentEpisode.number, saved.source, !saved.ignored); savedSubtitles = SubtitleStore.list(context, anime.id, currentEpisode.displayNumber, currentEpisode.number) } }) { Text(if (saved.ignored) "사용" else "제외", color = Color.White, fontSize = 9.sp) }
                                    TextButton(onClick = { playerScope.launch { SubtitleStore.deleteOne(context, anime.id, currentEpisode.displayNumber, currentEpisode.number, saved.source, saved.path); savedSubtitles = SubtitleStore.list(context, anime.id, currentEpisode.displayNumber, currentEpisode.number) } }) { Text("삭제", color = Color(0xFFFF8A80), fontSize = 9.sp) }
                                }
                            }
                        }

                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                            Text("사용자 자막 관리", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            userSubtitles.forEach { saved ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(File(saved.path).name, color = Color.White.copy(.75f), fontSize = 9.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { playerScope.launch { val playbackSubtitle = maybeTranslateSubtitle(saved.path) ?: saved.path; localSubtitle = playbackSubtitle; subtitleSource = "user"; vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = "user")); engine.replaceSubtitleTrack(playbackSubtitle); setSubtitleVisibleForMode(true) } }) { Text("사용", color = Color.White, fontSize = 9.sp) }
                                    TextButton(onClick = { playerScope.launch { SubtitleStore.deleteOne(context, anime.id, currentEpisode.displayNumber, currentEpisode.number, "user", saved.path); userSubtitles = SubtitleStore.listUser(context, anime.id, currentEpisode.displayNumber, currentEpisode.number) } }) { Text("삭제", color = Color(0xFFFF8A80), fontSize = 9.sp) }
                                }
                            }
                        }

                        }

                        if (anissiaSubtitlePickerOpen) {
                            AlertDialog(
                                onDismissRequest = { if (!anissiaSubtitleLoading) anissiaSubtitlePickerOpen = false },
                                title = { Text("Anissia 자막 선택") },
                                text = {
                                    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                                        Text("${anime.title} · ${currentEpisode.displayNumber}화", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(8.dp))
                                        if (anissiaSubtitleLoading) {
                                            Text("Anissia에서 자막 목록을 확인하는 중...", fontSize = 13.sp)
                                        } else if (anissiaSubtitleOptions.isEmpty()) {
                                            Text("이 회차의 Anissia 자막을 찾지 못했습니다.", fontSize = 13.sp)
                                        } else {
                                            LazyColumn(Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 300.dp)) {
                                                items(anissiaSubtitleOptions.size) { index ->
                                                    val option = anissiaSubtitleOptions[index]
                                                    val cached = option.cachedPath?.let { File(it).isFile } == true
                                                    Row(
                                                        Modifier.fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                if (anissiaSubtitleLoading) return@clickable
                                                                anissiaSubtitleLoading = true
                                                                playerScope.launch {
                                                                    val title = SubtitleTitleResolver.resolve(context, anime)
                                                                    val wasPlaying = engine.isPlaying
                                                                    // Download/apply the subtitle without forcing a pause. Some engines report
                                                                    // stale isPlaying state around subtitle-track replacement; the old pause/play
                                                                    // pair could leave playback stopped after selecting an Anissia subtitle.
                                                                    try {
                                                                        val downloaded = AnissiaSubtitleService.downloadSelectedSubtitle(
                                                                            context, title, currentEpisode.number, currentEpisode.id, anime.id, option
                                                                        )
                                                                        if (!downloaded.isNullOrBlank() && File(downloaded).isFile) {
                                                                            localSubtitle = downloaded
                                                                            engine.replaceSubtitleTrack(downloaded)
                                                                            engine.setSubtitleDelay(subtitleSyncMs)
                                                                            setSubtitleVisibleForMode(subtitleEnabled)
                                                                            subtitleSource = "anissia"
                                                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = "anissia"))
                                                                            savedSubtitles = SubtitleStore.list(context, anime.id, currentEpisode.id, currentEpisode.number)
                                                                            anissiaSubtitlePickerOpen = false
                                                                            // Selecting an Anissia subtitle should leave the video playable,
                                                                            // even if the playback engine briefly transitioned to paused.
                                                                            engine.play()
                                                                            Toast.makeText(context, "${option.creator.ifBlank { "Anissia" }} 자막을 적용했습니다.", Toast.LENGTH_SHORT).show()
                                                                        } else {
                                                                            Toast.makeText(context, "선택한 Anissia 자막을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                                                                        }
                                                                    } finally {
                                                                        anissiaSubtitleLoading = false
                                                                        if (wasPlaying && !engine.isPlaying) engine.play()
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 9.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(selected = cached, onClick = null)
                                                        Column(Modifier.weight(1f)) {
                                                            Text(option.creator.ifBlank { "Anissia 자막" }, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                                            Text(
                                                                buildString {
                                                                    if (option.updateDate.isNotBlank()) append(option.updateDate)
                                                                    if (option.website.isNotBlank()) {
                                                                        if (isNotEmpty()) append(" · ")
                                                                        append(option.website.substringAfter("//").substringBefore('/'))
                                                                    }
                                                                },
                                                                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2
                                                            )
                                                        }
                                                        if (cached) Text("저장됨", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { anissiaSubtitlePickerOpen = false }, enabled = !anissiaSubtitleLoading) { Text("닫기") }
                                }
                            )
                        }

                        if (jimakuSubtitlePickerOpen) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (!jimakuSubtitleLoading) jimakuSubtitlePickerOpen = false
                                },
                                title = { Text("Jimaku 자막 선택") },
                                text = {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        Text(
                                            "현재 ${currentEpisode.displayNumber}화에서 사용할 일본어 자막 파일을 선택하세요.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f)
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        when {
                                            jimakuSubtitleLoading -> {
                                                Text("Jimaku에서 자막 목록을 불러오는 중...", fontSize = 12.sp)
                                            }
                                            jimakuSubtitleOptions.isEmpty() -> {
                                                Text("이 회차에서 선택할 수 있는 Jimaku 자막을 찾지 못했습니다.", fontSize = 12.sp)
                                            }
                                            else -> {
                                                jimakuSubtitleOptions.forEach { option ->
                                                    val selected = option.cachedPath != null && localSubtitle == option.cachedPath
                                                    Surface(
                                                        onClick = {
                                                            playerScope.launch {
                                                                val wasPlaying = engine.isPlaying
                                                                jimakuSubtitleLoading = true
                                                                if (wasPlaying) engine.pause()
                                                                try {
                                                                    val downloaded = runCatching {
                                                                        JimakuSubtitleService.downloadSelectedSubtitle(
                                                                            context = context,
                                                                            anime = anime,
                                                                            episodeNumber = currentEpisode.number,
                                                                            episodeKey = currentEpisode.id,
                                                                            option = option
                                                                        )
                                                                    }.getOrNull()
                                                                    if (!downloaded.isNullOrBlank() && File(downloaded).isFile) {
                                                                        subtitleSource = "jimaku"
                                                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = "jimaku"))
                                                                        localSubtitle = downloaded
                                                                        engine.replaceSubtitleTrack(downloaded)
                                                                        engine.setSubtitleDelay(subtitleSyncMs)
                                                                        setSubtitleVisibleForMode(subtitleEnabled)
                                                                        savedSubtitles = SubtitleStore.list(context, anime.id, currentEpisode.id, currentEpisode.number)
                                                                        jimakuSubtitlePickerOpen = false
                                                                        Toast.makeText(context, "${option.name} 자막을 적용했습니다.", Toast.LENGTH_SHORT).show()
                                                                    } else {
                                                                        Toast.makeText(context, "선택한 Jimaku 자막을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                                                                    }
                                                                } finally {
                                                                    jimakuSubtitleLoading = false
                                                                    if (wasPlaying) engine.play()
                                                                }
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else Color.Transparent,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            RadioButton(selected = selected, onClick = null)
                                                            Column(Modifier.weight(1f)) {
                                                                Text(option.name, fontSize = 11.sp, maxLines = 2)
                                                                val sizeText = if (option.size > 0) " • ${option.size / 1024} KB" else ""
                                                                val bundleText = if (option.isBundle && option.bundleStartEpisode != null && option.bundleEndEpisode != null) {
                                                                    " • 묶음 ${option.bundleStartEpisode}-${option.bundleEndEpisode}화 · 현재 ${currentEpisode.displayNumber}화만 추출"
                                                                } else ""
                                                                Text(option.format.uppercase(Locale.ROOT) + sizeText + bundleText, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f))
                                                            }
                                                            if (option.cachedPath != null) {
                                                                Text("저장됨", fontSize = 8.sp, color = MaterialTheme.colorScheme.primary)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { jimakuSubtitlePickerOpen = false }, enabled = !jimakuSubtitleLoading) { Text("닫기") }
                                }
                            )
                        }

                        if (reAnimeSubtitleTrackPickerOpen) {
                            AlertDialog(
                                onDismissRequest = { reAnimeSubtitleTrackPickerOpen = false },
                                title = { Text("Re:Anime 자막 트랙") },
                                text = {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        if (reAnimeSubtitleTracks.isEmpty()) {
                                            Text("현재 회차에서 자막 트랙을 찾지 못했습니다.")
                                        } else {
                                            reAnimeSubtitleTracks.forEach { track ->
                                                val selectedTrack = selectedReAnimeSubtitleUrl == track.url
                                                Surface(
                                                    onClick = {
                                                        selectedReAnimeSubtitleUrl = track.url
                                                        selectedReAnimeSubtitleKey = subtitleTrackKey(track)
                                                        subtitlePreferencePrefs().edit().putString("reanime_track_${anime.id}", selectedReAnimeSubtitleKey).apply()
                                                        subtitleSource = "reanime"
                                                        vm.updatePlayerSettings(context, vm.playerSettings.copy(subtitleSourcePreference = "reanime"))
                                                        reAnimeSubtitleTrackPickerOpen = false
                                                        playerScope.launch {
                                                            val downloaded = runCatching {
                                                                downloadSubtitleFile(
                                                                    context = context,
                                                                    animeId = anime.id,
                                                                    episodeNumber = currentEpisode.number,
                                                                    vttUrl = track.url,
                                                                    episodeKey = currentEpisode.id,
                                                                    referer = subtitleReferer ?: resolvedVideoPageUrl ?: "https://flixcloud.cc/",
                                                                    source = "reanime"
                                                                )
                                                            }.getOrNull()
                                                            if (!downloaded.isNullOrBlank() && File(downloaded).isFile) {
                                                                SubtitleStore.save(context, anime.id, currentEpisode.id, currentEpisode.number, "reanime", downloaded)
                                                                val playbackSubtitle = maybeTranslateSubtitle(downloaded) ?: downloaded
                                                                localSubtitle = playbackSubtitle
                                                                engine.replaceSubtitleTrack(playbackSubtitle)
                                                                engine.setSubtitleDelay(subtitleSyncMs)
                                                                setSubtitleVisibleForMode(subtitleEnabled)
                                                                Toast.makeText(context, "${track.label} 자막을 적용했습니다.", Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                Toast.makeText(context, "자막을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (selectedTrack) MaterialTheme.colorScheme.primary.copy(alpha = .18f) else Color.Transparent,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(selected = selectedTrack, onClick = null)
                                                        Column(Modifier.weight(1f)) {
                                                            Text(track.label, fontSize = 12.sp)
                                                            Text(track.format.uppercase(Locale.ROOT), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { reAnimeSubtitleTrackPickerOpen = false }) { Text("닫기") }
                                }
                            )
                        }

                        if (parsedStreamingQualities.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                                Text("화질", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("현재 스트림에서 선택 가능한 화질", color = Color.White.copy(.50f), fontSize = 10.sp)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    parsedStreamingQualities.forEach { quality ->
                                        val selected = selectedStreamingQuality?.url == quality.url
                                        Surface(
                                            onClick = {
                                                // A quality/server change creates a new generation.
                                                // streamUrl is then consumed by the single Re:ANIME load effect.
                                                playbackGeneration += 1
                                                selectedStreamingQuality = quality
                                                streamHeaders = quality.headers
                                                quality.referer?.let { streamReferer = it }
                                                streamUrl = if (!quality.flixCloudPk.isNullOrBlank() && quality.url.contains("m3u8", true)) {
                                                    FlixCloudHlsProxy.createProxyUrl(quality.url, quality.flixCloudPk, quality.headers)
                                                } else quality.url
                                                loading = true
                                                error = null
                                                vm.updatePlayerSettings(context, vm.playerSettings.copy(defaultQuality = quality.label))
                                                settingsOpen = false
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) Color.White else Color.White.copy(.08f),
                                            border = BorderStroke(1.dp, if (selected) Color.White.copy(.75f) else Color.White.copy(.10f))
                                        ) {
                                            Text(quality.label, color = if (selected) Color.Black else Color.White, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("재생 속도", color = Color.White, fontSize = 13.sp)
                                Text("${"%.2f".format(Locale.US, speed)}x", color = Color.White.copy(.55f), fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                                    Surface(
                                        onClick = {
                                            speed = rate
                                            engine.setSpeed(rate)
                                            vm.updatePlayerSettings(context, vm.playerSettings.copy(playbackSpeed = rate))
                                        },
                                        modifier = Modifier.tvFocusable(),
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (speed == rate) Color.White else Color.White.copy(.10f)
                                    ) {
                                        Text(
                                            "${"%.2f".format(Locale.US, rate)}x",
                                            color = if (speed == rate) Color.Black else Color.White,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            "더블터치 이동: ${vm.playerSettings.doubleTapSeekSeconds}초",
                            color = Color.White.copy(.45f),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                        )
                    }
                }
                }
            }

            // Center transport controls: previous / rewind / play / forward / next.
            // The two outer episode buttons stay visible for a stable, symmetric layout.
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val episodeButtonSize = 50.dp
                val episodeButtonColor = Color.Black.copy(alpha = .46f)
                val disabledEpisodeColor = Color.Black.copy(alpha = .26f)
                val disabledTint = Color.White.copy(alpha = .28f)

                Surface(
                    onClick = { previousEpisode?.let(::switchEpisode) },
                    modifier = Modifier.size(episodeButtonSize).focusRequester(tvPreviousRequester).focusProperties { left = tvPreviousRequester; right = tvRewindRequester }.tvFocusable(),
                    shape = CircleShape,
                    color = if (previousEpisode != null) episodeButtonColor else disabledEpisodeColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (previousEpisode != null) .12f else .06f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            "이전 화",
                            tint = if (previousEpisode != null) Color.White else disabledTint,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                Surface(
                    onClick = { engine.seekBy(-vm.playerSettings.seekButtonSeekSeconds.toDouble()) },
                    modifier = Modifier.size(50.dp).focusRequester(tvRewindRequester).focusProperties { left = tvPreviousRequester; right = tvPlayRequester }.tvFocusable(),
                    shape = CircleShape,
                    color = episodeButtonColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .12f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.FastRewind, "뒤로", tint = Color.White, modifier = Modifier.size(23.dp))
                    }
                }

                Surface(
                    onClick = {
                        if (engine.isPlaying) engine.pause() else engine.play()
                        MainActivity.isVideoPlaying = engine.isPlaying
                    },
                    modifier = Modifier.size(68.dp).focusRequester(tvPlayRequester).focusProperties { left = tvRewindRequester; right = tvForwardRequester }.tvFocusable(),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = .92f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (isPlaying) "일시정지" else "재생",
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Surface(
                    onClick = { engine.seekBy(vm.playerSettings.seekButtonSeekSeconds.toDouble()) },
                    modifier = Modifier.size(50.dp).focusRequester(tvForwardRequester).focusProperties { left = tvPlayRequester; right = tvNextRequester }.tvFocusable(),
                    shape = CircleShape,
                    color = episodeButtonColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = .12f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.FastForward, "${vm.playerSettings.seekButtonSeekSeconds}초 앞으로", tint = Color.White, modifier = Modifier.size(23.dp))
                    }
                }

                Surface(
                    onClick = { nextEpisode?.let(::switchEpisode) },
                    modifier = Modifier.size(episodeButtonSize).focusRequester(tvNextRequester).focusProperties { left = tvForwardRequester; right = tvNextRequester }.tvFocusable(),
                    shape = CircleShape,
                    color = if (nextEpisode != null) episodeButtonColor else disabledEpisodeColor,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (nextEpisode != null) .12f else .06f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.SkipNext,
                            "다음 화",
                            tint = if (nextEpisode != null) Color.White else disabledTint,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }

            // Bottom progress/control dock.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 88.dp, top = 12.dp, bottom = 12.dp)
                    .align(Alignment.BottomCenter),
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = .52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .10f))
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(position), color = Color.White.copy(.78f), fontSize = 11.sp)
                        Slider(
                            value = if (duration > 0L) {
                                if (isSeeking) seekPreview.coerceIn(0f, duration.toFloat())
                                else position.toFloat().coerceIn(0f, duration.toFloat())
                            } else 0f,
                            onValueChange = { value ->
                                isSeeking = true
                                seekPreview = value.coerceIn(0f, duration.toFloat().coerceAtLeast(0f))
                                position = seekPreview.toLong()
                            },
                            onValueChangeFinished = {
                                val target = seekPreview.toLong().coerceIn(0L, duration)
                                engine.seekTo(target)
                                position = target
                                isSeeking = false
                            },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text(formatTime(duration), color = Color.White.copy(.58f), fontSize = 11.sp)
                    }
                    // Quick actions: the most-used toggles no longer require opening
                    // the long settings menu.
                    val quickSpeeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                    val quickNextSpeed = quickSpeeds[
                        (quickSpeeds.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }.coerceAtLeast(0) + 1) % quickSpeeds.size
                    ]
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                subtitleEnabled = !subtitleEnabled
                                setSubtitleVisibleForMode(subtitleEnabled)
                            },
                            modifier = Modifier.tvFocusable(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (subtitleEnabled) Color.White.copy(.20f) else Color.White.copy(.08f)
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Subtitles, "자막 켜기/끄기", tint = Color.White.copy(if (subtitleEnabled) 1f else .5f), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (subtitleEnabled) "자막 켜짐" else "자막 꺼짐", color = Color.White, fontSize = 11.sp)
                            }
                        }
                        Surface(
                            onClick = {
                                speed = quickNextSpeed
                                engine.setSpeed(quickNextSpeed)
                                vm.updatePlayerSettings(context, vm.playerSettings.copy(playbackSpeed = quickNextSpeed))
                            },
                            modifier = Modifier.tvFocusable(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (kotlin.math.abs(speed - 1f) > 0.01f) Color.White.copy(.20f) else Color.White.copy(.08f)
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Speed, "재생 속도", tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("${"%.2f".format(Locale.US, speed)}x", color = Color.White, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (duration > 0L) {
                            Text("남은 시간 ${formatTime((duration - position).coerceAtLeast(0L))}", color = Color.White.copy(.55f), fontSize = 10.sp)
                        }
                        if (nextEpisode != null) {
                            Surface(
                                onClick = { switchEpisode(nextEpisode) },
                                modifier = Modifier.tvFocusable(),
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(.08f)
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("다음 화", color = Color.White, fontSize = 11.sp)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                onClick = {
                    locked = true
                    controlsVisible = false
                    showUnlockButton = false
                    settingsOpen = false
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 16.dp)
                    .size(50.dp)
                    .tvFocusable(),
                shape = CircleShape,
                color = Color.Black.copy(alpha = .62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .14f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Lock, "화면 잠금", tint = Color.White, modifier = Modifier.size(21.dp))
                }
            }
        }

        // Keep the OP/ED skip pill outside the normal control-fade block.
        // It must remain visible even after the playback controls disappear.
        if (showSkipButton && currentChapter != null) {
            val chapter = currentChapter
            val isEd = chapter.type.contains("ed", true)
            Surface(
                onClick = {
                    android.util.Log.d(
                        "AniSkip",
                        "BUTTON_SKIP type=${chapter.type} position=${engine.currentPosition / 1000.0} target=${chapter.endTime}"
                    )
                    engine.seekTo((chapter.endTime * 1000.0).toLong())
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = if (controlsVisible && !locked) 172.dp else 28.dp)
                    .tvFocusable(),
                shape = RoundedCornerShape(15.dp),
                color = Color.Black.copy(alpha = .78f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .18f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FastForward, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.size(7.dp))
                    Text(
                        if (isEd) "ED 스킵" else "OP 스킵",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    if (subtitleSelectionOpen) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("자막 선택") },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 500.dp)) {
                    Text(if (subtitleDiscoveryLoading) "사용 가능한 자막을 확인하는 중..." else initialSubtitleTitle.ifBlank { anime.title }, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    if (!subtitleDiscoveryLoading && subtitleSelectionNeedsUserChoice) {
                        Text("이 회차에는 이전에 선택한 자막이 없어 이 회차의 자막을 선택해주세요.", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                    }
                    if (subtitleDiscoveryLoading) {
                        Text("사용 가능한 자막을 확인하는 중...", fontSize = 13.sp)
                    } else if (initialSubtitleChoices.isEmpty()) {
                        Text("사용 가능한 자막을 찾지 못했습니다. 자막 없이 재생할 수 있습니다.", fontSize = 13.sp)
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 330.dp)) {
                            items(initialSubtitleChoices.size) { index ->
                                val choice = initialSubtitleChoices[index]
                                val selected = choice.key in selectedInitialSubtitleKeys
                                val multi = isMultiSelectableSubtitle(choice)
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { updateInitialSubtitleSelection(choice) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (multi) {
                                        androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { updateInitialSubtitleSelection(choice) })
                                    } else {
                                        RadioButton(selected = selected, onClick = { updateInitialSubtitleSelection(choice) })
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(choice.label, fontWeight = FontWeight.SemiBold)
                                        Text("${choice.language} · ${choice.title}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (multi) Text("여러 트랙 선택 가능", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("보기", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = initialTranslationMode == "original", onClick = { initialTranslationMode = "original" }, label = { Text("원문 보기") })
                        FilterChip(selected = initialTranslationMode == "korean", onClick = { initialTranslationMode = "korean" }, label = { Text("번역 보기") })
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !subtitleDiscoveryLoading && selectedInitialSubtitleKeys.isNotEmpty(), onClick = {
                    playerScope.launch {
                        val choices = initialSubtitleChoices.filter { it.key in selectedInitialSubtitleKeys }
                        if (applyInitialSubtitles(choices)) {
                            subtitleSelectionOpen = false
                            subtitleSelectionNeedsUserChoice = false
                            setSubtitleVisibleForMode(subtitleEnabled)
                            subtitleTranslationMode = if (initialTranslationMode == "korean" && choices.any { it.language != "한국어" }) "korean" else "original"
                            engine.play()
                            MainActivity.isVideoPlaying = true
                        } else Toast.makeText(context, "선택한 자막을 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("재생") }
            },
            dismissButton = {
                if (!subtitleDiscoveryLoading) TextButton(onClick = {
                    SubtitleSelectionStore.clear(context, anime.id)
                    selectedInitialSubtitleKeys = emptySet()
                    subtitleSelectionOpen = false
                    setSubtitleVisibleForMode(false)
                    engine.play()
                    MainActivity.isVideoPlaying = true
                }) { Text("자막 없이") }
            }
        )
    }
}

@Composable
private fun TvDockButton(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 68.dp).onFocusChanged { focused = it.isFocused }.focusable(),
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color(0xFF303A25) else Color.White.copy(.055f),
        border = BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color(0xFFB6F05A) else Color.White.copy(.14f))
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (focused) Color(0xFFB6F05A) else Color.White.copy(.9f), modifier = Modifier.size(25.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White.copy(.66f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TvPlayerSettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.045f)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Color.White.copy(.58f), fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.focusable())
    }
}

@Composable
private fun TvActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    focusRequester: FocusRequester? = null,
    large: Boolean = false,
    compact: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(when { large -> 104.dp; compact -> 60.dp; else -> 76.dp })
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable(),
        shape = CircleShape,
        color = if (focused) Color(0xFF303A25) else Color.Black.copy(.64f),
        border = BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color(0xFFB6F05A) else Color.White.copy(.20f)),
        tonalElevation = if (focused) 8.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(if (large) 38.dp else if (compact) 22.dp else 27.dp))
        }
    }
}


private fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

// Goes to where the episode was left (progress 0–1; from the end on, 95 %, it starts over): once the stream knows its
// length (waited for up to 30 s), and again every second while mpv is not there yet — a seek sent while an HLS stream is
// still opening is dropped, which left a resumed episode at the start. Gives up after 6 tries.
private suspend fun resumePlayback(engine: MpvPlayerEngine, progress: Float?, current: () -> Boolean) {
    val target = progress?.takeIf { it > 0f && it < 0.95f } ?: return
    var tries = 0
    repeat(300) {
        if (!current()) return
        val duration = engine.duration
        if (duration > 0L) {
            val position = (duration * target).toLong().coerceAtMost((duration - 250L).coerceAtLeast(0L))
            if (engine.currentPosition >= position - 3_000L) return
            if (tries >= 6) return
            engine.seekTo(position)
            tries++
            kotlinx.coroutines.delay(1_000L)
        } else kotlinx.coroutines.delay(100L)
    }
}


// 자막 스타일 덮어쓰기에서 고를 수 있는 글자/테두리 색 프리셋.
private val SUBTITLE_TEXT_COLORS = listOf(
    android.graphics.Color.WHITE,
    android.graphics.Color.rgb(255, 235, 59),
    android.graphics.Color.rgb(128, 222, 234),
    android.graphics.Color.rgb(165, 214, 167),
    android.graphics.Color.rgb(244, 143, 177),
    android.graphics.Color.rgb(255, 183, 77),
)

private val SUBTITLE_OUTLINE_COLORS = listOf(
    android.graphics.Color.BLACK,
    android.graphics.Color.rgb(33, 33, 33),
    android.graphics.Color.rgb(13, 27, 62),
    android.graphics.Color.rgb(62, 13, 13),
    android.graphics.Color.rgb(13, 52, 33),
)

@Composable
private fun SubtitleColorChips(
    title: String,
    colors: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Text(title, color = Color.White.copy(.72f), fontSize = 11.sp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { argb ->
            val isSelected = argb == selected
            Surface(
                onClick = { onSelect(argb) },
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                color = Color(argb),
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) Color.White else Color.White.copy(.35f)
                )
            ) {}
        }
    }
}
