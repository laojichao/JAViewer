package io.github.javiewer.network.provider

import android.util.Log
import io.github.javiewer.adapter.item.DownloadLink
import io.github.javiewer.adapter.item.MagnetLink
import io.github.javiewer.network.BH
import okhttp3.ResponseBody
import org.jsoup.Jsoup

/**
 * BH 种子搜索站点的下载链接提供者实现。
 *
 * 仅支持第一页搜索。磁力链接直接从搜索结果的 `<a>` 标签 href 中提取，
 * 无需额外请求详情页。
 */
class BHLinkProvider : DownloadLinkProvider() {

    private companion object {
        private const val TAG = "BHLinkProvider"
    }

    override suspend fun search(keyword: String, page: Int): ResponseBody? {
        return if (page == 1) BH.INSTANCE.searchByQuery(keyword) else null
    }

    override fun parseDownloadLinks(htmlContent: String): List<DownloadLink> {
        val links = mutableListOf<DownloadLink>()
        val rows = Jsoup.parse(htmlContent).getElementsByClass("layui-colla-item fly-box")
        for (row in rows) {
            try {
                val a = row.getElementsByClass("layui-colla-item").first()
                    ?.getElementsByTag("a")?.first() ?: continue
                val magnet = a.attr("href")
                // 使用 getOrNull 而非 get(index)：Jsoup 的 Elements.get 越界时抛
                // IndexOutOfBoundsException，会导致整条记录被丢弃。
                val paragraphs = row
                    .getElementsByClass("layui-colla-content layui-show").first()
                    ?.getElementsByTag("p")
                links.add(
                    DownloadLink.create(
                        getTitle(row),
                        paragraphs?.getOrNull(3)?.text() ?: "",
                        paragraphs?.getOrNull(2)?.text() ?: "",
                        null,
                        magnet
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse download link", e)
            }
        }
        return links
    }

    override suspend fun get(url: String): ResponseBody? = null

    override fun parseMagnetLink(htmlContent: String): MagnetLink? = null

    /** 从元素中提取标题，优先使用 font 标签，回退到 h2 标签 */
    private fun getTitle(e: org.jsoup.nodes.Element): String {
        val font = e.getElementsByClass("layui-colla-title search-colla-title").first()?.getElementsByTag("font")?.text()
        if (!font.isNullOrEmpty()) return font
        val h2 = e.getElementsByTag("h2").first()?.text() ?: return ""
        val spaceIdx = h2.indexOf(" ")
        return if (spaceIdx >= 0) h2.substring(spaceIdx + 1) else h2
    }
}
