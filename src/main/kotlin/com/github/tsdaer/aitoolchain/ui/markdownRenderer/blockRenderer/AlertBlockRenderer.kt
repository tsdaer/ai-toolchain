package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.util.ui.JBUI
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.ext.gfm.alerts.Alert
import java.awt.BorderLayout
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JLabel
import javax.swing.JPanel

// 警示块渲染器
class AlertBlockRenderer : BlockRenderer {
    override fun getSupportedNodeType() = listOf(Alert::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val alertBlock = node as Alert
        val colors = MarkdownColors.alertColors(alertBlock.type)

        val alertContainer = JPanel().apply {
            layout = BorderLayout()
            isOpaque = true
            background = colors.background
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colors.border, 1),
                JBUI.Borders.empty(8, 12)
            )
        }

        // 标题行
        val titleLabel = JLabel().apply {
            text = when (alertBlock.type.uppercase()) {
                "NOTE"      -> "ℹ Note"
                "TIP"       -> "💡 Tip"
                "IMPORTANT" -> "❗ Important"
                "WARNING"   -> "⚠ Warning"
                "CAUTION"   -> "🔥 Caution"
                else        -> "Alert"
            }
            font = MarkdownRendererPanel.BASE_FONT.deriveFont(Font.BOLD)
            foreground = colors.border
            border = JBUI.Borders.emptyBottom(4)
        }
        alertContainer.add(titleLabel, BorderLayout.NORTH)

        // 正文内容（仅第一个段落）
        val contentPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
        }
        var child = alertBlock.firstChild
        while (child != null) {
            if (child is Paragraph) {
                val textPane = ParagraphRenderer.createBaseTextPane()
                MarkdownRendererPanel.appendInlineContent(textPane, child)
                textPane.isEditable = false
                contentPanel.add(textPane)
            }
            child = child.next
        }
        alertContainer.add(contentPanel, BorderLayout.CENTER)
        container.add(alertContainer)
    }
}