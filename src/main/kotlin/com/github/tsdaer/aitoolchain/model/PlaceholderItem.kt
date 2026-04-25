package com.github.tsdaer.aitoolchain.model

class PlaceholderItem {
    var name: String = ""
    var defaultValue: String = ""

    constructor()

    constructor(name: String, defaultValue: String = "") {
        this.name = name
        this.defaultValue = defaultValue
    }
}