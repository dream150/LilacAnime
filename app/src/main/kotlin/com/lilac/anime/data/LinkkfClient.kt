package com.lilac.anime.data

import com.lilac.anime.network.CloudflareSession
import com.lilac.anime.network.CloudflareWebFetcher
import com.lilac.anime.network.LinkaniTlsCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * HTTP client for the current Linkkf site.
 *
 * IMPORTANT: this is intentionally independent from linkkf.app/linkkf.tv's old
 * JSON API.  The current site captured in the supplied HAR is linkani.tv and
 * its catalog/detail/watch data is server-rendered HTML.
 *
 * 2026-12 (2차 수정): linkani.tv 가 Cloudflare 챌린지를 띄우는 네트워크(모바일
 * 캐리어/공유 IP)에서 watch 페이지 가져오기가 실패해 재생이 안 되는 사례가
 * 보고되었다. 이 클라이언트는 이제
 *  1) 공유 OkHttp 클라이언트(연결 풀/ TLS 세션 재사용 -> 에피소드마다 새
 *     핸드셰이크 하지 않음),
 *  2) CloudflareSession.cookieJar 공유(cf_clearance 를 WebView 인증 후 재사용),
 *  3) CloudflareSession.userAgent 와 동일한 UA(쿠키는 UA 에 묶여 있다),
 *  4) 챌린지 감지 -> 1회 인증(CloudflareSession.solve) -> 재시도,
 *  5) OkHttp 로 여전히 막히면 CloudflareWebFetcher(WebView fetch)로 전환
 * 을 지원한다. MiruroClient 와 동일한 패턴이다.
 */
class LinkkfClient {

    private class RawReply(val code: Int, val mitigated: String?, val server: String?, val bytes: ByteArray)

    fun getDocument(url: String, referer: String = LinkkfParser.BASE_URL + "/"): Document {
        var last: Exception? = null
        var cfSolved = false
        var attempt = 0
        while (attempt < 3) {
            attempt++
            try {
                val reply = send(url, referer)
                val bytes = reply.bytes
                if (CloudflareSession.isChallenge(reply.code, reply.mitigated, reply.server, bytes)) {
                    throw CloudflareChallengeSignal()
                }
                if (reply.code !in 200..299) {
                    throw LinkkfHttpException(reply.code)
                }
                val html = String(bytes, Charsets.UTF_8)
                if (html.isBlank()) throw IOException("Linkkf 빈 응답")
                // 200 이지만 본문이 챌린지 페이지인 변종(Managed Challenge) 대비.
                if (looksLikeChallenge(html)) throw CloudflareChallengeSignal()
                return Jsoup.parse(html, url)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (e is CloudflareChallengeSignal) {
                    val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
                    if (onMain) {
                        // solve()/WebView fetch 는 메인 스레드에서 불릴 수 없다: 그대로 실패시킨다.
                        throw IOException("linkani.tv Cloudflare 챌린지를 처리할 수 없습니다(메인 스레드).")
                    }
                    if (!cfSolved) {
                        cfSolved = true
                        attempt-- // 인증 자체는 재시도 횟수에서 제외
                        // 인증 실패(CloudflareChallengeException)는 그대로 전파해
                        // 사용자에게 실제 원인(네트워크 차단 등)을 보여준다.
                        CloudflareSession.solve(url)
                        continue
                    }
                    if (!CloudflareSession.useWebViewFetch) {
                        // 인증됐는데도 OkHttp(TLS 지문)가 막히면 WebView fetch 로 전환.
                        CloudflareSession.useWebViewFetch = true
                        attempt--
                        continue
                    }
                    throw IOException("linkani.tv Cloudflare 인증 후에도 watch 페이지를 가져오지 못했습니다.")
                }
                last = e
                if (!retryable(e) || attempt == 2) throw e
                Thread.sleep(longArrayOf(500L, 1200L)[attempt - 1])
            }
        }
        throw last ?: IOException("Linkkf 요청 실패")
    }

    /** OkHttp 우선. CloudflareSession.useWebViewFetch 가 켜져 있으면 WebView fetch. */
    private fun send(url: String, referer: String): RawReply {
        if (CloudflareSession.useWebViewFetch) {
            val r = CloudflareWebFetcher.fetch(url)
            return RawReply(r.status, r.mitigated, r.server, r.body)
        }
        val request = buildRequest(url, referer)
        sharedClient.newCall(request).execute().use { r ->
            return RawReply(r.code, r.header("cf-mitigated"), r.header("Server"), r.body?.bytes() ?: byteArrayOf())
        }
    }

    private fun buildRequest(url: String, referer: String): Request {
        val ua = CloudflareSession.userAgent
        val chromeVersion = Regex("Chrome/(\\d+)").find(ua)?.groupValues?.getOrNull(1)
        return Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .header("Referer", referer)
            .header("sec-fetch-dest", "document")
            .header("sec-fetch-mode", "navigate")
            .header("sec-fetch-site", "same-origin")
            .apply {
                if (chromeVersion != null) {
                    header("sec-ch-ua", "\"Chromium\";v=\"$chromeVersion\", \"Google Chrome\";v=\"$chromeVersion\", \"Not?A_Brand\";v=\"24\"")
                    header("sec-ch-ua-mobile", "?1")
                    header("sec-ch-ua-platform", "\"Android\"")
                }
            }
            .build()
    }

    private fun looksLikeChallenge(html: String): Boolean {
        val head = if (html.length > 8192) html.substring(0, 8192) else html
        return head.contains("Just a moment", true) ||
            head.contains("challenge-platform") ||
            head.contains("cf-chl") ||
            head.contains("Checking your browser", true)
    }

    /** CloudflareSession.solve 가 메인 스레드에서 불리는 비정상 경로를 막기 위한 내부 신호. */
    private class CloudflareChallengeSignal : IOException("cloudflare challenge")

    fun getHtml(url: String, referer: String = LinkkfParser.BASE_URL + "/"): String =
        getDocument(url, referer).html()

    private fun retryable(e: Exception): Boolean =
        e is IOException || e is SocketTimeoutException ||
            (e is LinkkfHttpException && e.code in 408..599)

    private class LinkkfHttpException(val code: Int) : IOException("HTTP $code")

    companion object {
        const val BASE_URL = LinkkfParser.BASE_URL
        const val LIST_BASE_URL = "$BASE_URL/list/2/"

        /**
         * 모든 LinkkfClient 인스턴스가 공유하는 클라이언트. 에피소드마다 새 클라이언트를
         * 만들면 커넥션 풀/TLS 세션이 매번 버려져 첫 프레임까지의 시간이 크게 늘어난다.
         * cf_clearance 는 CookieManager 와 공유되므로 인증 상태도 유지된다.
         */
        @Volatile private var shared: OkHttpClient? = null
        private val sharedClient: OkHttpClient
            get() = shared ?: synchronized(this) {
                shared ?: LinkaniTlsCompat.applyTo(OkHttpClient.Builder())
                    .cookieJar(CloudflareSession.cookieJar)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .callTimeout(45, TimeUnit.SECONDS)
                    .build()
                    .also { shared = it }
            }
    }
}
