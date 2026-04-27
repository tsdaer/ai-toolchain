package com.github.tsdaer.aitoolchain.ui

import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import org.commonmark.node.*
import org.commonmark.parser.Parser
import java.awt.*
import javax.swing.*
import javax.swing.text.*

/**
 * 将 Markdown 文本渲染为原生 Swing 组件的抽象面板。
 *
 * 采用 AST 遍历 + 节点类型到块级渲染器的映射架构，内联内容通过
 * [JTextPane] 的 [StyledDocument] 实现样式（加粗、斜体、代码等）。
 *
 * 可通过 [registerBlockRenderer] 动态扩展支持的节点类型。
 */
class MarkdownRendererPanel : JPanel() {

    private val parser = Parser.builder().build()
    private val blockRenderers = mutableMapOf<Class<out Node>, BlockRenderer>()

    init {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        border = JBUI.Borders.empty(4)

        // 注册默认块级渲染器
        registerDefaultRenderers()
    }

    /** 渲染 markdown 字符串，清除旧内容并重建 UI。 */
    fun render(markdown: String) {
        removeAll()
        val document = parser.parse(markdown)
        renderNode(document)
        revalidate()
        repaint()
    }

    /** 注册自定义块级渲染器 */
    fun registerBlockRenderer(nodeType: Class<out Node>, renderer: BlockRenderer) {
        blockRenderers[nodeType] = renderer
    }

    // ──────────────── 内部渲染调度 ────────────────

    private fun renderNode(node: Node) {
        var current: Node? = node.firstChild
        while (current != null) {
            val renderer = blockRenderers[current.javaClass]
            if (renderer != null) {
                renderer.render(this, current)
            } else {
                // 未注册的块级节点默认生成段落处理
                renderFallbackBlock(current)
            }
            current = current.next
        }
    }

    private fun renderFallbackBlock(node: Node) {
        // 把未识别节点当作普通段落处理
        blockRenderers[Paragraph::class.java]?.render(this, node)
    }

    // ──────────────── 默认块级渲染器注册 ────────────────

    private fun registerDefaultRenderers() {
        blockRenderers[Paragraph::class.java] = ParagraphRenderer()
        blockRenderers[Heading::class.java] = HeadingRenderer()
        blockRenderers[FencedCodeBlock::class.java] = CodeBlockRenderer()
        blockRenderers[IndentedCodeBlock::class.java] = CodeBlockRenderer()
        blockRenderers[BulletList::class.java] = ListRenderer()
        blockRenderers[OrderedList::class.java] = ListRenderer()
        blockRenderers[BlockQuote::class.java] = BlockQuoteRenderer()
        blockRenderers[ThematicBreak::class.java] = ThematicBreakRenderer()
    }

    // ──────────────── 内联内容构建工具 ────────────────

    companion object {
        /** 字体常量 */
        internal val BASE_FONT = UIManager.getFont("Label.font") ?: Font("SansSerif", Font.PLAIN, 13)
        internal val CODE_FONT = Font("Monospaced", Font.PLAIN, 13)

        /**
         * 将内联节点树转换为 [StyledDocument] 文本，应用到 [textPane]。
         * 后续可通过 [textPane] 的文档获取富文本内容。
         */
        fun appendInlineContent(textPane: JTextPane, parentNode: Node) {
            val doc = textPane.styledDocument
            var child = parentNode.firstChild
            while (child != null) {
                appendInlineNode(doc, child)
                child = child.next
            }
        }

        private fun appendInlineNode(doc: StyledDocument, node: Node) {
            when (node) {
                is Text -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setFontSize(style, BASE_FONT.size)
                    StyleConstants.setForeground(style, JBColor.foreground())
                    doc.insertString(doc.length, node.literal, style)
                }
                is Emphasis -> {
                    // 斜体
                    val style = doc.addStyle(null, null)
                    StyleConstants.setItalic(style, true)
                    processChildInline(doc, node, style)
                }
                is StrongEmphasis -> {
                    // 加粗
                    val style = doc.addStyle(null, null)
                    StyleConstants.setBold(style, true)
                    processChildInline(doc, node, style)
                }
                is Code -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, CODE_FONT.family)
                    StyleConstants.setFontSize(style, CODE_FONT.size)
                    StyleConstants.setBackground(style, JBColor(Color(0xEEEEEE), Color(0x333333)))
                    doc.insertString(doc.length, node.literal, style)
                }
                is SoftLineBreak -> doc.insertString(doc.length, " ", null)
                is HardLineBreak -> doc.insertString(doc.length, "\n", null)
                is Link -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setUnderline(style, true)
                    StyleConstants.setForeground(style, JBColor(Color(0x2A5DB0), Color(0x7AAEFF)))
                    val start = doc.length
                    processChildInline(doc, node, style)
                    // 可选：追加 URL 提示，此处省略
                }
                is org.commonmark.node.Image -> {
                    // 简化处理：显示替代文本
                    val style = doc.addStyle(null, null)
                    StyleConstants.setItalic(style, true)
                    StyleConstants.setForeground(style, JBColor.GRAY)
                    doc.insertString(doc.length, "[Image: ${node.destination}]", style)
                }
                else -> {
                    // 其他内联节点按普通文本处理
                    val fallback = doc.addStyle(null, null)
                    doc.insertString(doc.length, node.toString(), fallback)
                }
            }
        }

        private fun processChildInline(doc: StyledDocument, parent: Node, baseStyle: Style) {
            var child = parent.firstChild
            while (child != null) {
                if (child is Text) {
                    val combinedStyle = doc.addStyle(null, baseStyle)
                    doc.insertString(doc.length, child.literal, combinedStyle)
                } else {
                    // 嵌套内联样式（例如加粗中的斜体）递归处理
                    appendInlineNode(doc, child)
                }
                child = child.next
            }
        }
    }
}

