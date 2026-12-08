// port-lint: source ffi/miniz_oxide.rs
package io.github.kotlinmania.flate2.ffi.minizoxide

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
import io.github.kotlinmania.flate2.minizoxide.deflate.core.CompressorOxide
import io.github.kotlinmania.flate2.minizoxide.inflate.stream.InflateState
import io.github.kotlinmania.minizoxide.*
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result

// Implementation for `minizOxide` rust backend.

public val MZ_NO_FLUSH: Int = MZFlush.None.value.toInt()

public val MZ_PARTIAL_FLUSH: Int = MZFlush.Partial.value.toInt()

public val MZ_SYNC_FLUSH: Int = MZFlush.Sync.value.toInt()

public val MZ_FULL_FLUSH: Int = MZFlush.Full.value.toInt()

public val MZ_FINISH: Int = MZFlush.Finish.value.toInt()

// minizOxide doesn't provide any error messages (yet?)
public open class ErrorMessage {
    public open fun clone(): ErrorMessage = ErrorMessage()

    public open fun get(): String? = null

    public companion object {
        public fun default(): ErrorMessage = ErrorMessage()
    }
}

internal fun formatFromBool(zlibHeader: Boolean): DataFormat =
    if (zlibHeader) {
        DataFormat.Zlib
    } else {
        DataFormat.Raw
    }

public open class Inflate(
    public var inner: InflateState,
    internal var totalIn: ULong,
    internal var totalOut: ULong,
) : InflateBackend<Inflate>, Backend {
    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("miniz_oxide inflate internal state. total_in: ${this.totalIn}, total_out: ${this.totalOut}"); Result.Ok<Unit, Error>(Unit) }

    public override fun make(zlibHeader: Boolean, windowBits: UByte): Inflate = Companion.make(zlibHeader, windowBits)

    public override fun decompress(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError> {
        val mzFlush = flush.into()
        val res = Inflate.stream.inflate(this.inner, input, output, mzFlush)
        this.totalIn += res.bytesConsumed.toULong()
        this.totalOut += res.bytesWritten.toULong()
        return run {
            val matchVal = res.status
            when (matchVal) { is Result.Ok -> {
                val status = matchVal.okValue()
                when (status) {
                    MZStatus.Ok -> Result.Ok<Status, DecompressError>(Status.Ok)
                    MZStatus.StreamEnd -> Result.Ok<Status, DecompressError>(Status.StreamEnd)
                    MZStatus.NeedDict -> {
                        decompressNeedDict(this.inner.decompressor().adler32().unwrapOr(0))
                    }
                }
            }; is Result.Err -> {
                val status1 = matchVal.errValue()
                when (status1) {
                    MZError.Buf -> Result.Ok<Status, DecompressError>(Status.BufError)
                    else -> decompressFailed(ErrorMessage())
                }
            } }
        }
    }

    public override fun reset(zlibHeader: Boolean) {
        this.inner.reset(formatFromBool(zlibHeader))
        this.totalIn = 0uL
        this.totalOut = 0uL
    }

    public override fun totalIn(): ULong = this.totalIn

    public override fun totalOut(): ULong = this.totalOut

    public companion object {
        public fun make(zlibHeader: Boolean, windowBits: UByte): Inflate {
            val format = formatFromBool(zlibHeader)
            return Inflate(inner = InflateState.newBoxed(format), totalIn = 0uL, totalOut = 0uL)
        }
    }
}

public fun fromMZFlush(value: FlushDecompress): MZFlush =
    when (value) {
        FlushDecompress.None -> MZFlush.None
        FlushDecompress.Sync -> MZFlush.Sync
        FlushDecompress.Finish -> MZFlush.Finish
    }

public open class Deflate(
    public var inner: CompressorOxide,
    internal var totalIn: ULong,
    internal var totalOut: ULong,
) : DeflateBackend<Deflate>, Backend {
    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("miniz_oxide deflate internal state. total_in: ${this.totalIn}, total_out: ${this.totalOut}"); Result.Ok<Unit, Error>(Unit) }

    public override fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate = Companion.make(level, zlibHeader, windowBits)

    public override fun compress(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError> {
        val mzFlush = flush.into()
        val res = Deflate.stream.deflate(this.inner, input, output, mzFlush)
        this.totalIn += res.bytesConsumed.toULong()
        this.totalOut += res.bytesWritten.toULong()
        return run {
            val matchVal = res.status
            when (matchVal) { is Result.Ok -> {
                val status = matchVal.okValue()
                when (status) {
                    MZStatus.Ok -> Result.Ok<Status, CompressError>(Status.Ok)
                    MZStatus.StreamEnd -> Result.Ok<Status, CompressError>(Status.StreamEnd)
                    MZStatus.NeedDict -> compressFailed(ErrorMessage())
                }
            }; is Result.Err -> {
                val status1 = matchVal.errValue()
                when (status1) {
                    MZError.Buf -> Result.Ok<Status, CompressError>(Status.BufError)
                    else -> compressFailed(ErrorMessage())
                }
            } }
        }
    }

    public override fun reset() {
        this.totalIn = 0uL
        this.totalOut = 0uL
        this.inner.reset()
    }

    public override fun totalIn(): ULong = this.totalIn

    public override fun totalOut(): ULong = this.totalOut

    public companion object {
        public fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate {
            // Check in case the integer value changes at some point. Unlike the other zlib
            // implementations, minizOxide actually has a compression level 10.
            check(level.level() <= 10u)
            var inner: CompressorOxide = Box.default()
            val format = formatFromBool(zlibHeader)
            inner.setFormatAndLevel(format, level.level().tryInto().unwrapOr(1))
            return Deflate(inner = inner, totalIn = 0uL, totalOut = 0uL)
        }
    }
}

public fun fromMZFlush(value: FlushCompress): MZFlush =
    when (value) {
        FlushCompress.None -> MZFlush.None
        FlushCompress.Partial, FlushCompress.Sync -> MZFlush.Sync
        FlushCompress.Full -> MZFlush.Full
        FlushCompress.Finish -> MZFlush.Finish
    }
