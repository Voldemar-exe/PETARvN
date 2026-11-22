package org.example.project.components.translator

import org.example.project.components.translator.model.Instruction

interface InstructionCodec {
    fun encode(instruction: Instruction): Int
    fun decode(word: Int): Instruction
}