// port-lint: source ffi/zlib_rs.rs
package io.github.kotlinmania.flate2.ffi.zlibrs

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.ffi.Backend
import io.github.kotlinmania.flate2.ffi.DeflateBackend
import io.github.kotlinmania.flate2.ffi.InflateBackend
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.mem.Status
import io.github.kotlinmania.flate2.mem.compressFailed
import io.github.kotlinmania.flate2.mem.decompressFailed
import io.github.kotlinmania.flate2.mem.decompressNeedDict
import io.github.kotlinmania.flate2.zlibrs.DeflateFlush
import io.github.kotlinmania.flate2.zlibrs.InflateError
import io.github.kotlinmania.flate2.zlibrs.InflateFlush
import io.github.kotlinmania.rustlang.core.ffi.primitives.CInt
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result

// Implementation for `zlibRs` rust backend.
//
// Every backend must provide two types:
//
// - `Deflate` for compression, implements the `Backend` and `DeflateBackend` trait
// - `Inflate` for decompression, implements the `Backend` and `InflateBackend` trait
//
// Additionally the backend provides a number of constants, and a `ErrorMessage` type.
//
// ## Allocation
//
// The (de)compression state is not boxed. The C implementations require that the zStream is
// pinned in memory (has a fixed address), because their zStream is self-referential. The most
// convenient way in rust to guarantee a stable address is to `Holder` the data, but it does add an
// additional allocation.
//
// With zlibRs the state is not self-referential and hence no boxing is needed. The `new` methods
// internally do allocate space for the (de)compression state.

public val MZ_NO_FLUSH: Int = DeflateFlush.NoFlush.value.toInt()

public val MZ_PARTIAL_FLUSH: Int = DeflateFlush.PartialFlush.value.toInt()

public val MZ_SYNC_FLUSH: Int = DeflateFlush.SyncFlush.value.toInt()

public val MZ_FULL_FLUSH: Int = DeflateFlush.FullFlush.value.toInt()

public val MZ_FINISH: Int = DeflateFlush.Finish.value.toInt()

public val MZ_DEFAULT_WINDOW_BITS: CInt = 15

public fun fromStatus(value: Status): Status =
    when (value) {
        Status.Ok -> Status.Ok
        Status.BufError -> Status.BufError
        Status.StreamEnd -> Status.StreamEnd
    }

public open class ErrorMessage(
    public var value: String?,
) {
    public var field0: String?
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): ErrorMessage = ErrorMessage(value)

    public open fun get(): String? = this.value

    public companion object {
        public fun default(): ErrorMessage = ErrorMessage(null)
    }
}

public open class Inflate(
    public var inner: Inflate,
    // NOTE: these counts do not count the dictionary.
    internal var totalIn: ULong,
    internal var totalOut: ULong,
) : InflateBackend<Inflate>, Backend {
    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("zlib_rs inflate internal state. total_in: ${this.totalIn()}, total_out: ${this.totalOut()}"); Result.Ok<Unit, Error>(Unit) }

    public override fun make(zlibHeader: Boolean, windowBits: UByte): Inflate = Companion.make(zlibHeader, windowBits)

    public override fun decompress(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError> {
        val flush1 =
            when (flush) {
                FlushDecompress.None -> InflateFlush.NoFlush
                FlushDecompress.Sync -> InflateFlush.SyncFlush
                FlushDecompress.Finish -> InflateFlush.Finish
            }
        val totalInStart = this.inner.totalIn()
        val totalOutStart = this.inner.totalOut()
        val result = this.inner.decompress(input, output, flush1)
        this.totalIn += this.inner.totalIn() - totalInStart
        this.totalOut += this.inner.totalOut() - totalOutStart
        return when {
            result is Result.Ok -> {
                val status = result.okValue()
                Result.Ok<Status, DecompressError>(status)
            }
            result is Result.Err && result.errValue() is InflateError.NeedDict -> {
                val errValueVal = result.errValue()
                val dictId = (errValueVal as InflateError.NeedDict).dictId
                decompressNeedDict(dictId)
            }
            result is Result.Err -> this.decompressError()
            else -> error("unreachable")
        }
    }

    public override fun reset(zlibHeader: Boolean) {
        this.totalIn = 0uL
        this.totalOut = 0uL
        this.inner.reset(zlibHeader)
    }

    public override fun totalIn(): ULong = this.totalIn

    public override fun totalOut(): ULong = this.totalOut

    public open fun <T> decompressError(): Result<T, DecompressError> = decompressFailed(ErrorMessage(this.inner.errorMessage()))

    public open fun setDictionary(dictionary: List<UByte>): Result<UInt, DecompressError> =
        run {
            val matchVal = this.inner.setDictionary(dictionary)
            when (matchVal) { is Result.Ok -> {
                val v = matchVal.okValue()
                Result.Ok<UInt, DecompressError>(v)
            }; is Result.Err -> {
                this.decompressError()
            } }
        }

    public companion object {
        public fun make(zlibHeader: Boolean, windowBits: UByte): Inflate = Inflate(inner = Inflate.new(zlibHeader, windowBits), totalIn = 0uL, totalOut = 0uL)
    }
}

