package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownColors
import com.github.tsdaer.aitoolchain.ui.markdownRenderer.MarkdownRendererPanel
import com.intellij.ui.JBColor
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableBody
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.node.Node
import java.awt.Dimension
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JPanel
import javax.swing.JTextPane
import javax.swing.text.SimpleAttributeSet
import javax.swing.text.StyleConstants
import kotlin.math.max

/** 表格渲染器：使用对齐的 JTextPane 网格展示表格内容，表头加粗并着色 */
class TableRenderer : BlockRenderer {

    override fun getSupportedNodeType() = listOf(TableBlock::class.java)

    override fun render(container: JPanel, node: Node, depth: Int) {
        val tableBlock = node as TableBlock

        // 收集所有行的单元格 JTextPane
        val rows = mutableListOf<List<JTextPane>>()
        var isFirstRow = true

        var child = tableBlock.firstChild
        while (child != null) {
            if (child is TableHead || child is TableBody) {
                var rowNode = child.firstChild
                while (rowNode != null) {
                    if (rowNode is TableRow) {
                        val cells = mutableListOf<JTextPane>()
                        var cellNode = rowNode.firstChild
                        while (cellNode != null) {
                            if (cellNode is TableCell) {
                                val cellPane = ParagraphRenderer.createBaseTextPane().apply {
                                    MarkdownRendererPanel.appendInlineContent(this, cellNode)
                                    isEditable = false
                                    // 单元格边框
                                    border = BorderFactory.createLineBorder(JBColor.border(), 1)
                                    // 应用对齐方式
                                    val alignment = when (cellNode.alignment) {
                                        TableCell.Alignment.CENTER -> StyleConstants.ALIGN_CENTER
                                        TableCell.Alignment.RIGHT -> StyleConstants.ALIGN_RIGHT
                                        else -> StyleConstants.ALIGN_LEFT
                                    }
                                    val attrs = SimpleAttributeSet()
                                    StyleConstants.setAlignment(attrs, alignment)
                                    styledDocument.setParagraphAttributes(0, styledDocument.length, attrs, false)
                                }
                                if (isFirstRow && child is TableHead) {
                                    // 表头加粗并设置背景
                                    val doc = cellPane.styledDocument
                                    val boldStyle = doc.addStyle(null, null)
                                    StyleConstants.setBold(boldStyle, true)
                                    doc.setCharacterAttributes(0, doc.length, boldStyle, false)
                                    // 表头背景使用集中管理颜色
                                    cellPane.background = MarkdownColors.tableHeaderBackground
                                    cellPane.isOpaque = true
                                }
                                cells.add(cellPane)
                            }
                            cellNode = cellNode.next
                        }
                        if (cells.isNotEmpty()) rows.add(cells)
                        isFirstRow = false
                    }
                    rowNode = rowNode.next
                }
            }
            child = child.next
        }

        if (rows.isEmpty()) return

        // 计算各列最大宽度
        val columnCount = rows.maxOfOrNull { it.size } ?: 0
        val columnWidths = IntArray(columnCount)
        for (row in rows) {
            for (col in row.indices) {
                val prefWidth = row[col].preferredSize.width
                columnWidths[col] = max(columnWidths[col], prefWidth)
            }
        }

        // 构造表格面板
        val tablePanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createLineBorder(JBColor.border(), 1)
            isOpaque = false
        }

        for (row in rows) {
            val rowPanel = JPanel().apply {
                layout = BoxLayout(this, BoxLayout.X_AXIS)
                isOpaque = false
            }
            for ((colIndex, cell) in row.withIndex()) {
                // 设置单元格宽度，保持列对齐
                cell.preferredSize = Dimension(columnWidths[colIndex], cell.preferredSize.height)
                cell.maximumSize = Dimension(columnWidths[colIndex], Int.MAX_VALUE)
                rowPanel.add(cell)
            }
            tablePanel.add(rowPanel)
        }

        container.add(tablePanel)
    }
}