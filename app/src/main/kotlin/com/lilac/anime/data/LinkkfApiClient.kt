package com.lilac.anime.data

import com.lilac.anime.Anime
import com.lilac.anime.Episode

/**
 * Linkkf API client.
 *
 * 2026-11: linkkf.app 와 그 JSON API(5imgdarr.top 계열)가 모두 폐쇄되었다.
 * 사이트는 linkani.tv 로 이전했고 서버 렌더링 HTML 로 동작한다.
 * 이 클래스는 기존 호출처(AnimeRepository/AnimeViewModel/SearchScreen 등)의
 * 공개 API 를 그대로 유지하면서, 실제 동작은 [LinkaniApiClient] (linkani.tv
 * HTML 파싱) 로 위임한다. 죽은 옛 엔드포인트는 더 이상 호출하지 않는다.
 */
class LinkkfApiClient {
    companion object {
        /** linkkf.app -> linkani.tv 이전 후의 실제 웹 베이스. */
        const val WEB_BASE = "https://linkani.tv"
        /** 옛 JSON API 는 폐쇄됨. 호환을 위해 상수만 유지한다. */
        const val API_BASE = WEB_BASE
        const val EPISODE_API_BASE = WEB_BASE
    }

    private val linkani = LinkaniApiClient()

    data class FilterTag(
        val id: Int,
        val name: String,
        val slug: String = "",
        val count: Int = 0
    )

    data class FilterResult(
        val items: List<Anime>,
        val page: Int,
        val totalPages: Int,
        val totalResults: Int
    )

    data class EpisodeServer(
        val id: Int,
        val name: String,
        val episodes: List<Episode>
    )

    data class PlayerLink(val server: String, val url: String)

    data class ViewStats(
        val day: Int = 0,
        val week: Int = 0,
        val month: Int = 0,
        val total: Int = 0,
        val lastUpdated: String = ""
    )

    data class RelatedSeries(
        val id: Int,
        val name: String,
        val count: Int,
        val items: List<Anime>
    )

    fun getHome(page: Int = 1, limit: Int = 12): List<Anime> =
        linkani.getHome(page, limit)

    fun search(query: String, limit: Int = 60): List<Anime> =
        linkani.search(query, limit)

    fun getSeasonType(tagId: Int, limit: Int = 20): List<Anime> =
        linkani.getSeasonType(tagId, limit)

    fun getScheduleForDay(day: String, limit: Int = 50): List<Anime> =
        linkani.getScheduleForDay(day, limit)

    fun getFilterTags(taxonomy: String): List<FilterTag> =
        linkani.getFilterTags(taxonomy).map { FilterTag(it.id, it.name, it.slug, it.count) }

    fun getFilteredAnime(
        page: Int = 1,
        limit: Int = 20,
        seasonTypeIds: List<Int> = emptyList(),
        genreIds: List<Int> = emptyList(),
        yearIds: List<Int> = emptyList()
    ): FilterResult {
        val result = linkani.getFilteredAnime(page, limit, seasonTypeIds, genreIds, yearIds)
        return FilterResult(result.items, result.page, result.totalPages, result.totalResults)
    }

    fun getSchedule(categoryTagId: Int, limit: Int = 50): List<Anime> =
        linkani.getSchedule(categoryTagId, limit)

    fun getAnime(postId: String): Anime? = linkani.getAnime(postId)

    /** linkani.tv 는 조회수 API 를 노출하지 않는다. 항상 null. */
    fun getViewStats(postId: String): ViewStats? = null

    /** linkani.tv 는 조회수 기록 API 를 노출하지 않는다. 항상 false. */
    fun recordView(postId: String): Boolean = false

    fun getRelatedSeries(seriesTagIds: List<Int>, currentPostId: String): List<RelatedSeries> =
        linkani.getRelatedSeries(seriesTagIds, currentPostId)
            .map { RelatedSeries(it.id, it.name, it.count, it.items) }

    fun getEpisodeServers(postId: String): List<EpisodeServer> =
        linkani.getEpisodeServers(postId).map { EpisodeServer(it.id, it.name, it.episodes) }

    fun getEpisodes(postId: String, serverId: Int = 1): List<Episode> =
        linkani.getEpisodes(postId, serverId)

    /**
     * 옛 apilink2.php 토큰(player 링크) 조회는 폐쇄되었다. 재생은 이제
     * watch 페이지(player_aaaa) 기반 [com.lilac.anime.network.LinkaniPlayerResolver]
     * 로 해결된다. 호환 호출처를 위해 빈 목록을 반환한다.
     */
    fun getPlayerLinks(episodeToken: String): List<PlayerLink> = emptyList()
}
