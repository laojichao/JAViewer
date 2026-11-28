package io.github.javiewer.repository

import android.util.Log
import io.github.javiewer.JAViewer
import io.github.javiewer.adapter.item.DataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.URI
import java.net.URISyntaxException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 数据源仓库，管理可用数据源列表和域名重写映射。
 *
 * 从远程 `properties.json` 加载数据源后，自动提取各数据源的历史域名（[DataSource.legacies]），
 * 生成域名重写映射表供 OkHttp 拦截器使用，确保旧域名请求能正确转发到当前域名。
 *
 * **同步职责**：本类是数据源的唯一真相源。[setDataSources] 会将结果同时写入
 * 响应式状态（供新代码观察）与 [JAViewer.DATA_SOURCES] / [JAViewer.hostReplacements]
 * 静态字段（供网络层拦截器与旧代码读取），调用方无需再手动搬运。
 *
 * @property dataSources 可用数据源列表的响应式数据流
 */
@Singleton
class DataSourceRepository @Inject constructor() {

    private val _dataSources = MutableStateFlow<List<DataSource>>(emptyList())
    val dataSources: StateFlow<List<DataSource>> = _dataSources

    /**
     * 设置数据源列表并自动构建域名重写映射。
     *
     * 数据源可来自远程配置（不可信输入），此处做合法性校验：
     * 仅接受 `http`/`https` 协议且 host 非空的条目，拒绝 `file://` 等协议，
     * 防止被污染的配置把应用流量引向本地文件或任意协议处理程序。
     *
     * @param sources 从远程配置加载的数据源列表
     */
    fun setDataSources(sources: List<DataSource>) {
        val accepted = sources.filter { source -> isValidLink(source.link) }
        _dataSources.value = accepted
        val replacements = mutableMapOf<String, String>()
        val fallbacks = mutableMapOf<String, String>()
        for (source in accepted) {
            val link = source.link ?: continue
            // isValidLink 已校验过格式，此处的解析异常只来自竞态输入，忽略该条即可
            val host = try {
                URI(link).host ?: continue
            } catch (_: URISyntaxException) {
                continue
            }
            source.legacies?.forEach { legacy ->
                // legacies 中可能带有协议前缀或路径，统一归一化为纯 host，
                // 否则映射表 key 与实际请求的 url.host 永远不匹配。
                val legacyHost = try {
                    URI(legacy).host ?: legacy
                } catch (_: URISyntaxException) {
                    legacy
                }
                if (legacyHost.isNotEmpty() && legacyHost != host) {
                    replacements[legacyHost] = host
                }
            }
            // 主域名被阻断时改用镜像域名重试
            source.mirrors?.forEach { mirror ->
                val mirrorHost = try {
                    URI(mirror).host ?: mirror
                } catch (_: URISyntaxException) {
                    mirror
                }
                if (mirrorHost.isNotEmpty() && mirrorHost != host) {
                    fallbacks[host] = mirrorHost
                }
            }
        }

        // 同步到全局静态字段：
        // - hostReplacements 由 [io.github.javiewer.JAViewer.httpClient] 的拦截器读取
        // - DATA_SOURCES 由旧代码与 [io.github.javiewer.repository.ConfigRepository] 读取
        // 在此处统一同步，确保「设置数据源」与「域名重写生效」原子发生。
        JAViewer.hostReplacements.clear()
        JAViewer.hostReplacements.putAll(replacements)

        JAViewer.hostFallbacks.clear()
        JAViewer.hostFallbacks.putAll(fallbacks)

        JAViewer.DATA_SOURCES.clear()
        JAViewer.DATA_SOURCES.addAll(accepted)
    }

    /** 获取当前数据源列表 */
    fun getDataSources(): List<DataSource> = _dataSources.value

    /**
     * 校验数据源链接是否合法。
     *
     * @param link 待校验的链接
     * @return true 表示可安全用作请求基础地址
     */
    private fun isValidLink(link: String?): Boolean {
        if (link.isNullOrBlank()) return false
        val uri = try {
            URI(link)
        } catch (_: URISyntaxException) {
            Log.w(TAG, "Rejected data source with malformed link: $link")
            return false
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        val valid = (scheme == "https" || scheme == "http") && !host.isNullOrEmpty()
        if (!valid) {
            Log.w(TAG, "Rejected data source with unsupported scheme/host: $link")
        }
        return valid
    }

    private companion object {
        private const val TAG = "DataSourceRepository"
    }
}
