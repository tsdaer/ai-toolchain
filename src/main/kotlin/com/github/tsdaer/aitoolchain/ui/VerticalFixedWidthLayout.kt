package com.github.tsdaer.aitoolchain.ui

import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.Insets
import java.awt.LayoutManager

/**
 * 垂直布局：所有子组件共享同一宽度（= max(子组件首选宽度) 且不超过容器宽度），
 * 高度使用组件各自的首选高度，并支持 alignmentX 水平对齐。
 */
class VerticalFixedWidthLayout(private val gap: Int = 0) : LayoutManager {

    // 锚点组件
    private var anchorComponent: Component? = null

    /** 设置锚点组件：布局将遵循该组件的首选宽度 */
    fun setAnchorComponent(comp: Component?) {
        anchorComponent = comp
    }

    /** 获取当前锚点组件，可能为 null */
    fun getAnchorComponent(): Component? = anchorComponent

    override fun addLayoutComponent(name: String?, comp: Component?) {}
    override fun removeLayoutComponent(comp: Component?) {}

    override fun preferredLayoutSize(parent: Container): Dimension {
        val insets = parent.insets
        var maxWidth = 0
        var totalHeight = insets.vertical
        val comps = parent.components.filter { it.isVisible }
        comps.forEachIndexed { index, comp ->
            val d = comp.preferredSize
            maxWidth = maxOf(maxWidth, d.width)
            totalHeight += d.height
            if (index < comps.size - 1) totalHeight += gap
        }
        return Dimension(maxWidth + insets.horizontal, totalHeight)
    }

    override fun minimumLayoutSize(parent: Container): Dimension = preferredLayoutSize(parent)

    override fun layoutContainer(parent: Container) {
        val insets = parent.insets
        val innerWidth = parent.width - insets.horizontal
        val comps = parent.components.filter { it.isVisible }

        // 计算统一宽度：优先使用锚点组件的首选宽度，若不存在则取最大值
        val unifiedWidth: Int
        if (anchorComponent != null && anchorComponent!!.isVisible) {
            unifiedWidth = minOf(anchorComponent!!.preferredSize.width, innerWidth)
        } else {
            unifiedWidth = comps.map { it.preferredSize.width }.maxOrNull()?.let {
                minOf(it, innerWidth)
            } ?: innerWidth
        }

        var y = insets.top
        for (comp in comps) {
            val pref = comp.preferredSize
            val height = pref.height
            val x = when (comp.alignmentX) {
                Component.RIGHT_ALIGNMENT -> insets.left + innerWidth - unifiedWidth
                Component.CENTER_ALIGNMENT -> insets.left + (innerWidth - unifiedWidth) / 2
                else -> insets.left // LEFT_ALIGNMENT
            }
            comp.setBounds(x, y, unifiedWidth, height)
            y += height + gap
        }
    }

    private val Insets.vertical get() = top + bottom
    private val Insets.horizontal get() = left + right
}