/**
 * 块级节点渲染器接口。
 * 每个实现负责将一种块级节点转换为 Swing 组件并添加到 [parent] 容器。
 */
interface BlockRenderer {
    fun render(parent: MarkdownRendererPanel, node: Node)
}

// ────────────── 各块级节点的默认实现 ──────────────

/** 段落渲染器：使用 JTextPane 展示内联富文本 */
class ParagraphRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
        val textPane = createBaseTextPane()
        MarkdownRendererPanel.appendInlineContent(textPane, node)
        textPane.isEditable = false
        parent.add(textPane)
    }

    companion object {
        fun createBaseTextPane(): JTextPane {
            return JTextPane().apply {
                isOpaque = false
                border = JBUI.Borders.empty(2, 0)
                isEditable = false
                // 基础字体
                font = MarkdownRendererPanel.BASE_FONT
                foreground = JBColor.foreground()
            }
        }
    }
}

/** 标题渲染器：按级别调整字体大小并加粗 */
class HeadingRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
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
        parent.add(textPane)
    }
}

/** 围栏/缩进代码块渲染器：使用 JTextArea 展示等宽字体 */
class CodeBlockRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
        val code = when (node) {
            is FencedCodeBlock -> node.literal
            is IndentedCodeBlock -> node.literal
            else -> ""
        }.trimEnd()

        val textArea = JTextArea(code).apply {
            isEditable = false
            isOpaque = true
            background = JBColor(Color(0xF0F0F0), Color(0x2B2B2B))
            foreground = JBColor.foreground()
            font = Font("Monospaced", Font.PLAIN, 13)
            border = JBUI.Borders.empty(8)
            lineWrap = false
        }
        val scrollPane = JBScrollPane(textArea).apply {
            border = BorderFactory.createLineBorder(JBColor.border(), 1)
            minimumSize = Dimension(50, 40)
        }
        parent.add(scrollPane)
    }
}

/** 列表渲染器：条目前添加前缀（圆点/数字） */
class ListRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
        val isOrdered = node is OrderedList
        var itemIndex = 1
        var currentItem = node.firstChild
        while (currentItem != null) {
            if (currentItem is ListItem) {
                val textPane = ParagraphRenderer.createBaseTextPane()
                val prefix = if (isOrdered) "$itemIndex. " else "• "
                val doc = textPane.styledDocument
                doc.insertString(0, prefix, null)
                MarkdownRendererPanel.appendInlineContent(textPane, currentItem)
                textPane.isEditable = false
                parent.add(textPane)
                itemIndex++
            }
            currentItem = currentItem.next
        }
    }
}

/** 引用块渲染器：带左边框和缩进 */
class BlockQuoteRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
        val innerPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(4, 8, 4, 0),
                BorderFactory.createMatteBorder(0, 4, 0, 0, JBColor(Color(0xCCCCCC), Color(0x555555)))
            )
        }
        var child = node.firstChild
        while (child != null) {
            if (child is Paragraph) {
                val textPane = ParagraphRenderer.createBaseTextPane()
                MarkdownRendererPanel.appendInlineContent(textPane, child)
                textPane.isEditable = false
                innerPanel.add(textPane)
            }
            child = child.next
        }
        parent.add(innerPanel)
    }
}

/** 水平分割线 */
class ThematicBreakRenderer : BlockRenderer {
    override fun render(parent: MarkdownRendererPanel, node: Node) {
        val line = JPanel().apply {
            background = JBColor.border()
            // 高度固定为 1px，宽度由 BoxLayout 自动拉伸到容器宽度
            minimumSize = Dimension(0, 1)
            preferredSize = Dimension(0, 1)
            maximumSize = Dimension(Int.MAX_VALUE, 1)
        }
        parent.add(line)
    }
}