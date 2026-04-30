package com.github.tsdaer.aitoolchain.ui.markdownRenderer.linkNavigation

import com.intellij.ide.util.gotoByName.GotoClassModel2
import com.intellij.ide.util.gotoByName.GotoSymbolModel2
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Ref
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.util.PsiTreeUtil

/**
 * 解析符号链接并返回可导航的目标元素。
 *
 * 支持格式：
 * - 简单类名/符号名：com.example.MyClass
 * - 带 `#` 的成员：com.example.MyClass#myMethod
 * - 带 `::` 的成员：com.example.MyClass::myMethod  // Kotlin 风格
 * - 完全限定名（不包含 `#` 或 `::`）的直接索引查找
 *
 * 注意：调用此方法时应在读锁或 EDT 内，因为内部使用了索引查询 API。
 */
class PsiElementResolver(private val project: Project) {

    private val logger = thisLogger()

    // ──────────── 调试开关 ────────────
    // 设置为 true 时会在 IDEA 中弹出通知，显示解析的详细步骤
    var debugUiNotifications: Boolean = false

    // 可通过环境变量或 Registry 修改，例如：
    // -Dpsi.resolver.debug=true  或 在 IDE 注册表中添加 psi.resolver.debug
    // 这里简单取系统属性，也可以换成 Registry 或 PropertiesComponent
    private val isDebug: Boolean by lazy {
        System.getProperty("psi.resolver.debug")?.toBoolean() ?: debugUiNotifications
    }

