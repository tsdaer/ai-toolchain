package com.github.tsdaer.aitoolchain.ui.markdownRenderer.blockRenderer

import org.commonmark.node.Node
import javax.swing.JPanel

/**
 * 块级节点渲染器接口。
 * 每个实现负责将一种块级节点转换为 Swing 组件并添加到 [container] 容器。
 * [depth] 表示当前嵌套深度，用于缩进控制。
 */
interface BlockRenderer {
    /** 返回该渲染器处理的 node 类型 */
    fun getSupportedNodeType(): Collection<Class<out Node>>
    fun render(container: JPanel, node: Node, depth: Int = 0)
}