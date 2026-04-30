package com.github.tsdaer.aitoolchain.ui.markdownRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer.BlockRenderer
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXExtension
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXInline
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex.LaTeXRenderer
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.linkNavigation.LinkNavigationService
import com.intellij.ide.DataManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.colors.EditorColorsListener
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.util.Disposer
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.footnotes.FootnoteReference
import org.commonmark.ext.footnotes.FootnotesExtension
import org.commonmark.ext.front.matter.YamlFrontMatterBlock
import org.commonmark.ext.front.matter.YamlFrontMatterExtension
import org.commonmark.ext.front.matter.YamlFrontMatterNode
import org.commonmark.ext.gfm.alerts.AlertsExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.heading.anchor.HeadingAnchorExtension
import org.commonmark.ext.image.attributes.ImageAttributes
import org.commonmark.ext.image.attributes.ImageAttributesExtension
import org.commonmark.ext.ins.Ins
import org.commonmark.ext.ins.InsExtension
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.*
import org.commonmark.parser.Parser
import java.awt.Cursor
import java.awt.Font
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.net.URI
import java.util.*
import javax.swing.*
import javax.swing.text.Style
import javax.swing.text.StyleConstants
import javax.swing.text.StyledDocument
import kotlin.concurrent.thread


/**
 * 将 Markdown 文本渲染为原生 Swing 组件的抽象面板。
 *
 * 采用 AST 遍历 + 节点类型到块级渲染器的映射架构，内联内容通过
 * [JTextPane] 的 [StyledDocument] 实现样式（加粗、斜体、代码等）。
 *
 * 可通过 [registerBlockRenderer] 动态扩展支持的节点类型。
 */
class MarkdownRendererPanel : JPanel() {

    private val parser = Parser.builder()
        .extensions(listOf(
            AlertsExtension.create(),
            AutolinkExtension.create(),
            FootnotesExtension.create(),
            HeadingAnchorExtension.create(),
            ImageAttributesExtension.create(),
            InsExtension.create(),
            StrikethroughExtension.create(),
            TablesExtension.create(),
            TaskListItemsExtension.create(),
            YamlFrontMatterExtension.create(),

            LaTeXExtension.create()
        ))
        .build()
    private val blockRenderers = mutableMapOf<Class<out Node>, BlockRenderer>()

    // 保存最近渲染的原始 Markdown，用于主题/配色切换时自动重绘
    private var lastMarkdown: String = ""

    fun getMarkdownSource(): String = lastMarkdown

    // 用于关联消息总线连接的释放
    private var messageBusConnection: Disposable? = null

    init {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        border = JBUI.Borders.empty(4)

        registerAutoDiscoveredRenderers()

        // 监听 L&F 变化，自动重新渲染内容
        UIManager.addPropertyChangeListener { evt ->
            if ("lookAndFeel" == evt.propertyName && lastMarkdown.isNotEmpty()) {
                // 重新渲染需要清空并重建所有子组件，因此直接调用 render 方法
                render(lastMarkdown)
            }
        }

        // 监听编辑器配色方案变化，自动重新渲染内容
        val disposable = Disposer.newDisposable()
        messageBusConnection = disposable
        ApplicationManager.getApplication().messageBus.connect(disposable)
            .subscribe(EditorColorsManager.TOPIC, object : EditorColorsListener {
                override fun globalSchemeChange(scheme: EditorColorsScheme?) {
                    if (lastMarkdown.isNotEmpty()) {
                        render(lastMarkdown)
                    }
                }
            })
    }

    override fun removeNotify() {
        super.removeNotify()
        // 组件被移除时断开消息总线连接
        messageBusConnection?.let {
            Disposer.dispose(it)
            messageBusConnection = null
        }
    }

