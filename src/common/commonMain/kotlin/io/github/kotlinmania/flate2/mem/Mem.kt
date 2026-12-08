// port-lint: source mem.rs
package io.github.kotlinmania.flate2.mem

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.ffi.Deflate
import io.github.kotlinmania.flate2.ffi.ErrorMessage
import io.github.kotlinmania.flate2.ffi.Inflate
import io.github.kotlinmania.flate2.ffi.MZ_DEFAULT_WINDOW_BITS
import io.github.kotlinmania.flate2.ffi.MZ_FINISH
import io.github.kotlinmania.flate2.ffi.MZ_FULL_FLUSH
import io.github.kotlinmania.flate2.ffi.MZ_NO_FLUSH
import io.github.kotlinmania.flate2.ffi.MZ_PARTIAL_FLUSH
import io.github.kotlinmania.flate2.ffi.MZ_SYNC_FLUSH
import io.github.kotlinmania.flate2.zio.totalOut
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

/**
 * Raw in-memory compression stream for blocks of data.
 *
 * This type is the building block for the I/O streams in the rest of this
 * crate. It requires more management than the [Read]/[Write] API but is
 * maximally flexible in terms of accepting input from any source and being
 * able to produce output to any memory location.
 *
 * It is recommended to use the I/O stream adaptors over this type as they're
 * easier to use.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 */
public open class Compress(
    public var inner: Deflate,
) {
    /**
     * Returns the total number of input bytes which have been processed by
     * this compression object.
     */
    public open fun totalIn(): ULong = this.inner.totalIn()

    /**
     * Returns the total number of output bytes which have been produced by
     * this compression object.
     */
    public open fun totalOut(): ULong = this.inner.totalOut()

    /**
     * Quickly resets this compressor without having to reallocate anything.
     *
     * This is equivalent to dropping this object and then creating a new one.
     */
    public open fun reset() {
        this.inner.reset()
    }

    /**
     * Compresses the input data into the output, consuming only as much
     * input as needed and writing as much output as possible.
     *
     * The flush option can be any of the available `FlushCompress` parameters.
     *
     * To learn how much data was consumed or how much output was produced, use
     * the `totalIn` and `totalOut` functions before/after this is called.
     */
    public open fun compress(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError> = this.inner.compress(input, output, flush)

    /**
     * Similar to [Self.compress] but accepts uninitialized buffer.
     *
     * If you want to avoid the overhead of zero initializing the
     * buffer and you don't want to use a [Vec], then please use
     * this API.
     */
    public open fun compressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushCompress): Result<Status, CompressError> = this.inner.compressUninit(input, output, flush)

    /**
     * Compresses the input data into the extra space of the output, consuming
     * only as much input as needed and writing as much output as possible.
     *
     * This function has the same semantics as `compress`, except that the
     * length of `vec` is managed by this function. This will not reallocate
     * the vector provided or attempt to grow it, so space for the output must
     * be reserved in the output vector by the caller before calling this
     * function.
     */
    public open fun compressVec(input: List<UByte>, output: Vec<UByte, Global>, flush: FlushCompress): Result<Status, CompressError> {
        // SAFETY: bytesWritten is the number of bytes written into `out`
        return writeToSpareCapacityOfVec(output, { out ->
            val before = this.totalOut()
            val ret = this.compressUninit(input, out, flush)
            val bytesWritten = this.totalOut() - before
            Pair(bytesWritten.toInt(), ret)
        })
    }

    public companion object {
        /**
         * Creates a new object ready for compressing data that it's given.
         *
         * The `level` argument here indicates what level of compression is going
         * to be performed, and the `zlibHeader` argument indicates whether the
         * output data should have a zlib header or not.
         */
        public fun new(level: Compression, zlibHeader: Boolean): Compress = Compress(inner = Deflate.make(level, zlibHeader, MZ_DEFAULT_WINDOW_BITS.toUByte()))
    }
}

/**
 * Raw in-memory decompression stream for blocks of data.
 *
 * This type is the building block for the I/O streams in the rest of this
 * crate. It requires more management than the [Read]/[Write] API but is
 * maximally flexible in terms of accepting input from any source and being
 * able to produce output to any memory location.
 *
 * It is recommended to use the I/O stream adaptors over this type as they're
 * easier to use.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 */
