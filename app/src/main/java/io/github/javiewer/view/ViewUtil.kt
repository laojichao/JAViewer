package io.github.javiewer.view

import android.app.Activity
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import androidx.core.widget.NestedScrollView

/**
 * 视图工具类，提供常用的 UI 辅助方法。
 */
object ViewUtil {

    /**
     * 将图标垂直居中对齐到目标视图。
     * 通过 ViewTreeObserver 监听布局完成后计算并设置顶部 margin。
     *
     * 注意：RecyclerView 会复用同一个 itemView，而 `alignIconToView` 可能在
     * 每次绑定时都被调用。若不去重，同一 View 上会堆积多个监听器，
     * 且当 `layoutParams` 类型不符时原实现会提前 return 而不注销监听器，
     * 造成 ViewTreeObserver 永久持有 View/icon 引用。
     *
     * @param icon 要对齐的图标视图
     * @param view 目标对齐视图
     */
    @JvmStatic
    fun alignIconToView(icon: View, view: View) {
        // 先移除同一目标 View 上尚未触发的旧监听器
        (pendingIconAlignments.remove(view))?.let { previous ->
            view.viewTreeObserver.removeOnGlobalLayoutListener(previous)
        }
        val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                // 必须在所有提前返回之前注销，避免监听器永久驻留
                if (view.viewTreeObserver.isAlive) {
                    view.viewTreeObserver.removeOnGlobalLayoutListener(this)
                }
                pendingIconAlignments.remove(view)

                val viewMargin = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
                val iconMargin = icon.layoutParams as? ViewGroup.MarginLayoutParams ?: return
                if (view.measuredHeight <= 0 || icon.measuredHeight <= 0) return
                // 以目标视图的 topMargin 为基准（而非图标自身的），保证重复调用幂等
                val baseTopMargin = viewMargin.topMargin
                iconMargin.topMargin =
                    baseTopMargin + (view.measuredHeight - icon.measuredHeight) / 2
                icon.layoutParams = iconMargin
            }
        }
        pendingIconAlignments[view] = listener
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
    }

    /**
     * 已注册但尚未触发的图标对齐监听器，按目标 View 索引。
     *
     * 使用弱引用键集合避免长期持有已销毁的 View。
     */
    private val pendingIconAlignments =
        java.util.WeakHashMap<View, ViewTreeObserver.OnGlobalLayoutListener>()

    /**
     * dp 转 px。
     *
     * @param dp dp 值
     * @return 对应的 px 值
     */
    @JvmStatic
    fun dpToPx(dp: Int): Int = (dp * Resources.getSystem().displayMetrics.density).toInt()

    /**
     * px 转 dp。
     *
     * @param px px 值
     * @return 对应的 dp 值
     */
    @JvmStatic
    fun pxToDp(px: Int): Int = (px / Resources.getSystem().displayMetrics.density).toInt()

    /**
     * 对 ImageView 应用顶部裁剪缩放。
     * 图片按宽度适配，顶部对齐，超出部分裁剪。
     *
     * @param view 目标 ImageView
     */
    @JvmStatic
    fun imageTopCrop(view: ImageView) {
        val drawable = view.drawable ?: return
        val viewWidth = view.width - view.paddingLeft - view.paddingRight
        val viewHeight = view.height - view.paddingTop - view.paddingBottom
        val drawableWidth = drawable.intrinsicWidth
        val drawableHeight = drawable.intrinsicHeight
        // 尺寸非正时无法计算缩放比例，直接返回避免除零得到 NaN/Infinity
        if (viewWidth <= 0 || viewHeight <= 0 || drawableWidth <= 0 || drawableHeight <= 0) return

        view.scaleType = ImageView.ScaleType.MATRIX
        val matrix = view.imageMatrix
        val scale = if (drawableWidth * viewHeight > drawableHeight * viewWidth) {
            viewHeight.toFloat() / drawableHeight.toFloat()
        } else {
            viewWidth.toFloat() / drawableWidth.toFloat()
        }
        matrix.setScale(scale, scale)
        view.imageMatrix = matrix
    }

    /**
     * 将 NestedScrollView 的全部内容渲染为 Bitmap。
     * 用于截图分享功能。
     *
     * @param scrollView 目标 ScrollView
     * @return 渲染后的 Bitmap
     */
    @JvmStatic
    fun getBitmapByView(scrollView: NestedScrollView): Bitmap {
        var h = 0
        for (i in 0 until scrollView.childCount) {
            h += scrollView.getChildAt(i).height
        }
        // 宽或高为 0 时 createBitmap 会抛 IllegalArgumentException
        if (scrollView.width <= 0 || h <= 0) {
            throw IllegalStateException("View has not been laid out yet")
        }
        val bitmap = Bitmap.createBitmap(scrollView.width, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // 先铺白底再绘制内容，避免透明区域在 JPEG 压缩后变黑
        canvas.drawColor(Color.WHITE)
        scrollView.draw(canvas)
        return bitmap
    }

    /**
     * 获取状态栏高度。
     *
     * @param activity 当前 Activity
     * @return 状态栏高度（px）
     */
    @JvmStatic
    fun getStatusBarHeight(activity: Activity): Int {
        val rect = android.graphics.Rect()
        activity.window.decorView.getWindowVisibleDisplayFrame(rect)
        return rect.top
    }
}
