package org.example.project.components.runtime.model

data class LogEntry(val time: String, val level: LogLevel, val message: String) {
    val formatted: String get() = "[$time] $message"
}