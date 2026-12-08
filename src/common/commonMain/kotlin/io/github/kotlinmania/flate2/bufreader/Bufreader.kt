// port-lint: source bufreader.rs
package io.github.kotlinmania.flate2.bufreader

import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.io.prelude.*

public open class BufReader<R>(
    public var inner: R,
    public var buf: List<UByte>,
    public var pos: Int,
    public var cap: Int,
) {
    public open fun fmt(fmt: StringBuilder): Result<Unit, Error> = run { DebugStruct(fmt, "BufReader").field("reader", this.inner).field("buffer", "${this.cap - this.pos}/${this.buf.size}").finish(); Result.Ok<Unit, Error>(Unit) }

    public open fun getRef(): R = this.inner

    public open fun getMut(): kotlin.reflect.KMutableProperty0<R> {
        return this::inner
    }

    public open fun intoInner(): R = this.inner

    public open fun reset(inner: R): R {
        this.pos = 0
        this.cap = 0
        return (this.inner).also { this.inner = inner }
    }

    public companion object {
        public fun <R : Read<R>> new(inner: R): BufReader<R> = BufReader.withBuf(Vec.fromElem(0, (32 * 1024).toInt()), inner)

        public fun <R : Read<R>> withBuf(buf: Vec<UByte, Global>, inner: R): BufReader<R> = BufReader(inner = inner, buf = buf.intoBoxedSlice(), pos = 0, cap = 0)
    }
}

public fun <R : Read<R>> BufReader<R>.read(buf: MutableList<UByte>): Result<Int, io.github.kotlinmania.rustlang.core.io.error.Error> {
    // If we don't have any buffered data and we're doing a massive read
    // (larger than our internal buffer), bypass our internal buffer
    // entirely.
    if (this.pos == this.cap && buf.size >= this.buf.size) {
        return this.inner.read(buf)
    }
    val nread = run {
        val rem = when (val tryResult = this.fillBuf()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
        when (val tryResult = rem.read(buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
    }
    this.consume(nread)
    return Result.Ok<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(nread)
}

public fun <R : Read<R>> BufReader<R>.fillBuf(): Result<List<UByte>, io.github.kotlinmania.rustlang.core.io.error.Error> {
    // If we've reached the end of our internal buffer then we need to fetch
    // some more data from the underlying reader.
    if (this.pos == this.cap) {
        this.cap = when (val tryResult = this.inner.read(this.buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<List<UByte>, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
        this.pos = 0
    }
    return Result.Ok<List<UByte>, io.github.kotlinmania.rustlang.core.io.error.Error>(((this.buf).subList(this.pos, this.cap)))
}

public fun <R : Read<R>> BufReader<R>.consume(amt: Int) {
    this.pos = min(this.pos + amt, this.cap)
}
