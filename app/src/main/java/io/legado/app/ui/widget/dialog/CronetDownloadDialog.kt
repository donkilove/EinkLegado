package io.legado.app.ui.widget.dialog

import android.app.Dialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import io.legado.app.R
import io.legado.app.databinding.DialogCronetDownloadBinding
import io.legado.app.lib.cronet.CronetDownloadPolicy
import io.legado.app.lib.cronet.CronetDownloadProgress

/**
 * Cronet so 库下载进度对话框（T-17）。
 *
 * 墨水屏上进度条每帧刷新会累积残影，所以刷新经 [CronetDownloadPolicy] 节流：
 * 百分比变化 ≥ 5% 或距上次刷新 ≥ 2 秒才刷新；到达 100% 时立刻刷新一次。
 */
class CronetDownloadDialog(context: Context) : Dialog(context) {

    private val binding = DialogCronetDownloadBinding.inflate(layoutInflater)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastPercent: Int? = null
    private var lastRefreshAt = 0L

    init {
        setCanceledOnTouchOutside(false)
        setContentView(binding.root)
    }

    /**
     * 进度回调（可从任意线程调用）。
     */
    fun updateProgress(progress: CronetDownloadProgress) {
        val newPercent = progress.percent
        val now = System.currentTimeMillis()
        // 尚未 show 时不要记 lastPercent/lastRefreshAt，否则 show 之后第一个进度会被节流丢掉
        if (!isShowing) {
            mainHandler.post { applyProgress(newPercent) }
            return
        }
        if (!CronetDownloadPolicy.shouldRefreshProgress(lastPercent, newPercent, now - lastRefreshAt)) {
            return
        }
        lastPercent = newPercent
        lastRefreshAt = now
        mainHandler.post { applyProgress(newPercent) }
    }

    private fun applyProgress(newPercent: Int?) {
        if (!isShowing) return
        if (newPercent != null) {
            binding.pb.isIndeterminate = false
            binding.pb.progress = newPercent
            binding.tvPercent.text = context.getString(R.string.cronet_download_percent, newPercent)
            binding.tvMsg.text = context.getString(R.string.cronet_download_in_progress)
        } else {
            binding.pb.isIndeterminate = true
            binding.tvPercent.text = ""
            binding.tvMsg.text = context.getString(R.string.cronet_download_in_progress)
        }
    }

    fun updateResult(success: Boolean, error: String?) {
        mainHandler.post {
            if (isShowing) dismiss()
        }
    }

}
