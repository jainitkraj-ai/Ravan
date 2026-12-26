package com.example.core

/**
 * Master Rule F: Clear, visible assistant state across the entire app.
 */
enum class RavanStatus(val label: String, val shortLabel: String) {
    OFF("Off", "Off"),
    WAITING_FOR_PHRASE("Waiting for phrase", "Standby"),
    LISTENING("Listening", "Listening"),
    THINKING("Thinking", "Thinking"),
    SEEING_SCREEN("Seeing screen", "Screen"),
    DOING_TASK("Doing a task", "Working")
}

/**
 * Supported language modes (Requirement 13: Hindi, English, and mixed).
 */
enum class RavanLanguage(val displayName: String, val localeTag: String) {
    AUTO("Auto (En / हिंदी)", "en-IN"),
    ENGLISH("English", "en-US"),
    HINDI("हिंदी (Hindi)", "hi-IN"),
    HINGLISH("Hinglish (Mixed)", "en-IN")
}
