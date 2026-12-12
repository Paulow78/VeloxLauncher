package com.paulow.veloxlauncher.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.paulow.veloxlauncher.R
import com.paulow.veloxlauncher.data.AppEntry
import com.paulow.veloxlauncher.data.AppRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 120Hz-optimized RecyclerView adapter for the App Drawer & Folder overlays.
 */
class AppGridAdapter(
    private val repository: AppRepository,
    private val scope: CoroutineScope,
    private val themedContext: Context,
    private var showLabels: Boolean = true,
    private var iconSizeDp: Int = 50,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry) -> Unit
) : ListAdapter<AppEntry, AppGridAdapter.AppViewHolder>(DiffCallback) {

    init {
        setHasStableIds(true)
    }

    fun setShowLabels(show: Boolean) {
        if (showLabels != show) {
            showLabels = show
            notifyDataSetChanged()
        }
    }

    fun setIconSizeDp(dp: Int) {
        if (iconSizeDp != dp) {
            iconSizeDp = dp
            notifyDataSetChanged()
        }
    }

    override fun getItemId(position: Int): Long =
        getItem(position).componentKey.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_icon, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: AppViewHolder) {
        holder.cancelLoad()
        super.onViewRecycled(holder)
    }

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)
        private var iconJob: Job? = null
        private var boundKey: String? = null

        init {
            itemView.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN ->
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(85).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(125).start()
                }
                false
            }
        }

        fun bind(entry: AppEntry) {
            boundKey = entry.componentKey
            labelView.text = entry.label
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE

            val sizePx = (iconSizeDp * itemView.resources.displayMetrics.density).toInt()
            if (iconView.layoutParams.width != sizePx) {
                iconView.layoutParams.width = sizePx
                iconView.layoutParams.height = sizePx
                iconView.requestLayout()
            }

            cancelLoad()
            val cached = repository.getCachedIcon(entry)
            if (cached != null) {
                iconView.setImageDrawable(cached)
            } else {
                iconView.setImageDrawable(null)
                iconJob = scope.launch {
                    val drawable = repository.getIcon(entry, themedContext)
                    if (boundKey == entry.componentKey) {
                        iconView.setImageDrawable(drawable)
                    }
                }
            }

            itemView.setOnClickListener { onAppClick(entry) }
            itemView.setOnLongClickListener {
                onAppLongClick(entry)
                true
            }
        }

        fun cancelLoad() {
            iconJob?.cancel()
            iconJob = null
        }
    }

    companion object {
        private val DiffCallback = object : DiffUtil.ItemCallback<AppEntry>() {
            override fun areItemsTheSame(oldItem: AppEntry, newItem: AppEntry): Boolean =
                oldItem.componentKey == newItem.componentKey

            override fun areContentsTheSame(oldItem: AppEntry, newItem: AppEntry): Boolean =
                oldItem.label == newItem.label && oldItem.componentKey == newItem.componentKey
        }
    }
}
