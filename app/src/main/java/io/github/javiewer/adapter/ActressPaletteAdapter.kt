package io.github.javiewer.adapter

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.palette.graphics.Palette
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.color.MaterialColors
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.github.javiewer.R
import io.github.javiewer.adapter.item.Actress
import io.github.javiewer.databinding.CardActressPaletteBinding
import io.github.javiewer.repository.ConfigRepository
import io.github.javiewer.view.SquareTopCrop
import io.github.javiewer.view.ViewUtil
import io.github.javiewer.view.listener.ActressClickListener
import io.github.javiewer.view.listener.ActressLongClickListener

/**
 * 女优调色板适配器，用于影片详情页展示女优头像卡片。
 *
 * 使用 Palette 库从头像图片中提取亮色调作为卡片背景色，
 * 实现视觉上的动态配色效果。
 *
 * @param actresses 女优数据列表
 * @param activity 当前 Activity
 * @param icon 需要对齐的图标视图
 * @param configRepository 用户配置仓库，用于收藏操作
 */
class ActressPaletteAdapter(
    private val actresses: List<Actress>,
    private val activity: Activity?,
    private val icon: ImageView,
    private val configRepository: ConfigRepository
) : RecyclerView.Adapter<ActressPaletteAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = CardActressPaletteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pos = holder.bindingAdapterPosition
        if (pos == RecyclerView.NO_POSITION) return
        val actress = actresses[pos]
        val binding = holder.binding
        binding.cardActressPalette.setOnClickListener(ActressClickListener(actress, activity))
        binding.cardActressPalette.setOnLongClickListener(
            ActressLongClickListener(actress, activity, configRepository)
        )
        binding.actressPaletteName.text = actress.name

        // 复位为默认配色。之前使用 setCardBackgroundColor(0) 会设置全透明色，
        // 导致卡片背景消失；文字颜色同样需要复位，否则会残留上一项的颜色。
        binding.cardActressPalette.setCardBackgroundColor(
            MaterialColors.getColor(
                binding.cardActressPalette,
                com.google.android.material.R.attr.colorSurface,
                Color.TRANSPARENT
            )
        )
        binding.actressPaletteName.setTextColor(
            MaterialColors.getColor(
                binding.actressPaletteName,
                com.google.android.material.R.attr.colorOnSurface,
                Color.BLACK
            )
        )

        if (pos == 0) ViewUtil.alignIconToView(icon, binding.actressPaletteImg)
        binding.actressPaletteImg.setImageResource(R.drawable.ic_movie_actresses)
        if (actress.imageUrl.isBlank()) return

        Glide.with(holder.itemView)
            .asBitmap()
            .load(actress.imageUrl)
            .placeholder(R.drawable.ic_movie_actresses)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .skipMemoryCache(true)
            .transform(SquareTopCrop())
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    // 图片加载完成时 ViewHolder 可能已被复用，需校验位置
                    if (holder.bindingAdapterPosition != pos) return
                    binding.actressPaletteImg.setImageBitmap(resource)
                    try {
                        Palette.from(resource).generate { palette ->
                            if (holder.bindingAdapterPosition != pos) return@generate
                            val swatch = palette?.lightVibrantSwatch ?: return@generate
                            binding.cardActressPalette.setCardBackgroundColor(swatch.rgb)
                            binding.actressPaletteName.setTextColor(swatch.bodyTextColor)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Palette generation failed", e)
                    }
                }

                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {
                    binding.actressPaletteImg.setImageDrawable(placeholder)
                }
            })
    }

    private companion object {
        private const val TAG = "ActressPaletteAdapter"
    }

    override fun getItemCount(): Int = actresses.size

    class ViewHolder(val binding: CardActressPaletteBinding) : RecyclerView.ViewHolder(binding.root)
}
