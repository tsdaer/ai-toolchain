package com.github.tsdaer.aitoolchain.ui.markdownRenderer.linkNavigation

import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiTreeUtil
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class FileResolver(private val project: Project) {

    /**
     * 解析文件链接目标并返回可导航对象。
     * 返回 null 表示解析失败，调用方应给出适当的用户通知。
     */
    fun resolve(target: String): Navigatable? {
        // 1. 解析 target 为结构化信息
        val parsed = parseFileTarget(target)

        // 2. 通过文件名索引查找 VirtualFile
        val fileName = parsed.filePath.substringAfterLast('/')
        val vf = FilenameIndex.getVirtualFilesByName(
            fileName, GlobalSearchScope.projectScope(project)
        ).firstOrNull { it.path.endsWith(parsed.filePath) || it.name == fileName }

        if (vf != null) {
            // 构建 OpenFileDescriptor
            val line = parsed.line?.let { (it - 1).coerceAtLeast(0) } ?: 0
            val column = parsed.column ?: 0
            val descriptor = OpenFileDescriptor(project, vf, line, column)

            if (parsed.memberName != null) {
                val psiFile = PsiManager.getInstance(project).findFile(vf)
                if (psiFile != null) {
                    // 在文件内查找成员
                    val member = findChildByName(psiFile, parsed.memberName)
                    if (member != null) return member
                    // 找不到成员，但可以打开文件
                    // 此处可记录日志，但依然返回文件跳转
                }
            }
            return descriptor
        }

        // 3. 回退：如果文件找不到，尝试将文件名（不含扩展名）作为符号搜索
        //    这适用于类名与文件名一致、但索引中路径不匹配的场景
        val simpleName = fileName.substringBeforeLast('.')
        if (simpleName.isNotEmpty()) {
            // 使用优化后的 PsiElementResolver 搜索符号
            val owner = PsiElementResolver(project).resolve(simpleName)
            if (owner != null) {
                // 如果附加了成员名，在找到的 owner 内部继续查找
                if (parsed.memberName != null && owner is PsiElement) {
                    val member = findChildByName(owner, parsed.memberName)
                    if (member != null) return member
                }
                return owner as? Navigatable
            }
        }

        return null
    }

    // 解析目标字符串，支持以下格式：
    // path:line:column
    // path#member
    // path#L行号
    // path#行号,列号
    data class FileTarget(
        val filePath: String,
        val line: Int?,
        val column: Int?,
        val memberName: String?
    )

    private fun parseFileTarget(target: String): FileTarget {
        // URL 解码
        val decoded = try {
            URLDecoder.decode(target, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            target
        }

        // 检查 # 和 :
        val hashIdx = decoded.indexOf('#')
        val colonIdx = decoded.indexOf(':')

        // 处理存在 '#' 的情况（成员或行列）
        if (hashIdx > 0) {
            val file = decoded.substring(0, hashIdx)
            val tail = decoded.substring(hashIdx + 1)

            // 检查是否为 L行号 或 行号,列号 的形式
            val lineAndCol = parseLineAndColumn(tail)
            if (lineAndCol != null) {
                return FileTarget(file, lineAndCol.first, lineAndCol.second, null)
            }
            // 否则视为成员名
            return FileTarget(file, null, null, tail)
        }

        // 处理 ':' 分隔的行列
        if (colonIdx > 0) {
            val file = decoded.substring(0, colonIdx)
            val tail = decoded.substring(colonIdx + 1)
            // 冒号后只允许 行:列 或 行
            val parts = tail.split(':')
            val line = parts[0].toIntOrNull()
            val column = parts.getOrNull(1)?.toIntOrNull()
            return FileTarget(file, line, column, null)
        }

        // 纯文件路径
        return FileTarget(decoded, null, null, null)
    }

    /**
     * 尝试将字符串解析为 (行, 列?)。
     * 支持格式：
     * - L10       → (10, null)
     * - 10        → (10, null)
     * - 10,20     → (10, 20)
     * - 10:20     → (10, 20)   // 因为 ':' 已在外部处理，这里额外兼容一下
     * 返回 null 表示无法解析为行号。
     */
    private fun parseLineAndColumn(input: String): Pair<Int, Int?>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        // 去掉可选前缀 L
        val normalized = if (trimmed.startsWith('L', ignoreCase = true)) {
            trimmed.substring(1)
        } else {
            trimmed
        }

        // 尝试使用 ',' 或 ':' 分割行列
        val parts = normalized.split(',', ':')
        val lineStr = parts[0].trim()
        val line = lineStr.toIntOrNull() ?: return null
        val column = parts.getOrNull(1)?.trim()?.toIntOrNull()
        return Pair(line, column)
    }

    // 在当前 PsiElement 树中查找指定名称的子元素
    private fun findChildByName(parent: PsiElement, name: String): Navigatable? {
        return PsiTreeUtil.findChildrenOfType(parent, PsiNamedElement::class.java)
            .firstOrNull { it.name == name } as? Navigatable
    }
}