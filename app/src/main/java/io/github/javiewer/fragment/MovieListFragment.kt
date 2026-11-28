package io.github.javiewer.fragment

import android.os.Bundle
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.repository.MovieRepository
import javax.inject.Inject

/**
 * 通用影片列表 Fragment，根据传入的列表页地址加载影片。
 *
 * 地址仅作为页面标识（搜索词 / 类别 / 女优 / 片商 / 系列），
 * 实际数据由 [MovieRepository] 解析出参数后调用对应接口获取。
 * 通过 `arguments` 的 [ARG_LINK] 字段传入目标地址。
 */
@AndroidEntryPoint
class MovieListFragment : MovieFragment() {

    @Inject lateinit var movieRepository: MovieRepository

    private var link: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = arguments?.getString(ARG_LINK).orEmpty()
        if (link.isEmpty()) {
            Log.e(TAG, "Missing required argument '$ARG_LINK'")
        }
    }

    override suspend fun loadData(page: Int): List<Movie>? {
        if (link.isEmpty()) return null
        return movieRepository.getMoviesFromUrl(link, page)
    }

    companion object {
        private const val TAG = "MovieListFragment"

        /** 影片列表页地址的参数键 */
        const val ARG_LINK = "link"
    }
}
