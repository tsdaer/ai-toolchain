package com.github.tsdaer.aitoolchain.model

class ChatMessage {
    var role: String = ""
    var content: String = ""
    var reasoning: String? = null
    var timestamp: Long = System.currentTimeMillis()

    constructor()
    constructor(role: String, content: String, reasoning: String? = null) {
        this.role = role
        this.content = content
        this.reasoning = reasoning
    }
}