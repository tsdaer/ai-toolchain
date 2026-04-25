package com.github.tsdaer.aitoolchain

import com.intellij.DynamicBundle
import org.jetbrains.annotations.NonNls
import org.jetbrains.annotations.PropertyKey

object AiToolchainBundle : DynamicBundle("messages.AiToolchainBundle") {
    fun message(key: String, vararg params: Any) = getMessage(key, *params)
    fun messagePointer(key: String, vararg params: Any) = getLazyMessage(key, *params)
}
