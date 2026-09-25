package io.github.javiewer.adapter

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

/**
 * ViewPager2 适配器，管理 Fragment 列表和对应标签标题。
 *
 * 使用 [FragmentStateAdapter] 适配 ViewPager2。
 * 适用于 [io.github.javiewer.activity.FavouriteActivity]。
 *
 * **实现要点**：必须以「工厂」而非「实例」形式保存页面。
 * [FragmentStateAdapter] 会在页面滑出缓存后销毁 Fragment，
 * 并在需要时再次调用 [createFragment]；若返回同一个实例，
 * 会因该 Fragment 已被添加/销毁而抛出
 * `IllegalStateException: Fragment already added`。
 *
 * @param activity 宿主 Activity
 */
class ViewPagerAdapter2(activity: FragmentActivity) : FragmentStateAdapter(activity) {

    private val fragmentFactories = mutableListOf<() -> Fragment>()
    private val titleList = mutableListOf<String>()

    override fun getItemCount(): Int = fragmentFactories.size

    override fun createFragment(position: Int): Fragment = fragmentFactories[position].invoke()

    /**
     * 添加页面及其标签标题。
     *
     * @param factory 创建 Fragment 的工厂，每次调用都应返回新实例
     * @param title 标签标题
     */
    fun addFragment(factory: () -> Fragment, title: String) {
        fragmentFactories.add(factory)
        titleList.add(title)
    }

    /**
     * 添加页面及其标签标题。
     *
     * 便捷重载，适用于 Fragment 可安全重复创建的简单场景；
     * 内部每次调用 [createFragment] 都会新建实例。
     *
     * @param fragmentClass 页面 Fragment 的类
     * @param title 标签标题
     */
    fun addFragment(fragmentClass: Class<out Fragment>, title: String) {
        addFragment({ fragmentClass.getDeclaredConstructor().newInstance() }, title)
    }

    /** 获取指定位置的标签标题 */
    fun getPageTitle(position: Int): CharSequence = titleList[position]
}
