package com.github.tsdaer.aitoolchain.lifecycle

import com.github.tsdaer.aitoolchain.services.ChatHistoryService
import com.intellij.ide.AppLifecycleListener

class DatabaseCleanupListener : AppLifecycleListener {
    override fun appWillBeClosed(isRestart: Boolean) {
        ChatHistoryService.getInstance().shutdown()
    }
}