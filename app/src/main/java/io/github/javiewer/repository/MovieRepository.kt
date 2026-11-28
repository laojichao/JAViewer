package io.github.javiewer.repository

import io.github.javiewer.adapter.item.Genre
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.adapter.item.MovieDetail
import io.github.javiewer.network.avmoo.AvmooApi
import io.github.javiewer.network.avmoo.AvmooMapper
import io.github.javiewer.network.avmoo.AvmooUrl
import io.github.javiewer.network.avmoo.callAvmoo
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * 影片数据仓库，封装站点 JSON 接口的调用与 DTO 映射。
 *
 * 站点已改为前端渲染，页面 HTML 不含影片数据，因此不再抓取 HTML，
 * 改为调用前端实际使用的 POST 接口（见 [AvmooApi]）。
 *
 * 所有方法均为挂起函数；使用 [Provider] 注入以确保每次请求
 * 都基于当前数据源地址创建接口实例。
 */
@Singleton
class MovieRepository @Inject constructor(
    private val apiProvider: Provider<AvmooApi>
) {
    private val api get() = apiProvider.get()

    private companion object {
        /** 影片列表每页条数，与站点前端保持一致 */
        const val PAGE_SIZE = 60
    }

    /**
     * 获取首页影片列表。
     *
     * @param page 页码，从 1 开始
     * @return 当前页的影片列表
     */
    suspend fun getMovies(page: Int): List<Movie> =
        AvmooMapper.toMovies(callAvmoo { api.getMovies(homeArgs(page)) })

    /**
     * 获取最新发布影片列表。
     *
     * @param page 页码
     * @return 当前页的影片列表
     */
    suspend fun getReleased(page: Int): List<Movie> =
        AvmooMapper.toMovies(callAvmoo { api.getFilterMovies(filterArgs("released", null, page)) })

    /**
     * 获取热门影片列表。
     *
     * @param page 页码
     * @return 当前页的影片列表
     */
    suspend fun getPopular(page: Int): List<Movie> =
        AvmooMapper.toMovies(callAvmoo { api.getFilterMovies(filterArgs("popular", null, page)) })

    /**
     * 按列表页地址加载影片。
     *
     * 地址只作为页面标识：解析出「搜索词 / 类别 ID / 女优 ID / 片商 ID」后
     * 调用对应接口，不再请求 HTML。无法识别的地址按首页处理。
     *
     * @param url 列表页地址
     * @param page 页码
     * @return 当前页的影片列表
     */
    suspend fun getMoviesFromUrl(url: String, page: Int): List<Movie> =
        when (val target = AvmooUrl.parseListTarget(url)) {
            is AvmooUrl.ListTarget.Home -> getMovies(page)
            is AvmooUrl.ListTarget.Released -> getReleased(page)
            is AvmooUrl.ListTarget.Popular -> getPopular(page)
            is AvmooUrl.ListTarget.Search -> AvmooMapper.toMovies(
                callAvmoo {
                    api.search(
                        listOf(
                            mapOf("search" to target.query, "lang" to AvmooUrl.LANG),
                            PAGE_SIZE,
                            page
                        )
                    )
                }
            )
            is AvmooUrl.ListTarget.Genre -> filter(page, "genre", target.id)
            is AvmooUrl.ListTarget.Star -> filter(page, "star", target.id)
            is AvmooUrl.ListTarget.Studio -> filter(page, "studio", target.id)
            is AvmooUrl.ListTarget.Series -> filter(page, "series", target.id)
        }

    /**
     * 获取影片详情。
     *
     * @param url 影片详情页地址
     * @return 解析后的详情
     * @throws IllegalArgumentException 地址中不含影片 ID 时抛出
     */
    suspend fun getMovieDetail(url: String): MovieDetail {
        val movieId = requireNotNull(AvmooUrl.movieId(url)) { "Invalid movie url: $url" }
        val dto = callAvmoo { api.getMovie(listOf(movieId, AvmooUrl.LANG)) }
        return AvmooMapper.toMovieDetail(dto)
    }

    /**
     * 获取所有类别，按分组返回。
     *
     * @return 以分组标题为键、类别列表为值的有序 Map
     */
    suspend fun getGenres(): LinkedHashMap<String, List<Genre>> {
        val payload = callAvmoo { api.getGenres(listOf(AvmooUrl.LANG)) }
        return AvmooMapper.toGenreGroups(payload, AvmooUrl.project())
    }

    /** 按筛选类型加载影片 */
    private suspend fun filter(page: Int, type: String, id: String): List<Movie> =
        AvmooMapper.toMovies(callAvmoo { api.getFilterMovies(filterArgs(type, id, page)) })

    /** 首页接口参数 */
    private fun homeArgs(page: Int): List<Any?> =
        listOf(mapOf("lang" to AvmooUrl.LANG), PAGE_SIZE, page)

    /** 筛选接口参数，顺序由站点前端固定，不可调整 */
    private fun filterArgs(type: String, id: String?, page: Int): List<Any?> =
        listOf(type, id, AvmooUrl.LANG, PAGE_SIZE, page)
}
