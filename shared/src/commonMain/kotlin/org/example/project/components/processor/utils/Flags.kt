package org.example.project.components.processor.utils

enum class Flag(val bit: Int) {
    CF(0),
    PF(2),
    AF(4),
    ZF(6),
    SF(7),
    TF(8),
    IF(9),
    DF(10),
    OF(11)
}