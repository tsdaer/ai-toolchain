package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.model.MessageEntry
import com.github.tsdaer.aitoolchain.model.MessageListDefinition
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.table.JBTable
import net.miginfocom.swing.MigLayout
import java.awt.BorderLayout
import javax.swing.*
import javax.swing.table.DefaultTableModel

class MessageListEditorDialog(
    private val project: Project,
    private val existingList: MessageListDefinition? = null
) : DialogWrapper(project) {

    private val nameField = JTextField(existingList?.name ?: "")
    private val tableModel = DefaultTableModel(arrayOf("Role", "Content"), 0)
    private val table = JBTable(tableModel)

    init {
        title = if (existingList == null) "New Message List" else "Edit Message List"
        // 加载已有条目
        existingList?.entries?.forEach {
            tableModel.addRow(arrayOf(it.role, it.content))
        }
        // 如果没有条目，添加默认 system 消息
        if (existingList == null || existingList.entries.isEmpty()) {
            tableModel.addRow(arrayOf("system", "You are a helpful assistant"))
        }
        init()
    }

    override fun createCenterPanel(): JComponent {
        val panel = JPanel(MigLayout("fillx, wrap 2", "[right]10[grow]"))
        panel.add(JLabel("List Name:"))
        panel.add(nameField, "growx")

        val tablePanel = JPanel(BorderLayout()).apply {
            border = BorderFactory.createTitledBorder("Messages")
            add(JScrollPane(table), BorderLayout.CENTER)
            val btnPanel = JPanel()
            btnPanel.add(JButton("Add").apply {
                addActionListener { tableModel.addRow(arrayOf("user", "")) }
            })
            btnPanel.add(JButton("Delete").apply {
                addActionListener {
                    val row = table.selectedRow
                    if (row != -1) tableModel.removeRow(row)
                }
            })
            add(btnPanel, BorderLayout.SOUTH)
        }
        panel.add(tablePanel, "span, grow")

        return panel
    }

    fun getMessageList(): MessageListDefinition {
        val list = MessageListDefinition()
        list.name = nameField.text.trim().ifEmpty { "Unnamed" }
        list.entries.clear()
        for (i in 0 until tableModel.rowCount) {
            val role = tableModel.getValueAt(i, 0) as? String ?: "user"
            val content = tableModel.getValueAt(i, 1) as? String ?: ""
            list.entries.add(MessageEntry(role, content))
        }
        return list
    }
}