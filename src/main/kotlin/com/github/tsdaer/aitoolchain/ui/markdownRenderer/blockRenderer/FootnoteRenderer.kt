package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import org.commonmark.ext.footnotes.FootnoteDefinition
import org.commonmark.node.Node
import javax.swing.JPanel
import javax.swing.text.StyleConstants

/** 脚注定义渲染器 */
class FootnoteRenderer : BlockRenderer {
    override fun getSupportedNodeType() = listOf(
        FootnoteDefinition::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val fn = node as FootnoteDefinition
        val textPane = ParagraphRenderer.createBaseTextPane()
        val doc = textPane.styledDocument

        // 显示为 [^label]: 的样式
        val boldStyle = doc.addStyle(null, null)
        StyleConstants.setBold(boldStyle, true)
        doc.insertString(doc.length, "[^${fn.label}]: ", boldStyle)

        MarkdownRendererPanel.appendInlineContent(textPane, fn)
        textPane.isEditable = false
        container.add(textPane)
    }
}