public open class Decompress(
    public var inner: Inflate,
) {
    /**
     * Returns the total number of input bytes which have been processed by
     * this decompression object.
     */
    public open fun totalIn(): ULong = this.inner.totalIn()

    /**
     * Returns the total number of output bytes which have been produced by
     * this decompression object.
     */
    public open fun totalOut(): ULong = this.inner.totalOut()

    /**
     * Decompresses the input data into the output, consuming only as much
     * input as needed and writing as much output as possible.
     *
     * The flush option can be any of the available `FlushDecompress` parameters.
     *
     * If the first call passes `FlushDecompress.Finish` it is assumed that
     * the input and output buffers are both sized large enough to decompress
     * the entire stream in a single call.
     *
     * A flush value of `FlushDecompress.Finish` indicates that there are no
     * more source bytes available beside what's already in the input buffer,
     * and the output buffer is large enough to hold the rest of the
     * decompressed data.
     *
     * To learn how much data was consumed or how much output was produced, use
     * the `totalIn` and `totalOut` functions before/after this is called.
     *
     * # Errors
     *
     * If the input data to this instance of `Decompress` is not a valid
     * zlib/deflate stream then this function may return an instance of
     * `DecompressError` to indicate that the stream of input bytes is corrupted.
     */
    public open fun decompress(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError> = this.inner.decompress(input, output, flush)

    /**
     * Similar to [Self.decompress] but accepts uninitialized buffer
     *
     * If you want to avoid the overhead of zero initializing the
     * buffer and you don't want to use a [Vec], then please use
     * this API.
     */
    public open fun decompressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushDecompress): Result<Status, DecompressError> = this.inner.decompressUninit(input, output, flush)

    /**
     * Decompresses the input data into the extra space in the output vector
     * specified by `output`.
     *
     * This function has the same semantics as `decompress`, except that the
     * length of `vec` is managed by this function. This will not reallocate
     * the vector provided or attempt to grow it, so space for the output must
     * be reserved in the output vector by the caller before calling this
     * function.
     *
     * # Errors
     *
     * If the input data to this instance of `Decompress` is not a valid
     * zlib/deflate stream then this function may return an instance of
     * `DecompressError` to indicate that the stream of input bytes is corrupted.
     */
    public open fun decompressVec(input: List<UByte>, output: Vec<UByte, Global>, flush: FlushDecompress): Result<Status, DecompressError> {
        // SAFETY: bytesWritten is the number of bytes written into `out`
        return writeToSpareCapacityOfVec(output, { out ->
            val before = this.totalOut()
            val ret = this.decompressUninit(input, out, flush)
            val bytesWritten = this.totalOut() - before
            Pair(bytesWritten.toInt(), ret)
        })
    }

    /**
     * Performs the equivalent of replacing this decompression state with a
     * freshly allocated copy.
     *
     * This function may not allocate memory, though, and attempts to reuse any
     * previously existing resources.
     *
     * The argument provided here indicates whether the reset state will
     * attempt to decode a zlib header first or not.
     */
    public open fun reset(zlibHeader: Boolean) {
        this.inner.reset(zlibHeader)
    }

    public companion object {
        /**
         * Creates a new object ready for decompressing data that it's given.
         *
         * The `zlibHeader` argument indicates whether the input data is expected
         * to have a zlib header or not.
         */
        public fun new(zlibHeader: Boolean): Decompress = Decompress(inner = Inflate.make(zlibHeader, MZ_DEFAULT_WINDOW_BITS.toUByte()))
    }
}

/**
 * Values which indicate the form of flushing to be used when compressing
 * in-memory data.
 */
