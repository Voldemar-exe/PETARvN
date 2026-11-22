package org.example.project.components.compiler.model.program

enum class Section(val token: String) {
    TEXT(".text"),
    DATA(".data");

    companion object {
        fun byToken(token: String): Section? = entries.firstOrNull { it.token == token }
    }
}