package com.github.tsdaer.aitoolchain.ui.markdownRenderer

import com.intellij.ide.DataManager
import com.intellij.ide.browsers.BrowserLauncher
import com.intellij.ide.util.gotoByName.GotoSymbolModel2
import com.intellij.navigation.NavigationItem
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiParserFacade
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.xml.ui.PsiClassPanel
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.io.File
import java.net.URI
import javax.swing.JComponent

/**
 * 统一的链接跳转服务，根据 URL 协议分发到 IDE 内部导航或外部浏览器。
 */
object LinkNavigationService {
    const val LINK_ATTRIBUTE = "link_url"

    /**
     * 解析并导航到指定的 [url]。
     *
     * @param contextComponent 用于获取当前项目的 UI 组件
     * @param url 待处理的链接 URL
     */
    fun navigate(contextComponent: JComponent, url: String) {
        val project = CommonDataKeys.PROJECT.getData(
            DataManager.getInstance().getDataContext(contextComponent)
        )

        // 项目不可用时直接使用浏览器打开
        if (project == null) {
            BrowserLauncher.instance.browse(URI(url))
            return
        }

        when {
            // 符号跳转（泛用）
            url.startsWith("psi_element://") -> navigateToPsiElement(project, url)
            // 文件或本地路径跳转
            url.startsWith("file://") || url.contains(Regex("^[A-Za-z]:[\\\\/]|^/")) -> navigateToFile(project, url)
            // 其他 URL 使用外部浏览器
            else -> BrowserLauncher.instance.browse(URI(url))
        }
    }

    private fun navigateToPsiElement(project: Project, url: String) {
        try {
            val path = url.removePrefix("psi_element://")
            // 若有 # 号表示需要精确跳转到成员，但此处直接使用符号名搜索
            val symbolName = path.split("#").first()
            navigateToSymbol(project, symbolName)
        } catch (_: Exception) {
            // 内部导航失败，回退到浏览器
            BrowserLauncher.instance.browse(URI(url))
        }
    }

    /**
     * 使用 [GotoSymbolModel2] 进行泛用符号搜索并导航。
     * 支持所有注册了 [com.intellij.navigation.ChooseByNameContributor] 的语言。
     */
    private fun navigateToSymbol(project: Project, name: String) {
        val parentDisposable = Disposer.newDisposable()
        try {
            val model = GotoSymbolModel2(project, parentDisposable)
            val elements = model.getElementsByName(name, true, name)
            if (elements.isNotEmpty()) {
                val target = elements.first()
                if (target is NavigationItem) {
                    target.navigate(true)
                    return
                }
            }
            throw IllegalStateException("Symbol not found: $name")
        } finally {
            Disposer.dispose(parentDisposable)
        }
    }

    private fun navigateToFile(project: Project, url: String) {
        try {
            val (filePath, line, column) = parseFileUrl(url)
            val virtualFile: VirtualFile? = LocalFileSystem.getInstance().findFileByPath(filePath)

            if (virtualFile != null && !virtualFile.isDirectory) {
                // line 和 column 转换为 0-based
                val safeLine = line?.coerceAtLeast(0) ?: 0
                val safeColumn = column?.coerceAtLeast(0) ?: 0
                OpenFileDescriptor(project, virtualFile, safeLine, safeColumn).navigate(true)
            } else {
                BrowserLauncher.instance.browse(URI(url))
            }
        } catch (e: Exception) {
            BrowserLauncher.instance.browse(URI(url))
        }
    }

    /**
     * 解析文件 URL 或本地绝对路径，提取路径、行号、列号。
     * 支持格式：file:///path:line:column、/absolute/path:line、C:\path:line 等。
     */
    private fun parseFileUrl(url: String): Triple<String, Int?, Int?> {
        // 优先使用 URI 解析 file:// 协议，避免路径编码问题
        val cleanedUrl = if (url.startsWith("file://")) {
            try {
                val uri = URI(url)
                var path = uri.path ?: url
                // 处理 Windows 路径的 /C:/ 前缀
                if (Regex("^/[A-Za-z]:").matches(path)) {
                    path = path.drop(1)
                }
                path.replace("/", File.separator)
            } catch (_: Exception) {
                url.removePrefix("file://")
            }
        } else {
            url
        }

        // 从路径末尾提取 :line 和 :column
        val parts = cleanedUrl.split(":")
        var pathOnly = cleanedUrl
        var line: Int? = null
        var column: Int? = null

        if (parts.size >= 3) {
            val colCandidate = parts.last().toIntOrNull()
            val lineCandidate = parts[parts.size - 2].toIntOrNull()
            if (colCandidate != null && lineCandidate != null) {
                column = colCandidate - 1  // 转为 0-based
                line = lineCandidate - 1
                pathOnly = parts.dropLast(2).joinToString(":")
            } else if (lineCandidate != null) {
                line = lineCandidate - 1
                pathOnly = parts.dropLast(1).joinToString(":")
            }
        } else if (parts.size == 2) {
            val candidate = parts[1].toIntOrNull()
            if (candidate != null) {
                line = candidate - 1
                pathOnly = parts[0]
            }
        }

        return Triple(pathOnly, line, column)
    }
}