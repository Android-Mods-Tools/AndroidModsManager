package dev.ryuya.androidmods

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.OnTabSelectedListener
import com.google.android.material.tabs.TabLayout.Tab
import java.util.ArrayList
import kotlin.math.max
import kotlin.math.min

/** 各タブのスクロール位置を個別に保存し、表示時に復元する。 */
class SettingsTabs
constructor(
    context: Context,
    root: LinearLayout,
    saved: Bundle?,
) {
    private val context: Context
    @kotlin.jvm.JvmField val tabs: TabLayout
    private val content: FrameLayout
    private val pages = ArrayList<NestedScrollView>()
    private val saved: Bundle?
    private val pendingScrolls = ArrayList<Int?>()
    private var restoring: Pair<View, View.OnLayoutChangeListener>? = null

    init {
        this.context = context
        this.saved = saved
        tabs = TabLayout(context)
        tabs.setId(R.id.settings_tabs)
        tabs.setTabMode(TabLayout.MODE_FIXED)
        tabs.setTabGravity(TabLayout.GRAVITY_FILL)
        tabs.setTabIndicatorFullWidth(false)
        root.addView(tabs, android.widget.LinearLayout.LayoutParams(-1, -2))
        content = FrameLayout(context)
        root.addView(content, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        tabs.addOnTabSelectedListener(
            object : OnTabSelectedListener {
                override fun onTabSelected(tab: Tab) {
                    show(tab.getPosition())
                }

                override fun onTabUnselected(tab: Tab?) {}

                override fun onTabReselected(tab: Tab?) {}
            }
        )
    }

    fun page(title: Int): LinearLayout {
        val index = pages.size
        val scroll = NestedScrollView(context)
        scroll.setFillViewport(true)
        val body = LinearLayout(context)
        body.setOrientation(LinearLayout.VERTICAL)
        val density = context.getResources().getDisplayMetrics().density
        body.setPadding(
            Math.round(16 * density),
            Math.round(16 * density),
            Math.round(16 * density),
            Math.round(32 * density),
        )
        scroll.addView(body)
        pages.add(scroll)
        val restoreY = if (saved == null) 0 else saved.getInt("page_scroll_" + index, 0)
        pendingScrolls.add(if (restoreY > 0) restoreY else null)
        content.addView(scroll, android.widget.FrameLayout.LayoutParams(-1, -1))
        scroll.setVisibility(if (index == 0) View.VISIBLE else View.GONE)
        tabs.addTab(tabs.newTab().setText(title))
        return body
    }

    fun restore() {
        val selected = if (saved == null) 0 else saved.getInt("selected_tab", 0)
        val tab = tabs.getTabAt(max(0, min(selected, pages.size - 1)))
        if (tab != null) {
            tab.select()
            show(tab.position)
        }
    }

    fun save(out: Bundle) {
        out.putInt("selected_tab", max(0, tabs.getSelectedTabPosition()))
        for (i in pages.indices) out.putInt(
            "page_scroll_" + i,
            pendingScrolls[i] ?: pages[i].scrollY,
        )
    }

    fun dispose() {
        restoring?.let { (view, listener) -> view.removeOnLayoutChangeListener(listener) }
        restoring = null
    }

    private fun show(index: Int) {
        dispose()
        for (i in pages.indices) pages
            .get(i)
            .setVisibility(if (i == index) View.VISIBLE else View.GONE)
        val restoreY = pendingScrolls.getOrNull(index) ?: return
        val scroll = pages[index]
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            dispose()
            scroll.scrollTo(0, restoreY)
            pendingScrolls[index] = null
        }
        restoring = scroll to listener
        scroll.addOnLayoutChangeListener(listener)
        scroll.requestLayout()
    }
}
