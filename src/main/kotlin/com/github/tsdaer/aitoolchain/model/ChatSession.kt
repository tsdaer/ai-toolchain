package com.github.tsdaer.aitoolchain.model

import java.util.UUID

class ChatSession {
    var id: String = UUID.randomUUID().toString()
    var name: String = "New Chat"
    var messages: MutableList<ChatMessage> = mutableListOf()

    constructor()
    constructor(id: String, name: String, messages: MutableList<ChatMessage>? = null) {
        this.id = id
        this.name = name
        if (messages != null) {
            this.messages = messages
        }
    }
}