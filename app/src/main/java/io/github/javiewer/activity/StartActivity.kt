package io.github.javiewer.activity

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.Configurations
import io.github.javiewer.JAViewer
import io.github.javiewer.R
import io.github.javiewer.adapter.item.DataSource
import io.github.javiewer.data.migration.JsonToRoomMigrator
import io.github.javiewer.repository.DataSourceRepository
import io.github.javiewer.repository.PropertiesRepository
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * 启动/闪屏 Activity，负责应用初始化流程。
 *
 * 初始化步骤：
 * 1. 加载旧版 JSON 配置文件
 * 2. 触发 JSON 到 Room 的数据迁移
 * 3. 从 GitHub 获取远程配置（失败时回退到本地）
 * 4. 初始化数据源和域名重写映射
 * 5. 检查应用更新
 * 6. 跳转到 [MainActivity]
 *
 * 使用 Hilt 注入 [PropertiesRepository]、[DataSourceRepository]、[JsonToRoomMigrator]。
 */
@AndroidEntryPoint
class StartActivity : AppCompatActivity() {

    private companion object {
        private const val TAG = "StartActivity"
    }

    @Inject lateinit var propertiesRepository: PropertiesRepository
    @Inject lateinit var dataSourceRepository: DataSourceRepository
    @Inject lateinit var migrator: JsonToRoomMigrator

    /**
     * 由 Hilt 提供的 [Configurations] 单例。
     *
     * 必须复用该实例而非重新 [Configurations.load]，否则会产生两个独立对象，
     * 导致数据源切换只写入其中一个，网络层读取到过期 URL。
     */
    @Inject lateinit var configurations: Configurations

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_start)
        init()
    }

    /** 初始化应用：加载配置、触发迁移、获取远程属性 */
    private fun init() {
        val noMedia = File(JAViewer.getStorageDir(this), ".nomedia")
        try {
            noMedia.createNewFile()
        } catch (_: IOException) {
        }

        // 复用 Hilt 单例（AppModule 已同步到 JAViewer.CONFIGURATIONS），
        // 避免创建第二个 Configurations 对象导致配置写入丢失。
        JAViewer.CONFIGURATIONS = configurations

        lifecycleScope.launch {
            try {
                migrator.migrateIfNeeded()
            } catch (e: Exception) {
                Log.e(TAG, "Migration failed", e)
            }
            val properties = propertiesRepository.fetchProperties()
            if (properties != null && !isFinishing && !isDestroyed) {
                handleProperties(properties)
            } else if (!isFinishing && !isDestroyed) {
                // 远程与本地配置均不可用时仍需进入主界面，否则应用卡在闪屏
                Log.w(TAG, "No properties available, starting with current data source")
                start()
            }
        }
    }

    /** 处理远程配置：初始化数据源、检查更新 */
    private fun handleProperties(properties: io.github.javiewer.Properties) {
        if (isFinishing || isDestroyed) return

        val sources = properties.getDataSources()
        // setDataSources 内部会同步 JAViewer.DATA_SOURCES 与 JAViewer.hostReplacements，
        // 此处无需重复搬运。
        dataSourceRepository.setDataSources(sources)

        val currentVersion = try {
            val info = packageManager.getPackageInfo(packageName, 0)
            androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info).toInt()
        } catch (_: PackageManager.NameNotFoundException) {
            0 // 无法获取版本号时返回默认值
        }

        if (properties.getLatestVersionCode() > 0 && currentVersion < properties.getLatestVersionCode()) {
            var message = "新版本：${properties.getLatestVersion()}"
            properties.changelog?.let {
                message += "\n\n更新日志：\n\n$it\n"
            }
            AlertDialog.Builder(this)
                .setTitle("发现更新")
                .setMessage(message)
                .setNegativeButton("忽略更新") { _, _ -> start() }
                .setPositiveButton("更新") { _, _ ->
                    start()
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ccclao/JAViewer/releases")))
                }
                .create()
                .show()
        } else {
            start()
        }
    }

    /** 跳转到主页 */
    private fun start() {
        JAViewer.onDataSourceChanged()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
