package com.github.tsdaer.aitoolchain.ui.markdownRenderer

import com.intellij.ide.DataManager
import com.intellij.ide.browsers.BrowserLauncher
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiParserFacade
import com.intellij.psi.search.GlobalSearchScope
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
        when {
            // PSI 协议：跳转到类/方法/字段声明处
            url.startsWith("psi_element://") -> {
                val path = url.removePrefix("psi_element://")
                val parts = path.split("#")
                val fqn = parts.getOrElse(0) { return }
                val member = parts.getOrElse(1) { null }
                runCatching {
                    //TODO: 跳转到类

                    // 回退：打开浏览器
                    BrowserLauncher.instance.browse(URI(url))
                }.onFailure {
                    BrowserLauncher.instance.browse(URI(url))
                }
            }
            // 文件协议或本地绝对路径
            url.startsWith("file://") || url.contains(Regex("^[A-Za-z]:[\\\\/]|^/")) -> {
                val filePath = runCatching {
                    if (url.startsWith("file://")) {
                        url.removePrefix("file://").substringBeforeLast(":")
                    } else url.substringBeforeLast(":")
                }.getOrNull() ?: url

                //TODO: 打开文件
            }
            // 其他所有 URL 通过浏览器打开
            else -> BrowserLauncher.instance.browse(URI(url))
        }
    }
}