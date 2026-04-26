package com.github.tsdaer.aitoolchain.util

import com.github.tsdaer.aitoolchain.model.PlaceholderItem
import com.github.tsdaer.aitoolchain.services.KeyValuePair
import com.github.tsdaer.aitoolchain.services.RequestTemplateBean
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.intellij.openapi.diagnostic.Logger
import com.intellij.util.io.HttpRequests
import com.intellij.util.ui.JBUI
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JTextField

// 弹出占位符对话框，返回 {name: value} map
fun fillTemplatePlaceholders(template: RequestTemplateBean): Map<String, String> {
    val placeholders = template.placeholders.filter { it.name.isNotBlank() && it.name != "message" }
    if (placeholders.isEmpty()) return emptyMap()

    val panel = JPanel(GridBagLayout())
    val gbc = GridBagConstraints()
    gbc.fill = GridBagConstraints.HORIZONTAL
    gbc.insets = JBUI.insets(2)

    val fields = mutableListOf<Pair<JTextField, PlaceholderItem>>()
    placeholders.forEachIndexed { index, item ->
        gbc.gridx = 0; gbc.gridy = index; gbc.weightx = 0.0
        panel.add(JLabel("${item.name}:"), gbc)
        val field = JTextField(item.defaultValue)
        gbc.gridx = 1; gbc.gridy = index; gbc.weightx = 1.0
        panel.add(field, gbc)
        fields.add(field to item)
    }

    val result = JOptionPane.showConfirmDialog(null, panel, "Fill Placeholders",
        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
    return if (result == JOptionPane.OK_OPTION) {
        fields.associate { (field, item) -> item.name to field.text }
    } else {
        emptyMap()
    }
}

// 将占位符替换到 template 的 body 和 headers 中
fun applyPlaceholders(template: RequestTemplateBean, values: Map<String, String>): RequestTemplateBean {
    val resolved = RequestTemplateBean()
    resolved.name = template.name
    resolved.url = template.url
    resolved.method = template.method
    resolved.body = template.body
    resolved.headers = template.headers.map { kv ->
        KeyValuePair(kv.key, replacePlaceholdersInString(kv.value, values))
    }.toMutableList()
    resolved.body = replacePlaceholdersInString(template.body, values)
    return resolved
}

fun replacePlaceholdersInString(input: String, values: Map<String, String>): String {
    var result = input
    values.forEach { (key, value) ->
        result = result.replace("""\{\{\s*$key\s*}}""".toRegex(), value)
    }
    return result
}

class ApiLogger {
    companion object {
        private val LOG = Logger.getInstance("#com.github.tsdaer.aitoolchain.api")

        fun logRequest(url: String, headers: List<KeyValuePair>, body: String) {
            LOG.info("========== AI API Request ==========")
            LOG.info("URL: $url")
            LOG.info("Headers:")
            headers.forEach { kv ->
                val value = if (kv.key.equals("Authorization", ignoreCase = true)) {
                    // 遮蔽敏感信息，只显示前缀几位
                    if (kv.value.length > 10) kv.value.substring(0, 8) + "..." else "***"
                } else {
                    kv.value
                }
                LOG.info("  ${kv.key}: $value")
            }
            LOG.info("Body: $body")
            LOG.info("=====================================")
        }

        fun logResponse(response: String) {
            LOG.info("========== AI API Response ==========")
            LOG.info(response)
            LOG.info("======================================")
        }

        fun logError(error: String) {
            LOG.error("AI API Error: $error")
        }
    }
}

fun callAiApi(url: String, headers: List<KeyValuePair>, body: String): String {
    ApiLogger.logRequest(url, headers, body)

    return try {
        val response = HttpRequests.post(url, "application/json")
            .tuner { connection ->
                headers.forEach { kv ->
                    connection.setRequestProperty(kv.key, kv.value)
                }
            }
            .connect<String> { request ->   // 显式指定泛型参数 <String>
                request.write(body)
                request.readString()
            }
        ApiLogger.logResponse(response)
        response
    } catch (e: Exception) {
        ApiLogger.logError(e.message ?: "Unknown error")
        throw e
    }
}

// 提取结果的数据类，同时包含主内容与可选的推理内容
data class ExtractedContent(val mainContent: String, val reasoning: String?)

// 从 JSON 响应中提取主内容和推理内容（不再拼接）
fun extractContentFromJson(json: String, contentPath: String, reasoningPath: String): ExtractedContent {
    if (contentPath.isBlank()) return ExtractedContent(json, null)

    try {
        val root = JsonParser.parseString(json)

        // 提取主内容
        val mainContent = extractByPath(root, contentPath) ?: json

        // 提取推理内容
        val reasoning = if (reasoningPath.isNotBlank()) {
            extractByPath(root, reasoningPath)
        } else null

        return ExtractedContent(mainContent, reasoning)
    } catch (e: Exception) {
        return ExtractedContent(json, null)  // 解析失败时返回原文，无推理
    }
}

// 按路径提取 JSON 元素并尝试返回字符串
private fun extractByPath(root: com.google.gson.JsonElement, path: String): String? {
    var current: com.google.gson.JsonElement = root
    for (part in path.split('.')) {
        when {
            part.matches(Regex("\\d+")) -> {
                val idx = part.toInt()
                current = (current as? com.google.gson.JsonArray)?.get(idx) ?: return null
            }
            else -> {
                current = (current as? com.google.gson.JsonObject)?.get(part) ?: return null
            }
        }
    }
    return try {
        current?.asString ?: current?.toString()
    } catch (e: Exception) {
        current?.toString()
    }
}