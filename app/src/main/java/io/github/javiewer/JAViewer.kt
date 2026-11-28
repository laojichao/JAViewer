package io.github.javiewer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import io.github.javiewer.adapter.item.DataSource
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * 应用入口类，使用 Hilt 依赖注入框架。
 *
 * 包含全局静态状态和工具方法。部分静态字段（[SERVICE]、[CONFIGURATIONS]、[DATA_SOURCES]）
 * 正在被 Hilt 依赖注入逐步替代，目前仍作为旧代码的兼容层保留。
 *
 * **重要**：新代码应通过 Hilt 注入依赖，而非直接访问此伴生对象的静态字段。
 */
@HiltAndroidApp
class JAViewer : Application() {

    override fun onCreate() {
        super.onCreate()
    }

    companion object {
        private const val TAG = "JAViewer"

        private val webkit: String
        private val chrome: String

        init {
            val ts1 = System.currentTimeMillis()
            val ts2 = System.nanoTime()
            webkit = "${(ts1 % 550)}.${(ts2 % 99)}"
            chrome = "${(ts2 % 4000)}.${(ts1 % 999)}"
        }

        /** 动态生成的 User-Agent 字符串，模拟 Chrome 浏览器 */
        @JvmField
        val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/$webkit (KHTML, like Gecko) Chrome/89.0.$chrome Safari/$webkit"

        /** 可用数据源列表，由 [io.github.javiewer.repository.DataSourceRepository] 管理。
         *  使用 synchronizedList 保证线程安全。 */
        @JvmField
        val DATA_SOURCES: MutableList<DataSource> = java.util.Collections.synchronizedList(mutableListOf<DataSource>())

        /** 旧版用户配置对象，由 Hilt [io.github.javiewer.di.AppModule] 提供 */
        @JvmField
        @Volatile
        var CONFIGURATIONS: Configurations? = null

        /** 域名重写映射表（旧域名 -> 当前域名），由 [io.github.javiewer.repository.DataSourceRepository] 管理 */
        @JvmField
        val hostReplacements: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()

        /**
         * 镜像映射表（主域名 -> 备用域名），由 [io.github.javiewer.repository.DataSourceRepository] 管理。
         *
         * 主域名在部分网络下会被阻断（SNI 过滤导致 TLS 握手被重置），
         * 此时用同一后端的另一个入口域名重试一次。
         */
        @JvmField
        val hostFallbacks: MutableMap<String, String> = java.util.concurrent.ConcurrentHashMap()

        /**
         * 按 host 存储的内存 Cookie 管理器。
         *
         * 按 host（而非完整 URL）存储，否则同域不同路径/查询串的请求读不到 Cookie，
         * 站点会话（验证码、防盗链）会失效。
         */
        private val cookieStore =
            java.util.concurrent.ConcurrentHashMap<String, MutableList<okhttp3.Cookie>>()

        private val sharedCookieJar = object : okhttp3.CookieJar {
            override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                val host = url.host
                synchronized(cookieStore) {
                    val existing = cookieStore.getOrPut(host) { mutableListOf() }
                    for (cookie in cookies) {
                        existing.removeAll { it.name == cookie.name && it.path == cookie.path }
                        existing.add(cookie)
                    }
                }
            }

            override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> {
                val now = System.currentTimeMillis()
                synchronized(cookieStore) {
                    val cookies = cookieStore[url.host] ?: return emptyList()
                    cookies.removeAll { it.expiresAt < now }
                    return cookies.filter { it.matches(url) }
                }
            }
        }

        /**
         * 全局共享的 OkHttpClient，配置了超时、User-Agent、域名重写与 Cookie 管理。
         *
         * 这是应用内**唯一**的客户端实例：各站点 Retrofit 单例与 Hilt 路径
         * （[io.github.javiewer.di.NetworkModule]）共用它，
         * 确保连接池与 Cookie 全局一致，避免同一站点在两套 API 间丢失会话。
         *
         * 域名重写读取 [hostReplacements]，将旧域名请求转发到当前域名；
         * 连接失败时按 [hostFallbacks] 换用镜像域名重试一次。
         */
        @JvmField
        val httpClient: okhttp3.OkHttpClient = okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .addInterceptor(okhttp3.Interceptor { chain ->
                val original = chain.request()
                val replacement = hostReplacements[original.url.host]
                val url = if (replacement != null) {
                    original.url.newBuilder().host(replacement).build()
                } else {
                    original.url
                }
                val request = original.newBuilder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                try {
                    chain.proceed(request)
                } catch (e: java.io.IOException) {
                    // 主域名可能被中间设备阻断（TLS 握手即被重置），
                    // 换用同一后端的镜像域名重试一次；无镜像时原样抛出
                    val fallback = hostFallbacks[url.host] ?: throw e
                    val mirrorUrl = url.newBuilder().host(fallback).build()
                    chain.proceed(request.newBuilder().url(mirrorUrl).build())
                }
            })
            .cookieJar(sharedCookieJar)
            .build()

