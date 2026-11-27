package org.example.project.components.processor


import org.example.project.components.processor.utils.BitFields
import org.example.project.components.translator.model.instruction.OperandSize
import org.example.project.components.translator.model.instruction.Register

data class ProcessorState(
    var eax: Int = 0,
    var ecx: Int = 0,
    var edx: Int = 0,
    var ebx: Int = 0,
    var esp: Int = 0,
    var ebp: Int = 0,
    var esi: Int = 0,
    var edi: Int = 0,
    var eip: Int = 0,
    var eic: Int = 0,
    var eipVal: Int = 0,
    var eicVal: Int = 0,
    var cs: Int = 0,
    val ds: Int = 512,
    val ss: Int = 16320,
    var eflags: Int = DEFAULT_FLAGS
) {

    var ax: Short
        get() = read(Register.AX).toShort()
        set(value) {
            write(Register.AX, value.toInt())
        }

    var cx: Short
        get() = read(Register.CX).toShort()
        set(value) {
            write(Register.CX, value.toInt())
        }

    var dx: Short
        get() = read(Register.DX).toShort()
        set(value) {
            write(Register.DX, value.toInt())
        }

    var bx: Short
        get() = read(Register.BX).toShort()
        set(value) {
            write(Register.BX, value.toInt())
        }

    var sp: Short
        get() = read(Register.SP).toShort()
        set(value) {
            write(Register.SP, value.toInt())
        }

    var bp: Short
        get() = read(Register.BP).toShort()
        set(value) {
            write(Register.BP, value.toInt())
        }

    var si: Short
        get() = read(Register.SI).toShort()
        set(value) {
            write(Register.SI, value.toInt())
        }

    var di: Short
        get() = read(Register.DI).toShort()
        set(value) {
            write(Register.DI, value.toInt())
        }

    var al: Byte
        get() = read(Register.AL).toByte()
        set(value) {
            write(Register.AL, value.toInt())
        }

    var cl: Byte
        get() = read(Register.CL).toByte()
        set(value) {
            write(Register.CL, value.toInt())
        }

    var dl: Byte
        get() = read(Register.DL).toByte()
        set(value) {
            write(Register.DL, value.toInt())
        }

    var bl: Byte
        get() = read(Register.BL).toByte()
        set(value) {
            write(Register.BL, value.toInt())
        }

    var ah: Byte
        get() = read(Register.AH).toByte()
        set(value) {
            write(Register.AH, value.toInt())
        }

    var ch: Byte
        get() = read(Register.CH).toByte()
        set(value) {
            write(Register.CH, value.toInt())
        }

    var dh: Byte
        get() = read(Register.DH).toByte()
        set(value) {
            write(Register.DH, value.toInt())
        }

    var bh: Byte
        get() = read(Register.BH).toByte()
        set(value) {
            write(Register.BH, value.toInt())
        }

    var cf: Boolean
        get() = BitFields.isSet(eflags, CARRY_FLAG)
        set(value) {
            eflags = BitFields.with(eflags, CARRY_FLAG, value)
        }

    var zf: Boolean
        get() = BitFields.isSet(eflags, ZERO_FLAG)
        set(value) {
            eflags = BitFields.with(eflags, ZERO_FLAG, value)
        }

    var sf: Boolean
        get() = BitFields.isSet(eflags, SIGN_FLAG)
        set(value) {
            eflags = BitFields.with(eflags, SIGN_FLAG, value)
        }

    var of: Boolean
        get() = BitFields.isSet(eflags, OVERFLOW_FLAG)
        set(value) {
            eflags = BitFields.with(eflags, OVERFLOW_FLAG, value)
        }

    fun read(register: Register): Int =
        BitFields.extract(readFull(fullIndex(register)), register.width.mask, shiftOf(register))

    fun write(register: Register, value: Int) {
        val index = fullIndex(register)
        writeFull(
            index,
            BitFields.merge(readFull(index), value, register.width.mask, shiftOf(register))
        )
    }

    private fun fullIndex(register: Register): Int =
        if (isHighByte(register)) register.index - LOW_BYTE_COUNT else register.index

    private fun shiftOf(register: Register): Int = if (isHighByte(register)) 8 else 0

    private fun isHighByte(register: Register): Boolean =
        register.width == OperandSize.BYTE && register.index >= LOW_BYTE_COUNT

    private fun readFull(index: Int): Int = when (index) {
        0 -> eax
        1 -> ecx
        2 -> edx
        3 -> ebx
        4 -> esp
        5 -> ebp
        6 -> esi
        7 -> edi
        else -> throw IllegalArgumentException("No register with $index")
    }

    private fun writeFull(index: Int, value: Int) {
        when (index) {
            0 -> eax = value
            1 -> ecx = value
            2 -> edx = value
            3 -> ebx = value
            4 -> esp = value
            5 -> ebp = value
            6 -> esi = value
            7 -> edi = value
            else -> throw IllegalArgumentException("No register with $index")
        }
    }

    companion object {
        const val BYTE_MASK = 0xFF
        const val WORD_MASK = 0xFFFF
        const val LOW_BYTE_COUNT = 4
        const val CARRY_FLAG = 1
        const val ZERO_FLAG = 0x40
        const val SIGN_FLAG = 0x80
        const val OVERFLOW_FLAG = 0x800
        const val DEFAULT_FLAGS = 2
    }
}