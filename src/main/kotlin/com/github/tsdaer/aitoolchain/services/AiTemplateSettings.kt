package com.github.tsdaer.aitoolchain.services

import com.github.tsdaer.aitoolchain.model.MessageListDefinition
import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * AI模板设置
 *
 * 将模板列表保存到 IDE 配置目录的 XML 文件中
 */
@State(
    name = "AiTemplateSettings",
    storages = [Storage("ai-toolchain-templates.xml")]
)
@Service(Service.Level.PROJECT)
class AiTemplateSettings : PersistentStateComponent<AiTemplateSettings> {
    var templates: MutableList<RequestTemplateBean> = mutableListOf()
    var messageLists: MutableList<MessageListDefinition> = mutableListOf()

    override fun getState(): AiTemplateSettings = this

    override fun loadState(state: AiTemplateSettings) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        fun getInstance(project: Project): AiTemplateSettings =
            project.service<AiTemplateSettings>()
    }
}