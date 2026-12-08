// port-lint: tests deflate/write.rs
package io.github.kotlinmania.flate2.deflate.write

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.std.io.prelude.*

public val STR: String = "Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World"

public class WriteInlineTests {
    // DeflateDecoder consumes one zlib archive and then returns 0 for subsequent writes, allowing any
    // additional data to be consumed by the caller.
    @kotlin.test.Test
    public fun decodeExtraData() {
        val compressed = run {
            val e = DeflateEncoder.new(Vec.new(), Compression.default())
            e.writeAll(STR).unwrap()
            val b = e.finish().unwrap()
            b.push(120u.toUByte())
            b
        }
        var writer = Vec.new<UByte>()
        val decoder = DeflateDecoder.new(writer)
        var consumedBytes = 0
        while (true) {
            val n = decoder.write(compressed[consumedBytes until compressed.size]).unwrap()
            if (n == 0) {
                break
            }
            consumedBytes += n
        }
        writer = decoder.finish().unwrap()
        val actual = fromUtf8String(writer).expect("String parsing error")
        check(actual == STR)
        check(compressed[consumedBytes until compressed.size] == "x".encodeToByteArray())
    }
}
