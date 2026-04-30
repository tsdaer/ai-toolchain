package com.github.tsdaer.aitoolchain.ui.markdownRenderer.latex

import com.intellij.ui.JBColor
import org.scilab.forge.jlatexmath.TeXConstants
import org.scilab.forge.jlatexmath.TeXFormula
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.swing.Icon
import javax.swing.ImageIcon
import javax.swing.JLabel

object LaTeXRenderer {

    // 缓存 TeXIcon，避免重复解析公式，但颜色在绘制时动态应用
    private val cache = mutableMapOf<String, LaTeXIcon>()

    // 获取内联公式图标，尺寸自适应，颜色跟随主题
    fun renderInlineLatex(latex: String): Icon {
        return cache.getOrPut(latex) {
            val formula = TeXFormula(latex)
            val teXIcon = formula.createTeXIcon(TeXConstants.STYLE_TEXT, 16f)
            LaTeXIcon(teXIcon)
        }
    }

    // 获取块级公式图标，可能较大，颜色跟随主题
    fun renderBlockLatex(latex: String): Icon {
        return cache.getOrPut("latexBlock:$latex") {
            val formula = TeXFormula(latex)
            val teXIcon = formula.createTeXIcon(TeXConstants.STYLE_DISPLAY, 16f)
            LaTeXIcon(teXIcon)
        }
    }
}

/**
 * 可响应主题色的 LaTeX 图标。
 * 每次绘制时动态获取当前主题的前景色（并可选择背景色），从而在深色/浅色切换时自动适配。
 */
private class LaTeXIcon(private val teXIcon: org.scilab.forge.jlatexmath.TeXIcon) : Icon {

    override fun getIconWidth(): Int = teXIcon.iconWidth
    override fun getIconHeight(): Int = teXIcon.iconHeight

    override fun paintIcon(component: java.awt.Component?, g: java.awt.Graphics, x: Int, y: Int) {
        val g2d = g.create() as java.awt.Graphics2D
        try {
            // 可选：填充背景色。若需要透明背景可跳过，若需要跟随主题背景则取消注释
            // g2d.color = JBColor.background()
            // g2d.fillRect(x, y, iconWidth, iconHeight)

            // 动态应用当前主题的文字颜色
            teXIcon.setForeground(JBColor.foreground())
            // 将图标绘制到指定位置
            teXIcon.paintIcon(component, g2d, x, y)
        } finally {
            g2d.dispose()
        }
    }
}