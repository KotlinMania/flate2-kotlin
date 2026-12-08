// port-lint: source zio.rs
package io.github.kotlinmania.flate2.zio

import io.github.kotlinmania.flate2.mem.Compress
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.Decompress
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.mem.Status
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.ops.range.Bound
import io.github.kotlinmania.rustlang.core.ops.range.RangeBounds
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.std.io.prelude.*

public open class Writer<W : Write<W>, D : Ops<Error, Flush>, Error, Flush> internal constructor(
    public var obj: W?,
    public var data: D,
    bufCtorArg: Vec<UByte, Global>,
) : Write<Writer<W, D, Error, Flush>>, AutoCloseable {
    public var buf: Vec<UByte, Global> = bufCtorArg
        internal set

    override fun close() {
        this.drop()
    }

    public open fun finish(finishFlushFn: () -> Flush): Result<Unit, Error> {
        while (true) {
            when (val tryResult = this.dump()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            val before = this.data.totalOut()
            when (val tryResult = this.data.runVec(listOf(), this.buf, finishFlushFn()).mapErr(Into::into)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            if (before == this.data.totalOut()) {
                return Result.Ok<Unit, Error>(Unit)
            }
        }
    }

    public open fun replace(w: W): W {
        this.buf.truncate(0)
        return io.github.kotlinmania.rustlang.core.mem.replace(this.getMut(), w)
    }

    public open fun getRef(): W = this.obj!!

    public open fun getMut(): W = this.obj!!

    // Note that this should only be called if the outer object is just about
    // to be consumed!
    //
    // (e.g. an implementation of `intoInner`)
    public open fun takeInner(): W = (this.obj.also { this.obj = null })!!

    public open fun isPresent(): Boolean = this.obj != null

    // Returns total written bytes and status of underlying codec
    public open fun writeWithStatus(buf: List<UByte>, newErrorFn: (ErrorKind, String) -> Any?, noneFlushFn: () -> Flush): Result<Pair<Int, Status>, Error> {
        // miniz isn't guaranteed to actually write any of the buffer provided,
        // it may be in a flushing mode where it's just giving us data before
        // we're actually giving it any data. We don't want to spuriously return
        // `Ok(0)` when possible as it will cause calls to writeAll() to fail.
        // As a result we execute this in a loop to ensure that we try our
        // darndest to write the data.
        while (true) {
            when (val tryResult = this.dump()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Int, Status>, Error>(tryResult.errValue()) }
            val beforeIn = this.data.totalIn()
            val ret = this.data.runVec(buf, this.buf, D.Flush.none())
            val written = (this.data.totalIn() - beforeIn).toInt()
            val isStreamEnd =
                when {
                    ret is Result.Ok && ret.okValue() == Status.StreamEnd -> true
                    else -> false
                }
            if (!buf.isEmpty() && written == 0 && ret.isOk() && !isStreamEnd) {
                continue
            }
            return when (ret) { is Result.Ok -> {
                val st = ret.okValue()
                when (st) {
                    Status.Ok, Status.BufError, Status.StreamEnd -> Result.Ok<Pair<Int, Status>, Error>(Pair(written, st))
                }
            }; is Result.Err -> {
                Result.Err<Pair<Int, Status>, Error>(Error.new(ErrorKind.InvalidInput, "corrupt deflate stream"))
            } }
        }
    }

    public open fun dump(): Result<Unit, Error> {
        // Note: should manage this buffer not with `drain` but probably more of
        // a deque-like strategy.
        while (!this.buf.isEmpty()) {
            val n = when (val tryResult = this.obj!!.write(this.buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            if (n == 0) {
                return Result.Err<Unit, Error>(Error.from(ErrorKind.WriteZero))
            }
            this.buf.drain(run { val rEnd: Int = n; object : RangeBounds<Int> { override fun startBound(): Bound<Int> = Bound.Unbounded(); override fun endBound(): Bound<Int> = Bound.Excluded(rEnd) } })
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public override fun write(buf: List<UByte>, newErrorFn: (ErrorKind, String) -> Any?, noneFlushFn: () -> Flush): Result<Int, Error> = this.writeWithStatus(buf, newErrorFn, noneFlushFn).map({ res -> res.first })

    public override fun flush(noneFlushFn: () -> Flush, syncFlushFn: () -> Flush): Result<Unit, Error> {
        when (val tryResult = this.data.runVec(listOf(), this.buf, syncFlushFn()).mapErr(Into::into)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        // Unfortunately miniz doesn't actually tell us when we're done with
        // pulling out all the data from the internal stream. To remedy this we
        // have to continually ask the stream for more memory until it doesn't
        // give us a chunk of memory the same size as our own internal buffer,
        // at which point we assume it's reached the end.
        while (true) {
            when (val tryResult = this.dump()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            val before = this.data.totalOut()
            when (val tryResult = this.data.runVec(listOf(), this.buf, noneFlushFn()).mapErr(Into::into)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            if (before == this.data.totalOut()) {
                break
            }
        }
        return this.obj!!.flush()
    }

    public open fun drop(finishFlushFn: () -> Flush) {
        if (this.obj != null) {
            this.finish(finishFlushFn)
        }
    }

    public companion object {
        public operator fun <W : Write<W>, D : Ops<Error, Flush>, Error, Flush> invoke(
            obj: W?,
            data: D,
            buf: Vec<UByte, Global>,
        ): Writer<W, D, Error, Flush> = Writer<W, D, Error, Flush>(
            obj = obj,
            data = data,
            bufCtorArg = buf,
        )

        public fun <Error, Flush, W : Write<W>, D : Ops<Error, Flush>> new(w: W, d: D): Writer<W, D, Error, Flush> = Writer(obj = w, data = d, buf = Vec.withCapacity((32 * 1024).toInt()))
    }
}

public interface Ops<out Error, Flush> {
    public fun totalIn(): ULong

    public fun totalOut(): ULong

    public fun run(input: List<UByte>, output: MutableList<UByte>, flush: Flush): Result<Status, Error>

    public fun runVec(input: List<UByte>, output: Vec<UByte, Global>, flush: Flush): Result<Status, Error>
}

public fun Compress.totalInOps(): ULong = this.totalIn()

public fun Compress.totalOutOps(): ULong = this.totalOut()

public fun Compress.run(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError> = this.compress(input, output, flush)

public fun Compress.runVec(input: List<UByte>, output: Vec<UByte, Global>, flush: FlushCompress): Result<Status, CompressError> = this.compressVec(input, output, flush)

public fun Decompress.totalInOps(): ULong = this.totalIn()

public fun Decompress.totalOutOps(): ULong = this.totalOut()

public fun Decompress.run(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError> = this.decompress(input, output, flush)

public fun Decompress.runVec(input: List<UByte>, output: Vec<UByte, Global>, flush: FlushDecompress): Result<Status, DecompressError> = this.decompressVec(input, output, flush)

public interface Flush<T> {
    public fun none(): T

    public fun sync(): T

    public fun finish(): T
}

public fun flushNoneFlushCompress(): FlushCompress = FlushCompress.None

public fun flushSyncFlushCompress(): FlushCompress = FlushCompress.Sync

public fun flushFinishFlushCompress(): FlushCompress = FlushCompress.Finish

public fun flushNoneFlushDecompress(): FlushDecompress = FlushDecompress.None

public fun flushSyncFlushDecompress(): FlushDecompress = FlushDecompress.Sync

public fun flushFinishFlushDecompress(): FlushDecompress = FlushDecompress.Finish

public fun <Error, Flush, R, D> read(obj: R, data: D, dst: MutableList<UByte>, newErrorFn: (ErrorKind, String) -> Any?, finishFlushFn: () -> Flush, noneFlushFn: () -> Flush): Result<Int, Error> where R : BufRead, D : Ops<Error, Flush> {
    while (true) {
        val read: Int
        val consumed: Int
        val ret: Result<Status, Error>
        val eof: Any?
        run {
            val input = when (val tryResult = obj.fillBuf()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
            eof = input.isEmpty()
            val beforeOut = data.totalOut()
            val beforeIn = data.totalIn()
            val flush =
                if (eof) {
                    D.Flush.finish()
                } else {
                    D.Flush.none()
                }
            ret = data.run(input, dst, flush)
            read = (data.totalOut() - beforeOut).toInt()
            consumed = (data.totalIn() - beforeIn).toInt()
        }
        obj.consume(consumed)
        when {
            // If we haven't ready any data and we haven't hit EOF yet,
            // then we need to keep asking for more data because if we
            // return that 0 bytes of data have been read then it will
            // be interpreted as EOF.
            (ret is Result.Ok && (ret.okValue() == Status.Ok || ret.okValue() == Status.BufError)) && read == 0 && !eof && !dst.isEmpty() -> { continue }
            ret is Result.Ok && (ret.okValue() == Status.Ok || ret.okValue() == Status.BufError || ret.okValue() == Status.StreamEnd) -> { return Result.Ok<Int, Error>(read) }
            ret is Result.Err -> {
                return Result.Err<Int, Error>(Error.new(ErrorKind.InvalidInput, "corrupt deflate stream"))
            }
            else -> error("unreachable")
        }
    }
}
