package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.services.ChatHistoryService
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.openapi.project.Project
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.KeyListener
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*

/**
 * 纯聊天气泡，只显示消息正文，不包含头像和推理。
 * 背景为圆角矩形，颜色根据角色（用户/AI）不同。
 */
class ChatMessageBubble(
    private val role: String,
    private val content: String,
    private val enableMarkdown: Boolean = false,
    private val project: Project,
    private val messageId: Long? = null,
) : JPanel(BorderLayout()) {

    // 最大气泡宽度
    private var maxContainerWidth = Int.MAX_VALUE

    // 改用 JLayeredPane 分层容器
    private val layeredPane = JLayeredPane()
    private val contentPanel = BubbleContentPanel()

    private var messageComponent: JComponent = if (enableMarkdown) {
        MarkdownRendererPanel().apply { render(content) }
    } else {
        createMessageArea()
    }

    // 编辑状态标志
    private var isEditing = false

    private var originalContent: String? = null

    private var editKeyListener: KeyListener? = null

    init {
        isOpaque = false
        border = JBUI.Borders.empty(4)

        contentPanel.layout = BoxLayout(contentPanel, BoxLayout.Y_AXIS)
        contentPanel.border = JBUI.Borders.empty(8, 10)
        contentPanel.add(messageComponent)

        // 构建分层结构
        layeredPane.add(contentPanel, JLayeredPane.DEFAULT_LAYER)

        // 双击进入编辑
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    if (!isEditing) startEditing()
                }
            }
        })

        add(layeredPane, BorderLayout.CENTER)
        recalculateSize()
    }

    /** 容器可用宽度变化时调用，内部会重新计算气泡尺寸 */
    fun setMaxContainerWidth(width: Int) {
        if (width <= 0 || width == maxContainerWidth) return
        maxContainerWidth = width
        recalculateSize()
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


    private fun startEditing() {
        if (isEditing) return
        isEditing = true
        originalContent = content

        if (!enableMarkdown) {
            val area = messageComponent as? JTextArea ?: return
            area.isEditable = true
            area.background = JBColor.YELLOW.darker()
            area.requestFocus()
            installEditKeyListener(area)
        } else {
            val markdownPanel = messageComponent as? MarkdownRendererPanel ?: return
            val originalMarkdown = markdownPanel.getMarkdownSource()
            contentPanel.remove(markdownPanel)
            val editArea = JTextArea(originalMarkdown).apply {
                lineWrap = true
                wrapStyleWord = true
                border = JBUI.Borders.empty(4)
                font = UIManager.getFont("Label.font")
                background = JBColor.YELLOW.darker()
                isEditable = true
            }
            val scrollPane = JBScrollPane(editArea).apply {
                preferredSize = markdownPanel.preferredSize
            }
            contentPanel.add(scrollPane, 0)
            messageComponent = editArea
            contentPanel.revalidate()
            contentPanel.repaint()
            editArea.requestFocus()
            installEditKeyListener(editArea)
        }
    }

    private fun cancelEdit() {
        if (!isEditing) return
        isEditing = false

        // 移除快捷键监听
        if (messageComponent is JTextArea) {
            editKeyListener?.let { (messageComponent as JTextArea).removeKeyListener(it) }
        }
        editKeyListener = null

        if (!enableMarkdown) {
            // 纯文本模式：恢复只读并还原文本
            val area = messageComponent as? JTextArea ?: return
            area.isEditable = false
            area.background = UIManager.getColor("TextArea.background")
            area.text = originalContent ?: ""
        } else {
            // Markdown 模式：重建渲染视图，显示原始 Markdown 源码
            contentPanel.removeAll()
            val markdownPanel = MarkdownRendererPanel().apply {
                render(originalContent ?: content)
            }
            contentPanel.add(markdownPanel)
            messageComponent = markdownPanel
            contentPanel.revalidate()
            contentPanel.repaint()
        }

        // 重新计算气泡尺寸
        recalculateSize()
        revalidate()
        repaint()
    }

    private fun installEditKeyListener(component: JTextArea) {
        val listener = object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                when {
                    // Enter 保存
                    e.keyCode == KeyEvent.VK_ENTER && e.modifiersEx == 0 -> {
                        e.consume()
                        saveEdit()
                    }
                    // ESC 取消
                    e.keyCode == KeyEvent.VK_ESCAPE && e.modifiersEx == 0 -> {
                        e.consume()
                        cancelEdit()
                    }
                }
            }
        }
        component.addKeyListener(listener)
        editKeyListener = listener
    }

    private fun saveEdit() {
        if (!isEditing || messageId == null) return
        val newContent = when (val comp = messageComponent) {
            is JTextArea -> comp.text.trim()
            else -> return
        }
        if (newContent.isEmpty()) return

        ChatHistoryService.getInstance().updateMessageContent(messageId, newContent)

        isEditing = false

        // 移除 KeyListener
        if (messageComponent is JTextArea) {
            editKeyListener?.let { (messageComponent as JTextArea).removeKeyListener(it) }
        }
        editKeyListener = null

        if (!enableMarkdown) {
            val area = messageComponent as JTextArea
            area.isEditable = false
            area.background = UIManager.getColor("TextArea.background")
            area.text = newContent
        } else {
            contentPanel.removeAll()
            val markdownPanel = MarkdownRendererPanel().apply { render(newContent) }
            contentPanel.add(markdownPanel)
            messageComponent = markdownPanel
            contentPanel.revalidate()
            contentPanel.repaint()
        }

        // 重新计算气泡尺寸
        recalculateSize()
        revalidate()
        repaint()
    }

    private var cachedNaturalWidth: Int = -1

    private fun recalculateSize() {
        val insets = getBubbleInsets()
        val maxContentWidth = (maxContainerWidth - insets.horizontal).coerceAtLeast(10)

        if (messageComponent !is JTextArea) {
            if (cachedNaturalWidth <= 0) {
                val hugeWidth = Short.MAX_VALUE.toInt()
                messageComponent.maximumSize = Dimension(hugeWidth, Int.MAX_VALUE)
                messageComponent.size = Dimension(hugeWidth, 1)
                messageComponent.revalidate()
                messageComponent.doLayout()
                cachedNaturalWidth = messageComponent.preferredSize.width
                messageComponent.maximumSize = null   // 恢复默认
            }

            val naturalWidth = cachedNaturalWidth
            val targetContentWidth = minOf(naturalWidth, maxContentWidth).coerceAtLeast(20)

            // 在目标宽度下计算折行高度
            messageComponent.size = Dimension(targetContentWidth, 1)
            messageComponent.revalidate()
            messageComponent.doLayout()
            val targetHeight = messageComponent.preferredSize.height

            preferredSize = Dimension(
                targetContentWidth + insets.horizontal,
                targetHeight + insets.vertical
            )
            return
        }
        else{
            val area = messageComponent as JTextArea
            val availableWidth = (maxContainerWidth - insets.horizontal).coerceAtLeast(10)

            // 使用 FontMetrics 计算文本真实尺寸，避免直接操作组件尺寸
            val (textNaturalWidth, totalHeight) = calculateTextDimensions(area, availableWidth)
            val targetContentWidth = minOf(textNaturalWidth, availableWidth).coerceAtLeast(20) // 最小内容宽度

            preferredSize = Dimension(
                targetContentWidth + insets.horizontal,
                totalHeight + insets.vertical
            )
        }
    }

    /**
     * 利用 [JTextArea] 当前字体度量，计算文本在不换行时的自然宽度，
     * 以及在给定 [availableWidth] 内折行后的总高度（像素）。
     */
    private fun calculateTextDimensions(area: JTextArea, availableWidth: Int): Pair<Int, Int> {
        val text = area.text ?: ""
        val font = area.font
        val fm = area.getFontMetrics(font)

        // 1. 计算不换行时的宽度（最长单行宽度 + 内边距）
        val rawWidth = if (text.isEmpty()) 0 else {
            text.lines().maxOfOrNull { line -> fm.stringWidth(line) } ?: 0
        }
        // 考虑 JTextArea 默认内边距
        val insets = area.insets ?: JBUI.emptyInsets()
        val textNaturalWidth = rawWidth + insets.left + insets.right

        // 2. 计算在可用宽度内折行后的高度
        val targetWidth = minOf(textNaturalWidth, availableWidth)
        val contentWidth = targetWidth - insets.left - insets.right

        return if (text.isEmpty()) {
            Pair(0, fm.height + insets.top + insets.bottom)
        } else {
            val totalHeight = text.lines().sumOf { line ->
                if (line.isEmpty()) fm.height
                else {
                    val lineWidth = fm.stringWidth(line)
                    val lines = ((lineWidth + contentWidth - 1) / contentWidth).coerceAtLeast(1)
                    (lines + 3) * fm.height
                }
            } + insets.top + insets.bottom

            Pair(textNaturalWidth, totalHeight)
        }
    }

    private fun getBubbleInsets(): Insets {
        val bubbleInsets = insets ?: JBUI.emptyInsets()
        val panelInsets = contentPanel.insets ?: JBUI.emptyInsets()
        val borderInsets = contentPanel.border?.getBorderInsets(contentPanel) ?: JBUI.emptyInsets()
        return JBUI.insets(
            bubbleInsets.top + panelInsets.top + borderInsets.top,
            bubbleInsets.left + panelInsets.left + borderInsets.left,
            bubbleInsets.bottom + panelInsets.bottom + borderInsets.bottom,
            bubbleInsets.right + panelInsets.right + borderInsets.right
        )
    }

    private val Insets.horizontal get() = left + right
    private val Insets.vertical get() = top + bottom

    override fun doLayout() {
        super.doLayout()
        layeredPane.setBounds(0, 0, width, height)
        contentPanel.setBounds(0, 0, layeredPane.width, layeredPane.height)
    }

    override fun getMaximumSize(): Dimension {
        return Dimension(maxContainerWidth, Int.MAX_VALUE)
    }

    override fun removeNotify() {
        if (isEditing) {
            cancelEdit()   // 放弃修改并退出编辑
        }
        super.removeNotify()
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