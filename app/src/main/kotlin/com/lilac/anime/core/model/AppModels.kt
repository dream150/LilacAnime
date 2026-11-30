package com.lilac.anime.core.model

import com.lilac.anime.*

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
data class StreamQuality(
    val label: String,
    val url: String,
    val referer: String? = null,
    // Headers captured from the WebView request that produced this stream.
    // Protected HLS providers may require the same User-Agent/Cookie as the browser.
    val headers: String? = null,
    // FlixCloud's custom hls.js exposes this browser-side manifest XOR key as
    // window.__pk. It is carried with the detected quality so playback can
    // transparently proxy/decrypt the HLS responses in libmpv.
    val flixCloudPk: String? = null
)

data class PlayerSettings(
    val defaultQuality: String = "1080p",
    // 영상 소스: Linkkf는 기존 동작을 그대로 유지하고, Animenosub은 별도 선택 가능
    val videoSourcePreference: String = "reanime",
    val subtitleFont: String = "기본체",
    val subtitleSize: Float = 100f,
    val textColor: Int = android.graphics.Color.WHITE,
    val backgroundColor: Int = android.graphics.Color.TRANSPARENT,
    val strokeColor: Int = android.graphics.Color.BLACK,
    val syncOffsetMs: Long = 0L,
    // Media3 SubtitleView 기준: 값이 클수록 VTT/SRT 자막이 화면 위쪽으로 올라간다.
    val subtitleBottomPaddingFraction: Float = 0.12f,
    // 자막 소스: "linkkf" = Linkkf VTT, "reanime" = Re:Anime track, "jimaku" = Jimaku Japanese ASS/SRT, "anissia" = AniSIA Korean subtitle, legacy "kairan"/"csora" = saved old subtitle
    val subtitleSourcePreference: String = "linkkf",
    val customFontPath: String? = null,
    // Discovered Kairan/Csora ASS font selected by the user.
    val subtitleFontPath: String? = null,
    val subtitleFontSource: String? = null,
    val showChapterSkipButton: Boolean = true,
    // 다운로드 완료 회차에서만 수행하는 OP/ED 자동 분석
    val offlineOpEdAnalysisEnabled: Boolean = true,
    // 좌/우 더블 탭 시 이동할 시간(초)
    val doubleTapSeekSeconds: Long = 10L,
    // 중앙 뒤로/앞으로 버튼으로 이동할 시간(초)
    val seekButtonSeekSeconds: Long = 10L,
    // 기본 재생 배속
    val playbackSpeed: Float = 1.0f,
    val autoPlay: Boolean = true,
    val autoSkip: Boolean = true,
    val vttStyleEnabled: Boolean = true,
    // VTT 전용 표시 설정
    val vttBold: Boolean = true,
    val vttOutlineWidth: Float = 2.0f,
    // ASS/SSA effects can be disabled on lower-powered TV devices.
    val assEffectsEnabled: Boolean = true,
    // 자막 자동 번역
    val translationAutoEnabled: Boolean = false,
    // local = 설치된 GGUF + runtime, gemini/openai/deepl/qwen = 사용자 API Key
    val translationProvider: String = "local",
    val translationModelId: String? = null,
    val translationPrompt: String = com.lilac.anime.data.subtitle.translation.providers.LocalAiTranslationRuntime.DEFAULT_PROMPT,
    // Local AI advanced inference settings. 0 threads means automatic host-thread selection.
    val aiContextSize: Int = 4096,
    val aiThreads: Int = 0,
    val aiMaxTokens: Int = 512,
    val aiTemperature: Float = 0.25f,
    val aiTopP: Float = 0.85f,
    val aiTopK: Int = 40,
    val aiRepetitionPenalty: Float = 1.05f,
    // 번역 대상 자막 앞에서 모델에 참고로 유지할 이전 자막 Cue 수.
    val aiContextCues: Int = 6,
    val aiPrefetchEnabled: Boolean = true,
    val aiPrefetchAhead: Int = 10,
    // Video upscaling engine selection for the mpv playback path.
    // Playback mode: default, anime4k, whisper, animejanai.
    val playbackAiMode: String = "default",
    val aiUpscalingEnabled: Boolean = false,
    // gpu = mpv GPU scaler; anime4k = GLSL shaders; animejanai = Android port pending.
    val aiUpscalingBackend: String = "gpu",
    val aiUpscalingMode: String = "A",
    // Kept for settings migration compatibility.
    val aiUpscalingScale: Int = 2,
    // Watermark removal (mpv delogo). Regions are normalized "x,y,w,h" rectangles joined by ';'.
    val watermarkRemovalEnabled: Boolean = false,
    val watermarkRegions: String = "",
    // Hard-coded (burned-in) subtitle erasing. Regions use the same normalized format.
    val subtitleEraseEnabled: Boolean = false,
    val subtitleEraseRegions: String = "",
    // 자막 지우기를 앞뒤 프레임을 참조하는 시공간 방식으로 (신경망 없음). 꺼지면 한 프레임 안에서만 메우는 공간 방식.
    val subtitleEraseTemporal: Boolean = true,
    // "light" | "balanced" | "quality" : 참조 프레임 수/범위 (미래 프레임 버퍼 메모리 차이)
    val subtitleEraseTemporalPreset: String = "balanced",
    // 앰비언트 모드: 영상 여백(레터박스/필러박스)에 영상 색상이 번지는 은은한 조명 효과.
    val ambientModeEnabled: Boolean = false,
    // 앰비언트 모드가 켜져 있을 때, 영상 파일에 구워진 검은 띠를 검출해 잘라 내고 그 자리도 앰비언트로 채운다.
    val ambientCropBlackBars: Boolean = true,
    // 자막 스타일 덮어쓰기: 켜면 ASS/SSA 도 SRT/VTT 와 같은 내 스타일(폰트·크기·색·테두리·굵기·위치)로 그린다.
    val subtitleOverrideEnabled: Boolean = false
)

data class ExoVideoQualityOption(
    val label: String,
    val width: Int,
    val height: Int,
    val isAuto: Boolean = false
)

data class ChapterSkipSegment(
    val type: String,
    val startTime: Double,
    val endTime: Double,
    val episodeLength: Double
)

