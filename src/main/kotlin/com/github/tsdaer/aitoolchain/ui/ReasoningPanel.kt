package com.github.tsdaer.aitoolchain.ui

import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*

/**
 * 可折叠的推理面板，用于在聊天气泡上方显示推理内容。
 */
class ReasoningPanel(content: String) : JPanel(BorderLayout()) {

    private val toggleButton = JButton("🧠 推理").apply {
        isContentAreaFilled = false
        border = JBUI.Borders.empty(2, 0)
        font = font.deriveFont(Font.BOLD, 12f)
        foreground = JBColor.GRAY
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        horizontalAlignment = SwingConstants.LEFT
    }

    private val reasoningArea = JTextArea(content).apply {
        lineWrap = true
        wrapStyleWord = true
        isEditable = false
        isOpaque = false
        font = Font("SansSerif", Font.ITALIC, 12)
        foreground = JBColor.DARK_GRAY
        border = JBUI.Borders.empty(4, 12, 4, 4)
        isVisible = false
    }

    // 当前允许的最大宽度
    private var maxWidth = 400

    init {
        isOpaque = false
        add(toggleButton, BorderLayout.NORTH)
        add(reasoningArea, BorderLayout.CENTER)

        toggleButton.addActionListener {
            reasoningArea.isVisible = !reasoningArea.isVisible
            toggleButton.text = if (reasoningArea.isVisible) "− 推理" else "🧠 推理"
            revalidate()
            repaint()
            // 向上通知所有父容器，确保整个消息列表重新布局
            var parent = parent
            while (parent != null) {
                if (parent is JComponent) {
                    parent.revalidate()
                    parent.repaint()
                }
                // 到达滚动面板或顶层容器时可停止（避免无限循环）
                if (parent is JScrollPane) break
                parent = parent.parent
            }
        }
    }

    /**
     * 设置最大宽度并更新推理文本区域的尺寸。
     */
    fun setMaxContentWidth(width: Int) {
        if (width <= 0 || width == maxWidth) return
        maxWidth = width
        val availableWidth = width - 20
        // 使用 View 精确计算文本在给定宽度下的所需高度
        reasoningArea.size = Dimension(availableWidth, Short.MAX_VALUE.toInt())
        // 强制刷新，让 View 更新
        reasoningArea.revalidate()
        val view = reasoningArea.ui.getRootView(reasoningArea)
        if (view != null) {
            view.setSize(availableWidth.toFloat(), 0f)
            val prefHeight = view.getPreferredSpan(javax.swing.text.View.Y_AXIS).toInt() + 10 // 留一点 padding
            reasoningArea.preferredSize = Dimension(availableWidth, prefHeight)
        } else {
            // 降级方案：使用 JTextArea 自身计算的 preferredSize
            reasoningArea.preferredSize = reasoningArea.preferredSize
        }
        revalidate()
        repaint()
    }

    override fun getMaximumSize(): Dimension {
        return Dimension(maxWidth, Int.MAX_VALUE)
    }

    override fun getPreferredSize(): Dimension {
        val pref = super.getPreferredSize()
        return Dimension(minOf(pref.width, maxWidth), pref.height)
    }
}