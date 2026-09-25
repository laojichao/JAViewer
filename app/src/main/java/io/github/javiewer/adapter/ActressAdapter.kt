package io.github.javiewer.adapter

import android.app.Activity
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import io.github.javiewer.R
import io.github.javiewer.adapter.item.Actress
import io.github.javiewer.databinding.LayoutActressBinding
import io.github.javiewer.repository.ConfigRepository
import io.github.javiewer.view.listener.ActressClickListener
import io.github.javiewer.view.listener.ActressLongClickListener

/**
 * 女优列表适配器，用于 RecyclerView 展示女优条目。
 *
 * 点击跳转到该女优的作品列表，长按弹出收藏/复制菜单。
 * 使用 Glide 的 [CircleCrop] 裁剪头像为圆形。
 *
 * @param items 女优数据列表
 * @param activity 当前 Activity
 * @param configRepository 用户配置仓库，用于收藏操作
 */
class ActressAdapter(
    items: MutableList<Actress>,
    private val activity: Activity?,
    private val configRepository: ConfigRepository
) : ItemAdapter<Actress, ActressAdapter.ViewHolder>(items) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = LayoutActressBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pos = holder.bindingAdapterPosition
        if (pos == RecyclerView.NO_POSITION) return
        val actress = getItems()[pos]
        holder.bind(actress)
        holder.binding.layoutActress.setOnClickListener(ActressClickListener(actress, activity))
        holder.binding.layoutActress.setOnLongClickListener(ActressLongClickListener(actress, activity, configRepository))
        // 使用 itemView 而非 applicationContext：Glide.with(View) 会绑定到
        // 所属 Activity/Fragment 的生命周期，页面销毁时自动取消请求，
        // 避免请求继续持有 ImageView 造成内存泄漏。
        Glide.with(holder.itemView)
            .load(actress.imageUrl)
            .placeholder(R.drawable.ic_movie_actresses)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .skipMemoryCache(true)
            .transform(CircleCrop())
            .dontAnimate()
            .into(holder.binding.actressImg)
    }

    class ViewHolder(val binding: LayoutActressBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(actress: Actress) {
            binding.actressName.text = actress.name
            binding.actressName.isSelected = true
        }
    }
}
