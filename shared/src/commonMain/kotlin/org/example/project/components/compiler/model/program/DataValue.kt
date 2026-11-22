package org.example.project.components.compiler.model.program

sealed interface DataValue {
    fun byteSize(directive: DataDirective): Int

    data class Num(val value: Long) : DataValue {
        override fun byteSize(directive: DataDirective): Int = directive.bytes
    }

    data class Bytes(val values: List<Int>) : DataValue {
        override fun byteSize(directive: DataDirective): Int = values.size
    }

    data class Ref(val name: String) : DataValue {
        override fun byteSize(directive: DataDirective): Int = directive.bytes
    }
}