@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.gz.bufread.GzDecoder
import io.github.kotlinmania.flate2.gz.bufread.GzEncoder
import io.github.kotlinmania.flate2.gz.bufread.flush
import io.github.kotlinmania.flate2.randomBytes
import io.github.kotlinmania.quickcheck.quickcheck
import io.github.kotlinmania.rand.rng.Rng
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

public fun interface FnCallback {
    public operator fun invoke(arg0: Any?): Any?
}

public fun interface FnCallback1 {
    public operator fun invoke(arg0: Vec<UByte, Global>): Boolean
}

// A Rust implementation of CRC that closely matches the C code in RFC1952.
// Only use this to create CRCs for tests.
public open class Rfc1952Crc(
    // Table of CRCs of all 8-bit messages.
    public var crcTable: UIntArray,
) {
    //
    // Update a running crc with the bytes buf and return
    // the updated crc. The crc should be initialized to zero. Pre- and
    // post-conditioning (one's complement) is performed within this
    // function so it shouldn't be done by the caller.
    //
    public open fun updateCrc(crc: UInt, buf: List<UByte>): UInt {
        var c = crc xor 0xffffffffu
        for (b in buf) {
            c = this.crcTable[(c.toUByte() xor b).toInt()] xor (c shr 8)
        }
        return c xor 0xffffffffu
    }

    // Return the CRC of the bytes buf.
    public open fun crc(buf: List<UByte>): UInt = this.updateCrc(0u, buf)

    public companion object {
        public fun new(): Rfc1952Crc {
            val crc = Rfc1952Crc(crcTable = UIntArray(256) { 0u })
            // Make the table for a fast CRC.
            for (n in 0 until 256) {
                var c = n.toUInt()
                for (k in 0 until 8) {
                    if (c and 1u != 0u) {
                        c = 0xedb88320u xor (c shr 1)
                    } else {
                        c = c shr 1
                    }
                }
                crc.crcTable[n] = c
            }
            return crc
        }
    }
}

public class GzInlineTests {
    @kotlin.test.Test
    public fun roundtrip() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll("foo bar baz".encodeToByteArray()).unwrap()
        val inner = e.finish().unwrap()
        val d = GzDecoder.new(inner)
        val s = RustAllocString.new()
        d.readToString(s).unwrap()
        check(s == "foo bar baz")
    }

    @kotlin.test.Test
    public fun roundtripZero() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        val inner = e.finish().unwrap()
        val d = GzDecoder.new(inner)
        val s = RustAllocString.new()
        d.readToString(s).unwrap()
        check(s == "")
    }

    @kotlin.test.Test
    public fun roundtripBig() {
        val real = Vec.new()
        val w = GzEncoder.new(Vec.new(), Compression.default())
        val v = Vec.from(randomBytes().take(1024).toList())
        for (unused in 0 until 200) {
            val toWrite = ((v).asSlice().subList(0, Rng().randomRange(0 until v.len())))
            real.extend(toWrite.iter().copied())
            w.writeAll(toWrite).unwrap()
        }
        val result = w.finish().unwrap()
        val r = GzDecoder.new(result)
        val v1 = Vec.new()
        r.readToEnd(v1).unwrap()
        check(v1 == real)
    }

    @kotlin.test.Test
    public fun roundtripBig2() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val r = GzDecoder.new(GzEncoder.new((v).asSlice(), Compression.default()))
        val res = Vec.new()
        r.readToEnd(res).unwrap()
        check(res == v)
    }

    @kotlin.test.Test
    public fun roundtripHeader() {
        val header = GzBuilder.new().mtime(1234u).operatingSystem(57u.toUByte()).filename("filename").comment("comment").intoHeader(Compression.fast())
        // Add a CRC to the header
        header.set(3, header.get(3) xor FHCRC)
        val rfc1952Crc = Rfc1952Crc.new()
        val crc32 = rfc1952Crc.crc(header)
        val crc16 = crc32.toUShort()
        header.extend(run { val rawBits = crc16.toUInt(); ubyteArrayOf(rawBits.toUByte(), (rawBits shr 8).toUByte()) })
        val parser = GzHeaderParser.new()
        parser.parse(header.asSlice()).unwrap()
        val actual = parser.header()!!
        check(actual == GzHeader(extra = null, filename = Vec.from(("filename".encodeToByteArray().map { it.toUByte() })), comment = Vec.from(("comment".encodeToByteArray().map { it.toUByte() })), operatingSystem = 57u.toUByte(), mtime = 1234u))
    }

    @kotlin.test.Test
    public fun fields() {
        val r = listOf(0, 2, 4, 6)
        val e = GzBuilder.new().filename("foo.rs").comment("bar").extra(Vec.from(listOf(0, 1, 2, 3))).read(r, Compression.default())
        val d = GzDecoder.new(e)
        check(d.header()!!.filename() == "foo.rs".encodeToByteArray().map { it.toUByte() })
        check(d.header()!!.comment() == "bar".encodeToByteArray().map { it.toUByte() })
        check(d.header()!!.extra() == "\u0000\u0001\u0002\u0003".encodeToByteArray().map { it.toUByte() })
        val res = Vec.new()
        d.readToEnd(res).unwrap()
        check(res == Vec.from(listOf(0, 2, 4, 6)))
    }

    @kotlin.test.Test
    public fun keepReadingAfterEnd() {
        val e = GzEncoder.new(Vec.new(), Compression.default())
        e.writeAll("foo bar baz".encodeToByteArray()).unwrap()
        val inner = e.finish().unwrap()
        val d = GzDecoder.new(inner)
        val s = RustAllocString.new()
        d.readToString(s).unwrap()
        check(s == "foo bar baz")
        d.readToString(s).unwrap()
        check(s == "foo bar baz")
    }

    @kotlin.test.Test
    public fun qcReader() {
        fun test(v: Vec<UByte, Global>): Boolean {
            val r = GzEncoder.new((v).asSlice(), Compression.default())
            val r1 = GzDecoder.new(r)
            val v2 = Vec.new()
            r1.readToEnd(v2).unwrap()
            return v == v2
        }
        quickcheck(((::test as Any?) as FnCallback1))
    }

    @kotlin.test.Test
    public fun flushAfterWrite() {
        val f = GzEncoder.new(Vec.new(), Compression.default())
        f.append("Hello world")
        f.flush().unwrap()
    }
}
