package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.model.ChatMessage
import com.github.tsdaer.aitoolchain.model.ChatSession
import com.github.tsdaer.aitoolchain.model.MessageEntry
import com.github.tsdaer.aitoolchain.model.MessageListDefinition
import com.github.tsdaer.aitoolchain.services.AiTemplateSettings
import com.github.tsdaer.aitoolchain.services.ChatHistoryService
import com.github.tsdaer.aitoolchain.services.RequestTemplateBean
import com.github.tsdaer.aitoolchain.util.applyPlaceholders
import com.github.tsdaer.aitoolchain.util.callAiApi
import com.github.tsdaer.aitoolchain.util.extractContentFromJson
import com.github.tsdaer.aitoolchain.util.fillTemplatePlaceholders
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.layout.selected
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.*
import java.io.File
import javax.swing.*
import javax.swing.text.DefaultCaret

class FloatingChatWindow private constructor(private val project: Project) : JDialog(null as Frame?, false) {

    // ────────────────── 服务引用 ──────────────────
    private val templateSettings = AiTemplateSettings.getInstance(project)
    private val chatHistoryService = ChatHistoryService.getInstance(project)

    // ────────────────── UI 组件声明 ──────────────────
    private val templateCombo = ComboBox<String>()
    private val chatArea = JTextArea().apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        background = JBColor.background()
        foreground = JBColor.foreground()
        (caret as DefaultCaret).updatePolicy = DefaultCaret.ALWAYS_UPDATE
    }
    private val inputField = JTextField()
    private val sendButton = JButton("Send")

    // 会话管理
    private lateinit var historyCombo: ComboBox<String>
    private lateinit var newChatBtn: JButton
    private lateinit var deleteChatBtn: JButton

    private val promptLabel = JLabel().apply {
        foreground = JBColor.GRAY
        font = font.deriveFont(12f)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) = editDefaultSystemPrompt()
        })
    }

    // 当前选中的会话
    private var currentSession: ChatSession? = null

    // 窗口置顶按钮
    private val alwaysOnTopToggle = JToggleButton("📌").apply {
        toolTipText = "Keep window on top"
        isContentAreaFilled = false
        isFocusable = false
        border = null
        font = font.deriveFont(Font.BOLD, 14f)

        // 初始状态：默认不置顶，背景色与标题栏统一
        foreground = JBUI.CurrentTheme.Popup.headerForeground(false)
        background = JBUI.CurrentTheme.Popup.borderColor(true)

        addActionListener {
            isAlwaysOnTop = this.isSelected
            // 根据选中状态切换背景色
            foreground = if (this.isSelected) {
                // 激活状态：稍微亮一点或使用强调色
                JBUI.CurrentTheme.Popup.headerForeground(true)
            } else {
                JBUI.CurrentTheme.Popup.headerForeground(false)
            }
        }
    }

    // ────────────────── 初始化 ──────────────────
    init {
        title = "AI Chat"
        isUndecorated = true
        size = Dimension(600, 400)
        setLocationRelativeTo(null)
        layout = BorderLayout()

        // 视觉风格：近似 IDE 文档弹窗
        background = JBColor.foreground()
        rootPane.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(JBColor.border(), 1),
            JBUI.Borders.empty(1)
        )

        updatePromptLabel()

        // ── 顶部：标题栏（含 Chat 会话管理） + Prompt 提示行 ──
        val northPanel = JPanel(BorderLayout())
        northPanel.add(createTitleBar(), BorderLayout.NORTH)
        northPanel.add(createPromptPanel(), BorderLayout.SOUTH)
        add(northPanel, BorderLayout.NORTH)

        // ── 中部：聊天记录区域 ──
        val scrollPane = JBScrollPane(chatArea)
        scrollPane.border = JBUI.Borders.empty(5)
        add(scrollPane, BorderLayout.CENTER)

        // ── 底部：输入区（模板选择 + 输入框 + 发送按钮） ──
        add(createInputPanel(), BorderLayout.SOUTH)

        // 窗口右下角缩放手柄
        installResizeSupport()

        // 事件绑定
        bindEvents()

        // 初始化数据
        initData()

        isVisible = true
    }

    // ────────────────── UI 创建方法 ──────────────────
    private fun createTitleBar(): JPanel {
        historyCombo = ComboBox<String>()
        newChatBtn = JButton("+").apply {
            toolTipText = "New Chat"
            addActionListener { createNewSession() }
        }
        deleteChatBtn = JButton("🗑").apply {
            toolTipText = "Delete Chat"
            addActionListener { deleteCurrentSession() }
        }

        val bar = JPanel(BorderLayout()).apply {
            background = JBUI.CurrentTheme.Popup.borderColor(true)
            preferredSize = Dimension(width, 30)
        }

        // 左侧：Chat 下拉 + 新建/删除按钮
        val sessionPanel = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            val chatLabel = JLabel("Chat:").apply { foreground = JBColor.WHITE }
            add(chatLabel)
            add(historyCombo)
            add(newChatBtn)
            add(deleteChatBtn)
        }
        bar.add(sessionPanel, BorderLayout.WEST)

        // ★ 右侧：置顶按钮 + 关闭按钮
        val rightPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(alwaysOnTopToggle)
            val closeButton = JButton("✕").apply {
                isContentAreaFilled = false; border = null
                foreground = JBColor.WHITE
                font = font.deriveFont(Font.BOLD, 14f)
                addActionListener { closeWindow() }
            }
            add(closeButton)
        }
        bar.add(rightPanel, BorderLayout.EAST)

        // 拖拽监听
        val dragListener = DragListener()
        bar.addMouseListener(dragListener)
        bar.addMouseMotionListener(dragListener)

        return bar
    }

    private fun updatePromptLabel() {
        val prompt = getSystemPromptContent()
        promptLabel.text = "Prompt: ${prompt.take(50)}${if (prompt.length > 50) "..." else ""}"
        promptLabel.toolTipText = prompt
    }

    private fun editDefaultSystemPrompt() {
        val file = getSystemPromptFile()
        if (!file.exists()) {
            file.writeText("You are a helpful assistant")
        }
        val vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)
        if (vf != null) {
            FileEditorManager.getInstance(project).openFile(vf, true)
        }
    }

    private fun createPromptPanel(): JPanel {
        return JPanel(FlowLayout(FlowLayout.LEFT)).apply {
            border = JBUI.Borders.empty(2, 5)
            add(promptLabel)
            add(JButton("Edit").apply { addActionListener { editDefaultSystemPrompt() } })
        }
    }

    private fun createInputPanel(): JPanel {
        val panel = JPanel(BorderLayout(5, 0))
        panel.border = JBUI.Borders.empty(5)
        panel.add(templateCombo, BorderLayout.WEST)
        panel.add(inputField, BorderLayout.CENTER)
        panel.add(sendButton, BorderLayout.EAST)
        return panel
    }

    private fun bindEvents() {
        sendButton.addActionListener { sendMessage() }
        inputField.addActionListener { sendMessage() }

        historyCombo.addActionListener {
            if (historyCombo.selectedIndex >= 0) {
                switchSession()
            }
        }

        val escKey = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(escKey, "closeWindow")
        rootPane.actionMap.put("closeWindow", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) { closeWindow() }
        })
    }

    private fun initData() {
        refreshTemplateList()
        refreshSessionList()

        if (chatHistoryService.sessions.isEmpty()) {
            createNewSession()
        } else {
            historyCombo.selectedIndex = 0
            switchSession()
        }

        val promptFile = getSystemPromptFile()
        if (!promptFile.exists()) {
            promptFile.writeText("You are a helpful assistant")
        }
        updatePromptLabel()
    }

    // ────────────────── 窗口控制 ──────────────────
    private fun closeWindow() {
        isVisible = false
        dispose()
        instance = null
    }

    // 自由缩放支持
    private fun installResizeSupport() {
        val resizeCorner = JPanel().apply {
            preferredSize = Dimension(20, 20)
            cursor = Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR)
            // 半透明灰色背景，便于发现
            background = Color(128, 128, 128, 60)
            // 可选：绘制一个简单的三角形
            border = BorderFactory.createEmptyBorder()
            // 也可以覆盖 paintComponent 画一个三角形
        }

        // 用于记录拖拽起点
        var startPoint: Point? = null
        var startSize: Dimension? = null

        resizeCorner.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                startPoint = e.locationOnScreen
                startSize = size
            }
        })

        resizeCorner.addMouseMotionListener(object : MouseMotionAdapter() {
            override fun mouseDragged(e: MouseEvent) {
                val start = startPoint ?: return
                val original = startSize ?: return
                val current = e.locationOnScreen
                val dx = current.x - start.x
                val dy = current.y - start.y
                size = Dimension(original.width + dx, original.height + dy)
                validate()
            }
        })

        // 添加到 layeredPane 并固定在右下角
        layeredPane.add(resizeCorner, JLayeredPane.POPUP_LAYER)

        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent?) {
                resizeCorner.setBounds(width - 22, height - 22, 20, 20)
            }
            override fun componentMoved(e: ComponentEvent?) {
                // 保持位置（移动窗口时不需要更新相对位置）
            }
        })

        // 初始设置位置
        resizeCorner.setBounds(width - 22, height - 22, 20, 20)
    }

    // 拖拽内部类
    private inner class DragListener : MouseAdapter() {
        private var startPoint: Point? = null
        override fun mousePressed(e: MouseEvent) { startPoint = e.point }
        override fun mouseDragged(e: MouseEvent) {
            val current = e.locationOnScreen
            startPoint?.let {
                location = Point(current.x - it.x, current.y - it.y)
            }
        }
    }

    // ────────────────── prompt ──────────────────
    private fun getSystemPromptFile(): File {
        val ideaDir = File(project.basePath ?: System.getProperty("user.home"), ".idea")
        if (!ideaDir.exists()) ideaDir.mkdirs()
        return File(ideaDir, "ai-system-prompt.md")
    }

    private fun getSystemPromptContent(): String {
        val file = getSystemPromptFile()
        if (!file.exists()) {
            file.writeText("You are a helpful assistant")
        }
        return try {
            val vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file)
            if (vf != null) VfsUtil.loadText(vf) else file.readText()
        } catch (e: Exception) {
            "You are a helpful assistant"
        }
    }

    // ────────────────── 模板相关 ──────────────────
    private fun refreshTemplateList() {
        templateCombo.removeAllItems()
        templateSettings.templates.forEach { templateCombo.addItem(it.name) }
    }

    private fun getSelectedTemplate(): RequestTemplateBean? {
        val name = templateCombo.selectedItem as? String ?: return null
        return templateSettings.templates.find { it.name == name }
    }

    // ────────────────── 会话管理 ──────────────────
    private fun refreshSessionList() {
        val currentSelected = historyCombo.selectedItem as? String
        historyCombo.removeAllItems()
        chatHistoryService.sessions.forEach { session ->
            historyCombo.addItem("${session.name} (${session.messages.size})")
        }
        if (currentSelected != null && chatHistoryService.sessions.any { getSessionDisplayName(it) == currentSelected }) {
            historyCombo.selectedItem = currentSelected
        }
    }

    private fun getSessionDisplayName(session: ChatSession): String {
        return "${session.name} (${session.messages.size})"
    }

    private fun createNewSession() {
        val newSession = ChatSession()
        newSession.name = "Chat ${chatHistoryService.sessions.size + 1}"
        chatHistoryService.sessions.add(0, newSession)
        currentSession = newSession
        refreshSessionList()
        historyCombo.selectedIndex = 0
        loadSessionMessages()
    }

    private fun switchSession() {
        val idx = historyCombo.selectedIndex
        if (idx < 0 || idx >= chatHistoryService.sessions.size) return
        currentSession = chatHistoryService.sessions[idx]
        loadSessionMessages()
    }

    private fun deleteCurrentSession() {
        val idx = historyCombo.selectedIndex
        if (idx < 0 || idx >= chatHistoryService.sessions.size) return
        chatHistoryService.sessions.removeAt(idx)
        refreshSessionList()
        if (chatHistoryService.sessions.isEmpty()) {
            createNewSession()
        } else {
            historyCombo.selectedIndex = 0
            switchSession()
        }
    }

    private fun loadSessionMessages() {
        chatArea.text = ""
        currentSession?.messages?.forEach { msg ->
            val role = if (msg.role == "user") "You" else "AI"
            appendToChat("$role: ${msg.content}")
        }
    }

    // ────────────────── 发送消息 ──────────────────
    private fun sendMessage() {
        val userMessage = inputField.text.trim()
        if (userMessage.isEmpty()) return

        val session = currentSession ?: return

        session.messages.add(ChatMessage(role = "user", content = userMessage))
        appendToChat("You: $userMessage")
        inputField.text = ""
        sendButton.isEnabled = false
        inputField.isEnabled = false

        val systemPrompt = getSystemPromptContent()
        val fullMessagesJson = buildContextMessagesJson(systemPrompt, session)

        val worker = object : SwingWorker<String, Void>() {
            override fun doInBackground(): String {
                return try {
                    val template = getSelectedTemplate() ?: return "No template selected"
                    val placeholderValues = fillTemplatePlaceholders(template)
                    val resolved = applyPlaceholders(template, placeholderValues)
                    val finalBody = resolved.body.replace(
                        """\{\{\s*message\s*}}""".toRegex(), fullMessagesJson
                    )
                    val rawResponse = callAiApi(resolved.url, resolved.headers, finalBody)
                    extractContentFromJson(
                        rawResponse,
                        template.responsePath,
                        template.reasoningPath
                    )
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }

            override fun done() {
                try {
                    val response = get()
                    session.messages.add(ChatMessage(role = "assistant", content = response))
                    appendToChat("AI: $response")
                    refreshSessionList()
                } catch (e: Exception) {
                    appendToChat("AI: Error - ${e.message}")
                } finally {
                    sendButton.isEnabled = true
                    inputField.isEnabled = true
                    inputField.requestFocus()
                }
            }
        }
        worker.execute()
    }

    private fun buildContextMessagesJson(
        systemPrompt: String,
        session: ChatSession
    ): String {
        val jsonArray = com.google.gson.JsonArray()
        val systemObj = com.google.gson.JsonObject()
        systemObj.addProperty("role", "system")
        systemObj.addProperty("content", systemPrompt)
        jsonArray.add(systemObj)

        session.messages.forEach { msg ->
            val obj = com.google.gson.JsonObject()
            obj.addProperty("role", msg.role)
            obj.addProperty("content", msg.content)
            jsonArray.add(obj)
        }
        return jsonArray.toString()
    }

    private fun appendToChat(text: String) {
        chatArea.append("$text\n\n")
    }

    // ────────────────── 单例控制 ──────────────────
    companion object {
        private var instance: FloatingChatWindow? = null

        fun show(project: Project) {
            val existing = instance
            if (existing != null && existing.isVisible) {
                existing.refreshTemplateList()
                existing.toFront()
                existing.requestFocus()
            } else {
                instance = FloatingChatWindow(project)
            }
        }
    }
}