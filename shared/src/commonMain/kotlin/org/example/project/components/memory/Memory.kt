package org.example.project.components.memory

class Memory(val sizeWords: Int = DEFAULT_SIZE_WORDS) {

    private val words = MutableList(sizeWords) { 0 }
    val pubWords get() = words.slice(0..511).map { word ->
        "0x${word.toString(radix = 16)}"
    }

    init {
        require(sizeWords > 0) { "Size must be greater than 0: $sizeWords" }
    }

    val sizeBytes: Int get() = sizeWords * WORD_BYTES

    operator fun get(wordIndex: Int): Int = words[wordIndex]

    operator fun set(wordIndex: Int, value: Int) {
        words[wordIndex] = value
    }

    fun clear() {
        for (index in words.indices) words[index] = 0
    }

    companion object {
        const val DEFAULT_SIZE_WORDS = 16383
        const val WORD_BYTES = 4
    }
}