package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.util.ui.JBUI
import org.commonmark.node.BlockQuote
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JPanel

/** 引用块渲染器：带左边框和缩进 */
class BlockQuoteRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(BlockQuote::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val innerPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(4, 8, 4, 0),
                BorderFactory.createMatteBorder(0, 4, 0, 0, MarkdownColors.blockQuoteBorder)
            )
        }
        var child = node.firstChild
        while (child != null) {
            if (child is Paragraph) {
                val textPane = ParagraphRenderer.createBaseTextPane().apply {
                    MarkdownRendererPanel.appendInlineContent(this, child)
                    isEditable = false
                    // 给段落左侧增加内边距，拉开与竖线的距离
                    border = BorderFactory.createCompoundBorder(
                        JBUI.Borders.emptyLeft(16),
                        border
                    )
                }
                innerPanel.add(textPane)
            }
            child = child.next
        }
        container.add(innerPanel)
    }
}