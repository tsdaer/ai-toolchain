package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.model.PlaceholderItem
import com.github.tsdaer.aitoolchain.services.RequestTemplateBean
import com.github.tsdaer.aitoolchain.services.KeyValuePair
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.components.JBTextField
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.JBUI
import net.miginfocom.swing.MigLayout
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import javax.swing.*
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.DefaultTableModel

class TemplateEditDialog(
    private val project: Project,
    private val existingTemplate: RequestTemplateBean?
) : DialogWrapper(project) {

    private val nameField = JBTextField(existingTemplate?.name ?: "")
    private val urlField = JBTextField(existingTemplate?.url ?: "")
    private val methodCombo = ComboBox(arrayOf("GET", "POST", "PUT", "DELETE")).apply {
        selectedItem = existingTemplate?.method ?: "POST"
    }
    private val bodyArea = JTextArea(existingTemplate?.body ?: "", 8, 40)

    private val responsePathField = JTextField(existingTemplate?.responsePath ?: "choices.0.message.content")

    private val reasoningPathField = JTextField(existingTemplate?.reasoningPath ?: "choices.0.message.reasoning_content")

    // 新增：头像 URL 字段
    private val userAvatarUrlField = JBTextField(existingTemplate?.userAvatarUrl ?: "", 30)
    private val aiAvatarUrlField = JBTextField(existingTemplate?.aiAvatarUrl ?: "", 30)

    // 表头键值对表格
    private val headersTableModel = DefaultTableModel(arrayOf("Key", "Value"), 0)
    private val headersTable = JBTable(headersTableModel)

    // 占位符表格模型（单列）
    private val placeholderTableModel = object : DefaultTableModel(
        arrayOf("Name", "Default Value"), 0
    ) {
        override fun isCellEditable(row: Int, column: Int): Boolean {
            // 检查该行的占位符名称是否是 "message"
            val name = getValueAt(row, 0) as? String ?: ""
            if (name == "message" && column == 1) {
                return false  // message 的 Default Value 列不可编辑
            }
            return super.isCellEditable(row, column)
        }
    }
    private val placeholderTable = JBTable(placeholderTableModel)

    init {
        title = if (existingTemplate == null) "Add Template" else "Edit Template"
        if (existingTemplate == null) {
            insertDefaultHeaders()  // 新建时插入默认 Header
            insertDefaultPlaceholders()
        } else {
            initHeadersTable()      // 编辑时加载已有 Header
            initPlaceholdersTable()
        }
        init()

        placeholderTable.getColumnModel().getColumn(1).cellRenderer = object : DefaultTableCellRenderer() {
            override fun getTableCellRendererComponent(
                table: JTable, value: Any?,
                isSelected: Boolean, hasFocus: Boolean,
                row: Int, column: Int
            ): Component {
                val name = table.getValueAt(row, 0) as? String ?: ""
                val displayValue = if (name == "message") "Auto" else value
                return super.getTableCellRendererComponent(table, displayValue, isSelected, hasFocus, row, column)
            }
        }
    }

    private fun initHeadersTable() {
        existingTemplate?.headers?.forEach { header ->
            headersTableModel.addRow(arrayOf(header.key, header.value))
        }
    }

    private fun insertDefaultHeaders() {
        val defaultHeaders = listOf(
            KeyValuePair("Content-Type", "application/json"),
            KeyValuePair("Accept", "application/json"),
            KeyValuePair("Authorization", "Bearer {{token}}")
        )
        defaultHeaders.forEach { header ->
            headersTableModel.addRow(arrayOf(header.key, header.value))
        }
    }

    private fun insertDefaultPlaceholders() {
        listOf(
            PlaceholderItem("token", "YOUR_API_KEY"),
            PlaceholderItem("model", "MODEL_NAME"),
            PlaceholderItem("message", "")
        ).forEach { item ->
            placeholderTableModel.addRow(arrayOf(item.name, item.defaultValue))
        }
    }

    private fun initPlaceholdersTable() {
        existingTemplate?.placeholders?.forEach { item ->
            placeholderTableModel.addRow(arrayOf(item.name, item.defaultValue))
        }
    }


    override fun createCenterPanel(): JComponent {
        // 左侧表单面板 (Name, Method, URL, Body, Response Path, Reasoning Path, User/AI Avatar URL)
        val leftPanel = JPanel(MigLayout("fillx, wrap 2", "[right]10[grow]"))
        leftPanel.border = JBUI.Borders.empty(10)

        leftPanel.add(JLabel("Name:"))
        leftPanel.add(nameField, "growx")

        leftPanel.add(JLabel("Method:"))
        leftPanel.add(methodCombo, "growx")

        leftPanel.add(JLabel("URL:"))
        leftPanel.add(urlField, "growx")

        leftPanel.add(JLabel("Body:"))
        // 给 Body 区域一个合适的滚动高度，避免占据过多空间
        val bodyScroll = JScrollPane(bodyArea).apply { preferredSize = Dimension(400, 100) }
        leftPanel.add(bodyScroll, "span, grow")

        leftPanel.add(JLabel("Response Path:"))
        leftPanel.add(responsePathField, "growx")

        leftPanel.add(JLabel("Reasoning Path:"))
        leftPanel.add(reasoningPathField, "growx")

        leftPanel.add(JLabel("User Avatar URL:"))
        leftPanel.add(userAvatarUrlField, "growx")

        leftPanel.add(JLabel("AI Avatar URL:"))
        leftPanel.add(aiAvatarUrlField, "growx")

        // 右侧编辑面板：Headers 和 Placeholders 纵向排列
        val rightPanel = JPanel(MigLayout("fillx, flowy", "[grow]"))

        // Headers 表格区
        val headersTitledPanel = JPanel(BorderLayout())
        headersTitledPanel.border = BorderFactory.createTitledBorder("Headers")
        headersTitledPanel.add(JScrollPane(headersTable), BorderLayout.CENTER)
        val headerButtonPanel = JPanel()
        val addHeaderBtn = JButton("Add Header").apply {
            addActionListener { headersTableModel.addRow(arrayOf("", "")) }
        }
        val removeHeaderBtn = JButton("Remove Selected").apply {
            addActionListener {
                val selected = headersTable.selectedRow
                if (selected != -1) headersTableModel.removeRow(selected)
            }
        }
        headerButtonPanel.add(addHeaderBtn)
        headerButtonPanel.add(removeHeaderBtn)
        headersTitledPanel.add(headerButtonPanel, BorderLayout.SOUTH)
        rightPanel.add(headersTitledPanel, "grow")

        // Placeholders 表格区
        val placeholderTitledPanel = JPanel(BorderLayout())
        placeholderTitledPanel.border = BorderFactory.createTitledBorder("Placeholders")
        placeholderTitledPanel.add(JScrollPane(placeholderTable), BorderLayout.CENTER)
        val placeholderButtonPanel = JPanel()
        val addPlaceholderBtn = JButton("Add").apply {
            addActionListener { placeholderTableModel.addRow(arrayOf("")) }
        }
        val removePlaceholderBtn = JButton("Remove").apply {
            addActionListener {
                val selected = placeholderTable.selectedRow
                if (selected != -1) placeholderTableModel.removeRow(selected)
            }
        }
        placeholderButtonPanel.add(addPlaceholderBtn)
        placeholderButtonPanel.add(removePlaceholderBtn)
        placeholderTitledPanel.add(placeholderButtonPanel, BorderLayout.SOUTH)
        rightPanel.add(placeholderTitledPanel, "grow")

        // 分割面板，左右可调整大小
        val splitPane = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel)
        splitPane.resizeWeight = 0.5  // 初始各占一半
        splitPane.preferredSize = Dimension(800, 500)

        return splitPane
    }

    fun getTemplate(): RequestTemplateBean {
        val bean = RequestTemplateBean()
        bean.name = nameField.text
        bean.url = urlField.text
        bean.method = methodCombo.selectedItem as String
        bean.body = bodyArea.text
        bean.headers.clear()
        // Headers
        bean.headers.clear()
        for (i in 0 until headersTableModel.rowCount) {
            val key = headersTableModel.getValueAt(i, 0) as? String ?: ""
            val value = headersTableModel.getValueAt(i, 1) as? String ?: ""
            if (key.isNotBlank()) {
                bean.headers.add(KeyValuePair(key, value))
            }
        }
        // Placeholders
        bean.placeholders.clear()
        for (i in 0 until placeholderTableModel.rowCount) {
            val name = placeholderTableModel.getValueAt(i, 0) as? String ?: ""
            val defaultValue = placeholderTableModel.getValueAt(i, 1) as? String ?: ""
            if (name.isNotBlank()) {
                bean.placeholders.add(PlaceholderItem(name, defaultValue))
            }
        }
        bean.responsePath = responsePathField.text.trim()
        bean.reasoningPath = reasoningPathField.text.trim()
        // 设置头像 URL
        bean.userAvatarUrl = userAvatarUrlField.text.trim()
        bean.aiAvatarUrl = aiAvatarUrlField.text.trim()
        return bean
    }
}