package com.github.tsdaer.aitoolchain.actions

import com.github.tsdaer.aitoolchain.ui.FloatingChatWindow
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.Project

class ShowFloatingChatAction : AnAction("Show AI Chat") {
    override fun actionPerformed(e: AnActionEvent) {
        val project: Project = e.project ?: return
        FloatingChatWindow.show(project)   // 单例入口
    }
}