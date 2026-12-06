package com.lilac.anime.network

import android.content.Context
import android.util.Log
import com.lilac.anime.Episode
import com.lilac.anime.data.LinkkfClient
import com.lilac.anime.data.LinkkfParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Direct Linkani.tv watch-page resolver.
 *
 * HAR/실측(2026-12-06) 구조:
 *   linkani.tv/watch/{id}/{server}/{ep}/ HTML
 *       -> var player_aaaa = {...}
 *       -> actual_url = https://s9.toki56.com/v/e/{hash}/index.m3u8?t={token}
 *       -> subtitle_url = (null 또는 .vtt URL)
 *
 * watch 페이지는 서버 렌더링이므로 WebView 로 사이트 플레이어를 돌릴 필요가
 * 없다. 주의점 두 가지:
 *  1) m3u8 의 ?t= 토큰은 발급 시점(=watch 페이지를 가져온 직후)에 묶일 수
 *     있으므로 재생 직전마다 페이지를 다시 가져온다(오래된 URL 재사용 금지).
 *  2) 토큰이 User-Agent 에 묶여 있는 경우에 대비해, watch 페이지를 가져온
 *     UA 와 미디어 요청 UA 를 동일하게 맞춘다(과거엔 Chrome/131 로 하드코딩
 *     되어 있어 WebView UA 로 페이지를 가져온 뒤 다른 UA 로 재생하면 403 이
 *     날 수 있었다).
 */
object LinkaniPlayerResolver {
    private const val TAG = "LinkaniPlayerResolver"

    data class Result(
        val episodeId: String,
        val m3u8Url: String?,
        val referer: String?,
        val headers: String?,
        val subtitleUrl: String? = null,
        val subtitleReferer: String? = null,
        val playerUrl: String? = null,
        /** 해석 실패 이유(사용자에게 그대로 보여준다). 성공 시 null. */
        val error: String? = null
    )

    suspend fun resolve(context: Context, episode: Episode): Result =
        withContext(Dispatchers.IO) {
            resolvePage(context, episode.id, episode.videoUrl.orEmpty())
        }

    suspend fun resolvePage(
        context: Context,
        episodeId: String,
        watchPageUrl: String
    ): Result = withContext(Dispatchers.IO) {
        if (watchPageUrl.isBlank()) return@withContext Result(
            episodeId, null, null, null, error = "회차 정보에 재생 주소가 없습니다. 목록을 새로고침해 주세요."
        )

        val pageUrl = normalizeWatchUrl(watchPageUrl)
        var lastError: String? = null

        // A transient CDN/site response must not turn into a permanent player
        // failure. The watch page is cheap to fetch and contains a freshly signed
        // HLS URL, so retry the complete page->player_aaaa resolution instead of
        // retrying an already-issued (possibly stale) media URL.
        repeat(3) { attempt ->
            try {
                val document = LinkkfClient().getDocument(pageUrl)
                val watch = LinkkfParser.parseWatch(document)

                if (watch == null) {
                    lastError = "재생 정보(player_aaaa)를 찾지 못했습니다. 사이트 구조가 바뀌었을 수 있습니다."
                    Log.w(TAG, "PLAYER_DATA_NOT_FOUND attempt=${attempt + 1} episode=$episodeId page=$pageUrl")
                } else {
                    val stream = watch.streamUrl
                        ?.takeIf { it.contains(".m3u8", true) || it.contains("/hls/", true) || it.startsWith("http") }
                        ?.trim()

                    if (!stream.isNullOrBlank()) {
                        // 미디어 요청 헤더: watch 페이지를 가져온 것과 "동일한" UA 를 쓴다.
                        // (토큰이 UA/IP 에 묶여 있는 CDN 대응. Referer/Origin 은 브라우저가
                        //  iframe(hls.js) 에서 m3u8 을 요청할 때와 같게 origin 만 보낸다.)
                        val ua = CloudflareSession.userAgent.ifBlank { MEDIA_USER_AGENT_FALLBACK }
                        val mediaHeaders = buildString {
                            append("Origin: https://linkani.tv\n")
                            append("Referer: https://linkani.tv/\n")
                            append("User-Agent: ")
                            append(ua)
                        }

                        Log.d(
                            TAG,
                            "PLAYER_RESOLVED episode=$episodeId attempt=${attempt + 1} " +
                                "stream=$stream subtitle=${watch.subtitleUrl ?: "<none>"} page=$pageUrl"
                        )

                        return@withContext Result(
                            episodeId = episodeId,
                            m3u8Url = stream,
                            referer = "https://linkani.tv/",
                            headers = mediaHeaders,
                            subtitleUrl = watch.subtitleUrl,
                            subtitleReferer = "https://linkani.tv/",
                            playerUrl = pageUrl
                        )
                    }
                    lastError = "재생 주소(m3u8)가 비어 있습니다. 잠시 후 다시 시도해 주세요."
                    Log.w(TAG, "PLAYER_M3U8_MISSING attempt=${attempt + 1} episode=$episodeId page=$pageUrl url=${watch.streamUrl}")
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                lastError = describe(t)
                Log.w(TAG, "PLAYER_RESOLVE_RETRY attempt=${attempt + 1} episode=$episodeId page=$pageUrl", t)
            }

            if (attempt < 2) {
                Thread.sleep(if (attempt == 0) 350L else 900L)
            }
        }

        Log.e(TAG, "PLAYER_RESOLVE_FAILED episode=$episodeId page=$pageUrl reason=$lastError")
        Result(
            episodeId, null, null, null,
            playerUrl = pageUrl,
            error = lastError ?: "재생 정보를 가져오지 못했습니다."
        )
    }

    /** 실패 원인을 사용자 언어로 풀어 쓴다. 네트워크/인증서/HTTP 코드별로 다른 안내. */
    private fun describe(t: Throwable): String {
        val message = t.message.orEmpty()
        return when {
            message.contains("SSLPeerUnverified", true) ||
                message.contains("Certificate", true) ||
                message.contains("hostname", true) ->
                "linkani.tv 서버 인증서 오류입니다. (사이트 측 Azure 인증서 문제일 수 있습니다)"
            message.contains("Cloudflare 인증", true) || message.contains("challenge", true) ->
                "linkani.tv Cloudflare 인증에 실패했습니다. 네트워크를 바꿔 보거나 잠시 후 다시 시도해 주세요."
            message.contains("HTTP 4", true) ->
                "linkani.tv 가 요청을 거부했습니다. (${message.substringAfter("HTTP").trim().substringBefore(':')})"
            message.contains("HTTP 5", true) || message.contains("timeout", true) || message.contains("timed out", true) ->
                "linkani.tv 서버가 응답하지 않습니다. 잠시 후 다시 시도해 주세요."
            message.contains("Unable to resolve", true) || message.contains("UnknownHost", true) ->
                "linkani.tv 에 연결할 수 없습니다. 사이트가 도메인을 다시 바꿨거나 네트워크가 차단되었을 수 있습니다."
            else -> "linkani.tv 재생 페이지를 가져오지 못했습니다. (${t.javaClass.simpleName})"
        }
    }

    private const val MEDIA_USER_AGENT_FALLBACK =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private fun normalizeWatchUrl(value: String): String {
        val trimmed = value.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return LinkkfParser.BASE_URL + if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    }
}
