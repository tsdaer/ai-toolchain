package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import org.commonmark.node.HtmlBlock
import org.commonmark.node.Node
import java.awt.Dimension
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.JPanel
import javax.swing.JTextArea

/** HTML 块渲染器：将原始 HTML 作为代码块显示 */
class HtmlBlockRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(HtmlBlock::class.java)

        override fun render(container: JPanel, node: Node, depth: Int) {
        val htmlBlock = node as HtmlBlock
        val html = htmlBlock.literal.trimEnd()
        val textArea = JTextArea(html).apply {
            isEditable = false
            isOpaque = true
            background = MarkdownColors.codeBlockBackground
            foreground = JBColor.foreground()
            font = MarkdownRendererPanel.BASE_FONT
            border = JBUI.Borders.empty(8)
            lineWrap = true
            toolTipText = "HTML latexBlock"
        }
        val scrollPane = JBScrollPane(textArea).apply {
            border = BorderFactory.createLineBorder(JBColor.border(), 1)
            minimumSize = Dimension(50, 40)
        }
        container.add(scrollPane)
    }
}