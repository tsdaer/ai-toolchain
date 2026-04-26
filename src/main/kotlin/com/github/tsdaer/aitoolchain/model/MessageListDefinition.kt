package com.github.tsdaer.aitoolchain.model

class MessageListDefinition {
    var name: String = ""
    var entries: MutableList<MessageEntry> = mutableListOf()

    constructor()
    constructor(name: String, entries: List<MessageEntry> = emptyList()) {
        this.name = name
        this.entries = entries.toMutableList()
    }
}

class MessageEntry {
    var role: String = "system"
    var content: String = ""

    var reasoning: String = ""

    constructor()
    constructor(role: String, content: String, reasoning: String = "") {
        this.role = role
        this.content = content
        this.reasoning = reasoning
    }
}