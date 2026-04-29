package com.github.tsdaer.aitoolchain.services

import com.github.tsdaer.aitoolchain.db.DatabaseManager
import com.github.tsdaer.aitoolchain.model.ChatMessage
import com.github.tsdaer.aitoolchain.model.ChatSession
import com.intellij.ide.AppLifecycleListener
import com.intellij.openapi.components.Service
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.diagnostic.Logger
import java.util.UUID

// 保留 @Service 和 @State 以保持向后兼容性，但实际不再使用持久化组件
@Service
@State(name = "ChatHistoryService", storages = [Storage("ai-toolchain-chats.xml")])
class ChatHistoryService {
    private val logger = Logger.getInstance(ChatHistoryService::class.java)
    private val dbManager = DatabaseManager()

    companion object {
        fun getInstance(): ChatHistoryService = ApplicationManager.getApplication().getService(ChatHistoryService::class.java)
    }

    // 原 PersistentStateComponent 实现已移除，改为数据库调用

    // ---- 会话管理 ----
    fun getSessions(): List<ChatSession> {
        return dbManager.getAllSessions()
    }

    fun getSession(sessionId: String): ChatSession? {
        return dbManager.getSession(sessionId)
    }

    fun addSession(session: ChatSession) {
        dbManager.addSession(session)
    }

    fun deleteSession(sessionId: String) {
        dbManager.deleteSession(sessionId)
    }

    fun updateSessionName(sessionId: String, newName: String) {
        dbManager.updateSessionName(sessionId, newName)
    }

    // ---- 消息管理 ----
    fun getMessages(sessionId: String, offset: Int = 0, limit: Int = 50): List<ChatMessage> {
        return dbManager.getMessages(sessionId, offset, limit)
    }

    fun addMessage(sessionId: String, message: ChatMessage) {
        dbManager.addMessage(sessionId, message)
    }

    fun updateMessageContent(messageId: Long, newContent: String) {
        dbManager.updateMessageContent(messageId, newContent)
    }

    // ---- 初始化（迁移） ----
    fun init() {
        // 程序启动时调用，传入旧的 XML 数据（若存在）
        // 旧 XML 数据可通过 PersistentStateComponent 的 getState() 读取一次，然后迁移
        // 为简化，此处假设外部调用 init 时传入旧 sessions，或此服务不再需要迁移代码，可以直接在插件启动时处理
    }

    fun shutdown() {
        dbManager.close()
    }

    fun getMessagesDesc(sessionId: String, limit: Int, beforeTimestamp: Long? = null): List<ChatMessage>{
        return dbManager.getMessagesDesc(sessionId,limit,beforeTimestamp)
    }

    // 移除原 State 内部类和 PersistentStateComponent 的 getState/loadState 方法
}