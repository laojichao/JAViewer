package io.github.javiewer.network.avmoo

import io.github.javiewer.JAViewer
import java.net.URLDecoder

/**
 * 站点地址工具，集中处理「数据源基础地址 + 站内路径」的拼接与反向解析。
 *
 * 应用内部仍以 URL 作为页面标识（收藏夹、Intent 参数都存 URL），
 * 但站点已改为前端渲染，URL 不再直接请求，而是解析出 ID 后调用 JSON 接口。
 */
object AvmooUrl {

    /** 站内语言节点，接口参数与页面路径共用 */
    const val LANG = "cn"

    /**
     * 当前数据源的基础地址（不带尾斜杠）。
     *
     * 每次调用实时读取，确保切换数据源后立即生效。
     */
    fun base(): String =
        (JAViewer.getDataSource().link ?: "https://avmoo.shop").trimEnd('/')

    /** 拼接站内绝对地址 */
    fun absolute(path: String): String = base() + path

    /**
     * 接口项目代号。
     *
     * 同一后端同时提供有码（`jav`）与无码（`javu`）两套数据，
     * 用不同的路径前缀区分；旧配置缺少该字段时按域名推断。
     */
    fun project(): String {
        val declared = JAViewer.getDataSource().project
        if (!declared.isNullOrEmpty()) return declared
        return if (base().contains("avsox")) "javu" else "jav"
    }

    /**
     * 接口基础地址（以斜杠结尾，供 Retrofit 拼接相对路径）。
     */
    fun apiBaseUrl(): String = base() + "/" + project() + "/"

    /** 影片详情地址 */
    fun movie(movieId: String): String = absolute("/cn/movies/$movieId")

    /** 类别影片列表地址 */
    fun genre(genreId: String): String = absolute("/cn/genres/$genreId")

    /** 女优作品列表地址 */
    fun actress(starId: String): String = absolute("/cn/actresses/$starId")

    /** 片商影片列表地址 */
    fun studio(studioId: String): String = absolute("/cn/studios/$studioId")

    /** 系列影片列表地址 */
    fun series(seriesId: String): String = absolute("/cn/series/$seriesId")

    /**
     * 从任意 URL 中截取指定标记之后的路径段。
     *
     * @param url 完整或相对地址
     * @param marker 标记片段，如 `/search/`
     * @return 标记之后的第一个路径段，不存在时返回 null
     */
    fun segmentAfter(url: String, marker: String): String? {
        val index = url.indexOf(marker)
        if (index < 0) return null
        return url.substring(index + marker.length)
            .substringBefore('/')
            .substringBefore('?')
            .takeIf { it.isNotEmpty() }
    }

    /**
     * 从影片详情地址中解析影片 ID。
     *
     * @param url 形如 `https://host/cn/movies/kbexwdj` 的地址
     * @return 影片 ID，解析失败时返回 null
     */
    fun movieId(url: String): String? = segmentAfter(url, "/movies/")

    /** 影片列表的来源类型，决定调用哪个接口与参数 */
    sealed interface ListTarget {
        /** 首页 */
        data object Home : ListTarget

        /** 最新发布 */
        data object Released : ListTarget

        /** 热门 */
        data object Popular : ListTarget

        /** 关键字搜索 */
        data class Search(val query: String) : ListTarget

        /** 按类别筛选 */
        data class Genre(val id: String) : ListTarget

        /** 按女优筛选 */
        data class Star(val id: String) : ListTarget

        /** 按片商筛选 */
        data class Studio(val id: String) : ListTarget

        /** 按系列筛选 */
        data class Series(val id: String) : ListTarget
    }

    /**
     * 解析影片列表地址对应的接口目标。
     *
     * 兼容旧收藏里保存的地址形式（带 `/page/N`、带查询串）。
     *
     * @param url 列表页地址
     * @return 对应的 [ListTarget]，无法识别时按首页处理
     */
    fun parseListTarget(url: String): ListTarget {
        segmentAfter(url, "/search/")?.let { raw ->
            return ListTarget.Search(URLDecoder.decode(raw, "UTF-8"))
        }
        segmentAfter(url, "/genres/")?.let { return ListTarget.Genre(it) }
        segmentAfter(url, "/actresses/")?.let { return ListTarget.Star(it) }
        segmentAfter(url, "/studios/")?.let { return ListTarget.Studio(it) }
        segmentAfter(url, "/series/")?.let { return ListTarget.Series(it) }
        if (url.contains("/released")) return ListTarget.Released
        if (url.contains("/popular")) return ListTarget.Popular
        return ListTarget.Home
    }
}
