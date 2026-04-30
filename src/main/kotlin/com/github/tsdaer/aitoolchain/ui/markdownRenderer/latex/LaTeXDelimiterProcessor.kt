package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import org.commonmark.node.Node
import org.commonmark.node.Text
import org.commonmark.parser.delimiter.DelimiterProcessor
import org.commonmark.parser.delimiter.DelimiterRun

class LaTeXDelimiterProcessor : DelimiterProcessor {
    override fun getOpeningCharacter() = '$'
    override fun getClosingCharacter() = '$'
    override fun getMinLength() = 2

    override fun process(openingRun: DelimiterRun, closingRun: DelimiterRun): Int {
        val opener = openingRun.opener
        val closer = closingRun.closer

        // 收集 opener 和 closer 之间的文本
        val latexBuilder = StringBuilder()
        var node: Node? = opener.next
        while (node != null && node !== closer) {
            if (node is Text) latexBuilder.append(node.literal)
            else latexBuilder.append(node.toString())
            node = node.next
        }

        // 2. 从 AST 中移除 opener 到 closer 之间的所有内容节点
        //    包括 closer 本身（但不包括 opener，因为框架会基于 consumed 处理）
        var current: Node? = opener.next
        while (current != null && current !== closer) {
            val next = current.next
            current.unlink()
            current = next
        }
        // 移除 closer
        closer.unlink()

        val latexInline = LaTeXInline(latexBuilder.toString().trim())
        opener.insertBefore(latexInline)

        // 返回使用的分隔符长度，框架会自动移除 opener/closer 及相应字符
        return openingRun.length()
    }
}