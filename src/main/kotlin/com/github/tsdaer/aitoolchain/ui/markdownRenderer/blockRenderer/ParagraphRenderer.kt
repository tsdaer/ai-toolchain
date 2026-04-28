package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import org.commonmark.node.Node
import javax.swing.JPanel
import javax.swing.JTextPane

/** 段落渲染器：使用 JTextPane 展示内联富文本 */
class ParagraphRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(org.commonmark.node.Paragraph::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val textPane = createBaseTextPane()
        MarkdownRendererPanel.appendInlineContent(textPane, node)
        textPane.isEditable = false
        container.add(textPane)
    }

    companion object {
        fun createBaseTextPane(): JTextPane {
            return JTextPane().apply {
                isOpaque = false
                border = JBUI.Borders.empty(2, 0)
                isEditable = false
                font = MarkdownRendererPanel.BASE_FONT
                foreground = JBColor.foreground()
            }
        }
    }
}