package io.github.javiewer.repository

import io.github.javiewer.adapter.item.Actress
import io.github.javiewer.network.avmoo.AvmooApi
import io.github.javiewer.network.avmoo.AvmooMapper
import io.github.javiewer.network.avmoo.AvmooUrl
import io.github.javiewer.network.avmoo.callAvmoo
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * 女优数据仓库，封装站点女优列表接口。
 *
 * 使用 [Provider] 注入以确保每次请求基于当前数据源地址。
 */
@Singleton
class ActressRepository @Inject constructor(
    private val apiProvider: Provider<AvmooApi>
) {
    private val api get() = apiProvider.get()

    private companion object {
        /** 女优列表每页条数 */
        const val PAGE_SIZE = 50
    }

    /**
     * 获取女优列表。
     *
     * @param page 页码，从 1 开始
     * @return 当前页的女优列表
     */
    suspend fun getActresses(page: Int): List<Actress> {
        val args = listOf(
            mapOf("lang" to AvmooUrl.LANG, "actresses" to true),
            PAGE_SIZE,
            page
        )
        return AvmooMapper.toActresses(callAvmoo { api.getStars(args) })
    }
}
