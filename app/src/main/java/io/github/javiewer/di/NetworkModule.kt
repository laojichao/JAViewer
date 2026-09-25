package io.github.javiewer.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.javiewer.JAViewer
import io.github.javiewer.network.BasicService
import okhttp3.OkHttpClient
import javax.inject.Singleton

/**
 * Hilt 网络依赖模块，提供 [OkHttpClient] 和 [BasicService]。
 *
 * BasicService 基于当前数据源的 URL 创建，数据源切换后需重建。
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * 提供全局共享的 [OkHttpClient]。
     *
     * 直接复用 [JAViewer.httpClient]，而非新建实例。原因：
     * 各站点 Retrofit 单例（[io.github.javiewer.network.BTSO] 等）使用的是
     * `JAViewer.httpClient`，若此处另建实例，两者将拥有**独立的连接池与 CookieJar**，
     * 导致同一站点在旧版 API 与 Hilt 注入的 [BasicService] 之间丢失会话
     * （典型表现：验证码通过后换页仍被要求重新验证）。
     *
     * 该实例已包含：超时配置、User-Agent、域名重写拦截器（读取
     * [JAViewer.hostReplacements]）与按 host 存储的 Cookie 管理。
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = JAViewer.httpClient

    /**
     * 提供 [BasicService] Retrofit 实例。
     * 每次注入时基于当前数据源 URL 创建新实例，确保数据源切换后 URL 正确。
     * 不使用 @Singleton，因为数据源 URL 可能在运行时变更。
     */
    @Provides
    fun provideBasicService(okHttpClient: OkHttpClient): BasicService {
        val link = JAViewer.getDataSource().link ?: "https://avos.pw"
        return retrofit2.Retrofit.Builder()
            .baseUrl(link)
            .client(okHttpClient)
            .build()
            .create(BasicService::class.java)
    }
}
