package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*

/**
 * 纯聊天气泡，只显示消息正文，不包含头像和推理。
 * 背景为圆角矩形，颜色根据角色（用户/AI）不同。
 */
class ChatMessageBubble(
    private val role: String,      // 仅用于决定背景色
    private val content: String,
    private val enableMarkdown: Boolean = false
) : JPanel(BorderLayout()) {

    // 最大气泡宽度
    private var maxBubbleWidth = Int.MAX_VALUE

    private val contentPanel = BubbleContentPanel()

    private val messageComponent: JComponent = if (enableMarkdown) {
        MarkdownRendererPanel().apply { render(content) }
    } else {
        createMessageArea()
    }

    private val messageArea = createMessageArea()

    init {
        isOpaque = false
        border = JBUI.Borders.empty(4)

        contentPanel.layout = BoxLayout(contentPanel, BoxLayout.Y_AXIS)
        contentPanel.border = JBUI.Borders.empty(8, 10)
        contentPanel.add(messageComponent)
        add(contentPanel, BorderLayout.CENTER)
    }

    /**
     * 设置最大宽度，并重新计算内部文本组件的尺寸。
     */
    fun setMaxBubbleWidth(width: Int) {
        if (width <= 0 || width == maxBubbleWidth) return
        maxBubbleWidth = width
        updateMessageAreaSize()
        revalidate()
        repaint()
    }

    private fun createMessageArea(): JTextArea {
        return JTextArea(content).apply {
            lineWrap = true
            wrapStyleWord = true
            isEditable = false
            isOpaque = false
            font = UIManager.getFont("Label.font") ?: Font("SansSerif", Font.PLAIN, 13)
            foreground = JBColor.foreground()
        }
    }

    private fun updateMessageAreaSize() {
        val availableWidth = (maxBubbleWidth - 20).coerceAtLeast(50) // 减去圆角内边距
        messageArea.size = Dimension(availableWidth, Short.MAX_VALUE.toInt())
        messageArea.revalidate()
        val prefHeight = messageArea.preferredSize.height
        messageArea.preferredSize = Dimension(availableWidth, prefHeight)
    }

    override fun getMaximumSize(): Dimension {
        return Dimension(maxBubbleWidth, Int.MAX_VALUE)
    }

    override fun getPreferredSize(): Dimension {
        val pref = super.getPreferredSize()
        return Dimension(minOf(pref.width, maxBubbleWidth), pref.height)
    }

    fun refreshTheme() {
        contentPanel.updateBackgroundForTheme()
        SwingUtilities.updateComponentTreeUI(this)
    }

    private inner class BubbleContentPanel : JPanel() {
        init {
            isOpaque = false
            updateBackgroundForTheme()
        }

        fun updateBackgroundForTheme() {
            background = when (role) {
                "user" -> JBColor(Color(0xE3F2FD), Color(0x2A3B4C))
                else   -> JBColor(Color(0xF5F5F5), Color(0x313134))
            }
        }

        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = background
            g2.fillRoundRect(0, 0, width - 1, height - 1, 16, 16)
            g2.dispose()
        }
    }
}