package com.github.tsdaer.aitoolchain.ui.markdownRenderer.linkNavigation

import com.intellij.ide.browsers.BrowserLauncher
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.pom.Navigatable
import com.intellij.util.concurrency.AppExecutorUtil
import java.net.URI

/**
 * 统一的链接跳转服务，根据 URL 协议分发到 IDE 内部导航或外部浏览器。
 */
object LinkNavigationService {
    const val LINK_ATTRIBUTE = "link_url"

    /**
     * 导航到指定链接。
     * @param project 可为 null，null 时自动回退到外部浏览器
     * @param url 待处理的链接
     */
    fun navigate(project: Project?, url: String) {
        if (project == null) {
            BrowserLauncher.instance.browse(URI(url))
            return
        }
        if (url.startsWith("psi_element://")) {
            navigatePsiElement(project, url)
        } else if (url.startsWith("file://") || url.contains(Regex("^[A-Za-z]:[\\\\/]|^/"))) {
            navigateFile(project, url)
        } else {
            // 外部链接直接用浏览器
            BrowserLauncher.instance.browse(URI(url))
        }
    }

    private fun navigatePsiElement(project: Project, url: String) {
        val target = url.removePrefix("psi_element://")
        resolveAndNavigatePsi(project, target)
    }

    private fun navigateFile(project: Project, url: String) {
        val target = url.removePrefix("file://")
        resolveAndNavigateFile(project, target)
    }

    private fun resolveAndNavigatePsi(project: Project, target: String) {
        ReadAction.nonBlocking<Navigatable?> {
            PsiElementResolver(project).resolve(target)
        }
            .finishOnUiThread(ModalityState.nonModal()) { navigatable ->
                navigatable?.let { if (it.canNavigate()) it.navigate(true) }
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    private fun resolveAndNavigateFile(project: Project, target: String) {
        ReadAction.nonBlocking<Navigatable?> {
            FileResolver(project).resolve(target)
        }
            .finishOnUiThread(ModalityState.nonModal()) { navigatable ->
                navigatable?.let { if (it.canNavigate()) it.navigate(true) }
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }
}