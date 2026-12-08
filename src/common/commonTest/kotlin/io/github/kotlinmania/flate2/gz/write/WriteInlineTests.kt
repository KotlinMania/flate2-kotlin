// port-lint: tests gz/write.rs
package io.github.kotlinmania.flate2.gz.write

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.gz.GzBuilder
import io.github.kotlinmania.flate2.gz.read.write
import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

public val STR: String = "Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World Hello World"

public class WriteInlineTests {
    @kotlin.test.Test
    public fun decodeWriterOneChunk() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll(STR).unwrap()
        val bytes = e.finish().unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        val n = decoder.write(bytes).unwrap()
        decoder.writeAll(bytes[n until bytes.size]).unwrap()
        decoder.tryFinish().unwrap()
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    @kotlin.test.Test
    public fun decodeWriterPartialHeader() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll(STR).unwrap()
        val bytes = e.finish().unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        check(decoder.write(bytes[0 until 5]).unwrap() == 5)
        val n = decoder.write(bytes[5 until bytes.size]).unwrap()
        if (n < bytes.len() - 5) {
            decoder.writeAll(bytes[n + 5 until bytes.size]).unwrap()
        }
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    @kotlin.test.Test
    public fun decodeWriterPartialHeaderFilename() {
        val filename = "test.txt"
        val e = GzBuilder.new().filename(filename).read(STR.encodeToByteArray().map { it.toUByte() }, Compression.default())
        val bytes = Vec.new()
        e.readToEnd(bytes).unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        check(decoder.write(((bytes).asSlice().subList(0, 12))).unwrap() == 12)
        val n = decoder.write(((bytes).asSlice().subList(12, (bytes).len()))).unwrap()
        if (n < bytes.len() - 12) {
            decoder.writeAll(((bytes).asSlice().subList(n + 12, (bytes).len()))).unwrap()
        }
        check(decoder.header()!!.filename()!! == filename.encodeToByteArray().map { it.toUByte() })
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    @kotlin.test.Test
    public fun decodeWriterPartialHeaderComment() {
        val comment = "test comment"
        val e = GzBuilder.new().comment(comment).read(STR.encodeToByteArray().map { it.toUByte() }, Compression.default())
        val bytes = Vec.new()
        e.readToEnd(bytes).unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        check(decoder.write(((bytes).asSlice().subList(0, 12))).unwrap() == 12)
        val n = decoder.write(((bytes).asSlice().subList(12, (bytes).len()))).unwrap()
        if (n < bytes.len() - 12) {
            decoder.writeAll(((bytes).asSlice().subList(n + 12, (bytes).len()))).unwrap()
        }
        check(decoder.header()!!.comment()!! == comment.encodeToByteArray().map { it.toUByte() })
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    @kotlin.test.Test
    public fun decodeWriterExactHeader() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll(STR).unwrap()
        val bytes = e.finish().unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        check(decoder.write(bytes[0 until 10]).unwrap() == 10)
        decoder.writeAll(bytes[10 until bytes.size]).unwrap()
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    @kotlin.test.Test
    public fun decodeWriterPartialCrc() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll(STR).unwrap()
        val bytes = e.finish().unwrap()
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
        val l = bytes.len() - 5
        val n = decoder.write(bytes[0 until l]).unwrap()
        decoder.writeAll(bytes[n until bytes.size]).unwrap()
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        check(returnString == STR)
    }

    // Two or more gzip files concatenated form a multi-member gzip file. MultiGzDecoder will
    // concatenate the decoded contents of all members.
    @kotlin.test.Test
    public fun decodeMultiWriter() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll(STR).unwrap()
        val bytes = e.finish().unwrap().repeat(2)
        var writer = Vec.new<UByte>()
        val decoder = MultiGzDecoder.new(writer)
        var count = 0
        while (count < bytes.len()) {
            val n = decoder.write(bytes[count until bytes.size]).unwrap()
            check(n != 0)
            count += n
        }
        writer = decoder.finish().unwrap()
        val returnString = fromUtf8String(writer).expect("String parsing error")
        val expected = STR.repeat(2)
        check(returnString == expected)
    }

    // GzDecoder consumes one gzip member and then returns 0 for subsequent writes, allowing any
    // additional data to be consumed by the caller.
    @kotlin.test.Test
    public fun decodeExtraData() {
        val compressed = run {
            val e = GzEncoder.new(Vec.new(), Compression.default())
            e.writeAll(STR).unwrap()
            val b = e.finish().unwrap()
            b.push(120u.toUByte())
            b
        }
        var writer = Vec.new<UByte>()
        val decoder = GzDecoder.new(writer)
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
