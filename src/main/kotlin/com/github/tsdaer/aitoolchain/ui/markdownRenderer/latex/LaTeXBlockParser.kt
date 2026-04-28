package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import org.commonmark.parser.block.AbstractBlockParser
import org.commonmark.parser.block.BlockContinue
import org.commonmark.parser.block.BlockStart
import org.commonmark.parser.block.MatchedBlockParser
import org.commonmark.parser.block.ParserState

class LaTeXBlockParser(private val latexBuilder: StringBuilder = StringBuilder()) : AbstractBlockParser() {
    val latexBlock = LaTeXBlock("")

    override fun getBlock() = latexBlock

    override fun isContainer() = false
    override fun canContain(block: org.commonmark.node.Block) = false

    override fun tryContinue(state: ParserState): BlockContinue {
        val lineContent = state.line.content
        if (lineContent.trim().endsWith("$$") && lineContent.trim().length >= 4) {
            // 结束行：提取最后 $$ 之前的内容
            val endIndex = lineContent.lastIndexOf("$$")
            val part = lineContent.substring(0, endIndex).trim()
            if (part.isNotEmpty()) {
                latexBuilder.append(part).append("\n")
            }
            // 设置最终 LaTeX 字符串
            (latexBlock as LaTeXBlock).updateLatex(latexBuilder.toString().trim())
            return BlockContinue.finished()
        } else {
            // 继续收集行
            latexBuilder.append(lineContent).append("\n")
            return BlockContinue.atIndex(state.index)
        }
    }

    class Factory : org.commonmark.parser.block.BlockParserFactory {
        override fun tryStart(state: ParserState, matchedBlockParser: MatchedBlockParser): BlockStart? {
            val line = state.line
            if (line.content.length >= 2 && line.content.startsWith("$$")) {
                // 去掉开头的 "$$"
                val after = line.content.substring(2)
                val endIdx = after.indexOf("$$")
                if (endIdx != -1) {
                    // 单行公式：同一行内即结束
                    val latex = after.substring(0, endIdx).trim()
                    return BlockStart.of(LaTeXBlockParser().apply {
                        (latexBlock as LaTeXBlock).updateLatex(latex)
                    }).atIndex(state.index)
                } else {
                    // 多行公式：开始收集行
                    val builder = StringBuilder()
                    if (after.isNotBlank()) {
                        builder.append(after.trim()).append("\n")
                    }
                    return BlockStart.of(LaTeXBlockParser(builder)).atIndex(state.index)
                }
            }
            return BlockStart.none()
        }
    }
}