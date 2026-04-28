package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import org.commonmark.node.Heading
import org.commonmark.node.Node
import java.awt.Dimension
import javax.swing.BorderFactory
import javax.swing.JPanel
import javax.swing.text.StyleConstants

/** 标题渲染器：按级别调整字体大小并加粗，一二级标题下方添加分隔线 */
class HeadingRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(Heading::class.java)

        override fun render(container: JPanel, node: Node, depth: Int) {
        val heading = node as Heading
        val textPane = ParagraphRenderer.createBaseTextPane()
        MarkdownRendererPanel.appendInlineContent(textPane, node)
        val size = when (heading.level) {
            1 -> 20
            2 -> 18
            3 -> 16
            else -> 14
        }
        val doc = textPane.styledDocument
        // 将整个段落设定为标题样式
        val style = doc.addStyle(null, null)
        StyleConstants.setBold(style, true)
        StyleConstants.setFontSize(style, size)
        doc.setCharacterAttributes(0, doc.length, style, false)
        textPane.isEditable = false
        container.add(textPane)

        // 一级或二级标题下方添加细横线
        if (heading.level == 1 || heading.level == 2) {
            addHeadingSeparator(container)
        }
    }

    private fun addHeadingSeparator(container: JPanel) {
        val line = JPanel().apply {
            background = MarkdownColors.separatorBackground
            minimumSize = Dimension(0, 2)
            preferredSize = Dimension(0, 2)
            maximumSize = Dimension(Int.MAX_VALUE, 2)
            border = BorderFactory.createEmptyBorder(2, 0, 0, 0)
        }
        container.add(line)
    }
}