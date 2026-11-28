package io.github.javiewer.network.avmoo

import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

/**
 * 站点 JSON 接口（SPA 前端实际调用的接口）。
 *
 * 站点自 2026 年起改为前端渲染，页面 HTML 不再包含影片数据，
 * 因此列表/详情全部通过此处的 POST 接口获取。
 *
 * **参数约定**：接口使用位置参数数组而非具名对象，例如
 * `[{"lang":"cn"}, 60, 1]` 表示「语言 cn、每页 60 条、第 1 页」。
 * 参数顺序由站点前端固定，调整顺序会导致 400。
 *
 * **响应约定**：统一为 [AvmooResponse]，`code` 为 200 时 [AvmooResponse.data] 有效。
 */
interface AvmooApi {

    /**
     * 首页影片列表。
     *
     * 参数：`[{"lang":语言}, 每页条数, 页码]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/getMovies")
    suspend fun getMovies(@Body args: Any): AvmooResponse<List<MovieDto>>

    /**
     * 筛选影片列表（已发布/热门/类别/女优/片商/系列）。
     *
     * 参数：`[筛选类型, 筛选 ID 或 null, 语言, 每页条数, 页码]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/getFilterMovies")
    suspend fun getFilterMovies(@Body args: Any): AvmooResponse<List<MovieDto>>

    /**
     * 关键字搜索。
     *
     * 参数：`[{"search":关键词,"lang":语言}, 每页条数, 页码]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/search")
    suspend fun search(@Body args: Any): AvmooResponse<List<MovieDto>>

    /**
     * 影片详情。
     *
     * 参数：`[影片 ID, 语言]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/getMovie")
    suspend fun getMovie(@Body args: Any): AvmooResponse<MovieDto>

    /**
     * 女优列表。
     *
     * 参数：`[{"lang":语言,"actresses":true}, 每页条数, 页码]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/getStars")
    suspend fun getStars(@Body args: Any): AvmooResponse<List<StarDto>>

    /**
     * 全部类别，按分组返回（分组键为站点内部的 type 编号）。
     *
     * 参数：`[语言]`
     */
    @Headers("Content-Type: application/json", "Accept: application/json", "X-Requested-With: XMLHttpRequest")
    @POST("jav/data/api/getGenres")
    suspend fun getGenres(@Body args: Any): AvmooResponse<Map<String, List<GenreDto>>>

}