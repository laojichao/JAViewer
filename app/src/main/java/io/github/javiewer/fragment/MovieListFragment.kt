package io.github.javiewer.fragment

import android.os.Bundle
import android.util.Log
import io.github.javiewer.JAViewer
import okhttp3.ResponseBody

/**
 * 通用影片列表 Fragment，根据传入的 URL 加载影片数据。
 *
 * 用于搜索结果、类别影片列表、女优作品列表等场景。
 * 通过 `arguments` 的 [ARG_LINK] 字段传入目标 URL。
 */
class MovieListFragment : MovieFragment() {

    private var link: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = arguments?.getString(ARG_LINK).orEmpty()
        if (link.isEmpty()) {
            Log.e(TAG, "Missing required argument '$ARG_LINK'")
        }
    }

    override suspend fun loadData(page: Int): ResponseBody? {
        if (link.isEmpty()) return null
        // link 可能已带查询串（如搜索页），此时应使用 & 拼接分页参数
        val separator = if (link.contains("?")) "&" else "/page/"
        val url = if (separator == "&") "$link${separator}page=$page" else "$link$separator$page"
        return JAViewer.SERVICE?.get(url)
    }

    companion object {
        private const val TAG = "MovieListFragment"

        /** 影片列表页 URL 的参数键 */
        const val ARG_LINK = "link"
    }
}
