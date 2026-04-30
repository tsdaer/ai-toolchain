package com.github.tsdaer.aitoolchain.ui

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.ui.svg.renderSvgWithSize
import com.intellij.util.ui.ImageUtil
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import javax.swing.*

/**
 * 消息块：水平排列头像 + 垂直排列（推理＋气泡）
 */
class MessageBlock(
    val role: String,
    content: String,
    reasoning: String? = null,
    userAvatarUrl: String? = null,
    aiAvatarUrl: String? = null,
    enableMarkdown: Boolean,
    private val project: Project,
    private val messageId: Long? = null
) : JPanel(BorderLayout()) {

    private var maxContentWidth = Int.MAX_VALUE

    // 用于内部引用但未在当前代码中直接使用（例如重绘时可能需要）
    private val currentAvatarUrl: String? = if (role == "user") userAvatarUrl else aiAvatarUrl

    private val avatarLabel = JLabel()
    private val contentPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = if (role == "user") Component.RIGHT_ALIGNMENT else Component.LEFT_ALIGNMENT
    }
    private var reasoningPanel: ReasoningPanel? = null
    private val bubble: ChatMessageBubble

    init {
        isOpaque = false
        border = JBUI.Borders.empty(4)
        layout = BorderLayout(10, 0)

        // 创建气泡
        bubble = ChatMessageBubble(
            role = role,
            content = content,
            enableMarkdown = enableMarkdown,
            project = project,
            messageId = messageId)

        // 构建垂直内容列
        if (!reasoning.isNullOrBlank()) {
            reasoningPanel = ReasoningPanel(reasoning)
            contentPanel.add(reasoningPanel!!)
            contentPanel.add(Box.createVerticalStrut(2))
        }
        contentPanel.add(bubble)

        // 头像配置（默认占位）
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

        // 异步加载实际头像 URL
        currentAvatarUrl?.let { loadAvatarAsync(it) }

        // 设置子组件水平对齐，使气泡和推理面板贴边显示
        val alignX = if (role == "user") Component.RIGHT_ALIGNMENT else Component.LEFT_ALIGNMENT
        reasoningPanel?.alignmentX = alignX
        bubble.alignmentX = alignX
        contentPanel.layout = VerticalFixedWidthLayout(2)
        (contentPanel.layout as VerticalFixedWidthLayout).setAnchorComponent(bubble)
    }

    // ──── 异步头像加载 ──────────────────────────────────────
    private fun loadAvatarAsync(urlString: String) {
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                val url = java.net.URI(urlString).toURL()
                val connection = url.openConnection()
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                val contentType = connection.contentType ?: ""
                connection.getInputStream().use { stream ->
                    val targetSize = 36
                    val image: BufferedImage? = when {
                        contentType.startsWith("image/svg") || urlString.endsWith(".svg", ignoreCase = true) -> {
                            // 直接渲染到目标尺寸，无需后续缩放
                            renderSvgWithSize(stream, targetSize.toFloat(), targetSize.toFloat(), 1.0f)
                        }
                        else -> {
                            // 位图：高质量缩放
                            val raw = ImageIO.read(stream) ?: return@use null
                            scaleImageHighQuality(raw, targetSize, targetSize)
                        }
                    }

                    if (image != null) {
                        ApplicationManager.getApplication().invokeLater {
                            avatarLabel.icon = ImageIcon(image)
                            avatarLabel.text = null
                            avatarLabel.preferredSize = Dimension(targetSize, targetSize)
                            avatarLabel.revalidate()
                            avatarLabel.repaint()
                        }
                    }
                }
            } catch (_: Exception) {
                // 加载失败，保留默认头像
            }
        }
    }

    private fun scaleImageHighQuality(src: BufferedImage, width: Int, height: Int): BufferedImage {
        val scaled = ImageUtil.createImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = scaled.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.drawImage(src, 0, 0, width, height, null)
        g.dispose()
        return scaled
    }

    // ──── 原有方法 ──────────────────────────────────────────
    fun setMaxContentWidth(width: Int) {
        if (width <= 0 || width == maxContentWidth) return
        maxContentWidth = width
        reasoningPanel?.setMaxContentWidth(width)
        bubble.setMaxContainerWidth(width - 64)
        revalidate()
        repaint()
    }

    private fun configureAvatar() {
        avatarLabel.apply {
            preferredSize = Dimension(36, 36)
            horizontalAlignment = SwingConstants.CENTER
            verticalAlignment = SwingConstants.NORTH
            // 默认头像，可异步加载真实图像
            icon = createDefaultAvatar(
                text = if (role == "user") "U" else "AI",
                bgColor = if (role == "user") Color(0x42A5F5) else Color(0x66BB6A)
            )
        }
    }

    private fun createDefaultAvatar(text: String, bgColor: Color): ImageIcon {
        val size = 36
        val image = ImageUtil.createImage(size, size, BufferedImage.TYPE_INT_ARGB)
        return ImageIcon(image)
    }

    override fun getMaximumSize(): Dimension {
        val pref = super.getPreferredSize()
        return Dimension(pref.width, Int.MAX_VALUE)
    }

    override fun getPreferredSize(): Dimension {
        val pref = super.getPreferredSize()
        val avatarWidth = if (role == "user") 0 else 44
        val maxTotal = if (maxContentWidth > Int.MAX_VALUE - avatarWidth) {
            Int.MAX_VALUE
        } else {
            maxContentWidth + avatarWidth
        }
        return Dimension(minOf(pref.width, maxTotal), pref.height)
    }
}