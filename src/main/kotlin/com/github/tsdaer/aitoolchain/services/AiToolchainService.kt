package com.github.tsdaer.aitoolchain.services

import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.github.tsdaer.aitoolchain.AiToolchainBundle

@Service(Service.Level.PROJECT)
class AiToolchainService(project: Project) {

    init {
        thisLogger().info(AiToolchainBundle.message("projectService", project.name))
    }

    fun getRandomNumber() = (1..100).random()
}
