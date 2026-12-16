package io.legado.app.ui.widget

import android.view.MotionEvent
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * 给 RecyclerView 挂「墨水屏左右滑动翻页」手势。
 *
 * 判定与 `BaseActivity.detectHorizontalSwipe` / `NoAnimViewPager` 一致：
 * 横向位移 > 屏宽 15% 且 `|dx| > |dy| * 1.5`。方向：右滑（dx > 0）= -1（上一页），
 * 左滑 = +1（下一页）。
 *
 * 只在 `onInterceptTouchEvent` 里识别、**不消费事件**（返回 false），
 * 因此不会影响列表项点击、按钮点击与纵向滚动。
 *
 * 用于没有宿主 Activity `onHorizontalSwipe` 可用、又不想显示
 * 「上一页 / 下一页」按钮的列表（弹窗内的 EinkPager / PreferencePager）。
 *
 * @param onSwipe 收到方向（-1 上一页 / +1 下一页）时回调；调用方自行做越界保护
 */
fun RecyclerView.attachHorizontalSwipe(onSwipe: (direction: Int) -> Unit) {
    addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
        private var downX = 0f
        private var downY = 0f

        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                }

                MotionEvent.ACTION_UP -> {
                    val dx = e.x - downX
                    val dy = e.y - downY
                    val threshold = rv.resources.displayMetrics.widthPixels * 0.15f
                    if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.5f) {
                        onSwipe(if (dx > 0) -1 else 1)
                    }
                }
            }
            return false
        }

        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) = Unit

        override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit
    })
}
