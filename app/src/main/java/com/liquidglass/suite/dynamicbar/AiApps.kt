package com.liquidglass.suite.dynamicbar

/**
 * Assistants and AI chat apps. Search offers \u201cAsk …\u201d for the installed ones,
 * and the island shows the Siri glow while one of them is on screen.
 */
object AiApps {

    /** Package → name shown in Search. */
    val chat: Map<String, String> = linkedMapOf(
        "com.google.android.apps.bard" to "Gemini",
        "com.openai.chatgpt" to "ChatGPT",
        "com.anthropic.claude" to "Claude",
        "ai.perplexity.app.android" to "Perplexity",
        "com.microsoft.copilot" to "Copilot",
        "com.deepseek.chat" to "DeepSeek",
        "ai.x.grok" to "Grok",
        "com.mistral.chat" to "Le Chat",
    )

    /** Voice assistants that open over whatever is on screen. */
    val assistants: Set<String> = setOf(
        "com.google.android.googlequicksearchbox",
        "com.google.android.apps.googleassistant",
        "com.samsung.android.bixby.agent",
        "com.samsung.android.visionintelligence",
        "com.amazon.dee.app",
    )

    fun isAi(packageName: String, assistantsToo: Boolean = true, chatToo: Boolean = true): Boolean =
        (chatToo && packageName in chat) || (assistantsToo && packageName in assistants)
}
