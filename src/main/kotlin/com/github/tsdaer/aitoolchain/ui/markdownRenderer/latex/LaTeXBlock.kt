package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import org.commonmark.node.CustomBlock

class LaTeXBlock(latex: String) : CustomBlock(){
    var latex: String = latex
        private set

    fun updateLatex(value: String) {
        latex = value
    }
}