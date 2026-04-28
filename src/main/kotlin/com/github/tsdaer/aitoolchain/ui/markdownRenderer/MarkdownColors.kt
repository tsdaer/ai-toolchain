package com.github.tsdaer.aitoolchain.ui.markdownRenderer

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.ui.JBColor
import java.awt.Color

/**
 * 集中管理 Markdown 渲染器中所有语义颜色。
 * 优先从 IDEA 编辑器配色方案获取，若无对应 key 则使用亮/暗主题的 JBColor 后备值。
 */
object MarkdownColors {
    // 内联代码背景
    val inlineCodeBackground: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_INLINE_CODE"),
            Color(0xEEEEEE), Color(0x333333)
        )

    // Separator背景
    val separatorBackground: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_SEPARATOR"),
            Color(0xE0E0E0), Color(0x3C3F41)
        )

    // 链接前景
    val linkForeground: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_LINK"),
            Color(0x2A5DB0), Color(0x7AAEFF)
        )

    // 图片替代文本
    val imageAltForeground: Color = JBColor.GRAY

    // 代码块背景
    val codeBlockBackground: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_CODE_BLOCK"),
            Color(0xF0F0F0), Color(0x2B2B2B)
        )

    // 块引用左边框
    val blockQuoteBorder: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_BLOCKQUOTE"),
            Color(0xCCCCCC), Color(0x555555)
        )

    // 表格表头背景
    val tableHeaderBackground: Color
        get() = getColorFromEditorOrJB(
            TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_TABLE_HEADER"),
            Color(0xF5F5F5), Color(0x3C3F41)
        )

    // 警示块颜色：按类型返回 (边框, 背景) 对
    data class AlertColors(val border: Color, val background: Color)

    fun alertColors(type: String): AlertColors {
        return when (type.uppercase()) {
            "NOTE"      -> AlertColors(
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_NOTE_BORDER"),
                    Color(0x0969DA),
                    Color(0x58A6FF)
                ),
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_NOTE_BG"),
                    Color(0xDDF4FF),
                    Color(0x172F47)
                )
            )
            "TIP"       -> AlertColors(
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_TIP_BORDER"),
                    Color(0x1A7F37),
                    Color(0x3FB950)
                ),
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_TIP_BG"),
                    Color(0xDAFBE1),
                    Color(0x112A1D)
                )
            )
            "IMPORTANT" -> AlertColors(
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_IMPORTANT_BORDER"),
                    Color(0x8250DF),
                    Color(0xBC8CFF)
                ),
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_IMPORTANT_BG"),
                    Color(0xF3F0FF),
                    Color(0x1F1935)
                )
            )
            "WARNING"   -> AlertColors(
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_WARNING_BORDER"),
                    Color(0xBF8700),
                    Color(0xD29922)
                ),
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_WARNING_BG"),
                    Color(0xFFF8C5),
                    Color(0x2E2111)
                )
            )
            "CAUTION"   -> AlertColors(
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_CAUTION_BORDER"),
                    Color(0xCF222E),
                    Color(0xF85149)
                ),
                getColorFromEditorOrJB(
                    TextAttributesKey.createTextAttributesKey("AI_TOOLCHAIN_MARKDOWN_ALERT_CAUTION_BG"),
                    Color(0xFFEBE9),
                    Color(0x3D1117)
                )
            )
            else        -> AlertColors(JBColor.GRAY, JBColor.WHITE)
        }
    }

    /**
     * 尝试从编辑器全局方案中获取指定 key 的前景色，若为 null 则回退到 [light] 或 [dark] 对应的 JBColor。
     */
    private fun getColorFromEditorOrJB(key: TextAttributesKey, light: Color, dark: Color): Color {
        val scheme = EditorColorsManager.getInstance().globalScheme
        val attributes = scheme.getAttributes(key)
        val editorColor = attributes?.foregroundColor
        return editorColor ?: JBColor(light, dark)
    }
}