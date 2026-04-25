package com.github.tsdaer.aitoolchain.model

import java.util.UUID

class ChatSession {
    var id: String = UUID.randomUUID().toString()
    var name: String = "New Chat"
    var messages: MutableList<ChatMessage> = mutableListOf()
}