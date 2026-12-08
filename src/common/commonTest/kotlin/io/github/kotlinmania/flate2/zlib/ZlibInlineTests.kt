package io.github.kotlinmania.flate2.zlib

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.randomBytes
import io.github.kotlinmania.flate2.zlib.read.ZlibDecoder
import io.github.kotlinmania.flate2.zlib.write.ZlibEncoder
import io.github.kotlinmania.quickcheck.quickcheck
import io.github.kotlinmania.rand.rng.Rng
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

public fun interface FnCallback {
    public operator fun invoke(arg0: Any?): Any?
}

public fun interface FnCallback1 {
    public operator fun invoke(arg0: Vec<UByte, Global>): Boolean
}

public class ZlibInlineTests {
    @kotlin.test.Test
    public fun roundtrip() {
        val real = Vec.new()
        val w = ZlibEncoder.new(Vec.new(), Compression.default())
        val v = Vec.from(randomBytes().take(1024).toList())
        for (unused in 0 until 200) {
            val toWrite = ((v).asSlice().subList(0, Rng().randomRange(0 until v.len())))
            real.extend(toWrite.iter().copied())
            w.writeAll(toWrite).unwrap()
        }
        val result = w.finish().unwrap()
        val r = ZlibDecoder.new(result)
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == real)
    }

    @kotlin.test.Test
    public fun dropWrites() {
        val data = Vec.new()
        ZlibEncoder.new(data, Compression.default()).writeAll("foo".encodeToByteArray()).unwrap()
        val r = ZlibDecoder.new((data).asSlice())
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == "foo".encodeToByteArray())
    }

    @kotlin.test.Test
    public fun totalIn() {
        val real = Vec.new()
        val w = ZlibEncoder.new(Vec.new(), Compression.default())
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
        val r = ZlibDecoder.new(result)
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == real)
        check(r.totalIn() == resultLen.toULong())
    }

    @kotlin.test.Test
    public fun roundtrip2() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val r = ZlibDecoder.new(io.github.kotlinmania.flate2.zlib.read.ZlibEncoder.new((v).asSlice(), Compression.default()))
        val ret = Vec.new()
        r.readToEnd(ret).unwrap()
        check(ret == v)
    }

    @kotlin.test.Test
    public fun roundtrip3() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val w = ZlibEncoder.new(io.github.kotlinmania.flate2.zlib.write.ZlibDecoder.new(Vec.new()), Compression.default())
        w.writeAll(v).unwrap()
        val w1 = w.finish().unwrap().finish().unwrap()
        check(w1 == v)
    }

    @kotlin.test.Test
    public fun resetDecoder() {
        val v = Vec.from(randomBytes().take(1024 * 1024).toList())
        val w = ZlibEncoder.new(Vec.new(), Compression.default())
        w.writeAll(v).unwrap()
        val data = w.finish().unwrap()
        run {
            var (a, b, c) = Triple(Vec.new(), Vec.new(), Vec.new())
            val r = ZlibDecoder.new(data)
            r.readToEnd(a).unwrap()
            r.reset(data)
            r.readToEnd(b).unwrap()
            val r1 = ZlibDecoder.new(data)
            r1.readToEnd(c).unwrap()
            check(a == b && b == c && c == v)
        }
        run {
            val w1 = io.github.kotlinmania.flate2.zlib.write.ZlibDecoder.new(Vec.new())
            w1.writeAll(data).unwrap()
            val a1 = w1.reset(Vec.new()).unwrap()
            w1.writeAll(data).unwrap()
            val b1 = w1.finish().unwrap()
            val w2 = io.github.kotlinmania.flate2.zlib.write.ZlibDecoder.new(Vec.new())
            w2.writeAll(data).unwrap()
            val c1 = w2.finish().unwrap()
            check(a1 == b1 && b1 == c1 && c1 == v)
        }
    }

    @kotlin.test.Test
    public fun badInput() {
        // regress tests: previously caused a panic on drop
        val out: Vec<UByte, Global> = Vec.new()
        val data: Vec<UByte, Global> = Vec.from((0 until 255).cycle().take(1024).toList())
        val w = io.github.kotlinmania.flate2.zlib.write.ZlibDecoder.new(out)
        run {
            val matchVal = w.writeAll((data).asSlice())
            when (matchVal) { is Result.Ok -> {
                error("Expected an error to be returned!")
            }; is Result.Err -> {
                val e = matchVal.errValue()
                check(e.kind() == ErrorKind.InvalidInput)
            } }
        }
    }

    @kotlin.test.Test
    public fun qcReader() {
        fun test(v: Vec<UByte, Global>): Boolean {
            val r = ZlibDecoder.new(io.github.kotlinmania.flate2.zlib.read.ZlibEncoder.new((v).asSlice(), Compression.default()))
            val v2 = Vec.new()
            r.readToEnd(v2).unwrap()
            return v == v2
        }
        quickcheck(((::test as Any?) as FnCallback1))
    }

    @kotlin.test.Test
    public fun qcWriter() {
        fun test(v: Vec<UByte, Global>): Boolean {
            val w = ZlibEncoder.new(io.github.kotlinmania.flate2.zlib.write.ZlibDecoder.new(Vec.new()), Compression.default())
            w.writeAll(v).unwrap()
            return v == w.finish().unwrap().finish().unwrap()
        }
        quickcheck(((::test as Any?) as FnCallback1))
    }
}