public sealed class FlushCompress(
    public val value: Int,
) {
    /**
     * A typical parameter for passing to compression/decompression functions,
     * this indicates that the underlying stream to decide how much data to
     * accumulate before producing output in order to maximize compression.
     */
    public data object None : FlushCompress(MZ_NO_FLUSH.toInt())
    /**
     * All pending output is flushed to the output buffer, but the output is
     * not aligned to a byte boundary.
     *
     * All input data so far will be available to the decompressor (as with
     * `Flush.Sync`). This completes the current deflate block and follows it
     * with an empty fixed codes block that is 10 bits long, and it assures
     * that enough bytes are output in order for the decompressor to finish the
     * block before the empty fixed code block.
     */
    public data object Partial : FlushCompress(MZ_PARTIAL_FLUSH.toInt())
    /**
     * All pending output is flushed to the output buffer and the output is
     * aligned on a byte boundary so that the decompressor can get all input
     * data available so far.
     *
     * Flushing may degrade compression for some compression algorithms and so
     * it should only be used when necessary. This will complete the current
     * deflate block and follow it with an empty stored block.
     */
    public data object Sync : FlushCompress(MZ_SYNC_FLUSH.toInt())
    /**
     * All output is flushed as with `Flush.Sync` and the compression state is
     * reset so decompression can restart from this point if previous
     * compressed data has been damaged or if random access is desired.
     *
     * Using this option too often can seriously degrade compression.
     */
    public data object Full : FlushCompress(MZ_FULL_FLUSH.toInt())
    /**
     * Pending input is processed and pending output is flushed.
     *
     * The return value may indicate that the stream is not yet done and more
     * data has yet to be processed.
     */
    public data object Finish : FlushCompress(MZ_FINISH.toInt())

    public fun rustEquals(other: FlushCompress): Boolean = this == other

    public fun toByte(): Byte = value.toByte()

    public fun toUByte(): UByte = value.toUByte()

    public fun toShort(): Short = value.toShort()

    public fun toUShort(): UShort = value.toUShort()

    public fun toInt(): Int = value

    public fun toUInt(): UInt = value.toUInt()

    public fun toLong(): Long = value.toLong()

    public fun toULong(): ULong = value.toULong()
}

/**
 * Values which indicate the form of flushing to be used when
 * decompressing in-memory data.
 */
public sealed class FlushDecompress(
    public val value: Int,
) {
    /**
     * A typical parameter for passing to compression/decompression functions,
     * this indicates that the underlying stream to decide how much data to
     * accumulate before producing output in order to maximize compression.
     */
    public data object None : FlushDecompress(MZ_NO_FLUSH.toInt())
    /**
     * All pending output is flushed to the output buffer and the output is
     * aligned on a byte boundary so that the decompressor can get all input
     * data available so far.
     *
     * Flushing may degrade compression for some compression algorithms and so
     * it should only be used when necessary. This will complete the current
     * deflate block and follow it with an empty stored block.
     */
    public data object Sync : FlushDecompress(MZ_SYNC_FLUSH.toInt())
    /**
     * Pending input is processed and pending output is flushed.
     *
     * The return value may indicate that the stream is not yet done and more
     * data has yet to be processed.
     */
    public data object Finish : FlushDecompress(MZ_FINISH.toInt())

    public fun rustEquals(other: FlushDecompress): Boolean = this == other

    public fun toByte(): Byte = value.toByte()

    public fun toUByte(): UByte = value.toUByte()

    public fun toShort(): Short = value.toShort()

    public fun toUShort(): UShort = value.toUShort()

    public fun toInt(): Int = value

    public fun toUInt(): UInt = value.toUInt()

    public fun toLong(): Long = value.toLong()

    public fun toULong(): ULong = value.toULong()
}

/**
 * The inner state for an error when decompressing
 */
public sealed class DecompressErrorInner {
    public data class General(public var msg: ErrorMessage) : DecompressErrorInner()
    public data class NeedsDictionary(public var value: UInt) : DecompressErrorInner()
}

/**
 * Error returned when a decompression object finds that the input stream of
 * bytes was not a valid input stream of bytes.
 */
