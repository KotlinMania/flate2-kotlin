// port-lint: tests mem.rs
package io.github.kotlinmania.flate2.mem

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.deflate.bufread.DeflateEncoder
import io.github.kotlinmania.flate2.zio.totalOut
import io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.mem.drop
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

public class MemInlineTests {
    @kotlin.test.Test
    public fun issue51() {
        val data = listOf(0x1f, 0x8b, 0x08, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x03, 0xb3, 0xc9, 0x28, 0xc9, 0xcd, 0xb1, 0xe3, 0xe5, 0xb2, 0xc9, 0x48, 0x4d, 0x4c, 0xb1, 0xb3, 0x29, 0xc9, 0x2c, 0xc9, 0x49, 0xb5, 0x33, 0x31, 0x30, 0x51, 0xf0, 0xcb, 0x2f, 0x51, 0x70, 0xcb, 0x2f, 0xcd, 0x4b, 0xb1, 0xd1, 0x87, 0x08, 0xda, 0xe8, 0x83, 0x95, 0x00, 0x95, 0x26, 0xe5, 0xa7, 0x54, 0x2a, 0x24, 0xa5, 0x27, 0xe7, 0xe7, 0xe4, 0x17, 0xd9, 0x2a, 0x95, 0x67, 0x64, 0x96, 0xa4, 0x2a, 0x81, 0x8c, 0x48, 0x4e, 0xcd, 0x2b, 0x49, 0x2d, 0xb2, 0xb3, 0xc9, 0x30, 0x44, 0x37, 0x01, 0x28, 0x62, 0xa3, 0x0f, 0x95, 0x06, 0xd9, 0x05, 0x54, 0x04, 0xe5, 0xe5, 0xa5, 0x67, 0xe6, 0x55, 0xe8, 0x1b, 0xea, 0x99, 0xe9, 0x19, 0x21, 0xab, 0xd0, 0x07, 0xd9, 0x01, 0x32, 0x53, 0x1f, 0xea, 0x3e, 0x00, 0x94, 0x85, 0xeb, 0xe4, 0xa8, 0x00, 0x00, 0x00)
        val decoded = Vec.withCapacity(data.len() * 2)
        val d = Decompress.new(false)
        // decompressed whole deflate stream
        d.decompressVec(data[10 until data.size], decoded, FlushDecompress.Finish).unwrap()
        // decompress data that has nothing to do with the deflate stream (this
        // used to panic)
        drop(d.decompressVec(listOf(0u.toUByte()), decoded, FlushDecompress.None))
    }

    @kotlin.test.Test
    public fun reset() {
        val string = ("hello world").encodeToByteArray().map { it.toUByte() }
        val zlib = Vec.new()
        val deflate = Vec.new()
        val comp = Compression.default()
        ZlibEncoder.new(zlib, comp).writeAll(string).unwrap()
        DeflateEncoder.new(deflate, comp).writeAll(string).unwrap()
        val dst = MutableList(1024) { 0 }
        val decoder = Decompress.new(true)
        decoder.decompress(zlib, dst, FlushDecompress.Finish).unwrap()
        check(decoder.totalOut() == string.size.toULong())
        check(dst.startsWith(string))
        decoder.reset(false)
        decoder.decompress(deflate, dst, FlushDecompress.Finish).unwrap()
        check(decoder.totalOut() == string.size.toULong())
        check(dst.startsWith(string))
    }
}
