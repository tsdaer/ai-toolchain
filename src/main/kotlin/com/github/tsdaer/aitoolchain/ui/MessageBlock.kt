package com.github.tsdaer.aitoolchain.ui

import com.intellij.ui.JBColor
import com.intellij.util.ui.ImageUtil
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*

/**
 * 消息块：水平排列头像 + 垂直排列（推理＋气泡）
 */
class MessageBlock(
    val role: String,
    content: String,
    reasoning: String? = null,
    userAvatarUrl: String? = null,
    aiAvatarUrl: String? = null
) : JPanel(BorderLayout()) {

    private var maxContentWidth = Int.MAX_VALUE

    // 子组件
    private val avatarLabel = JLabel()
    private val contentPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = Component.LEFT_ALIGNMENT
    }
    private var reasoningPanel: ReasoningPanel? = null
    private val bubble: ChatMessageBubble

    init {
        isOpaque = false
        border = JBUI.Borders.empty(4)

        // 创建气泡
        bubble = ChatMessageBubble(
            role = role,
            content = content
        )

        // 构建垂直内容列
        if (reasoning != null && reasoning.isNotBlank()) {
            reasoningPanel = ReasoningPanel(reasoning)
            contentPanel.add(reasoningPanel!!)
            contentPanel.add(Box.createVerticalStrut(2))
        }
        contentPanel.add(bubble)

        // 头像配置
        configureAvatar()

        // 根据角色排列头像和内容
        when (role) {
            "user" -> {
                // 用户消息：内容在左，头像在右
                add(contentPanel, BorderLayout.CENTER)
                add(avatarLabel, BorderLayout.EAST)
            }
            else -> {
                // AI 消息：头像在左，内容在右
                add(avatarLabel, BorderLayout.WEST)
                add(contentPanel, BorderLayout.CENTER)
            }
        }
    }

    /**
     * 设置内容区域最大宽度，并传递给推理面板和气泡
     */
    fun setMaxContentWidth(width: Int) {
        if (width <= 0 || width == maxContentWidth) return
        maxContentWidth = width
        reasoningPanel?.setMaxContentWidth(width)
        bubble.setMaxBubbleWidth(width)
        revalidate()
        repaint()
    }

    private fun configureAvatar() {
        avatarLabel.apply {
            preferredSize = Dimension(36, 36)
            horizontalAlignment = SwingConstants.CENTER
            verticalAlignment = SwingConstants.NORTH
            // 默认头像，后续可异步加载真实图像
            icon = createDefaultAvatar(
                text = if (role == "user") "U" else "AI",
                bgColor = if (role == "user") Color(0x42A5F5) else Color(0x66BB6A)
            )
        }
    }

    private fun createDefaultAvatar(text: String, bgColor: Color): ImageIcon {
        val size = 36
        val image = ImageUtil.createImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g2 = image.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            color = bgColor
            fillOval(0, 0, size, size)
            color = JBColor.WHITE
            font = Font("SansSerif", Font.BOLD, 16)
            val fm = fontMetrics
            val x = (size - fm.stringWidth(text)) / 2
            val y = (size - fm.height) / 2 + fm.ascent
            drawString(text, x, y)
            dispose()
        }
        return ImageIcon(image)
    }

    override fun getMaximumSize(): Dimension {
        val pref = preferredSize
        return Dimension(pref.width, Int.MAX_VALUE)
    }

    override fun getPreferredSize(): Dimension {
        val pref = super.getPreferredSize()
        // 宽度不能超过最大内容宽度加上头像区域
        val avatarWidth = if (role == "user") 0 else 44 // 头像在左时预留宽度
        val maxTotal = maxContentWidth + avatarWidth
        return Dimension(minOf(pref.width, maxTotal), pref.height)
    }
}