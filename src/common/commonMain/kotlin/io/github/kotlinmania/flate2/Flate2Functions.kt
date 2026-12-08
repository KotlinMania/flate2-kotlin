package io.github.kotlinmania.flate2

import io.github.kotlinmania.flate2.deflate.read.DeflateDecoder
import io.github.kotlinmania.flate2.deflate.read.DeflateEncoder
import io.github.kotlinmania.flate2.gz.read.GzDecoder
import io.github.kotlinmania.flate2.gz.read.GzEncoder
import io.github.kotlinmania.flate2.gz.read.MultiGzDecoder
import io.github.kotlinmania.flate2.zlib.read.ZlibDecoder
import io.github.kotlinmania.flate2.zlib.read.ZlibEncoder
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec

internal fun assertSendSync() {
    fun <T> assertSendSync() {}
    assertSendSync<DeflateEncoder<List<UByte>>>()
    assertSendSync<DeflateDecoder<List<UByte>>>()
    assertSendSync<ZlibEncoder<List<UByte>>>()
    assertSendSync<ZlibDecoder<List<UByte>>>()
    assertSendSync<GzEncoder<List<UByte>>>()
    assertSendSync<GzDecoder<List<UByte>>>()
    assertSendSync<MultiGzDecoder<List<UByte>>>()
    assertSendSync<io.github.kotlinmania.flate2.deflate.write.DeflateEncoder<Vec<UByte, Global>>>()
    assertSendSync<io.github.kotlinmania.flate2.deflate.write.DeflateDecoder<Vec<UByte, Global>>>()
    assertSendSync<io.github.kotlinmania.flate2.zlib.write.ZlibEncoder<Vec<UByte, Global>>>()
    assertSendSync<io.github.kotlinmania.flate2.zlib.write.ZlibDecoder<Vec<UByte, Global>>>()
    assertSendSync<io.github.kotlinmania.flate2.gz.write.GzEncoder<Vec<UByte, Global>>>()
    assertSendSync<io.github.kotlinmania.flate2.gz.write.GzDecoder<Vec<UByte, Global>>>()
}