public fun fromDeflateFlush(value: FlushDecompress): DeflateFlush =
    when (value) {
        FlushDecompress.None -> DeflateFlush.NoFlush
        FlushDecompress.Sync -> DeflateFlush.SyncFlush
        FlushDecompress.Finish -> DeflateFlush.Finish
    }

public open class Deflate(
    public var inner: Deflate,
    // NOTE: these counts do not count the dictionary.
    internal var totalIn: ULong,
    internal var totalOut: ULong,
) : DeflateBackend<Deflate>, Backend {
    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("zlib_rs deflate internal state. total_in: ${this.totalIn()}, total_out: ${this.totalOut()}"); Result.Ok<Unit, Error>(Unit) }

    public override fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate = Companion.make(level, zlibHeader, windowBits)

    public override fun compress(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError> {
        val flush1 =
            when (flush) {
                FlushCompress.None -> DeflateFlush.NoFlush
                FlushCompress.Partial -> DeflateFlush.PartialFlush
                FlushCompress.Sync -> DeflateFlush.SyncFlush
                FlushCompress.Full -> DeflateFlush.FullFlush
                FlushCompress.Finish -> DeflateFlush.Finish
            }
        val totalInStart = this.inner.totalIn()
        val totalOutStart = this.inner.totalOut()
        val result = this.inner.compress(input, output, flush1)
        this.totalIn += this.inner.totalIn() - totalInStart
        this.totalOut += this.inner.totalOut() - totalOutStart
        return when (result) { is Result.Ok -> {
            val status = result.okValue()
            Result.Ok<Status, CompressError>(status)
        }; is Result.Err -> {
            this.compressError()
        } }
    }

    public override fun reset() {
        this.totalIn = 0uL
        this.totalOut = 0uL
        this.inner.reset()
    }

    public override fun totalIn(): ULong = this.totalIn

    public override fun totalOut(): ULong = this.totalOut

    public open fun <T> compressError(): Result<T, CompressError> = compressFailed(ErrorMessage(this.inner.errorMessage()))

    public open fun setDictionary(dictionary: List<UByte>): Result<UInt, CompressError> =
        run {
            val matchVal = this.inner.setDictionary(dictionary)
            when (matchVal) { is Result.Ok -> {
                val v = matchVal.okValue()
                Result.Ok<UInt, CompressError>(v)
            }; is Result.Err -> {
                this.compressError()
            } }
        }

    public open fun setLevel(level: Compression): Result<Unit, CompressError> =
        run {
            val matchVal = this.inner.setLevel(level.level().toInt())
            when (matchVal) { is Result.Ok -> {
                val status = matchVal.okValue()
                when (status) {
                    Status.Ok -> Result.Ok<Unit, CompressError>(Unit)
                    Status.BufError -> compressFailed(ErrorMessage("insufficient space"))
                    Status.StreamEnd -> {
                        error("zlib-rs is known to never return the StreamEnd status")
                    }
                }
            }; is Result.Err -> {
                this.compressError()
            } }
        }

    public companion object {
        public fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate {
            // Check in case the integer value changes at some point.
            check(level.level() <= 9u)
            return Deflate(inner = Deflate.new(level.level().toInt(), zlibHeader, windowBits), totalIn = 0uL, totalOut = 0uL)
        }
    }
}
