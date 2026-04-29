package com.github.tsdaer.aitoolchain.toolWindow

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import com.github.tsdaer.aitoolchain.ui.TemplateListPanel


class TemplateListWindowFactory : ToolWindowFactory {

    init {

    }

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = TemplateListPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, "Templates", false)
        toolWindow.contentManager.addContent(content)
    }

    override fun shouldBeAvailable(project: Project) = true

}
