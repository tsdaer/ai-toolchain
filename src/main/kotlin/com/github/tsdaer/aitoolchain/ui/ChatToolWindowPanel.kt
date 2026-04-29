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
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.RenderingHints
import java.awt.event.ActionEvent
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.util.UUID
import javax.swing.AbstractAction
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListCellRenderer
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JLayeredPane
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextArea
import javax.swing.JToggleButton
import javax.swing.KeyStroke
import javax.swing.ScrollPaneConstants
import javax.swing.SwingUtilities
import javax.swing.SwingWorker
import javax.swing.UIManager
import kotlin.math.abs
import kotlin.text.isNotBlank
import kotlin.text.trim

class ChatToolWindowPanel(val project: Project) : JPanel(BorderLayout()) {
    // ────────────────── 服务引用 ──────────────────
    private val templateSettings = AiTemplateSettings.getInstance(project)
    private val chatHistoryService = ChatHistoryService.getInstance()
    /** 当前选中的会话 ID，用于数据库查询。 */
    private var currentSessionId: String? = null

    /** 当前已加载的消息偏移量（用于分页）。 */
    private var messagesOffset = 0
    private val pageSize = 30

    private var oldestLoadedTimestamp: Long = Long.MAX_VALUE

    private var isSending = false

    /** 是否正在加载更多消息（防止重复触发）。 */
    private var isLoadingMore = false

    /** 防止重入的标志 */
    private var adjustingBubbleWidths = false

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

    // 气泡水平边距（像素）
    private val bubbleHorizontalMargin = 40

    // 会话管理组件
    private lateinit var historyCombo: ComboBox<String>
    private lateinit var newChatBtn: JButton
    private lateinit var deleteChatBtn: JButton

    // 交互区整体容器
    private lateinit var interactionPanel: JPanel
    // 文本输入区
    private lateinit var messageTextArea: JTextArea
    // 暂停按钮
    private lateinit var pauseButton: JButton
    // 发送按钮
    private lateinit var sendButton: JButton

    // 未读会话 ID 集合（不持久化）
    private val unreadSessions = mutableSetOf<String>()

    // 显示名到会话 ID 的映射（用于 ComboBox 渲染器快速查找）
    private val displayToId = mutableMapOf<String, String>()

