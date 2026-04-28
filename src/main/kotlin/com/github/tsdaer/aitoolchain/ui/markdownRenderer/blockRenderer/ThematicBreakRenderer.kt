package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import org.commonmark.node.Node
import java.awt.Dimension
import javax.swing.JPanel

/** 水平分割线 */
class ThematicBreakRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(org.commonmark.node.ThematicBreak::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val line = JPanel().apply {
            background = MarkdownColors.separatorBackground
            minimumSize = Dimension(0, 4)
            preferredSize = Dimension(0, 4)
            maximumSize = Dimension(Int.MAX_VALUE, 4)
        }
        container.add(line)
    }
}