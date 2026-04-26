package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.model.ChatMessage
import com.github.tsdaer.aitoolchain.model.ChatSession
import com.github.tsdaer.aitoolchain.services.AiTemplateSettings
import com.github.tsdaer.aitoolchain.services.ChatHistoryService
import com.github.tsdaer.aitoolchain.services.RequestTemplateBean
import com.github.tsdaer.aitoolchain.util.applyPlaceholders
import com.github.tsdaer.aitoolchain.util.callAiApi
import com.github.tsdaer.aitoolchain.util.extractContentFromJson
import com.github.tsdaer.aitoolchain.util.fillTemplatePlaceholders
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.*
import java.io.File
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

class FloatingChatWindow private constructor(private val project: Project) : JDialog(null as Frame?, false) {

    // ────────────────── 服务引用 ──────────────────
    private val templateSettings = AiTemplateSettings.getInstance(project)
    private val chatHistoryService = ChatHistoryService.getInstance(project)

    // ────────────────── UI 组件声明 ──────────────────
    private val templateCombo = ComboBox<String>()
    private val messageContainer = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        background = JBColor.background()
        border = JBUI.Borders.empty(0, 5)
    }
    private val messageScrollPane = JBScrollPane(messageContainer).apply {
        border = JBUI.Borders.empty(5)
        verticalScrollBar.unitIncrement = 16
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    }

    private val inputField = JTextArea(3, 40).apply {
        lineWrap = true
        wrapStyleWord = true
        font = UIManager.getFont("TextField.font") ?: font.deriveFont(12f)
        border = JBUI.Borders.empty(2, 4)
    }
    private val sendButton = JButton("Send")

    // 气泡水平固定边距（像素）
    private val bubbleHorizontalMargin = 40

    // 会话管理
    private lateinit var historyCombo: ComboBox<String>
    private lateinit var newChatBtn: JButton
    private lateinit var deleteChatBtn: JButton

    // 未读会话 ID 集合（不持久化）
    private val unreadSessions = mutableSetOf<String>()

    // 显示名到会话 ID 的映射（用于渲染器快速查找）
    private val displayToId = mutableMapOf<String, String>()

    private val promptLabel = JLabel().apply {
        foreground = JBColor.GRAY
        font = font.deriveFont(12f)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) = editDefaultSystemPrompt()
        })
    }

    private var messageBusConnection: com.intellij.util.messages.MessageBusConnection? = null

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
        size = Dimension(600, 500)
        setLocationRelativeTo(null)
        layout = BorderLayout()

        val bgColor = JBUI.CurrentTheme.Popup.toolbarPanelColor()
        background = bgColor
        rootPane.border = BorderFactory.createLineBorder(JBColor.border(), 1)

        // 确保容器背景色正确，否则在拉伸时会出现白色/黑色色块
        messageContainer.background = bgColor
        messageScrollPane.background = bgColor
        messageScrollPane.viewport.background = bgColor

        // 容器大小变化时重新计算气泡宽度
        messageScrollPane.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent?) {
                updateAllBubbleWidths()
            }
        })

        updatePromptLabel()
        // 订阅文件变化事件，实时响应 prompt.md 的修改
        val connection = project.messageBus.connect()
        messageBusConnection = connection
        val promptFile = getSystemPromptFile()
        val promptUrl = promptFile.toURI().toString()
        connection.subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
            override fun after(events: MutableList<out VFileEvent>) {
                if (events.any { it.file?.url == promptUrl }) {
                    ApplicationManager.getApplication().invokeLater { updatePromptLabel() }
                }
            }
        })
        connection.subscribe(com.intellij.ide.ui.LafManagerListener.TOPIC, com.intellij.ide.ui.LafManagerListener {
            updateTheme()
        })


        // ── 顶部：标题栏（含 Chat 会话管理） + Prompt 提示行 ──
        val northPanel = JPanel(BorderLayout())
        northPanel.add(createTitleBar(), BorderLayout.NORTH)
        northPanel.add(createPromptPanel(), BorderLayout.SOUTH)
        add(northPanel, BorderLayout.NORTH)

        // ── 中部：聊天记录区域 ──
        add(messageScrollPane, BorderLayout.CENTER)

        // ── 底部：输入区（模板选择 + 输入框 + 发送按钮） ──
        add(createInputPanel(), BorderLayout.SOUTH)

        // 窗口右下角缩放手柄
        installResizeSupport()

        // 事件绑定
        bindEvents()

        addWindowListener(object : WindowAdapter() {
            override fun windowOpened(e: WindowEvent?) {
                initData()
                updateAllBubbleWidths()
            }
        })

        // 先将窗口设为可见，再初始化数据，确保容器尺寸有效
        isVisible = true
    }

    private fun updateTheme() {
        val bgColor = JBUI.CurrentTheme.Popup.toolbarPanelColor()
        background = bgColor
        messageContainer.background = bgColor
        messageScrollPane.background = bgColor
        messageScrollPane.viewport.background = bgColor

        // 刷新所有已存在的气泡主题
        for (comp in messageContainer.components) {
            if (comp is ChatMessageBubble) {
                comp.refreshTheme()
            }
        }
        SwingUtilities.updateComponentTreeUI(this)
    }

    // ────────────────── UI 创建方法 ──────────────────
    private fun createTitleBar(): JPanel {
        historyCombo = ComboBox<String>()
        historyCombo.setRenderer(object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(
                list: JList<*>?,
                value: Any?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean
            ): Component {
                val comp = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
                if (value is String) {
                    val sessionId = displayToId[value]
                    if (sessionId != null && unreadSessions.contains(sessionId)) {
                        text = "●  $value"
                    } else {
                        text = value
                    }
                }
                return comp
            }
        })
        newChatBtn = JButton("+").apply {
            toolTipText = "New Chat"
            addActionListener { createNewSession() }
        }
        deleteChatBtn = JButton("🗑").apply {
            toolTipText = "Delete Chat"
            addActionListener { deleteCurrentSession() }
        }

        val bar = JPanel(BorderLayout()).apply {
            background = JBUI.CurrentTheme.ComplexPopup.HEADER_BACKGROUND
            preferredSize = Dimension(width, 32)
            border = JBUI.Borders.customLine(JBColor.border(), 0, 0, 1, 0)
        }

        // 左侧：Chat 下拉 + 新建/删除按钮
        val sessionPanel = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(JLabel("Chat:").apply { foreground = JBUI.CurrentTheme.Label.foreground() })
            add(historyCombo)
            add(newChatBtn)
            add(deleteChatBtn)
        }
        bar.add(sessionPanel, BorderLayout.WEST)

        // 右侧：置顶按钮 + 关闭按钮
        val rightPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(alwaysOnTopToggle)
            val closeButton = JButton("✕").apply {
                isContentAreaFilled = false
                border = JBUI.Borders.empty(0, 8)
                foreground = JBUI.CurrentTheme.Label.foreground()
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

    // 添加消息气泡与推理面板
    private fun addMessageBubble(role: String, content: String, reasoning: String? = null) {
        val template = getSelectedTemplate()

        // 创建消息块
        val block = MessageBlock(
            role = role,
            content = content,
            reasoning = reasoning,
            userAvatarUrl = template?.userAvatarUrl,
            aiAvatarUrl = template?.aiAvatarUrl
        )

        // 计算并应用宽度
        applyBlockWidth(block)

        // 消息块本身已经包含头像和内容的左右布局，因此只需整体左对齐添加即可
        // 但为了支持用户消息靠右、AI 靠左，我们用 FlowLayout 包装并设置对齐
        val alignment = if (role == "user") FlowLayout.RIGHT else FlowLayout.LEFT
        val wrapper = JPanel(FlowLayout(alignment, 0, 0)).apply {
            isOpaque = false
            add(block)
        }

        removeBottomGlue()
        messageContainer.add(wrapper)
        messageContainer.add(Box.createVerticalGlue())
        messageContainer.revalidate()
        messageContainer.repaint()

        // 仅 AI 新消息滚动到底部
        if (role == "assistant") {
            SwingUtilities.invokeLater {
                messageScrollPane.verticalScrollBar.value = messageScrollPane.verticalScrollBar.maximum
            }
        }
    }

    // 为 MessageBlock 设置最大宽度（根据角色使用不同比例）
    private fun applyBlockWidth(block: MessageBlock) {
        val viewport = messageScrollPane.viewport
        val viewWidth = viewport.width
        if (viewWidth <= 0) return

        val ratio = if (block.role == "user") 0.6 else 0.75
        val maxWidth = (viewWidth * ratio).toInt() - bubbleHorizontalMargin
        block.setMaxContentWidth(maxWidth)
    }

    // 新增辅助方法：移除所有垂直胶水
    private fun removeBottomGlue() {
        val components = messageContainer.components
        for (i in components.indices.reversed()) {
            if (components[i] is Box.Filler) {
                messageContainer.remove(i)
            }
        }
    }


    /**
     * 确保消息容器底部只有一个垂直胶水，吸收额外空间，避免气泡之间被拉伸。
     */
    private fun ensureBottomGlue() {
        removeBottomGlue()
        messageContainer.add(Box.createVerticalGlue())
        messageContainer.revalidate()
        messageContainer.repaint()
    }

    private fun updateAllBubbleWidths() {
        val viewport = messageScrollPane.viewport
        val viewWidth = viewport.width
        if (viewWidth <= 0) return

        for (comp in messageContainer.components) {
            if (comp is JPanel) { // wrapper
                val block = comp.components.firstOrNull() as? MessageBlock
                if (block != null) {
                    val ratio = if (block.role == "user") 0.6 else 0.75
                    val maxWidth = (viewWidth * ratio).toInt() - bubbleHorizontalMargin
                    block.setMaxContentWidth(maxWidth)
                }
            }
        }
        messageContainer.revalidate()
        messageContainer.repaint()
    }

    private fun updatePromptLabel() {
        val prompt = getSystemPromptContent()
        promptLabel.text = prompt
        promptLabel.toolTipText = prompt.lines().firstOrNull() ?: prompt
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

        // 输入区域使用 JScrollPane，但高度自适应，最大 6 行
        val inputScrollPane = JBScrollPane(inputField).apply {
            verticalScrollBarPolicy = JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED
            horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
            // 初始高度根据默认行数计算
            val metrics = inputField.getFontMetrics(inputField.font)
            val height = metrics.height * 3 + JBUI.scale(8)
            preferredSize = Dimension(200, height)
        }

        // 监听文档变化，动态调整高度（上限 6 行）
        inputField.document.addDocumentListener(object : DocumentListener {
            private val maxRows = 6
            override fun insertUpdate(e: DocumentEvent) = updateHeight()
            override fun removeUpdate(e: DocumentEvent) = updateHeight()
            override fun changedUpdate(e: DocumentEvent) = updateHeight()
            private fun updateHeight() {
                val metrics = inputField.getFontMetrics(inputField.font)
                val lines = minOf(maxRows, inputField.lineCount.coerceAtLeast(1))
                val newHeight = metrics.height * lines + JBUI.scale(8)
                inputScrollPane.preferredSize = Dimension(inputScrollPane.preferredSize.width, newHeight)
                inputScrollPane.revalidate()
            }
        })

        panel.add(inputScrollPane, BorderLayout.CENTER)
        panel.add(sendButton, BorderLayout.EAST)
        return panel
    }

    // ────────────────── 事件绑定（回车/Shift+回车不变） ──────────────────
    private fun bindEvents() {
        sendButton.addActionListener { sendMessage() }

        historyCombo.addActionListener {
            if (historyCombo.selectedIndex >= 0) switchSession()
        }

        // 回车发送，Shift+回车换行
        val inputMap = inputField.getInputMap(JComponent.WHEN_FOCUSED)
        // 先将原来的 enter 动作设置为发送
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send")
        // 显式注册 Shift+Enter 为插入换行，防止被覆盖
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "insert-break")
        inputField.actionMap.put("send", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                sendMessage()
            }
        })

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
        messageBusConnection?.disconnect()
        messageBusConnection = null
        isVisible = false
        dispose()
        openWindows.remove(project)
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
            override fun componentMoved(e: ComponentEvent?) {}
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
        val selectedSessionId = currentSession?.id
        historyCombo.removeAllItems()
        displayToId.clear()

        chatHistoryService.sessions.forEach { session ->
            val display = getSessionDisplayName(session)
            historyCombo.addItem(display)
            displayToId[display] = session.id
        }

        // 根据ID恢复选中（而非显示名）
        if (selectedSessionId != null) {
            val item = displayToId.entries.firstOrNull { it.value == selectedSessionId }?.key
            if (item != null) historyCombo.selectedItem = item
        }
        // 如果没有选中或找不到，默认选第一个
        if (historyCombo.selectedItem == null && historyCombo.itemCount > 0) {
            historyCombo.selectedIndex = 0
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
        val targetSession = chatHistoryService.sessions[idx]

        // 如果目标会话就是当前会话，不需要重新加载
        if (currentSession?.id == targetSession.id) return

        currentSession = targetSession
        loadSessionMessages()
        targetSession.let { sess ->
            if (unreadSessions.remove(sess.id)) {
                historyCombo.repaint()
            }
        }
    }

    private fun deleteCurrentSession() {
        val idx = historyCombo.selectedIndex
        if (idx < 0 || idx >= chatHistoryService.sessions.size) return
        // 清理未读标记
        val session = chatHistoryService.sessions[idx]
        unreadSessions.remove(session.id)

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
        messageContainer.removeAll()
        currentSession?.messages?.forEach { msg ->
            addMessageBubble(msg.role, msg.content, msg.reasoning)
        }
        // 加载完所有消息后，在底部统一添加胶水
        ensureBottomGlue()
    }

    // ────────────────── 发送消息 ──────────────────
    private fun sendMessage() {
        val userMessage = inputField.text.trim()
        if (userMessage.isEmpty()) return

        val session = currentSession ?: return

        session.messages.add(ChatMessage(role = "user", content = userMessage))
        addMessageBubble("user", userMessage)
        inputField.document.remove(0, inputField.document.length)
        sendButton.isEnabled = false
        inputField.isEnabled = false

        val systemPrompt = getSystemPromptContent()
        val fullMessagesJson = buildContextMessagesJson(systemPrompt, session)

        // 用于在后台线程和 EDT 之间传递推理内容
        var extractedReasoning: String? = null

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
                    val extracted = extractContentFromJson(
                        rawResponse,
                        template.responsePath,
                        template.reasoningPath
                    )
                    // 将推理内容保存到外部变量
                    extractedReasoning = extracted.reasoning
                    // 返回主内容
                    extracted.mainContent
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }

            override fun done() {
                try {
                    val response = get()
                    val reasoning = extractedReasoning
                    session.messages.add(ChatMessage(role = "assistant", content = response, reasoning = reasoning))
                    addMessageBubble("assistant", response, reasoning)
                    // 添加完新气泡后，重新调整底部胶水
                    ensureBottomGlue()
                    val activeSessionId = session.id
                    refreshSessionList()
                    // 强制恢复原先的会话
                    val item = displayToId.entries.firstOrNull { it.value == activeSessionId }?.key
                    if (item != null) {
                        historyCombo.selectedItem = item
                    }
                    // 如果返回回复的会话不是当前选中会话，标记为未读
                    if (session != currentSession) {
                        unreadSessions.add(session.id)
                        // 刷新下拉列表以显示圆点（需要重新绘制 combo）
                        historyCombo.repaint()
                    }
                } catch (e: Exception) {
                    addMessageBubble("assistant", "AI: Error - ${e.message}")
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

    // ────────────────── 单例控制 ──────────────────
    companion object {
        private val openWindows = mutableMapOf<Project, FloatingChatWindow>()

        fun show(project: Project) {
            val existing = openWindows[project]
            if (existing != null && existing.isVisible) {
                existing.refreshTemplateList()
                existing.refreshSessionList()
                existing.toFront()
                existing.requestFocus()
            } else {
                FloatingChatWindow(project).also { openWindows[project] = it }
            }
        }
    }
}