// port-lint: tests zlib/bufread.rs
package io.github.kotlinmania.flate2.zlib.bufread

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

public class BufreadInlineTests {
    // ZlibDecoder consumes one zlib archive and then returns 0 for subsequent reads, allowing any
    // additional data to be consumed by the caller.
    @kotlin.test.Test
    public fun decodeExtraData() {
        val expected = "Hello World"
        val compressed = run {
            val e = io.github.kotlinmania.flate2.zlib.write.ZlibEncoder.new(Vec.new(), Compression.default())
            e.writeAll(expected).unwrap()
            val b = e.finish().unwrap()
            b.push(120u.toUByte())
            b
        }
        val output = Vec.new<UByte>()
        val decoder = ZlibDecoder.new(compressed.asSlice())
        val decodedBytes = decoder.readToEnd(output).unwrap()
        check(decodedBytes == output.len())
        val actual = fromUtf8(output).expect("String parsing error")
        check(actual == expected)
        output.clear()
        check(decoder.read(output).unwrap() == 0)
        val reader = decoder.intoInner()
        check(reader.readToEnd(output).unwrap() == 1)
        check(output == "x".encodeToByteArray())
    }
}
