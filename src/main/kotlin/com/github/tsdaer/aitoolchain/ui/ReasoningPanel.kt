package com.github.tsdaer.aitoolchain.ui

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*
import javax.swing.text.html.HTMLEditorKit

/**
 * 可折叠的推理面板，用于在聊天气泡上方显示推理内容。
 */
class ReasoningPanel(content: String) : JPanel(BorderLayout()) {

    private var currentText = content
    private var maxWidth = 400

    private val reasoningFont: Font
        get() {
            val scheme = EditorColorsManager.getInstance().globalScheme
            val face = scheme.editorFontName ?: "Monospaced"
            val size = scheme.editorFontSize
            return Font(face, Font.ITALIC, size)
        }

    private val toggleButton = JButton("🧠 推理").apply {
        isContentAreaFilled = false
        border = JBUI.Borders.empty(2, 0)
        font = font.deriveFont(Font.BOLD, 12f)
        foreground = JBColor.GRAY
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        horizontalAlignment = SwingConstants.LEFT
    }

    private val reasoningPane = JTextPane().apply {
        isEditable = false
        isOpaque = false
        this.font = reasoningFont
        border = JBUI.Borders.empty(4, 12, 4, 4)
        contentType = "text/html"
        editorKit = HTMLEditorKit()
        text = formatAsHtml(currentText)
        isVisible = false
    }

    init {
        isOpaque = false

        font = reasoningFont

        add(toggleButton, BorderLayout.NORTH)
        add(reasoningPane, BorderLayout.CENTER)

        toggleButton.addActionListener {
            reasoningPane.isVisible = !reasoningPane.isVisible
            toggleButton.text = if (reasoningPane.isVisible) "− 推理" else "🧠 推理"
            revalidateAndNotifyParents()
        }
    }

    /**
     * 根据传入的字体生成 CSS 样式字符串
     */
    private fun getFontCSS(): String {
        val family = font.family
        val size = font.size
        val isItalic = font.isItalic
        val isBold = font.isBold

        val style = when {
            isItalic && isBold -> "italic bold"
            isItalic -> "italic"
            isBold -> "bold"
            else -> "normal"
        }
        return "font-family:'$family', sans-serif; font-size:${size}px; font-style:${if (isItalic) "italic" else "normal"}; font-weight:${if (isBold) "bold" else "normal"};"
    }

    /**
     * 将普通文本转换为 HTML，换行转为 <br>，并对特殊字符转义
     */
    private fun formatAsHtml(text: String): String {
        val escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
        val withBreaks = escaped.replace("\n", "<br>")
        val fontCSS = getFontCSS()
        return "<html><body style='margin:0; padding:0; ${fontCSS} color:#5A5A5A;'>$withBreaks</body></html>"
    }

    /**
     * 设置最大宽度（主要影响父容器布局，JTextPane 自身会适应宽度）
     */
    fun setMaxContentWidth(width: Int) {
        if (width <= 0 || width == maxWidth) return
        maxWidth = width
        // 无需重新设置 HTML，因为 JTextPane 会自动适应新宽度
        revalidateAndNotifyParents()
    }

    /**
     * 更新推理内容（支持流式追加）
     */
    fun setText(newText: String) {
        currentText = newText
        reasoningPane.text = formatAsHtml(currentText)
        revalidateAndNotifyParents()
    }

    private fun revalidateAndNotifyParents() {
        revalidate()
        repaint()
        var parent = parent
        while (parent != null) {
            if (parent is JComponent) {
                parent.revalidate()
                parent.repaint()
            }
            // 如果遇到滚动面板或顶层窗口，停止向上传播（可选）
            if (parent is JScrollPane || parent is JDialog || parent is JFrame) break
            parent = parent.parent
        }
    }

    override fun getMaximumSize(): Dimension = Dimension(maxWidth, Int.MAX_VALUE)

    override fun getPreferredSize(): Dimension {
        // 让父布局根据 JTextPane 的实际首选尺寸决定总高度
        val pref = super.getPreferredSize()
        return Dimension(minOf(pref.width, maxWidth), pref.height)
    }
}