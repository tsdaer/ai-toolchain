package com.github.tsdaer.aitoolchain.services

import com.github.tsdaer.aitoolchain.model.PlaceholderItem
import com.intellij.util.xmlb.annotations.Attribute

class RequestTemplateBean {
    var name: String = ""

    var url: String = ""

    var method: String = "POST"

    var headers: MutableList<KeyValuePair> = mutableListOf()

    var body: String = ""

    var placeholders: MutableList<PlaceholderItem> = mutableListOf()

    // 响应内容提取路径
    var responsePath: String = ""

    // 思维链提取路径
    var reasoningPath: String = ""

    var userAvatarUrl: String = ""

    var aiAvatarUrl: String = ""
}

class KeyValuePair {
    var key: String = ""
    var value: String = ""

    constructor() // 保留无参构造
    constructor(key: String, value: String) {
        this.key = key
        this.value = value
    }
}