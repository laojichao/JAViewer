package io.github.javiewer.network.avmoo

import com.google.gson.annotations.SerializedName

/**
 * 站点 JSON 接口的统一响应包装。
 *
 * 服务端始终返回 `{"code":200,"data":...}`，失败时 `code` 为 4xx
 * 并通过 [message] 给出原因。
 *
 * @property code 业务状态码，200 表示成功
 * @property data 业务数据，失败时为 null
 * @property message 失败原因
 */
data class AvmooResponse<T>(
    @SerializedName("code") val code: Int = 0,
    @SerializedName("data") val data: T? = null,
    @SerializedName("message") val message: String? = null
) {
    /** 是否为成功响应 */
    val isSuccess: Boolean get() = code == 200
}

/**
 * 影片数据，列表与详情接口共用。
 *
 * 列表接口只返回基础字段；详情接口额外返回 [studio]、[label]、[series]、
 * [director]、[genre]、[star] 等关联对象。
 *
 * @property movieId 影片短 ID，用于拼接详情页地址
 * @property movieFanHao 影片番号（如 `SSIS-960`）
 * @property title 按当前语言本地化后的标题
 * @property releaseDate 发行日期（`yyyy-MM-dd`）
 * @property length 时长（分钟）
 * @property posterSmall 小封面
 * @property posterLarge 大封面
 * @property sampleSmall 小截图列表
 * @property sampleLarge 大截图列表
 */
data class MovieDto(
    @SerializedName("movieId") val movieId: String = "",
    @SerializedName("movieFanHao") val movieFanHao: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("releaseDate") val releaseDate: String = "",
    @SerializedName("length") val length: Int = 0,
    @SerializedName("posterSmall") val posterSmall: String = "",
    @SerializedName("posterLarge") val posterLarge: String = "",
    @SerializedName("sampleSmall") val sampleSmall: List<String> = emptyList(),
    @SerializedName("sampleLarge") val sampleLarge: List<String> = emptyList(),
    @SerializedName("studio") val studio: StudioDto? = null,
    @SerializedName("label") val label: LabelDto? = null,
    @SerializedName("series") val series: SeriesDto? = null,
    @SerializedName("director") val director: DirectorDto? = null,
    @SerializedName("genre") val genre: List<GenreDto> = emptyList(),
    @SerializedName("star") val star: List<StarDto> = emptyList()
)

/** 女优数据，列表与详情接口共用。 */
data class StarDto(
    @SerializedName("starId") val starId: String = "",
    @SerializedName("starName") val starName: String = "",
    @SerializedName("avatarUrl") val avatarUrl: String = "",
    @SerializedName("movieCount") val movieCount: Int = 0
)

/** 类别数据。 */
data class GenreDto(
    @SerializedName("genreId") val genreId: String = "",
    @SerializedName("genreName") val genreName: String = "",
    /** 所属分组编号，接口按项目使用不同编号体系 */
    @SerializedName("type") val type: Int = -1
)

/** 片商数据。 */
data class StudioDto(
    @SerializedName("studioId") val studioId: String = "",
    @SerializedName("studioName") val studioName: String = ""
)

/** 厂牌数据。 */
data class LabelDto(
    @SerializedName("labelId") val labelId: String = "",
    @SerializedName("labelName") val labelName: String = ""
)

/** 系列数据。 */
data class SeriesDto(
    @SerializedName("seriesId") val seriesId: String = "",
    @SerializedName("seriesName") val seriesName: String = ""
)

/** 导演数据。 */
data class DirectorDto(
    @SerializedName("directorId") val directorId: String = "",
    @SerializedName("directorName") val directorName: String = ""
)