    fun resolve(target: String): Navigatable? {
        debug("开始解析目标: '$target'")

        // 统一处理 `#` 和 `::` 作为成员分隔符
        val memberSep = target.indexOfFirst { it == '#' || it == ':' }
        if (memberSep > 0) {
            // 检查是否是 `::` 分隔符（后面紧跟第二个 `:`）
            val isDoubleColon = target[memberSep] == ':' && memberSep + 1 < target.length && target[memberSep + 1] == ':'
            val ownerEnd = if (isDoubleColon) memberSep else memberSep
            val ownerName = target.substring(0, ownerEnd)
            val memberName = if (isDoubleColon) {
                target.substring(memberSep + 2)  // 跳过 “::”
            } else {
                target.substring(memberSep + 1)  // 跳过 “#”
            }

            debug("检测到成员分隔符: ${if (isDoubleColon) "::" else "#"}, owner='$ownerName', member='$memberName'")

            // 尝试通过索引模型查找 owner
            val ownerElement = searchOwnerByName(ownerName)
            debug("搜索 owner 结果: $ownerElement (${ownerElement?.javaClass?.simpleName})")

            if (ownerElement is PsiElement) {
                // 在 owner 内查找成员
                val child = findChildByName(ownerElement, memberName)
                debug("在 owner 内查找成员 '$memberName': $child")
                if (child != null) {
                    debugSuccess("找到成员: $child")
                    return child
                }
            }

            // 回退：全限定名搜索
            debug("owner/成员未命中，回退到全限定名搜索: '$target'")
            val fallback = searchFullQualified(target)
            if (fallback != null) {
                debugSuccess("全限定名回退成功: $fallback")
                return fallback
            }

            debugFail("无法解析目标: '$target'")
            return null
        }

        // 无分隔符：直接全限定名搜索
        debug("无分隔符，直接全限定名搜索: '$target'")
        val result = searchFullQualified(target)
        if (result != null) {
            debugSuccess("全限定名命中: $result")
        } else {
            debugFail("全限定名搜索未命中: '$target'")
        }
        return result
    }

    // ────────── 内部搜索方法（与最终优化版一致） ──────────

    private fun searchOwnerByName(name: String): Navigatable? {
        debug("  searchOwnerByName: 尝试查找 '$name'")
        return withModelDisposable { disposable ->
            // 优先类模型
            val classResult = GotoClassModel2(project)
                .getElementsByName(name, true, name)
                .filterIsInstance<Navigatable>()
                .firstOrNull {
                    val can = it.canNavigate()
                    debug("    GotoClassModel2 候选: $it (可导航=$can)")
                    can
                }
            if (classResult != null) {
                debug("  searchOwnerByName: 类模型命中 => $classResult")
                return@withModelDisposable classResult
            }

            // 符号模型
            val symbolResult = GotoSymbolModel2(project, disposable)
                .getElementsByName(name, true, name)
                .filterIsInstance<Navigatable>()
                .firstOrNull {
                    val can = it.canNavigate()
                    debug("    GotoSymbolModel2 候选: $it (可导航=$can)")
                    can
                }
            debug("  searchOwnerByName: 符号模型结果 => $symbolResult")
            symbolResult
        }
    }

    /** 查找完全限定名（用于无分隔符或回退场景） */
    private fun searchFullQualified(fullName: String): Navigatable? {
        debug("  searchFullQualified: 尝试全名 '$fullName'")
        return withModelDisposable { disposable ->
            // 符号模型优先（可覆盖 top-level 声明）
            val symbolResult = GotoSymbolModel2(project, disposable)
                .getElementsByName(fullName, true, fullName)
                .filterIsInstance<Navigatable>()
                .firstOrNull {
                    val can = it.canNavigate()
                    debug("    GotoSymbolModel2 候选: $it (可导航=$can)")
                    can
                }
            if (symbolResult != null) {
                debug("  searchFullQualified: 符号模型命中 => $symbolResult")
                return@withModelDisposable symbolResult
            }

            // 类模型回退
            val classResult = GotoClassModel2(project)
                .getElementsByName(fullName, true, fullName)
                .filterIsInstance<Navigatable>()
                .firstOrNull {
                    val can = it.canNavigate()
                    debug("    GotoClassModel2 候选: $it (可导航=$can)")
                    can
                }
            debug("  searchFullQualified: 类模型结果 => $classResult")
            classResult
        }
    }

    /** 在父元素中递归查找指定名称的子元素（可用于成员搜索） */
    private fun findChildByName(parent: PsiElement, name: String): Navigatable? {
        debug("    findChildByName: 在 ${parent::class.simpleName} '${(parent as? PsiNamedElement)?.name}' 中查找 '$name'")
        val result = PsiTreeUtil.findChildrenOfType(parent, PsiNamedElement::class.java)
            .firstOrNull { it.name == name }
        debug("    findChildByName: 找到 $result")
        return result as? Navigatable
    }

    // ────────── 工具函数 ──────────

    /**
     * 安全地创建一个 Disposable，执行操作后自动释放。
     * 主要用于 GotoSymbolModel2 所需的 parentDisposable。
     */
    private inline fun <T> withModelDisposable(block: (disposable: com.intellij.openapi.Disposable) -> T): T {
        val disposable = Disposer.newDisposable()
        try {
            return block(disposable)
        } finally {
            Disposer.dispose(disposable)
        }
    }

    // ────────── 调试通知和日志 ──────────

    private fun debug(msg: String) {
        logger.debug(msg)
        if (isDebug) showNotification(msg, NotificationType.INFORMATION)
    }

    private fun debugSuccess(msg: String) {
        logger.info("PsiElementResolver 成功: $msg")
        if (isDebug) showNotification("✅ 解析成功: $msg", NotificationType.INFORMATION)
    }

    private fun debugFail(msg: String) {
        logger.warn("PsiElementResolver 失败: $msg")
        if (isDebug) showNotification("❌ 解析失败: $msg", NotificationType.WARNING)
    }

    private fun showNotification(content: String, type: NotificationType) {
        // 确保在 EDT 上执行，防止并发问题
        ApplicationManager.getApplication().invokeLater {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("AI Toolchain")
                .createNotification("PsiElementResolver 调试", content, type)
                .notify(project)
        }
    }
}