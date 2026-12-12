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
import com.paulow.veloxlauncher.data.AppFolder
import com.paulow.veloxlauncher.data.AppRepository
import com.paulow.veloxlauncher.data.HomeItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Multi-type 120Hz Home screen adapter rendering pinned apps and 2x2 interactive folders.
 */
class HomeGridAdapter(
    private val repository: AppRepository,
    private val scope: CoroutineScope,
    private val themedContext: Context,
    private var showLabels: Boolean = true,
    private var iconSizeDp: Int = 50,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry) -> Unit,
    private val onFolderClick: (AppFolder, List<AppEntry>) -> Unit,
    private val onFolderLongClick: (AppFolder) -> Unit
) : ListAdapter<HomeItem, RecyclerView.ViewHolder>(DiffCallback) {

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

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is HomeItem.App -> TYPE_APP
        is HomeItem.Folder -> TYPE_FOLDER
    }

    override fun getItemId(position: Int): Long =
        getItem(position).stableId.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_FOLDER -> FolderViewHolder(inflater.inflate(R.layout.item_home_folder, parent, false))
            else -> AppViewHolder(inflater.inflate(R.layout.item_app_icon, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is HomeItem.App -> (holder as AppViewHolder).bind(item.entry)
            is HomeItem.Folder -> (holder as FolderViewHolder).bind(item.folder, item.apps)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        when (holder) {
            is AppViewHolder -> holder.cancelLoad()
            is FolderViewHolder -> holder.cancelLoads()
        }
        super.onViewRecycled(holder)
    }

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)
        private var iconJob: Job? = null
        private var boundKey: String? = null

        init {
            attachPressScale(itemView)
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

    inner class FolderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val previewBox: View = itemView.findViewById(R.id.folderPreviewBox)
        private val labelView: TextView = itemView.findViewById(R.id.folderLabel)
        private val miniViews = listOf<ImageView>(
            itemView.findViewById(R.id.folderMini1),
            itemView.findViewById(R.id.folderMini2),
            itemView.findViewById(R.id.folderMini3),
            itemView.findViewById(R.id.folderMini4)
        )
        private val jobs = mutableListOf<Job>()
        private var boundId: String? = null

        init {
            attachPressScale(itemView)
        }

        fun bind(folder: AppFolder, apps: List<AppEntry>) {
            boundId = folder.id
            labelView.text = folder.name
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE

            val sizePx = (iconSizeDp * itemView.resources.displayMetrics.density).toInt()
            if (previewBox.layoutParams.width != sizePx) {
                previewBox.layoutParams.width = sizePx
                previewBox.layoutParams.height = sizePx
                previewBox.requestLayout()
            }

            cancelLoads()
            for (i in miniViews.indices) {
                val iv = miniViews[i]
                val app = apps.getOrNull(i)
                if (app == null) {
                    iv.setImageDrawable(null)
                } else {
                    val cached = repository.getCachedIcon(app)
                    if (cached != null) {
                        iv.setImageDrawable(cached)
                    } else {
                        iv.setImageDrawable(null)
                        val job = scope.launch {
                            val d = repository.getIcon(app, themedContext)
                            if (boundId == folder.id) {
                                iv.setImageDrawable(d)
                            }
                        }
                        jobs.add(job)
                    }
                }
            }

            itemView.setOnClickListener { onFolderClick(folder, apps) }
            itemView.setOnLongClickListener {
                onFolderLongClick(folder)
                true
            }
        }

        fun cancelLoads() {
            jobs.forEach { it.cancel() }
            jobs.clear()
        }
    }

    private fun attachPressScale(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(85).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(125).start()
            }
            false
        }
    }

    companion object {
        private const val TYPE_APP = 0
        private const val TYPE_FOLDER = 1

        private val DiffCallback = object : DiffUtil.ItemCallback<HomeItem>() {
            override fun areItemsTheSame(oldItem: HomeItem, newItem: HomeItem): Boolean =
                oldItem.stableId == newItem.stableId

            override fun areContentsTheSame(oldItem: HomeItem, newItem: HomeItem): Boolean =
                oldItem == newItem
        }
    }
}
