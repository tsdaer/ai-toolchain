package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.util.ui.JBUI
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BulletList
import org.commonmark.node.ListBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import javax.swing.BoxLayout
import javax.swing.JPanel

/** 列表渲染器：支持有序/无序列表、任务列表以及嵌套缩进 */
class ListRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(
        OrderedList::class.java,
        BulletList::class.java
    )

    override fun render(container: JPanel, node: Node, depth: Int) {
        val isOrdered = node is OrderedList
        var itemIndex = 1
        var currentItem = node.firstChild
        while (currentItem != null) {
            if (currentItem is ListItem) {
                // 先扫描该列表项，获取任务标记（如果存在）
                var taskMarker: TaskListItemMarker? = null
                var scanNode = currentItem.firstChild
                while (scanNode != null) {
                    if (scanNode is TaskListItemMarker) {
                        taskMarker = scanNode
                        break
                    }
                    scanNode = scanNode.next
                }

                val itemPanel = JPanel().apply {
                    layout = BoxLayout(this, BoxLayout.Y_AXIS)
                    isOpaque = false
                    border = JBUI.Borders.emptyLeft(16 + depth * 16)
                }

                var isFirstParagraph = true
                var child = currentItem.firstChild
                while (child != null) {
                    when (child) {
                        is Paragraph -> {
                            val textPane = ParagraphRenderer.createBaseTextPane()
                            if (isFirstParagraph) {
                                if (taskMarker != null) {
                                    // 任务列表项：有序时加序号，无序时仅复选框
                                    val prefix = if (isOrdered) "$itemIndex. " else ""
                                    val check = if (taskMarker.isChecked) "☑ " else "☐ "
                                    val doc = textPane.styledDocument
                                    doc.insertString(0, prefix + check, null)
                                    // 渲染段落内容（跳过 marker，因为它不在段落内）
                                    MarkdownRendererPanel.appendInlineContent(textPane, child)
                                } else {
                                    // 普通列表项：有序时加序号，无序时用层次标记
                                    val prefix = if (isOrdered) "$itemIndex. " else getUnorderedPrefix(depth)
                                    val doc = textPane.styledDocument
                                    doc.insertString(0, prefix, null)
                                    MarkdownRendererPanel.appendInlineContent(textPane, child)
                                }
                                isFirstParagraph = false
                            } else {
                                MarkdownRendererPanel.appendInlineContent(textPane, child)
                            }
                            textPane.isEditable = false
                            itemPanel.add(textPane)
                        }

                        is BulletList, is OrderedList -> {
                            (container.parent as? MarkdownRendererPanel)?.renderBlockToContainer(
                                itemPanel, child, depth + 1
                            ) ?: run {
                                ListRenderer().render(itemPanel, child, depth + 1)
                            }
                        }

                        else -> {
                            (container.parent as? MarkdownRendererPanel)?.renderBlockToContainer(
                                itemPanel, child, depth
                            ) ?: run {
                                ParagraphRenderer().render(itemPanel, child, depth)
                            }
                        }
                    }
                    child = child.next
                }
                container.add(itemPanel)
                // 每处理完一个列表项，序号递增（仅用于有序列表）
                itemIndex++
            }
            currentItem = currentItem.next
        }
    }

    /** 根据嵌套深度返回无序列表的前缀标记 */
    private fun getUnorderedPrefix(depth: Int): String {
        return when (depth) {
            0 -> "● "
            1 -> "○ "
            2 -> "■ "
            else -> "□ "
        }
    }
}