    // 系统提示词标签（可编辑）
    private val promptLabel = JLabel().apply {
        foreground = JBColor.GRAY
        font = font.deriveFont(12f)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) = editDefaultSystemPrompt()
        })
    }

    private var promptVfsPath: String? = null

    // 消息总线连接，用于监听文件变化
    private var messageBusConnection: com.intellij.util.messages.MessageBusConnection? = null

    override fun addNotify() {
        super.addNotify()
        if (messageBusConnection == null) {
            val connection = project.messageBus.connect()
            messageBusConnection = connection
            // 系统提示词文件监听
            val promptFile = getSystemPromptFile()
            // 存储规范化路径以便精确匹配
            promptVfsPath = FileUtil.toSystemIndependentName(promptFile.absolutePath)
            connection.subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
                override fun after(events: MutableList<out VFileEvent>) {
                    if (events.any { it.file?.path == promptVfsPath }) {
                        ApplicationManager.getApplication().invokeLater { updatePromptLabel() }
                    }
                }
            })
            // 主题变化监听
            connection.subscribe(com.intellij.ide.ui.LafManagerListener.TOPIC, com.intellij.ide.ui.LafManagerListener {
                updateTheme()
            })
            // 初始化提示词标签
            updatePromptLabel()
        }
    }

    override fun removeNotify() {
        super.removeNotify()
        messageBusConnection?.disconnect()
        messageBusConnection = null
    }

    // ────────────────── 初始化块 ──────────────────
    init {
        layout = BorderLayout()

        val bgColor = JBUI.CurrentTheme.Popup.toolbarPanelColor()
        background = bgColor

        // 确保容器背景色正确
        messageContainer.background = bgColor
        messageScrollPane.background = bgColor
        messageScrollPane.viewport.background = bgColor

        // 容器大小变化时重新计算气泡宽度
        messageScrollPane.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent?) {
                SwingUtilities.invokeLater { updateAllBubbleWidths() }
            }
        })

        // 初始化提示词标签并订阅文件变化
        updatePromptLabel()

        // 构建窗口布局
        val northPanel = JPanel(BorderLayout())

        val topBar = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = JBUI.Borders.empty(4, 6)
            // 模板选择
            add(JLabel("Template:").apply { font = font.deriveFont(12f) }, BorderLayout.WEST)
            add(templateCombo.apply {
                preferredSize = Dimension(200, 30)
            }, BorderLayout.CENTER)
            // 会话管理按钮组
            val sessionPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply { isOpaque = false }
            historyCombo = ComboBox<String>().apply {
                preferredSize = Dimension(180, 30)
                renderer = object : DefaultListCellRenderer() {
                    override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean): Component {
                        val comp = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
                        comp.font = comp.font.deriveFont(12f)
                        return comp
                    }
                }
            }
            newChatBtn = JButton("＋").apply { toolTipText = "New chat" }
            deleteChatBtn = JButton("🗑").apply { toolTipText = "Delete chat" }

            sessionPanel.add(historyCombo)
            sessionPanel.add(newChatBtn)
            sessionPanel.add(deleteChatBtn)
            add(sessionPanel, BorderLayout.EAST)
        }

        northPanel.add(topBar, BorderLayout.NORTH)

        northPanel.add(createPromptPanel(), BorderLayout.SOUTH)
        add(northPanel, BorderLayout.NORTH)

        val filePanel = JPanel(FlowLayout(FlowLayout.LEFT)).apply {
            isOpaque = false
            val addButton = IconButton(
                text = "+",
                size = Dimension(36, 36),
                isRoundBorder = false,
            ).apply {
                isEnabled = false
                toolTipText = "附件（开发中）"
            }
            add(addButton)
        }

        // 文本输入区
        messageTextArea = JTextArea().apply {
            lineWrap = true
            wrapStyleWord = true
            rows = 5
            border = null
            background = UIUtil.getTextFieldBackground()
            foreground = UIUtil.getTextFieldForeground()
            font = UIUtil.getLabelFont()
        }
        val textInputScrollPane = JBScrollPane(messageTextArea).apply {
            border = null
            viewport.isOpaque = true
            viewport.background = UIUtil.getTextFieldBackground()
            isOpaque = true
            verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
        }

        // 底部参数面板（暂停 + 发送）
        val paramPanel = JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
            isOpaque = false

            pauseButton = IconButton(
                text = "⏸",
                size = Dimension(36, 36),
                isRoundBorder = false,
                foregroundColor = JBUI.CurrentTheme.Label.foreground()
            ).apply {
                toolTipText = "暂停生成"
                addActionListener {
                    // TODO: 实现真正的暂停逻辑
                }
            }

            val sendIcon = UIManager.getIcon("Actions.Forward") ?: UIManager.getIcon("Actions.Execute")
            sendButton = IconButton(
                icon = sendIcon,
                size = Dimension(36, 36),
                isRoundBorder = false
            ).apply {
                toolTipText = "发送消息"
                addActionListener { sendMessage() }
            }

            add(pauseButton)
            add(sendButton)
        }

        // 交互区主面板（包含输入框和按钮）
        interactionPanel = object : JPanel(BorderLayout()) {
            init {
                add(filePanel, BorderLayout.NORTH)
                add(textInputScrollPane, BorderLayout.CENTER)
                add(paramPanel, BorderLayout.SOUTH)
                isOpaque = false
                border = BorderFactory.createEmptyBorder(6, 6, 6, 6)
                addPropertyChangeListener("ancestor") { _ ->
                    repaint()
                }
            }

            override fun paintComponent(g: Graphics) {
                val g2d = g.create() as Graphics2D
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2d.color = UIUtil.getTextFieldBackground()
                g2d.fillRoundRect(0, 0, width - 1, height - 1, 15, 15)
                g2d.dispose()
                super.paintComponent(g)
            }

            override fun paintBorder(g: Graphics) {
                val g2d = g.create() as Graphics2D
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2d.color = JBColor.border()
                g2d.drawRoundRect(0, 0, width - 1, height - 1, 15, 15)
                g2d.dispose()
            }
        }

        // 将消息区和输入区分割
        val splitPane = JSplitPane(JSplitPane.VERTICAL_SPLIT, messageScrollPane, interactionPanel).apply {
            resizeWeight = 0.0
            dividerSize = JBUI.scale(6)
            border = null
            dividerLocation = 400
        }

        add(splitPane, BorderLayout.CENTER)



        bindEvents()

        // 监听滚动条以加载更多
        setupLoadMoreOnScroll()
    }

    // ────────────────── UI 构建方法 ──────────────────

    /** 创建系统提示词显示条（可点击编辑）。 */
    private fun createPromptPanel(): JPanel {
        return JPanel(FlowLayout(FlowLayout.LEFT)).apply {
            border = JBUI.Borders.empty(2, 5)
            add(promptLabel)
            add(JButton("Edit").apply { addActionListener { editDefaultSystemPrompt() } })
        }
    }

    // ────────────────── 事件绑定 ──────────────────

    /** 绑定快捷键和组件事件。 */
    private fun bindEvents() {
        historyCombo.addActionListener {
            if (historyCombo.selectedIndex >= 0) switchSession()
        }

        // historyCombo 双击重命名
        historyCombo.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    renameCurrentSession()
                }
            }
        })

        newChatBtn.addActionListener { createNewSession() }
        deleteChatBtn.addActionListener {
            val confirm = JOptionPane.showConfirmDialog(this, "Delete this chat?", "Confirm", JOptionPane.YES_NO_OPTION)
            if (confirm == JOptionPane.YES_OPTION) deleteCurrentSession()
        }

        // 回车发送，Shift+回车换行
        val inputMap = messageTextArea.getInputMap(JComponent.WHEN_FOCUSED)
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "insert-break")
        messageTextArea.actionMap.put("send", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                sendMessage()
            }
        })
    }

    // ────────────────── 数据初始化 ──────────────────

    /** 初始化模板列表、会话列表及系统提示词。若没有会话则自动创建。 */
    fun initData() {
        refreshTemplateList()
        refreshSessionList()

        // 若数据库为空则自动创建会话
        if (chatHistoryService.getSessions().isEmpty()) {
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

    // ────────────────── 模板相关 ──────────────────

    /** 刷新模板下拉列表。 */
    private fun refreshTemplateList() {
        templateCombo.removeAllItems()
        templateSettings.templates.forEach { templateCombo.addItem(it.name) }
        if (templateCombo.itemCount > 0) {
            templateCombo.selectedIndex = 0
        }
    }

    /** 获取当前选中的模板对象。 */
    private fun getSelectedTemplate(): RequestTemplateBean? {
        val name = templateCombo.selectedItem as? String ?: return null
        return templateSettings.templates.find { it.name == name }
    }

    // ────────────────── 会话管理 ──────────────────

    /** 刷新会话下拉列表，保留当前选中的会话。 */
    private fun refreshSessionList() {
        val selectedSessionId = currentSessionId
        historyCombo.removeAllItems()
        displayToId.clear()

        chatHistoryService.getSessions().forEach { session ->
            val display = getSessionDisplayName(session)
            historyCombo.addItem(display)
            displayToId[display] = session.id
        }

        if (selectedSessionId != null) {
            val item = displayToId.entries.firstOrNull { it.value == selectedSessionId }?.key
            if (item != null) historyCombo.selectedItem = item
        }
        if (historyCombo.selectedItem == null && historyCombo.itemCount > 0) {
            historyCombo.selectedIndex = 0
        }
    }

    /**
     * 生成会话的显示名称。
     * 为避免额外查询，暂不显示消息数量，仅显示会话名。
     */
    private fun getSessionDisplayName(session: ChatSession): String {
        return session.name
    }

    /** 创建新会话并立即切换过去。 */
    private fun createNewSession() {
        val newSession = ChatSession(
            id = UUID.randomUUID().toString(),
            name = generateNewSessionName()
        )
        chatHistoryService.addSession(newSession)
        refreshSessionList()
        loadSessionMessages(newSession.id)
        // 确保下拉框选中新会话
        val display = displayToId.entries.firstOrNull { it.value == newSession.id }?.key
        if (display != null) historyCombo.selectedItem = display
    }

    /**
     * 生成新会话默认名称，格式为 "Chat N"，数字基于已有会话数量递增。
     * 若名称冲突则追加时间戳。
     */
    private fun generateNewSessionName(): String {
        val existingSessions = chatHistoryService.getSessions()
        var base = "Chat ${existingSessions.size + 1}"
        // 极低概率的冲突处理：若已存在同名，则追加毫秒后缀
        while (existingSessions.any { it.name == base }) {
            base = "Chat ${System.currentTimeMillis() % 10000}"
        }
        return base
    }

    /**
     * 切换到下拉框选中的会话。
     * 通过数据库加载该会话的第一页消息并重建 UI。
     */
    private fun switchSession() {
        val selectedDisplay = historyCombo.selectedItem as? String ?: return
        val sessionId = displayToId[selectedDisplay] ?: return

        if (currentSessionId == sessionId) return

        currentSessionId = sessionId
        // 清除未读标记
        if (unreadSessions.remove(sessionId)) {
            historyCombo.repaint()
        }
        loadSessionMessages(sessionId)
    }

    /**
     * 删除当前选中的会话。
     * 若数据库中没有剩余会话，则自动创建一个新会话。
     */
    private fun deleteCurrentSession() {
        val sessionId = currentSessionId ?: return
        unreadSessions.remove(sessionId)

        chatHistoryService.deleteSession(sessionId)
        currentSessionId = null
        refreshSessionList()

        if (chatHistoryService.getSessions().isEmpty()) {
            createNewSession()
        } else {
            // 切换到列表第一个
            historyCombo.selectedIndex = 0
            switchSession()
        }
    }

    /**
     * 弹出对话框重命名当前选中的会话。
     * 输入为空或取消时不执行任何操作。
     */
    private fun renameCurrentSession() {
        val sessionId = currentSessionId ?: return
        val session = chatHistoryService.getSession(sessionId) ?: return
        val newName = JOptionPane.showInputDialog(
            this,
            "Enter new chat name:",
            session.name
        )
        if (newName != null && newName.isNotBlank()) {
            chatHistoryService.updateSessionName(sessionId, newName.trim())
            refreshSessionList()
            // 刷新后根据 sessionId 重新选中对应的显示项
            val display = displayToId.entries.firstOrNull { it.value == sessionId }?.key
            if (display != null) {
                historyCombo.selectedItem = display
            }
        }
    }

    // ────────────────── 消息加载与显示 ──────────────────

    /**
     * 加载指定会话的第一页消息并刷新消息容器。
     * @param sessionId 会话 ID
     */
    private fun loadSessionMessages(sessionId: String) {
        currentSessionId = sessionId
        messagesOffset = 0
        oldestLoadedTimestamp = Long.MAX_VALUE // 重置

        // 获取最新的 pageSize 条消息（降序）
        val messages = chatHistoryService.getMessagesDesc(sessionId, limit = pageSize)

        messageContainer.removeAll()
        // 反转后添加，保证旧在上、新在下
        messages.reversed().forEach { addMessageToUI(it) }
        ensureBottomGlue()

        if (messages.isNotEmpty()) {
            oldestLoadedTimestamp = messages.last().timestamp // messages 已降序，最后一个时间戳最小（最旧）
        }
        messagesOffset = messages.size

        SwingUtilities.invokeLater {
            messageScrollPane.verticalScrollBar.value = messageScrollPane.verticalScrollBar.maximum
        }
    }

    /**
     * 加载更早的历史消息，并插入到消息容器顶部。
     * 由滚动监听触发。
     */
    private fun loadMoreMessages() {
        val sessionId = currentSessionId ?: return
        if (isLoadingMore) return
        isLoadingMore = true

        try {
            val before = if (oldestLoadedTimestamp == Long.MAX_VALUE) null else oldestLoadedTimestamp
            val newMessages = chatHistoryService.getMessagesDesc(sessionId, limit = pageSize, beforeTimestamp = before)
            if (newMessages.isNotEmpty()) {
                removeTopGlue()
                // 反转后插入顶部，保持旧消息在上方
                newMessages.reversed().forEach { addMessageToUI(it, atTop = true) }
                oldestLoadedTimestamp = newMessages.last().timestamp // 更新最旧时间戳
                messagesOffset += newMessages.size
            }
            ensureTopGlue()
        } finally {
            isLoadingMore = false
        }
    }

    /** 将单条消息转换为气泡并添加到 UI 容器。 */
    private fun addMessageToUI(message: ChatMessage, atTop: Boolean = false) {
        val block = MessageBlock(
            role = message.role,
            content = message.content,
            reasoning = message.reasoning,
            enableMarkdown = message.role == "assistant",
            userAvatarUrl = getSelectedTemplate()?.userAvatarUrl,
            aiAvatarUrl = getSelectedTemplate()?.aiAvatarUrl,
            project = project,
            messageId = message.id
        )

        // 传递容器宽度约束，供气泡自适应
        applyBlockWidth(block)

        // 直接设置水平对齐，无需额外包装
        block.alignmentX = if (message.role == "user") Component.RIGHT_ALIGNMENT else Component.LEFT_ALIGNMENT

        val wrapper = JPanel(FlowLayout(if (message.role == "user") FlowLayout.RIGHT else FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(block)
        }

        if (atTop) {
            // 插入到容器最开头，保持旧消息在上方
            messageContainer.add(wrapper, 0)
        } else {
            // 移除底部弹簧，添加消息块后再补回弹簧
            removeBottomGlue()
            messageContainer.add(wrapper)
            messageContainer.add(Box.createVerticalGlue())
        }

        messageContainer.revalidate()
        messageContainer.repaint()
    }

    /** 设置滚动监听，当用户滚动到顶部时触发加载更多。 */
    private fun setupLoadMoreOnScroll() {
        messageScrollPane.verticalScrollBar.model.addChangeListener {
            if (messageScrollPane.verticalScrollBar.value == 0) {
                loadMoreMessages()
            }
        }
    }

    /** 移除容器顶部的垂直胶水组件。 */
    private fun removeTopGlue() {
        val components = messageContainer.components
        if (components.isNotEmpty() && components[0] is Box.Filler) {
            messageContainer.remove(0)
        }
    }

    /** 在容器顶部添加一个垂直胶水，用于后续底部消息的对齐。 */
    private fun ensureTopGlue() {
        removeTopGlue()
        messageContainer.add(Box.createVerticalGlue(), 0)
        messageContainer.revalidate()
        messageContainer.repaint()
    }

    /** 移除所有垂直胶水，避免重复添加。 */
    private fun removeBottomGlue() {
        val components = messageContainer.components
        for (i in components.indices.reversed()) {
            if (components[i] is Box.Filler) {
                messageContainer.remove(i)
            }
        }
    }

    /** 确保消息容器底部有一个垂直胶水吸收多余空间。 */
    private fun ensureBottomGlue() {
        removeBottomGlue()
        messageContainer.add(Box.createVerticalGlue())
        messageContainer.revalidate()
        messageContainer.repaint()
    }

    /** 根据视图宽度动态调整气泡最大宽度（仅在添加新消息时使用）。 */
    private fun applyBlockWidth(block: MessageBlock) {
        // 同样基于滚动窗格物理宽度
        val scrollPaneWidth = messageScrollPane.width
        if (scrollPaneWidth <= 0) return
        val vScrollBarWidth = if (messageScrollPane.verticalScrollBar.isVisible)
            messageScrollPane.verticalScrollBar.width else 0
        val maxWidth = scrollPaneWidth - vScrollBarWidth - bubbleHorizontalMargin
        block.setMaxContentWidth(maxWidth)
    }

    private var lastAppliedAvailableWidth: Int = -1

    /** 刷新所有已渲染气泡的宽度（窗口尺寸变化时）。 */
    private fun updateAllBubbleWidths() {
        if (adjustingBubbleWidths) return
        adjustingBubbleWidths = true
        try {
            val viewportWidth = messageScrollPane.viewport.width
            if (viewportWidth <= 0) return

            val availableWidth = viewportWidth - bubbleHorizontalMargin

            // 变化小于 2 像素时跳过，切断滚动条微调引起的震荡
            if (lastAppliedAvailableWidth > 0 && abs(availableWidth - lastAppliedAvailableWidth) < 2) {
                return
            }
            lastAppliedAvailableWidth = availableWidth

            for (comp in messageContainer.components) {
                if (comp is JPanel) {
                    val block = comp.components.firstOrNull() as? MessageBlock
                    block?.let {
                        it.setMaxContentWidth(availableWidth)
                        comp.revalidate()
                        comp.repaint()
                    }
                }
            }
            messageContainer.revalidate()
            messageContainer.repaint()
        } finally {
            adjustingBubbleWidths = false
        }
    }

    // ────────────────── 消息发送 ──────────────────

    /** 发送当前输入框中的消息。 */
    private fun sendMessage() {
        if (isSending) return
        val userMessage = messageTextArea.text.trim()
        if (userMessage.isEmpty()) return

        isSending = true
        messageTextArea.isEnabled = false

        val sessionId = currentSessionId ?: return

        val userChatMessage = ChatMessage(role = "user", content = userMessage, timestamp = System.currentTimeMillis())
        chatHistoryService.addMessage(sessionId, userChatMessage)
        addMessageToUI(userChatMessage)
        messageTextArea.document.remove(0, messageTextArea.document.length)

        val systemPrompt = getSystemPromptContent()
        val fullMessagesJson = buildContextMessagesJson(systemPrompt, sessionId)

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
                    extractedReasoning = extracted.reasoning
                    extracted.mainContent
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }

            override fun done() {
                try {
                    val response = get()
                    val reasoning = extractedReasoning
                    val assistantMessage = ChatMessage(
                        role = "assistant",
                        content = response,
                        reasoning = reasoning,
                        timestamp = System.currentTimeMillis()
                    )
                    chatHistoryService.addMessage(sessionId, assistantMessage)
                    addMessageToUI(assistantMessage)
                    ensureBottomGlue()

                    if (sessionId != currentSessionId) {
                        unreadSessions.add(sessionId)
                        historyCombo.repaint()
                    }
                } catch (e: Exception) {
                    addMessageToUI(ChatMessage(role = "assistant", content = "Error: ${e.message}"))
                } finally {
                    messageTextArea.isEnabled = true
                    messageTextArea.requestFocus()
                    isSending = false
                }
            }
        }
        worker.execute()
    }

    /**
     * 构建包含系统提示词和会话历史的消息 JSON 字符串。
     * 注意：从数据库加载所有消息以避免缺失，但仅用于当前会话上下文。
     */
    private fun buildContextMessagesJson(systemPrompt: String, sessionId: String): String {
        val jsonArray = com.google.gson.JsonArray()
        val systemObj = com.google.gson.JsonObject()
        systemObj.addProperty("role", "system")
        systemObj.addProperty("content", systemPrompt)
        jsonArray.add(systemObj)

        // 从数据库获取该会话的所有消息（可能较多，但发送时构建完整上下文是必要的）
        val allMessages = chatHistoryService.getMessages(sessionId, 0, Int.MAX_VALUE)
        allMessages.forEach { msg ->
            val obj = com.google.gson.JsonObject()
            obj.addProperty("role", msg.role)
            obj.addProperty("content", msg.content)
            jsonArray.add(obj)
        }
        return jsonArray.toString()
    }

    // ────────────────── Prompt 文件操作 ──────────────────

    /** 获取系统提示词文件。位于项目的 `.idea/ai-system-prompt.md`。 */
    private fun getSystemPromptFile(): File {
        val ideaDir = File(project.basePath ?: System.getProperty("user.home"), ".idea")
        if (!ideaDir.exists()) ideaDir.mkdirs()
        return File(ideaDir, "ai-system-prompt.md")
    }

    /** 读取系统提示词内容。 */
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

    /** 更新提示词标签并设置工具提示。 */
    private fun updatePromptLabel() {
        val prompt = getSystemPromptContent()
        promptLabel.text = prompt
        promptLabel.toolTipText = prompt.lines().firstOrNull() ?: prompt
    }

    /** 打开系统提示词文件供用户编辑。 */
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

    // ────────────────── 主题更新 ──────────────────

    /** 更新窗口所有组件的主题色（响应 IDE 外观变化）。 */
    private fun updateTheme() {
        val bgColor = JBUI.CurrentTheme.Popup.toolbarPanelColor()
        background = bgColor
        messageContainer.background = bgColor
        messageScrollPane.background = bgColor
        messageScrollPane.viewport.background = bgColor

        for (comp in messageContainer.components) {
            if (comp is ChatMessageBubble) {
                comp.refreshTheme()
            }
        }
        SwingUtilities.updateComponentTreeUI(this)
    }
}