public open class DecompressError(
    public var value: DecompressErrorInner,
) : Error {
    public var field0: DecompressErrorInner
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): DecompressError = DecompressError(value)

    /**
     * Indicates whether decompression failed due to requiring a dictionary.
     *
     * The resulting integer is the Adler-32 checksum of the dictionary
     * required.
     */
    public open fun needsDictionary(): UInt? =
        when (val matchVal = this.value) {
            is DecompressErrorInner.NeedsDictionary -> {
                val (adler) = matchVal
                adler
            }
            else -> null
        }

    /**
     * Retrieve the implementation's message about why the operation failed, if one exists.
     */
    public open fun message(): String? =
        when (val matchVal = this.value) {
            is DecompressErrorInner.General -> {
                val msg = matchVal.msg
                msg.get()
            }
            else -> null
        }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val msg1 =
            when (val matchVal = this.value) {
                is DecompressErrorInner.General -> {
                    val msg = matchVal.msg
                    msg.get()
                }
                is DecompressErrorInner.NeedsDictionary -> "requires a dictionary"
            }
        return when (msg1) {
            null -> run { f.append("deflate decompression error"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val msg2 = msg1
                run { f.append("deflate decompression error: $msg2"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }
    }

    public companion object
}

public fun <T> decompressFailed(msg: ErrorMessage): Result<T, DecompressError> = Result.Err<T, DecompressError>(DecompressError(DecompressErrorInner.General(msg = msg)))

public fun <T> decompressNeedDict(adler: UInt): Result<T, DecompressError> = Result.Err<T, DecompressError>(DecompressError(DecompressErrorInner.NeedsDictionary(adler)))

/**
 * Error returned when a compression object is used incorrectly or otherwise
 * generates an error.
 */
public open class CompressError(
    public var msg: ErrorMessage,
) : Error {
    public open fun clone(): CompressError = CompressError(msg)

    /**
     * Retrieve the implementation's message about why the operation failed, if one exists.
     */
    public open fun message(): String? = this.msg.get()

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.msg.get()) {
            null -> run { f.append("deflate compression error"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val msg = matchVal
                run { f.append("deflate compression error: $msg"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public companion object
}

public fun <T> compressFailed(msg: ErrorMessage): Result<T, CompressError> = Result.Err<T, CompressError>(CompressError(msg = msg))

/**
 * Possible status results of compressing some data or successfully
 * decompressing a block of data.
 */
public sealed class Status {
    /**
     * Indicates success.
     *
     * Means that more input may be needed but isn't available
     * and/or there's more output to be written but the output buffer is full.
     */
    public data object Ok : Status()
    /**
     * Indicates that forward progress is not possible due to input or output
     * buffers being empty.
     *
     * For compression it means the input buffer needs some more data or the
     * output buffer needs to be freed up before trying again.
     *
     * For decompression this means that more input is needed to continue or
     * the output buffer isn't large enough to contain the result. The function
     * can be called again after fixing both.
     */
    public data object BufError : Status()
    /**
     * Indicates that all input has been consumed and all output bytes have
     * been written. Decompression/compression should not be called again.
     *
     * For decompression with zlib streams the adler-32 of the decompressed
     * data has also been verified.
     */
    public data object StreamEnd : Status()

    public fun rustEquals(other: Status): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        Ok -> 0
        BufError -> 1
        StreamEnd -> 2
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()
}

public fun fromError(data: DecompressError): io.github.kotlinmania.rustlang.core.io.error.Error = io.github.kotlinmania.rustlang.core.io.error.Error.new(ErrorKind.Other, data)

public fun fromError(data: CompressError): io.github.kotlinmania.rustlang.core.io.error.Error = io.github.kotlinmania.rustlang.core.io.error.Error.new(ErrorKind.Other, data)

/**
 * Allows `writer` to write data into the spare capacity of the `output` vector.
 * This will not reallocate the vector provided or attempt to grow it, so space
 * for the `output` must be reserved by the caller before calling this
 * function.
 *
 * `writer` needs to return the number of bytes written (and can also return
 * another arbitrary return value).
 *
 * # Safety:
 *
 * The length returned by the `writer` must be equal to actual number of bytes written
 * to the uninitialized slice passed in and initialized.
 */
internal fun <T> writeToSpareCapacityOfVec(output: Vec<UByte, Global>, writer: (MutableList<MaybeUninit<UByte>>) -> Pair<Int, T>): T {
    val cap = output.capacity()
    val len = output.len()
    val (bytesWritten, ret) = writer(output.spareCapacityMut())
    output.setLen(cap.min(len + bytesWritten))
    // Sanitizes `bytesWritten`.
    return ret
}
