package org.example.project.components.processor.utils

fun interface Readable<T> {
    fun read(): T
}

fun interface Writable<T> {
    fun write(newValue: T): Boolean
}