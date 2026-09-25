package io.github.javiewer.activity

import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity

/**
 * 安全 Activity 基类，在进入后台时设置 FLAG_SECURE 以阻止截屏。
 *
 * 行为说明：
 * - [onPause] 设置标志：应用切到后台时，系统抓取的最近任务缩略图会被遮蔽，
 *   避免敏感内容出现在多任务界面；
 * - [onResume] 清除标志：应用处于前台时允许用户正常截屏。
 *
 * 若需要「前台也禁止截屏」的更强策略，应在 `onCreate` 中设置标志且不再清除。
 */
open class SecureActivity : AppCompatActivity() {

    override fun onPause() {
        super.onPause()
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
    }

    override fun onResume() {
        super.onResume()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
