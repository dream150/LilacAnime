package com.lilac.anime.network

import com.lilac.anime.data.LinkkfApiClient

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lilac.anime.Episode
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Single LinkKF playback resolver.
 *
 * Contract:
 *   linkkf.app watch page -> player page -> browser's real HLS request.
 *
 * No media host is guessed. The URL, Referer and request headers are captured
 * from the actual Chromium request. Therefore an m3u8 can live on any host,
 * and individual HLS resources may also move between hosts.
 */
object LinkkfPlayerResolver {
    private const val TAG = "LinkkfPlayerResolver"
    private const val TIMEOUT_MS = 15_000L
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val main = Handler(Looper.getMainLooper())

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
        resolvePage(context, episode.id, episode.videoUrl.orEmpty())

    suspend fun resolvePage(
        context: Context,
        episodeId: String,
        watchPageUrl: String
    ): Result {
        // 2026-11: linkkf.app 폐쇄. 옛 형식(/up/{postId}/watch/?server=a&slug=k)의
        // watch URL 은 같은 postId/slug 로 linkani.tv watch 페이지에 그대로 대응된다.
        // 히스토리에 남은 옛 URL 도 재생되도록 정규화한다.
        val normalizedUrl = rewriteLegacyLinkkfUrl(watchPageUrl)
        if (normalizedUrl.contains("linkani.tv", ignoreCase = true)) {
            val result = LinkaniPlayerResolver.resolvePage(context, episodeId, normalizedUrl)
            return Result(result.episodeId, result.m3u8Url, result.referer, result.headers,
                result.subtitleUrl, result.subtitleReferer, result.playerUrl, result.error)
        }
        if (watchPageUrl.isBlank()) {
            return Result(episodeId, null, null, null, error = "회차 정보에 재생 주소가 없습니다. 목록을 새로고침해 주세요.")
        }

        val directPlayer = runCatching {
            if (Regex("""^\d+s\d+(?:[A-Za-z0-9_-]*)$""").matches(episodeId.trim())) {
                LinkkfApiClient().getPlayerLinks(episodeId.trim())
                    .sortedBy { if (it.server.equals("NR", true) || it.server.equals("NR-HD", true)) 0 else 1 }
                    .firstOrNull()?.url
            } else null
        }.getOrNull()

        return suspendCancellableCoroutine { continuation ->
            var webView: WebView? = null
            var done = false
            var lastPlayerUrl: String? = directPlayer
            var lastReferer: String? = null
            var lastHeaders: String? = null
            var subtitle: String? = null
            var subtitleRef: String? = null
            var capturedM3u8: String? = null

            fun result() = Result(
                episodeId = episodeId,
                m3u8Url = capturedM3u8,
                referer = lastReferer,
                headers = lastHeaders,
                subtitleUrl = subtitle,
                subtitleReferer = subtitleRef,
                playerUrl = lastPlayerUrl
            )

            fun finish() {
                if (done || capturedM3u8.isNullOrBlank()) return
                done = true
                val value = result()
                main.post {
                    runCatching { webView?.stopLoading() }
                    runCatching { webView?.destroy() }
                    webView = null
                }
                if (continuation.isActive) continuation.resume(value)
            }

            fun timeout() {
                if (done) return
                done = true
                val value = result()
                main.post {
                    runCatching { webView?.stopLoading() }
                    runCatching { webView?.destroy() }
                    webView = null
                }
                if (continuation.isActive) continuation.resume(value)
            }

            main.post {
                if (done) return@post

                @SuppressLint("SetJavaScriptEnabled")
                val view = WebView(context.applicationContext)
                webView = view

                fun openPlayer(url: String) {
                    if (done || url.isBlank()) return
                    val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
                    // Only follow player URLs generated by LinkKF. We never navigate
                    // to an unrelated redirect discovered in an ad.
                    if (host == "linkkf.app" || host == "www.linkkf.app" ||
                        host == "kf.carsstore365.com" ||
                        host.endsWith(".sub3.top") ||
                        host.endsWith(".carsstore365.com")
                    ) {
                        lastPlayerUrl = url
                        view.loadUrl(url)
                    }
                }

                view.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = UA
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

                view.webViewClient = object : WebViewClient() {
                    private fun inspect(
                        url: String,
                        requestHeaders: Map<String, String> = emptyMap()
                    ) {
                        if (done) return
                        val uri = runCatching { Uri.parse(url) }.getOrNull()
                        val path = uri?.path.orEmpty().lowercase()

                        if (path.endsWith(".vtt") || path.endsWith(".srt") ||
                            url.contains(".vtt?", true) || url.contains(".srt?", true)
                        ) {
                            if (subtitle == null) {
                                subtitle = url
                                subtitleRef = requestHeaders.entries.firstOrNull {
                                    it.key.equals("Referer", true)
                                }?.value?.takeIf { it.isNotBlank() } ?: lastPlayerUrl
                            }
                        }

                        val isHls = url.contains(".m3u8", true) ||
                            path.contains("m3u8") ||
                            url.contains("/hls/", true)
                        if (!isHls || capturedM3u8 != null) return

                        capturedM3u8 = url
                        lastReferer = requestHeaders.entries.firstOrNull {
                            it.key.equals("Referer", true)
                        }?.value?.takeIf { it.isNotBlank() }
                        lastHeaders = requestHeaders.entries
                            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
                            .joinToString("\n") { "${it.key}: ${it.value}" }

                        Log.d(TAG, "M3U8_FOUND episode=$episodeId url=$url referer=$lastReferer")
                        finish()
                    }

                    override fun onPageStarted(
                        view: WebView?, url: String?, favicon: Bitmap?
                    ) {
                        if (!url.isNullOrBlank()) {
                            val lower = url.lowercase()
                            if (lower.contains("/playhd3.php") || lower.contains("/play.php")) {
                                lastPlayerUrl = url
                            }
                        }
                        super.onPageStarted(view, url, favicon)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (done || view == null) return

                        // If the watch page did not expose the player URL directly,
                        // resolve the stable episode token through LinkKF's API.
                        val host = runCatching {
                            Uri.parse(url.orEmpty()).host?.lowercase().orEmpty()
                        }.getOrDefault("")
                        if (host == "linkkf.app" || host == "www.linkkf.app") {
                            val postId = Regex("""/up/([^/?#]+)/watch""")
                                .find(url.orEmpty())?.groupValues?.getOrNull(1).orEmpty()
                            val slug = runCatching {
                                Uri.parse(url.orEmpty()).getQueryParameter("slug").orEmpty()
                            }.getOrDefault("")
                            if (postId.isNotBlank() && slug.isNotBlank()) {
                                Thread {
                                    runCatching {
                                        val token = "${postId}v${slug}"
                                        val api =
                                            "https://emdlinkkf.5imgdarr.top/apilink2.php?data=" +
                                                URLEncoder.encode(token, "UTF-8")
                                        val client = OkHttpClient.Builder()
                                            .connectTimeout(8, TimeUnit.SECONDS)
                                            .readTimeout(12, TimeUnit.SECONDS)
                                            .followRedirects(true)
                                            .build()
                                        val req = Request.Builder()
                                            .url(api)
                                            .header("User-Agent", UA)
                                            .header("Accept", "application/json")
                                            .header("Referer", "https://linkkf.app/")
                                            .build()
                                        client.newCall(req).execute().use { response ->
                                            val arr = JSONObject(response.body?.string().orEmpty())
                                                .optJSONArray("data")
                                            var player: String? = null
                                            if (arr != null) {
                                                for (i in 0 until arr.length()) {
                                                    val item = arr.optJSONObject(i) ?: continue
                                                    val link = item.optString("link").trim()
                                                    if (link.isBlank()) continue
                                                    if (player == null) player = link
                                                    if (item.optString("server").equals("NR-HD", true)) {
                                                        player = link
                                                        break
                                                    }
                                                }
                                            }
                                            player?.let { main.post { openPlayer(it) } }
                                        }
                                    }
                                }.start()
                            }
                        }

                        // Generic fallback: inspect actual DOM/resource URLs. We do not
                        // require a particular player host here; only /play.php and
                        // /playhd3.php are considered player documents.
                        view.evaluateJavascript(
                            """(function(){
                                var a=[];
                                try{a=a.concat(Array.from(document.querySelectorAll(
                                  'iframe[src],video[src],source[src],[data-src],a[href]'
                                )).map(function(x){
                                  return x.src||x.href||x.getAttribute('data-src')||'';
                                }));}catch(e){}
                                try{a=a.concat(performance.getEntriesByType('resource').map(
                                  function(x){return x.name||'';}
                                ));}catch(e){}
                                return a.filter(Boolean).join('\\n');
                            })()"""
                        ) { raw ->
                            if (done) return@evaluateJavascript
                            val decoded = raw.orEmpty()
                                .trim('"')
                                .replace("\\u003d", "=")
                                .replace("\\u0026", "&")
                                .replace("\\/", "/")
                            decoded.split('\n')
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .firstOrNull {
                                    val p = runCatching { Uri.parse(it).path.orEmpty().lowercase() }
                                        .getOrDefault("")
                                    p.contains("/play.php") || p.contains("/playhd3.php")
                                }
                                ?.let { openPlayer(it) }
                        }
                        super.onPageFinished(view, url)
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?, request: WebResourceRequest?
                    ): WebResourceResponse? {
                        request?.let {
                            inspect(it.url.toString(), it.requestHeaders)
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    @Suppress("DEPRECATION")
                    override fun shouldInterceptRequest(
                        view: WebView?, url: String?
                    ): WebResourceResponse? {
                        url?.let { inspect(it) }
                        return super.shouldInterceptRequest(view, url)
                    }
                }

                view.loadUrl(directPlayer ?: watchPageUrl)
            }

            main.postDelayed({ timeout() }, TIMEOUT_MS)

            continuation.invokeOnCancellation {
                main.post {
                    runCatching { webView?.stopLoading() }
                    runCatching { webView?.destroy() }
                    webView = null
                }
            }
        }
    }

    private val legacyWatchUrl = Regex(
        """^https?://(?:www\.)?(?:linkkf\.app|linkkf\.tv)/up/(\d+)/watch/?\?.*$""",
        RegexOption.IGNORE_CASE
    )

    /** 죽은 linkkf.app/linkkf.tv watch URL 을 linkani.tv watch URL 로 바꾼다. 그 외 URL 은 그대로. */
    private fun rewriteLegacyLinkkfUrl(url: String): String {
        val trimmed = url.trim()
        val match = legacyWatchUrl.find(trimmed) ?: return trimmed
        val postId = match.groupValues[1]
        val uri = runCatching { android.net.Uri.parse(trimmed) }.getOrNull() ?: return trimmed
        val server = uri.getQueryParameter("server").orEmpty()
        val slug = uri.getQueryParameter("slug").orEmpty()
        if (postId.isBlank() || server.isBlank() || slug.isBlank()) return trimmed
        val slugNum = slug.toIntOrNull()?.toString() ?: slug.lowercase()
        return "https://linkani.tv/watch/$postId/a${server.lowercase()}/k$slugNum/"
    }
}
