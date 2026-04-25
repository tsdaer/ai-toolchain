package com.github.tsdaer.aitoolchain.services

import com.github.tsdaer.aitoolchain.model.ChatMessage
import com.github.tsdaer.aitoolchain.model.ChatSession
import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.XmlSerializerUtil

@State(
    name = "AIToolchainChatHistory",
    storages = [Storage("ai-toolchain-chats.xml")]
)
@Service(Service.Level.PROJECT)
class ChatHistoryService : PersistentStateComponent<ChatHistoryService> {
    var sessions: MutableList<ChatSession> = mutableListOf()

    override fun getState(): ChatHistoryService = this

    override fun loadState(state: ChatHistoryService) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        fun getInstance(project: Project): ChatHistoryService =
            project.service<ChatHistoryService>()
    }
}