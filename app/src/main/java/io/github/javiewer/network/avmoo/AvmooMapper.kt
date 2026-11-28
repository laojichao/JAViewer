package io.github.javiewer.network.avmoo

import com.google.gson.JsonElement
import io.github.javiewer.adapter.item.Actress
import io.github.javiewer.adapter.item.Genre
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.adapter.item.MovieDetail
import io.github.javiewer.adapter.item.Screenshot

/**
 * 接口 DTO 到领域模型的映射。
 *
 * 所有站内链接在这里统一生成为绝对地址（基于当前数据源），
 * 这样收藏夹、Intent 参数无需了解接口细节。
 */
object AvmooMapper {

    /**
     * 列表项转换。
     *
     * @param dto 接口返回的影片数据
     * @return 影片模型，[Movie.hot] 恒为 false（接口不提供热门标记）
     */
    fun toMovie(dto: MovieDto): Movie = Movie(
        title = dto.title,
        code = dto.movieFanHao,
        coverUrl = dto.posterSmall.ifEmpty { dto.posterLarge },
        date = dto.releaseDate,
        hot = false,
        link = AvmooUrl.movie(dto.movieId)
    )

    /** 批量转换列表项 */
    fun toMovies(list: List<MovieDto>?): List<Movie> =
        list.orEmpty().filter { it.movieId.isNotEmpty() }.map(::toMovie)

    /**
     * 女优转换。
     *
     * @param dto 接口返回的女优数据
     * @return 女优模型，详情链接指向其作品列表
     */
    fun toActress(dto: StarDto): Actress = Actress.create(
        dto.starName,
        dto.avatarUrl,
        AvmooUrl.actress(dto.starId)
    )

    /** 批量转换女优列表 */
    fun toActresses(list: List<StarDto>?): List<Actress> =
        list.orEmpty().filter { it.starId.isNotEmpty() }.map(::toActress)

    /** 类别转换 */
    fun toGenre(dto: GenreDto): Genre = Genre.create(dto.genreName, AvmooUrl.genre(dto.genreId))

    /**
     * 有码站（jav）的分组编号到中文分组名。
     *
     * 编号与站点类别页的标签顺序一致，站点新增分组时回退为「类别 + 编号」。
     */
    private val JAV_GROUP_NAMES = mapOf(
        -1 to "主题",
        0 to "角色",
        1 to "服装",
        2 to "身体",
        3 to "性行为",
        4 to "玩法",
        5 to "类别",
        6 to "其他",
        7 to "其他"
    )

    /** 无码站（javu）的分组编号到中文分组名，与有码站是两套独立的分类体系 */
    private val JAVU_GROUP_NAMES = mapOf(
        0 to "情节主题",
        1 to "身份关系",
        2 to "服装造型",
        3 to "体型外貌",
        4 to "性行为",
        5 to "特殊玩法",
        6 to "作品属性",
        7 to "场景地点"
    )

    /**
     * 类别分组转换。
     *
     * 两个项目的返回结构不同，必须分别解析：
     * - 有码站返回对象 `{"-1":[...],"0":[...]}`，键是分组编号；
     * - 无码站返回数组 `[[...],[...]]`，按顺序分组，分组编号在条目内。
     *
     * 分组名重复时（有码站有两个「其他」分组）追加序号，
     * 避免 Map 键冲突导致整组类别丢失。
     *
     * @param payload 接口返回的原始 JSON
     * @param project 项目代号，决定分组名对照表
     * @return 以中文分组名为键的有序 Map
     */
    fun toGenreGroups(payload: JsonElement?, project: String): LinkedHashMap<String, List<Genre>> {
        val names = if (project == "javu") JAVU_GROUP_NAMES else JAV_GROUP_NAMES
        val groups = mutableListOf<Pair<Int, List<GenreDto>>>()
        when {
            payload == null || payload.isJsonNull -> Unit
            payload.isJsonObject -> {
                for ((key, value) in payload.asJsonObject.entrySet()) {
                    groups.add((key.toIntOrNull() ?: -100) to parseGenres(value))
                }
            }
            payload.isJsonArray -> {
                for (element in payload.asJsonArray) {
                    val list = parseGenres(element)
                    if (list.isNotEmpty()) groups.add(list.first().type to list)
                }
            }
        }

        val result = linkedMapOf<String, List<Genre>>()
        for ((type, list) in groups) {
            if (list.isEmpty()) continue
            val title = names[type] ?: "类别$type"
            val key = if (result.containsKey(title)) "$title(2)" else title
            result[key] = list.filter { it.genreId.isNotEmpty() }.map(::toGenre)
        }
        return result
    }

    /** 解析一个分组内的类别数组 */
    private fun parseGenres(element: JsonElement?): List<GenreDto> {
        if (element == null || !element.isJsonArray) return emptyList()
        return element.asJsonArray.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val id = obj.get("genreId")?.takeUnless { it.isJsonNull }?.asString
            if (id.isNullOrEmpty()) return@mapNotNull null
            val name = obj.get("genreName")?.takeUnless { it.isJsonNull }?.asString.orEmpty()
            val type = obj.get("type")?.takeUnless { it.isJsonNull }?.asInt ?: -1
            GenreDto(genreId = id, genreName = name, type = type)
        }
    }

    /**
     * 详情转换。
     *
     * 头部信息按站点详情页顺序生成：番号、发行日期、时长、发行商、系列、
     * 制作商、导演。片商与系列支持跳转到筛选列表，其余为纯文本。
     *
     * @param dto 详情接口返回的数据
     * @return 详情模型
     */
    fun toMovieDetail(dto: MovieDto): MovieDetail {
        val headers = mutableListOf<MovieDetail.Header>()

        if (dto.movieFanHao.isNotEmpty()) {
            headers.add(MovieDetail.Header.create("番号", dto.movieFanHao, null))
        }
        if (dto.releaseDate.isNotEmpty()) {
            headers.add(MovieDetail.Header.create("发行日期", dto.releaseDate, null))
        }
        if (dto.length > 0) {
            headers.add(MovieDetail.Header.create("时长", "${dto.length} 分钟", null))
        }
        dto.studio?.takeIf { it.studioId.isNotEmpty() }?.let {
            headers.add(
                MovieDetail.Header.create("发行商", it.studioName, AvmooUrl.studio(it.studioId))
            )
        }
        dto.series?.takeIf { it.seriesId.isNotEmpty() }?.let {
            headers.add(
                MovieDetail.Header.create("系列", it.seriesName, AvmooUrl.series(it.seriesId))
            )
        }
        dto.label?.takeIf { it.labelName.isNotEmpty() }?.let {
            headers.add(MovieDetail.Header.create("制作商", it.labelName, null))
        }
        dto.director?.takeIf { it.directorName.isNotEmpty() }?.let {
            headers.add(MovieDetail.Header.create("导演", it.directorName, null))
        }

        val screenshots = dto.sampleLarge.mapIndexed { index, large ->
            val thumbnail = dto.sampleSmall.getOrNull(index) ?: large
            Screenshot.create(thumbnail, large)
        }.ifEmpty {
            dto.sampleSmall.map { Screenshot.create(it, it) }
        }

        return MovieDetail(
            title = dto.title,
            coverUrl = dto.posterLarge.ifEmpty { dto.posterSmall },
            headers = headers,
            screenshots = screenshots,
            genres = dto.genre.filter { it.genreId.isNotEmpty() }.map(::toGenre),
            actresses = dto.star.filter { it.starId.isNotEmpty() }.map(::toActress)
        )
    }
}