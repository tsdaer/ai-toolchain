package com.github.tsdaer.aitoolchain.toolWindow

import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.content.ContentFactory
import com.github.tsdaer.aitoolchain.AiToolchainBundle
import com.github.tsdaer.aitoolchain.services.AiToolchainService
import com.github.tsdaer.aitoolchain.ui.TemplateListPanel
import javax.swing.JButton


class AiToolchainToolWindowFactory : ToolWindowFactory {

    init {
        thisLogger().warn("Don't forget to remove all non-needed sample code files with their corresponding registration entries in `plugin.xml`.")
    }

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = TemplateListPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, "Templates", false)
        toolWindow.contentManager.addContent(content)
    }

    override fun shouldBeAvailable(project: Project) = true

}
