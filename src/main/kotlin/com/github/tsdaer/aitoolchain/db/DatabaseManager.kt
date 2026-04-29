package com.github.tsdaer.aitoolchain.db

import com.github.tsdaer.aitoolchain.model.ChatMessage
import com.github.tsdaer.aitoolchain.model.ChatSession
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.diagnostic.Logger
import java.nio.file.Paths
import java.sql.Connection
import java.sql.DriverManager

class DatabaseManager {
    private val logger = Logger.getInstance(DatabaseManager::class.java)
    private val dbPath = Paths.get(PathManager.getConfigPath(), "ai-toolchain-chats.db").toString()
    private var connection: Connection? = null

    @Synchronized
    fun getConnection(): Connection {
        if (connection == null || connection!!.isClosed) {
            // 显式加载 SQLite JDBC 驱动
            Class.forName("org.sqlite.JDBC")
            connection = DriverManager.getConnection("jdbc:sqlite:$dbPath")
            connection!!.createStatement().use { stmt ->
                stmt.execute("PRAGMA journal_mode=WAL")
                stmt.execute("PRAGMA foreign_keys=ON")
            }
            initTables()
        }
        return connection!!
    }

    private fun initTables() {
        val conn = getConnection()
        conn.createStatement().apply {
            execute("""CREATE TABLE IF NOT EXISTS chat_session (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""")
            execute("""CREATE TABLE IF NOT EXISTS chat_message (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                reasoning TEXT,
                timestamp INTEGER NOT NULL,
                FOREIGN KEY (session_id) REFERENCES chat_session(id)
            )""")
            execute("CREATE INDEX IF NOT EXISTS idx_message_session ON chat_message(session_id, timestamp)")
            close()
        }
    }

    // ---- 会话操作 ----
    fun getAllSessions(): List<ChatSession> {
        val sessions = mutableListOf<ChatSession>()
        getConnection().prepareStatement("SELECT id, name, created_at FROM chat_session ORDER BY created_at DESC").use { stmt ->
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    sessions.add(ChatSession(
                        id = rs.getString("id"),
                        name = rs.getString("name"),
                    ))
                }
            }
        }
        return sessions
    }

    fun getSession(sessionId: String): ChatSession? {
        getConnection().prepareStatement("SELECT id, name, created_at FROM chat_session WHERE id = ?").use { stmt ->
            stmt.setString(1, sessionId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) {
                    return ChatSession(
                        id = rs.getString("id"),
                        name = rs.getString("name"),
                    )
                }
            }
        }
        return null
    }

    fun addSession(session: ChatSession) {
        getConnection().prepareStatement(
            "INSERT OR REPLACE INTO chat_session (id, name, created_at) VALUES (?, ?, ?)"
        ).use { stmt ->
            stmt.setString(1, session.id)
            stmt.setString(2, session.name)
            stmt.setLong(3, System.currentTimeMillis()) // 实际应保存原有的创建时间
            stmt.executeUpdate()
        }
    }

    fun deleteSession(sessionId: String) {
        getConnection().apply {
            prepareStatement("DELETE FROM chat_message WHERE session_id = ?").use { stmt ->
                stmt.setString(1, sessionId)
                stmt.executeUpdate()
            }
            prepareStatement("DELETE FROM chat_session WHERE id = ?").use { stmt ->
                stmt.setString(1, sessionId)
                stmt.executeUpdate()
            }
        }
    }

    fun updateSessionName(sessionId: String, newName: String) {
        getConnection().prepareStatement("UPDATE chat_session SET name = ? WHERE id = ?").use { stmt ->
            stmt.setString(1, newName)
            stmt.setString(2, sessionId)
            stmt.executeUpdate()
        }
    }

    // ---- 消息操作 ----
    fun getMessages(sessionId: String, offset: Int, limit: Int): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        getConnection().prepareStatement(
            "SELECT id, role, content, reasoning, timestamp FROM chat_message WHERE session_id = ? ORDER BY timestamp ASC LIMIT ? OFFSET ?"
        ).use { stmt ->
            stmt.setString(1, sessionId)
            stmt.setInt(2, limit)
            stmt.setInt(3, offset)
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    messages.add(ChatMessage(
                        role = rs.getString("role"),
                        content = rs.getString("content"),
                        reasoning = rs.getString("reasoning"),
                        id = rs.getLong("id")
                    ))
                }
            }
        }
        return messages
    }

    fun getMessagesDesc(sessionId: String, limit: Int, beforeTimestamp: Long? = null): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        val sql = if (beforeTimestamp != null) {
            "SELECT id, role, content, reasoning, timestamp FROM chat_message WHERE session_id = ? AND timestamp < ? ORDER BY timestamp DESC LIMIT ?"
        } else {
            "SELECT id, role, content, reasoning, timestamp FROM chat_message WHERE session_id = ? ORDER BY timestamp DESC LIMIT ?"
        }
        getConnection().prepareStatement(sql).use { stmt ->
            stmt.setString(1, sessionId)
            var idx = 2
            if (beforeTimestamp != null) {
                stmt.setLong(idx++, beforeTimestamp)
            }
            stmt.setInt(idx, limit)
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    messages.add(ChatMessage(
                        role = rs.getString("role"),
                        content = rs.getString("content"),
                        reasoning = rs.getString("reasoning"),
                        timestamp = rs.getLong("timestamp"),
                        id = rs.getLong("id")
                    ))
                }
            }
        }
        return messages
    }

    fun addMessage(sessionId: String, message: ChatMessage) {
        getConnection().prepareStatement(
            "INSERT INTO chat_message (session_id, role, content, reasoning, timestamp) VALUES (?, ?, ?, ?, ?)"
        ).use { stmt ->
            stmt.setString(1, sessionId)
            stmt.setString(2, message.role)
            stmt.setString(3, message.content)
            stmt.setString(4, message.reasoning)
            stmt.setLong(5, System.currentTimeMillis())
            stmt.executeUpdate()
        }
    }

    // 更新消息内容
    fun updateMessageContent(messageId: Long, newContent: String) {
        getConnection().prepareStatement(
            "UPDATE chat_message SET content = ? WHERE id = ?"
        ).use { stmt ->
            stmt.setString(1, newContent)
            stmt.setLong(2, messageId)
            stmt.executeUpdate()
        }
    }

    fun deleteMessage(messageId: Long) {
        getConnection().prepareStatement("DELETE FROM chat_message WHERE id = ?").use { stmt ->
            stmt.setLong(1, messageId)
            stmt.executeUpdate()
        }
    }

    // ---- 迁移旧 XML 数据 ----
    fun migrateFromXmlIfNeeded(oldXmlPath: String, chatSessions: List<ChatSession>) {
        val dbFile = java.io.File(dbPath)
        if (!dbFile.exists() || dbFile.length() == 0L) {
            logger.info("Migrating old chat sessions from XML to database...")
            chatSessions.forEach { session ->
                addSession(session)
                session.messages.forEach { msg ->
                    addMessage(session.id, msg)
                }
            }
            // 迁移完成后可重命名旧文件作为备份
            val oldFile = java.io.File(oldXmlPath)
            if (oldFile.exists()) {
                oldFile.renameTo(java.io.File("$oldXmlPath.bak"))
            }
            logger.info("Migration completed.")
        }
    }

    fun close() {
        try {
            connection?.close()
        } catch (e: Exception) {
            logger.warn("Failed to close database connection", e)
        }
    }
}