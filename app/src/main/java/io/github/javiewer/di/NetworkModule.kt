package io.github.javiewer.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.javiewer.JAViewer
import io.github.javiewer.network.avmoo.AvmooApi
import io.github.javiewer.network.avmoo.AvmooUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

/**
 * Hilt 网络依赖模块，提供 [OkHttpClient] 与站点 JSON 接口 [AvmooApi]。
 *
 * AvmooApi 基于当前数据源的地址创建，数据源切换后需要新实例，
 * 因此不标注 [Singleton]，调用方通过 `Provider<AvmooApi>` 按需获取。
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
     * 导致同一站点在不同 API 之间丢失会话
     * （典型表现：验证码通过后换页仍被要求重新验证）。
     *
     * 该实例已包含：超时配置、User-Agent、域名重写拦截器（读取
     * [JAViewer.hostReplacements]）与按 host 存储的 Cookie 管理。
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = JAViewer.httpClient

    /**
     * 提供 [AvmooApi] Retrofit 实例。
     *
     * 每次注入时基于当前数据源地址创建，确保切换数据源后请求发往正确站点。
     */
    @Provides
    fun provideAvmooApi(okHttpClient: OkHttpClient): AvmooApi {
        return Retrofit.Builder()
            .baseUrl(AvmooUrl.base() + "/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AvmooApi::class.java)
    }
}
