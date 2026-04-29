package com.github.tsdaer.aitoolchain.toolWindow

import com.github.tsdaer.aitoolchain.ui.ChatToolWindowPanel
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory

class ChatToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = ChatToolWindowPanel(project)
        val content = toolWindow.contentManager.factory.createContent(panel, "Chat", false)
        toolWindow.contentManager.addContent(content)
        panel.initData()   // 关键：在这里初始化数据
    }

}