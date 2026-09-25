package io.github.javiewer.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.ui.navigation.JaviewerNavGraph
import io.github.javiewer.ui.theme.JaviewerTheme

/**
 * Compose 版主 Activity，作为单 Activity 架构的入口。
 *
 * 使用 [JaviewerTheme] 应用 Material 3 主题，
 * 通过 [JaviewerNavGraph] 管理所有 Compose 屏幕的导航。
 * 启用 Edge-to-Edge 显示以支持沉浸式状态栏。
 *
 * **当前状态：未接入**。本类尚未在 `AndroidManifest.xml` 中注册，
 * 也没有任何调用入口，因此整个 Compose 屏幕层（[JaviewerNavGraph]、
 * [io.github.javiewer.ui.screen.HomeScreen] 等）目前不可达，
 * 应用实际入口仍是旧版 [io.github.javiewer.activity.MainActivity]。
 *
 * 启用 Compose 入口时需要：
 * 1. 在 `AndroidManifest.xml` 中重新声明本 Activity（可保留 launcher
 *    指向 [io.github.javiewer.activity.StartActivity] 的现状）；
 * 2. 补齐 [io.github.javiewer.ui.navigation.Screen] 中尚未实现的
 *    路由（影片列表、类别、下载等）与搜索功能。
 *
 * 与旧版 [io.github.javiewer.activity.MainActivity]（XML）共存，
 * 待全部屏幕迁移完成后将移除旧版。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JaviewerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    JaviewerNavGraph(navController = navController)
                }
            }
        }
    }
}