        /**
         * 全局数据源快照，由 [io.github.javiewer.repository.ConfigRepository] 在
         * 写入 DataStore 的同时同步到此处。
         *
         * 迁移后 DataStore 是数据源的唯一持久化真相，但静态路径
         * （[onDataSourceChanged]、[io.github.javiewer.di.NetworkModule]）运行在
         * 无协程上下文的场景，无法阻塞读取 DataStore。若不同步，
         * JSON 中的旧值会让这些路径指向已废弃的域名。
         */
        @JvmField
        @Volatile
        var currentDataSource: DataSource? = null

        /**
         * 获取当前数据源快照，未同步时回退到旧版 JSON 配置，默认 [DataSource.AVMO]。
         *
         * @return 当前数据源
         */
        @JvmStatic
        fun getDataSource(): DataSource = currentDataSource ?: CONFIGURATIONS?.getDataSource() ?: DataSource.AVMO

        /**
         * 数据源代次。
         *
         * 数据源变更时自增。列表类 Fragment 用它判断
         * 「已缓存的数据是否仍属于当前数据源」：
         * 若不一致，必须丢弃缓存并重新加载，否则切换数据源后
         * 用户看到的仍是旧站点的内容。
         */
        @JvmField
        val dataSourceGeneration = java.util.concurrent.atomic.AtomicLong(0)

        /**
         * 数据源变更后的通知入口。
         *
         * 接口客户端按请求实时创建（见 [io.github.javiewer.di.NetworkModule]），
         * 这里只需推进代次，让列表类 Fragment 丢弃属于旧数据源的缓存。
         */
        @JvmStatic
        fun onDataSourceChanged() {
            Log.d(TAG, "onDataSourceChanged: ${getDataSource().link}")
            dataSourceGeneration.incrementAndGet()
        }

        /**
         * 获取应用外部存储目录。
         * Android Q+ 使用应用专属目录，旧版本使用公共外部存储。
         *
         * @param context 上下文
         * @return 存储目录 File 对象
         */
        @JvmStatic
        fun getStorageDir(context: Context): File {
            // getExternalFilesDir 在外部存储不可用（未挂载/被移除）时返回 null，
            // 直接包裹会 NPE，故回退到内部存储的 files 目录。
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                File(base, "JAViewer/")
            } else {
                @Suppress("DEPRECATION")
                File(Environment.getExternalStorageDirectory(), "JAViewer/")
            }
            if (!dir.exists() && !dir.mkdirs()) {
                Log.w(TAG, "Failed to create storage dir: ${dir.absolutePath}")
            }
            return dir
        }

        /** kotlinx.serialization JSON 实例 */
        val kotlinJson = Json { ignoreUnknownKeys = true }

        /**
         * 使用 kotlinx.serialization 反序列化 JSON 字符串。
         *
         * @param json JSON 字符串
         * @return 反序列化后的对象
         */
        @JvmStatic
        inline fun <reified T> parseJson(json: String): T {
            return kotlinJson.decodeFromString(json)
        }

        /**
         * 将字节数组转换为十六进制字符串。
         *
         * @param bytes 字节数组
         * @return 十六进制字符串
         */
        @JvmStatic
        fun bytesToHex(bytes: ByteArray): String {
            val hexArray = "0123456789abcdef".toCharArray()
            val hexChars = CharArray(bytes.size * 2)
            for (j in bytes.indices) {
                val v = bytes[j].toInt() and 0xFF
                hexChars[j * 2] = hexArray[v ushr 4]
                hexChars[j * 2 + 1] = hexArray[v and 0x0F]
            }
            return String(hexChars)
        }

        /**
         * 打开支付宝捐赠二维码页面。
         *
         * @param context 上下文
         */
        @JvmStatic
        fun a(context: Context) {
            val url = "https://qr.alipay.com/a6x05027ymf6n8kl0qkoa54"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            context.startActivity(intent)
        }

        /**
         * 生成 MD5 签名，用于视频播放 URL 的 sign 参数。
         *
         * @param s1 第一个字符串（通常是 vid）
         * @param s2 第二个字符串（通常是时间戳）
         * @return MD5 十六进制字符串，失败时返回 null
         */
        @JvmStatic
        fun b(s1: String, s2: String): String? {
            return try {
                val md = MessageDigest.getInstance("MD5")
                val bytes = md.digest("$s1${s2}Brynhildr".toByteArray())
                bytesToHex(bytes)
            } catch (_: Exception) {
                null
            }
        }
    }
}
