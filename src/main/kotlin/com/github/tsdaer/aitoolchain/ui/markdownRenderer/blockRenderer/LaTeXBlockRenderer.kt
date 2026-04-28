package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXBlock
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXRenderer
import org.commonmark.node.Node
import java.awt.Component.CENTER_ALIGNMENT
import javax.swing.BoxLayout
import javax.swing.JLabel
import javax.swing.JPanel

class LaTeXBlockRenderer : BlockRenderer {
    override fun getSupportedNodeType(): Collection<Class<out Node>> = listOf(LaTeXBlock::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val block = node as LaTeXBlock
        val icon = LaTeXRenderer.renderBlockLatex(block.latex)
        val label = JLabel(icon)
        label.alignmentX = CENTER_ALIGNMENT
        container.add(label)
    }
}