package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXRenderer
import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.FileTypes
import com.intellij.openapi.fileTypes.PlainTextLanguage
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.ui.EditorTextField
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Node
import java.awt.Dimension
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.Icon
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.SwingConstants

/** 围栏/缩进代码块渲染器：使用 JTextArea 展示等宽字体 */
class CodeBlockRenderer : BlockRenderer {
    override fun getSupportedNodeType() = listOf(
        FencedCodeBlock::class.java,
        IndentedCodeBlock::class.java
    )

    override fun render(container: JPanel, node: Node, depth: Int) {
        val code = when (node) {
            is FencedCodeBlock -> node.literal
            is IndentedCodeBlock -> node.literal
            else -> ""
        }.trimEnd()

        // 仅围栏代码块具有 info 属性，支持特殊语言标识
        val info = if (node is FencedCodeBlock) node.info?.trim()?.lowercase() else null

        // 根据 info 渲染数学公式
        when {
            info in listOf("math", "katex", "latex") -> {
                renderLatexBlock(container, code)
                return
            }
            info in listOf("flow", "seq") -> {
                renderDiagramPlaceholder(container, info!!)
                return
            }
        }

        // 默认代码高亮渲染
        val language = when (node) {
            is FencedCodeBlock -> resolveLanguage(node.info)
            else -> PlainTextLanguage.INSTANCE
        }

        val project: Project = ProjectManager.getInstance().openProjects.firstOrNull()
            ?: ProjectManager.getInstance().defaultProject

        if (project != null) {
            val fileType = language.associatedFileType ?: FileTypes.PLAIN_TEXT
            val codeViewer = EditorTextField(code, project, fileType).apply {
                setOneLineMode(false)
                isViewer = true
                font = MarkdownRendererPanel.BASE_FONT
                background = MarkdownColors.codeBlockBackground
                border = JBUI.Borders.empty(8)
            }
            codeViewer.minimumSize = Dimension(50, 40)
            container.add(codeViewer)
        } else {
            val textArea = JTextArea(code).apply {
                isEditable = false
                isOpaque = true
                background = MarkdownColors.codeBlockBackground
                foreground = JBColor.foreground()
                font = MarkdownRendererPanel.BASE_FONT
                border = JBUI.Borders.empty(8)
                lineWrap = false
            }
            val scrollPane = JBScrollPane(textArea).apply {
                border = BorderFactory.createLineBorder(JBColor.border(), 1)
                minimumSize = Dimension(50, 40)
            }
            container.add(scrollPane)
        }
    }

    /** 渲染 LaTeX 公式块（块级公式） */
    private fun renderLatexBlock(container: JPanel, latex: String) {
        val icon: Icon = LaTeXRenderer.renderBlockLatex(latex)
        val label = JLabel(icon).apply {
            horizontalAlignment = SwingConstants.CENTER
            alignmentX = JPanel.CENTER_ALIGNMENT
        }
        container.add(label)
    }

    /** 流程图 / 序列图占位提示（可后续替换为 Mermaid 渲染） */
    private fun renderDiagramPlaceholder(container: JPanel, diagramType: String) {
        val text = "<html><i>${diagramType.uppercase()} diagram rendering is not yet supported.</i></html>"
        val label = JLabel(text).apply {
            foreground = JBColor.GRAY
            horizontalAlignment = SwingConstants.CENTER
            alignmentX = JPanel.CENTER_ALIGNMENT
        }
        container.add(label)
    }

    /** 将 markdown 的 info 字符串（如 "java"）转换为 IntelliJ Language */
    private fun resolveLanguage(info: String?): Language {
        if (info.isNullOrBlank()) return PlainTextLanguage.INSTANCE
        val trimmed = info.trim()

        Language.findLanguageByID(trimmed)?.let { return it }
        Language.findLanguageByID(trimmed.lowercase())?.let { return it }
        Language.findLanguageByID(trimmed.uppercase())?.let { return it }

        for (lang in Language.getRegisteredLanguages()) {
            if (lang.id.equals(trimmed, ignoreCase = true) ||
                lang.displayName.equals(trimmed, ignoreCase = true)) {
                return lang
            }
        }
        return PlainTextLanguage.INSTANCE
    }
}