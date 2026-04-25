package com.github.tsdaer.aitoolchain.startup

import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

class AiToolchainStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        // 初始化 AI 相关配置，例如检查 API Key
        thisLogger().warn("Don't forget to remove all non-needed sample code files with their corresponding registration entries in `plugin.xml`.")
    }
}