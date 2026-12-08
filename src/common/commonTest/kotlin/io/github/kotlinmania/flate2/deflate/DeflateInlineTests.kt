package io.github.kotlinmania.flate2.deflate

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.deflate.bufread.DeflateDecoder
import io.github.kotlinmania.flate2.deflate.bufread.DeflateEncoder
import io.github.kotlinmania.flate2.deflate.bufread.read
import io.github.kotlinmania.flate2.randomBytes
import io.github.kotlinmania.quickcheck.quickcheck
import io.github.kotlinmania.rand.rng.Rng
import io.github.kotlinmania.rustlang.alloc.alloc.Global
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

public class DeflateInlineTests {
    @kotlin.test.Test
    public fun roundtrip() {
        val real = Vec.new()
        val w = DeflateEncoder.new(Vec.new(), Compression.default())
        val v = Vec.from(randomBytes().take(1024).toList())
        for (unused in 0 until 200) {
            val toWrite = ((v).asSlice().subList(0, Rng().randomRange(0 until v.len())))
            real.extend(toWrite.iter().copied())
            w.writeAll(toWrite).unwrap()
        }
        val result = w.finish().unwrap()
        val r = DeflateDecoder.new(result)
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == real)
    }

    @kotlin.test.Test
    public fun dropWrites() {
        val data = Vec.new()
        DeflateEncoder.new(data, Compression.default()).writeAll("foo".encodeToByteArray()).unwrap()
        val r = DeflateDecoder.new((data).asSlice())
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == "foo".encodeToByteArray())
    }

    @kotlin.test.Test
    public fun totalIn() {
        val real = Vec.new()
        val w = DeflateEncoder.new(Vec.new(), Compression.default())
        val v = Vec.from(randomBytes().take(1024).toList())
        for (unused in 0 until 200) {
            val toWrite = ((v).asSlice().subList(0, Rng().randomRange(0 until v.len())))
            real.extend(toWrite.iter().copied())
            w.writeAll(toWrite).unwrap()
        }
        val result = w.finish().unwrap()
        val resultLen = result.len()
        for (unused1 in 0 until 200) {
            result.extend(ArrayDeque(v.asSlice()))
        }
        val r = DeflateDecoder.new(result)
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == real)
        check(r.totalIn() == resultLen.toULong())
    }

    @kotlin.test.Test
    public fun roundtrip2() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val r = DeflateDecoder.new(DeflateEncoder.new((v).asSlice(), Compression.default()))
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == v)
    }

    @kotlin.test.Test
    public fun roundtrip3() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val w = DeflateEncoder.new(DeflateDecoder.new(Vec.new()), Compression.default())
        w.writeAll(v).unwrap()
        val w1 = w.finish().unwrap().finish().unwrap()
        check(w1 == v)
    }

    @kotlin.test.Test
    public fun resetWriter() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val w = DeflateEncoder.new(Vec.new(), Compression.default())
        w.writeAll(v).unwrap()
        val a = w.reset(Vec.new()).unwrap()
        w.writeAll(v).unwrap()
        val b = w.finish().unwrap()
        val w1 = DeflateEncoder.new(Vec.new(), Compression.default())
        w1.writeAll(v).unwrap()
        val c = w1.finish().unwrap()
        check(a == b && b == c)
    }

    @kotlin.test.Test
    public fun resetReader() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        var (a, b, c) = Triple(Vec.new(), Vec.new(), Vec.new())
        val r = DeflateEncoder.new((v).asSlice(), Compression.default())
        r.readToEnd(a).unwrap()
        r.reset((v).asSlice())
        r.readToEnd(b).unwrap()
        val r1 = DeflateEncoder.new((v).asSlice(), Compression.default())
        r1.readToEnd(c).unwrap()
        check(a == b && b == c)
    }

    @kotlin.test.Test
    public fun resetDecoder() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val w = DeflateEncoder.new(Vec.new(), Compression.default())
        w.writeAll(v).unwrap()
        val data = w.finish().unwrap()
        run {
            var (a, b, c) = Triple(Vec.new(), Vec.new(), Vec.new())
            val r = DeflateDecoder.new(data)
            r.readToEnd(a).unwrap()
            r.reset(data)
            r.readToEnd(b).unwrap()
            val r1 = DeflateDecoder.new(data)
            r1.readToEnd(c).unwrap()
            check(a == b && b == c && c == v)
        }
        run {
            val w1 = DeflateDecoder.new(Vec.new())
            w1.writeAll(data).unwrap()
            val a1 = w1.reset(Vec.new()).unwrap()
            w1.writeAll(data).unwrap()
            val b1 = w1.finish().unwrap()
            val w2 = DeflateDecoder.new(Vec.new())
            w2.writeAll(data).unwrap()
            val c1 = w2.finish().unwrap()
            check(a1 == b1 && b1 == c1 && c1 == v)
        }
    }

    @kotlin.test.Test
    public fun zeroLengthReadWithData() {
        val m = Vec.fromElem(3u.toUByte(), (128 * 1024 + 1).toInt())
        val c = DeflateEncoder.new((m).asSlice(), Compression.default())
        val result = Vec.new()
        c.readToEnd(result).unwrap()
        val d = DeflateDecoder.new((result).asSlice())
        val data = Vec.new()
        check(d.read(data).unwrap() == 0)
    }

    @kotlin.test.Test
    public fun qcReader() {
        fun test(v: Vec<UByte, Global>): Boolean {
            val r = DeflateDecoder.new(DeflateEncoder.new((v).asSlice(), Compression.default()))
            val v2 = Vec.new()
            r.readToEnd(v2).unwrap()
            return v == v2
        }
        quickcheck(((::test as Any?) as FnCallback1))
    }

    @kotlin.test.Test
    public fun qcWriter() {
        fun test(v: Vec<UByte, Global>): Boolean {
            val w = DeflateEncoder.new(DeflateDecoder.new(Vec.new()), Compression.default())
            w.writeAll(v).unwrap()
            return v == w.finish().unwrap().finish().unwrap()
        }
        quickcheck(((::test as Any?) as FnCallback1))
    }
}
