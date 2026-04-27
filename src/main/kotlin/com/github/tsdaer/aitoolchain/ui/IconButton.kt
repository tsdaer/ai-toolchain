package com.github.tsdaer.aitoolchain.ui

import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*
import javax.swing.border.Border

/**
 * 自定义图标/文本按钮，默认正方形且无边距，支持可选的圆角边框。
 *
 * @param text 按钮文字（可选）
 * @param icon 图标（可选）
 * @param size 按钮首选尺寸（宽高相同），默认 30×30
 * @param isRoundBorder 是否显示圆角边框，默认 false
 * @param cornerRadius 圆角半径，默认 10
 * @param backgroundColor 背景色，null 则使用默认背景
 * @param foregroundColor 前景色，null 则使用默认前景
 */
class IconButton(
    text: String? = null,
    icon: Icon? = null,
    size: Dimension = Dimension(30, 30),
    isRoundBorder: Boolean = false,
    cornerRadius: Int = 10,
    backgroundColor: Color? = null,
    foregroundColor: Color? = null
) : JButton(text, icon) {

    /**
     * 是否绘制圆角边框，切换时自动更新边框。
     */
    var isRoundBorder: Boolean = isRoundBorder
        set(value) {
            field = value
            updateBorder()
        }

    /**
     * 圆角半径（仅当 [isRoundBorder] 为 true 时生效）。
     */
    var cornerRadius: Int = cornerRadius
        set(value) {
            field = value
            updateBorder()
        }

    init {
        // 固定尺寸
        this.preferredSize = size
        this.minimumSize = size
        this.maximumSize = size
        // 去除内边距
        this.margin = JBUI.emptyInsets()
        // 不绘制焦点指示
        this.isFocusPainted = false
        // 取消默认内容区填充
        this.isContentAreaFilled = false
        // 设置为透明背景（如果需要填充背景，可重写 paintComponent）
        this.isOpaque = false

        if (backgroundColor != null) this.background = backgroundColor
        if (foregroundColor != null) this.foreground = foregroundColor

        updateBorder()
    }

    /**
     * 根据 [isRoundBorder] 状态更新边框。
     */
    private fun updateBorder() {
        border = if (isRoundBorder) {
            RoundedBorder(cornerRadius)
        } else {
            // 无边框
            null
        }
    }

    /**
     * 圆角矩形边框
     */
    private inner class RoundedBorder(private val radius: Int) : Border {
        override fun paintBorder(c: Component?, g: Graphics?, x: Int, y: Int, width: Int, height: Int) {
            g?.let { gfx ->
                val g2 = gfx.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.color = JBUI.CurrentTheme.Popup.borderColor(true)
                g2.drawRoundRect(x, y, width - 1, height - 1, radius, radius)
                g2.dispose()
            }
        }

        override fun getBorderInsets(c: Component?) = JBUI.emptyInsets()
        override fun isBorderOpaque() = false
    }
}