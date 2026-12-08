package io.github.kotlinmania.flate2.gz

public var FHCRC: UByte = ((1u.toUByte()).toUInt() shl 1).toUByte()

public var FEXTRA: UByte = ((1u.toUByte()).toUInt() shl 2).toUByte()

public var FNAME: UByte = ((1u.toUByte()).toUInt() shl 3).toUByte()

public var FCOMMENT: UByte = ((1u.toUByte()).toUInt() shl 4).toUByte()

public var FRESERVED: UByte = (((1u.toUByte()).toUInt() shl 5).toUByte() or ((1u.toUByte()).toUInt() shl 6).toUByte() or ((1u.toUByte()).toUInt() shl 7).toUByte()).toUByte()

// The maximum length of the header filename and comment fields. More than
// enough for these fields in reasonable use, but prevents possible attacks.
public val MAX_HEADER_BUF: Int = 65535
