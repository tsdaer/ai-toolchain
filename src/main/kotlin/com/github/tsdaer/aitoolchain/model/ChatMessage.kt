package com.github.tsdaer.aitoolchain.model

class ChatMessage {
    var role: String = ""
    var content: String = ""
    var timestamp: Long = System.currentTimeMillis()

    constructor()
    constructor(role: String, content: String) {
        this.role = role
        this.content = content
    }
}