    /** 渲染 markdown 字符串，清除旧内容并重建 UI。 */
    fun render(markdown: String) {
        lastMarkdown = markdown   // 缓存内容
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

    /**
     * 将节点 `node` 按照块级渲染器规则渲染到目标容器 `container` 中。
     * 可指定嵌套深度，供列表等需要缩进的情况使用。
     */
    fun renderBlockToContainer(container: JPanel, node: Node, depth: Int = 0) {
        val renderer = blockRenderers[node.javaClass]
        if (renderer != null) {
            renderer.render(container, node, depth)
        } else {
            // 未注册的节点回退到段落渲染
            blockRenderers[Paragraph::class.java]?.render(container, node, depth)
        }
    }

    // ──────────────── 内部渲染调度 ────────────────

    private fun renderNode(node: Node) {
        var current: Node? = node.firstChild
        var isFirst = true
        while (current != null) {
            if (!isFirst) {
                add(Box.createVerticalStrut(18))
            }
            // 忽略 YAML front matter 块（不显示）
            if (current is YamlFrontMatterBlock) {
                current = current.next
                continue
            }
            // 使用统一入口渲染到本面板
            renderBlockToContainer(this, current)
            current = current.next
            isFirst = false
        }
    }

    // ──────────────── 默认块级渲染器注册 ────────────────
    private fun registerAutoDiscoveredRenderers() {
        val loader = ServiceLoader.load(BlockRenderer::class.java, javaClass.classLoader)
        for (renderer in loader) {
            renderer.getSupportedNodeType().forEach { nodeType ->
                registerBlockRenderer(nodeType, renderer)
            }
        }
    }

    // ──────────────── 内联内容构建工具 ────────────────

    companion object {
        /** 字体常量 */
        internal val BASE_FONT: Font
            get() {
                val scheme = EditorColorsManager.getInstance().globalScheme
                val face = scheme.editorFontName ?: "Monospaced"
                val size = scheme.editorFontSize
                return Font(face, Font.PLAIN, size)
            }

        // ---------- 图片缓存 ----------
        private val imageCacheLock = Any()
        private val imageCache = HashMap<String, ImageIcon?>()  // null 表示加载失败

        /**
         * 将内联节点树转换为 [StyledDocument] 文本，应用到 [textPane]。
         * 后续可通过 [textPane] 的文档获取富文本内容。
         */
        fun appendInlineContent(textPane: JTextPane, parentNode: Node) {
            val doc = textPane.styledDocument
            installLinkHandlerIfNeeded(textPane)
            var child = parentNode.firstChild
            while (child != null) {
                appendInlineNode(textPane, doc, child)
                child = child.next
            }
        }

        fun appendInlineNode(textPane: JTextPane, doc: StyledDocument, node: Node) {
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
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setItalic(style, true)
                    processChildInline(textPane, doc, node, style)
                }
                is StrongEmphasis -> {
                    // 加粗
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setBold(style, true)
                    processChildInline(textPane, doc, node, style)
                }
                is Code -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setFontSize(style, BASE_FONT.size)
                    StyleConstants.setBackground(style, MarkdownColors.inlineCodeBackground)
                    doc.insertString(doc.length, node.literal, style)
                }
                is FootnoteReference -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setForeground(style, MarkdownColors.linkForeground)
                    StyleConstants.setSuperscript(style, true)
                    doc.insertString(doc.length, "[^${node.label}]", style)
                }
                is ImageAttributes -> {
                    // 图片属性由外部图片节点处理，此处无需渲染
                }
                is Ins -> {
                    // 下划线样式
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setUnderline(style, true)
                    processChildInline(textPane, doc, node, style)
                }
                is TaskListItemMarker -> {
                    // 任务列表复选框
                    val style = doc.addStyle(null, null)
                    val check = if (node.isChecked) "☑ " else "☐ "
                    doc.insertString(doc.length, check, style)
                }
                is YamlFrontMatterNode ->{

                }
                is Strikethrough -> {
                    // 删除线
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setStrikeThrough(style, true)
                    processChildInline(textPane, doc, node, style)
                }
                is SoftLineBreak -> doc.insertString(doc.length, " ", null)
                is HardLineBreak -> doc.insertString(doc.length, "\n", null)
                is HtmlInline -> {
                    // 处理 HTML 上标和下标标签
                    val literal = node.literal
                    when {
                        literal.startsWith("<sub>", ignoreCase = true) && literal.endsWith("</sub>", ignoreCase = true) -> {
                            val inner = literal.removeSurrounding("<sub>", "</sub>") ?: literal.removeSurrounding("<SUB>", "</SUB>")
                            val style = doc.addStyle(null, null)
                            StyleConstants.setFontFamily(style, BASE_FONT.family)
                            StyleConstants.setSubscript(style, true)
                            doc.insertString(doc.length, inner ?: "", style)
                        }
                        literal.startsWith("<sup>", ignoreCase = true) && literal.endsWith("</sup>", ignoreCase = true) -> {
                            val inner = literal.removeSurrounding("<sup>", "</sup>") ?: literal.removeSurrounding("<SUP>", "</SUP>")
                            val style = doc.addStyle(null, null)
                            StyleConstants.setFontFamily(style, BASE_FONT.family)
                            StyleConstants.setSuperscript(style, true)
                            doc.insertString(doc.length, inner ?: "", style)
                        }
                        else -> {
                            // 其他 HTML 内联原样输出
                            val style = doc.addStyle(null, null)
                            StyleConstants.setFontFamily(style, BASE_FONT.family)
                            doc.insertString(doc.length, literal, style)
                        }
                    }
                }
                is Link -> {
                    val style = doc.addStyle(null, null)
                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                    StyleConstants.setUnderline(style, true)
                    StyleConstants.setForeground(style, MarkdownColors.linkForeground)
                    // 将目标 URL 存入样式属性
                    style.addAttribute(LinkNavigationService.LINK_ATTRIBUTE, node.destination)
                    processChildInline(textPane, doc, node, style)
                }
                is Image -> {
                    val offset = doc.length
                    val placeholderText = "[Loading...] "
                    val placeholderStyle = doc.addStyle(null, null)
                    StyleConstants.setItalic(placeholderStyle, true)
                    StyleConstants.setForeground(placeholderStyle, MarkdownColors.imageAltForeground)
                    doc.insertString(offset, placeholderText, placeholderStyle)

                    val pos = doc.createPosition(offset)
                    loadImageIconAsync(node.destination) { icon ->
                        SwingUtilities.invokeLater {
                            try {
                                val currentOffset = pos.offset
                                doc.remove(currentOffset, placeholderText.length)
                                if (icon != null) {
                                    val style = doc.addStyle(null, null)
                                    StyleConstants.setIcon(style, icon)
                                    doc.insertString(currentOffset, " ", style)
                                } else {
                                    val style = doc.addStyle(null, null)
                                    StyleConstants.setFontFamily(style, BASE_FONT.family)
                                    StyleConstants.setItalic(style, true)
                                    StyleConstants.setForeground(style, MarkdownColors.imageAltForeground)
                                    doc.insertString(currentOffset, "[Image: ${node.destination}]", style)
                                }
                                textPane.invalidate()
                                textPane.setSize(textPane.width, textPane.preferredSize.height)
                                textPane.revalidate()
                                textPane.repaint()

                                var parent = textPane.parent
                                while (parent != null) {
                                    parent.invalidate()
                                    parent.revalidate()
                                    parent.repaint()

                                    // 如果某一层是 JScrollPane，确保视口也被刷新
                                    if (parent is JScrollPane) {
                                        parent.viewport.revalidate()
                                        parent.viewport.repaint()
                                    }
                                    parent = parent.parent
                                }
                            } catch (_: Exception) {
                                // 文档可能已被修改，忽略
                            }
                        }
                    }
                }
                is LaTeXInline -> {
                    val icon = LaTeXRenderer.renderInlineLatex(node.latex)
                    val style = doc.addStyle(null, null)
                    StyleConstants.setIcon(style, icon)
                    doc.insertString(doc.length, " ", style)
                }
                else -> {
                    // 其他内联节点按普通文本处理
                    val fallback = doc.addStyle(null, null)
                    doc.insertString(doc.length, node.toString(), fallback)
                }
            }
        }

        private fun processChildInline(textPane: JTextPane, doc: StyledDocument, parent: Node, baseStyle: Style) {
            var child = parent.firstChild
            while (child != null) {
                if (child is Text) {
                    val combinedStyle = doc.addStyle(null, baseStyle)
                    doc.insertString(doc.length, child.literal, combinedStyle)
                } else {
                    // 嵌套内联样式（例如加粗中的删除线）递归处理
                    appendInlineNode(textPane, doc, child)
                }
                child = child.next
            }
        }

        private const val MAX_IMAGE_WIDTH = 400

        private fun loadImageIcon(source: String): ImageIcon? {
            return try {
                val url = try {
                    // 尝试作为绝对 URL 解析
                    URI(source).toURL()
                } catch (_: java.net.MalformedURLException) {
                    // 尝试作为本地文件
                    java.io.File(source).toURI().toURL()
                }
                val originalImage = javax.imageio.ImageIO.read(url) ?: return null
                // 缩放图片，保持宽高比
                val scaledWidth = originalImage.width.coerceAtMost(MAX_IMAGE_WIDTH)
                val scaledHeight = if (originalImage.width > scaledWidth)
                    (originalImage.height.toDouble() * scaledWidth / originalImage.width).toInt()
                else originalImage.height
                val scaledImage = originalImage.getScaledInstance(scaledWidth, scaledHeight, java.awt.Image.SCALE_SMOOTH)
                ImageIcon(scaledImage)
            } catch (_: Exception) {
                null
            }
        }

        private fun loadImageIconAsync(source: String, callback: (ImageIcon?) -> Unit) {
            // 1. 检查缓存
            synchronized(imageCacheLock) {
                if (imageCache.containsKey(source)) {
                    callback(imageCache[source])
                    return
                }
            }
            // 2. 缓存未命中，后台加载
            thread(isDaemon = true) {
                val icon = loadImageIcon(source)
                // 3. 存入缓存（包括 null，表示加载失败，避免重复尝试）
                synchronized(imageCacheLock) {
                    imageCache[source] = icon
                }
                callback(icon)
            }
        }

        private fun installLinkHandlerIfNeeded(textPane: JTextPane) {
            if (textPane.getClientProperty("linkHandlerInstalled") == true) return
            textPane.putClientProperty("linkHandlerInstalled", true)

            val motionListener = object : MouseMotionAdapter() {
                override fun mouseMoved(e: MouseEvent) {
                    val pane = e.source as? JTextPane ?: return
                    val pos = pane.viewToModel2D(e.point) ?: return
                    val attr = pane.styledDocument.getCharacterElement(pos).attributes
                    val linkUrl = attr.getAttribute(LinkNavigationService.LINK_ATTRIBUTE) as? String
                    pane.cursor = if (linkUrl != null) {
                        Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    } else {
                        Cursor.getDefaultCursor()
                    }
                    pane.toolTipText = linkUrl
                }
            }

            val clickListener = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (!e.isControlDown) return
                    val pane = e.source as? JTextPane ?: return
                    val pos = pane.viewToModel2D(e.point) ?: return
                    val attr = pane.styledDocument.getCharacterElement(pos).attributes
                    val linkUrl = attr.getAttribute(LinkNavigationService.LINK_ATTRIBUTE) as? String ?: return
                    val dataContext = DataManager.getInstance().getDataContext(pane)
                    val project = CommonDataKeys.PROJECT.getData(dataContext)
                    LinkNavigationService.navigate(project, linkUrl)
                }
                override fun mouseExited(e: MouseEvent) {
                    (e.source as? JTextPane)?.toolTipText = null
                }
            }

            textPane.addMouseMotionListener(motionListener)
            textPane.addMouseListener(clickListener)
        }

    }
}
