@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz

import io.github.kotlinmania.flate2.crc.Crc

public sealed class GzHeaderState {
    public data class Start(public var field0: UByte, public var field1: UByteArray) : GzHeaderState()
    public data class Xlen(public var field0: io.github.kotlinmania.flate2.crc.Crc?, public var field1: UByte, public var field2: UByteArray) : GzHeaderState()
    public data class Extra(public var field0: io.github.kotlinmania.flate2.crc.Crc?, public var field1: UShort) : GzHeaderState()
    public data class Filename(public var value: io.github.kotlinmania.flate2.crc.Crc?) : GzHeaderState()
    public data class Comment(public var value: io.github.kotlinmania.flate2.crc.Crc?) : GzHeaderState()
    public data class Crc(public var field0: io.github.kotlinmania.flate2.crc.Crc?, public var field1: UByte, public var field2: UByteArray) : GzHeaderState()
    public data object Complete : GzHeaderState()
}
