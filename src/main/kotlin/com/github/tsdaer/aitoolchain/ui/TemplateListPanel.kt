package com.github.tsdaer.aitoolchain.ui

import com.github.tsdaer.aitoolchain.services.AiTemplateSettings
import com.github.tsdaer.aitoolchain.services.RequestTemplateBean
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import java.awt.BorderLayout
import javax.swing.JButton
import javax.swing.JPanel

class TemplateListPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val settings = AiTemplateSettings.getInstance(project)
    private val listModel = javax.swing.DefaultListModel<String>()
    private val templateList = JBList(listModel)

    init {
        refreshList()

        val buttonPanel = JPanel()
        val addButton = JButton("Add").apply {
            addActionListener { openTemplateEditor(null) }
        }
        val editButton = JButton("Edit").apply {
            addActionListener {
                val selected = templateList.selectedValue
                val template = settings.templates.find { it.name == selected }
                if (template != null) {
                    openTemplateEditor(template)
                }
            }
        }
        val deleteButton = JButton("Delete").apply {
            addActionListener {
                val selected = templateList.selectedValue
                settings.templates.removeAll { it.name == selected }
                refreshList()
            }
        }

        buttonPanel.add(addButton)
        buttonPanel.add(editButton)
        buttonPanel.add(deleteButton)

        add(JBScrollPane(templateList), BorderLayout.CENTER)
        add(buttonPanel, BorderLayout.SOUTH)
    }

    private fun refreshList() {
        listModel.clear()
        settings.templates.forEach { listModel.addElement(it.name) }
    }

    private fun openTemplateEditor(template: RequestTemplateBean?) {
        val dialog = TemplateEditDialog(project, template)
        if (dialog.showAndGet()) {
            val edited = dialog.getTemplate()
            if (template == null) {
                settings.templates.add(edited)
            } else {
                // 替换旧项
                val idx = settings.templates.indexOf(template)
                if (idx >= 0) settings.templates[idx] = edited
            }
            refreshList()
        }
    }
}