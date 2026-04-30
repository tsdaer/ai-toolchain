package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import org.commonmark.Extension
import org.commonmark.parser.Parser

class LaTeXExtension : Parser.ParserExtension {
    override fun extend(parserBuilder: Parser.Builder) {
        parserBuilder.customDelimiterProcessor(LaTeXDelimiterProcessor())
        // parserBuilder.customBlockParserFactory(LaTeXBlockParser.Factory())
    }

    companion object {
        fun create(): Extension = LaTeXExtension()
    }
}