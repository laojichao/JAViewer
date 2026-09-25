package io.github.javiewer.repository

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.javiewer.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 远程配置仓库，负责从 GitHub 获取 `properties.json` 配置文件。
 *
 * 加载策略：先尝试从 GitHub 远程获取最新配置，失败时回退到本地 assets 中的备份。
 * 配置内容包括最新版本号、更新日志和可用数据源列表。
 *
 * **信任边界**：远程 `properties.json` 可完全决定应用的数据源列表，
 * 即所有流量的去向。因此 [REMOTE_PROPERTIES_URL] 必须指向本应用可控的仓库。
 * 即使远程地址失效（404/网络失败），[fetchProperties] 也会回退到 assets
 * 内置配置，不会导致功能不可用，故指向可控仓库是安全且可恢复的。
 *
 * @property context 应用上下文，用于访问 assets 资源
 * @property httpClient OkHttp 客户端，用于发起网络请求
 */
@Singleton
class PropertiesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val gson: Gson
) {
    /**
     * 获取远程配置，远程失败时回退到本地配置。
     *
     * @return 解析后的 [Properties] 实例，获取失败时返回 null
     */
    suspend fun fetchProperties(): Properties? {
        return withContext(Dispatchers.IO) {
            fetchRemoteProperties() ?: fetchLocalProperties()
        }
    }

    /** 从 GitHub 远程获取配置 */
    private fun fetchRemoteProperties(): Properties? {
        return try {
            val request = Request.Builder()
                .url("$REMOTE_PROPERTIES_URL?t=${System.currentTimeMillis() / 1000}")
                .build()
            val response = httpClient.newCall(request).execute()
            response.use {
                if (it.isSuccessful) {
                    val body = it.body?.string() ?: return null
                    gson.fromJson(body, Properties::class.java)
                } else {
                    Log.w(TAG, "Remote properties request failed: HTTP ${it.code}")
                    null
                }
            }
        } catch (e: Exception) {
            // 网络不可用属预期情况（回退到本地配置），但需保留日志便于排查
            Log.w(TAG, "Failed to fetch remote properties: ${e.message}")
            null
        }
    }

    /** 从本地 assets 获取备份配置 */
    private fun fetchLocalProperties(): Properties? {
        return try {
            val json = context.assets.open("properties.json").bufferedReader().use { it.readText() }
            gson.fromJson(json, Properties::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read bundled properties.json", e)
            null
        }
    }

    private companion object {
        private const val TAG = "PropertiesRepository"

        /**
         * 远程配置地址。必须指向**本应用可控**的仓库。
         *
         * 指向本仓库（laojichao/JAViewer）的当前分支，其内容与 assets
         * 内置配置一致；修改该文件即可在不发版的情况下推送新数据源。
         * 不可指向无关 fork：此前指向 ipcjs/JAViewer，其配置会在每次
         * 启动时覆盖本应用的本地数据源，构成供应链风险。
         */
        private const val REMOTE_PROPERTIES_URL =
            "https://raw.githubusercontent.com/laojichao/JAViewer/fuck/app/src/main/assets/properties.json"
    }
}
