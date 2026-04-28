package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import org.commonmark.node.Node
import org.commonmark.node.Text
import org.commonmark.parser.delimiter.DelimiterProcessor
import org.commonmark.parser.delimiter.DelimiterRun

class LaTeXDelimiterProcessor : DelimiterProcessor {
    override fun getOpeningCharacter() = '$'
    override fun getClosingCharacter() = '$'
    override fun getMinLength() = 1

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

        val latexInline = LaTeXInline(latexBuilder.toString().trim())
        opener.insertBefore(latexInline)

        // 返回使用的分隔符长度，框架会自动移除 opener/closer 及相应字符
        return minOf(openingRun.length(), closingRun.length())
    }
}