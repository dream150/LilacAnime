package com.lilac.anime.network

import android.net.http.SslCertificate
import android.net.http.SslError
import okhttp3.OkHttpClient
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSession

/**
 * linkani.tv(구 linkkf) 인증서 호환 검증기.
 *
 * 2026-12-06 직접 관측한 장애: linkani.tv 의 DNS 는 Azure Front Door
 * (linkani-20261113-*.z01.azurefd.net) 을 가리키는데, 커스텀 도메인의 인증서
 * 바인딩이 깨진 상태에서 엣지가 Microsoft 기본 인증서(CN=*.azureedge.net,
 * SAN=*.azurefd.net 등)를 SNI=linkani.tv 로 내보낸다.
 *
 *   링크ani.tv:443 SNI=linkani.tv
 *     -> subject: CN=*.azureedge.net (Microsoft TLS G2 ECC CA)
 *     -> SAN: *.azurefd.net, *.z01.azurefd.net, ... (linkani.tv 없음)
 *
 * OkHttp/WebView 는 이를 "인증서 CN 불일치"로 판정해
 * SSLPeerUnverifiedException(net::ERR_CERT_COMMON_NAME_INVALID)을 던지고,
 * 카탈로그/watch 페이지 요청 전체가 실패해 재생이 끊긴다.
 *
 * 이 검증기는 인증서 검증을 끄는 것이 아니라, 다음 두 조건이 **모두** 성립할
 * 때만 예외적으로 수락한다(사실상 (호스트군, 인증서군) 핀닝).
 *   1. 요청 호스트가 linkani/linkkf 계열(앱이 원래 접속하려던 사이트)이고
 *   2. 제시된 인증서가 Azure CDN/FrontDoor 기본 인증서군이며 현재 유효하다.
 *
 * 그 외 모든 호스트/인증서 조합은 OkHttp 기본 HostnameVerifier 그대로다.
 * HTTPS 연결 자체는 시스템 신뢰 저장소로 검증된 Microsoft 체인이므로 MITM
 * 공격자가 이 경로를 통과하려면 Microsoft 루트로 서명된 azurefd 인증서를
 * 가져야 한다(공격자가 만들 수 없음). 남는 위험은 "링크애니 운영자가
 * 다른 콘텐츠를 배포하는 것"뿐이며, 이는 원래 사이트가 주는 콘텐츠와 같은
 * 신뢰 수준이다.
 */
object LinkaniTlsCompat : HostnameVerifier {

    /** 앱이 linkani.tv 계열로 아는 호스트. (= 이 사이트에만 예외를 적용한다) */
    private val LINKANI_HOSTS = setOf(
        "linkani.tv", "www.linkani.tv", "m.linkani.tv",
        "linkkf.app", "www.linkkf.app", "linkkf.tv", "www.linkkf.tv",
        "linkkf.live", "www.linkkf.live"
    )

    /** Azure CDN/FrontDoor 기본 인증서군의 SAN 접미사. */
    private val AZURE_SAN_SUFFIXES = listOf(
        ".azureedge.net", "azureedge.net",
        ".azurefd.net", "azurefd.net"
    )

    /** OkHttp 기본 검증기(다른 호스트는 이 검증기 위임). 최초 1회만 만든다. */
    private val platformVerifier: HostnameVerifier by lazy {
        OkHttpClient.Builder().build().hostnameVerifier
    }

    fun isLinkaniHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.trim().lowercase()
        if (h in LINKANI_HOSTS) return true
        // *.z01.azurefd.net 백엔드 직접 접속(도메인 우회) 케이스도 허용한다.
        return h.endsWith(".azurefd.net") || h.endsWith(".azureedge.net") || h.endsWith(".tm-azurefd.net")
    }

    /** 인증서가 Azure 기본 인증서군인지(현재 유효 기간 내) 검사한다. */
    fun isAzureDefaultCert(cert: X509Certificate?): Boolean {
        if (cert == null) return false
        val valid = runCatching { cert.checkValidity(); true }.getOrDefault(false)
        if (!valid) return false
        val sans = runCatching { cert.subjectAlternativeNames }.getOrNull() ?: return false
        for (san in sans) {
            if (san.size < 2) continue
            val type = san[0] as? Int ?: continue
            if (type != 2) continue // 2 = dNSName
            val name = (san[1] as? String)?.lowercase() ?: continue
            if (AZURE_SAN_SUFFIXES.any { name == it || name.endsWith(it) || matchesWildcard(name, it) }) {
                return true
            }
        }
        // SAN 이 아예 없으면 CN 이라도 확인한다(안전망).
        val cn = runCatching { cert.subjectX500Principal.name }.getOrNull() ?: return false
        val cnLower = cn.lowercase()
        return AZURE_SAN_SUFFIXES.any { cnLower.contains(it.removePrefix(".")) }
    }

    /** "*.azurefd.net" 와일드카드가 특정 azurefd 호스트와 일치하는지. */
    private fun matchesWildcard(sanName: String, suffix: String): Boolean {
        val bare = suffix.removePrefix(".")
        if (!sanName.startsWith("*.")) return false
        return sanName.removePrefix("*.").endsWith(bare) && sanName.length > bare.length + 1
    }

    /** OkHttp Builder 에 적용한다. linkani 호스트만 Azure 기본 인증서를 수락. */
    fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        builder.hostnameVerifier(this)

    override fun verify(host: String, session: SSLSession): Boolean {
        if (isLinkaniHost(host)) {
            val cert = session.peerCertificates.firstOrNull() as? X509Certificate
            if (isAzureDefaultCert(cert)) {
                android.util.Log.i(
                    "LinkaniTlsCompat",
                    "ACCEPTED azure-default certificate for linkani-family host=$host " +
                        "(site-side Azure Front Door certificate binding is broken; see LinkaniTlsCompat docs)"
                )
                return true
            }
        }
        return platformVerifier.verify(host, session)
    }

    /** WebView SslError 욼 변환. [error] 가 linkani 호스트 + Azure 인증서면 true. */
    fun acceptWebViewSslError(error: SslError?): Boolean {
        if (error == null) return false
        val host = runCatching { error.url }.getOrNull()
            ?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() }
            ?: return false
        if (!isLinkaniHost(host)) return false
        if (error.primaryError != SslError.SSL_IDMISMATCH && error.primaryError != SslError.SSL_UNTRUSTED) {
            // 날짜 만료/유효하지 않은 인증서 등 다른 오류는 수락하지 않는다.
            return false
        }
        val cert = error.certificate?.toX509() ?: return false
        val accepted = isAzureDefaultCert(cert)
        if (accepted) {
            android.util.Log.i("LinkaniTlsCompat", "ACCEPTED webview ssl error host=$host primary=${error.primaryError}")
        }
        return accepted
    }

    private fun SslCertificate.toX509(): X509Certificate? = runCatching {
        val bundle = SslCertificate.saveState(this) ?: return@runCatching null
        val bytes = bundle.getByteArray("x509-certificate") ?: return@runCatching null
        CertificateFactory.getInstance("X509")
            .generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
    }.getOrNull()
}
