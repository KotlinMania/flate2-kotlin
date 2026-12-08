// port-lint: source zlib/write.rs
package io.github.kotlinmania.flate2.zlib.write

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.mem.Compress
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.Decompress
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.zio.Writer
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.std.io.prelude.*

/**
 * A ZLIB encoder, or compressor.
 *
 * This structure implements a [Write] interface and takes a stream of
 * uncompressed data, writing the compressed data to the wrapped writer.
 *
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.Compression
 * import flate2.write.ZlibEncoder
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Vec<u8> implements Write, assigning the compressed bytes of sample string
 * var e = ZlibEncoder.new(Vec.new(), Compression.default())
 * when (val tryResult = e.writeAll("Hello World".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val compressed = when (val tryResult = e.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * return Result.Ok(Unit)
 * ```
 */
public open class ZlibEncoder<W : Write<W>> internal constructor(
    innerCtorArg: Writer<W, Compress, CompressError, FlushCompress>,
) : Write<ZlibEncoder<W>> {
    public var inner: Writer<W, Compress, CompressError, FlushCompress> = innerCtorArg
        internal set

    /**
     * Acquires a reference to the underlying writer.
     */
    public open fun getRef(): W = this.inner.getRef()

    /**
     * Acquires a mutable reference to the underlying writer.
     *
     * Note that mutating the output/input state of the stream may corrupt this
     * object, so care must be taken when using this method.
     */
    public open fun getMut(): W = this.inner.getMut()

    /**
     * Resets the state of this encoder entirely, swapping out the output
     * stream for another.
     *
     * This function will finish encoding the current stream into the current
     * output stream before swapping out the two output streams.
     *
     * After the current stream has been finished, this will reset the internal
     * state of this encoder and replace the output stream with the one
     * provided, returning the previous output stream. Future data written to
     * this encoder will be the compressed into the stream `w` provided.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun reset(w: W): Result<W, Error> {
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        this.inner.data.reset()
        return Result.Ok<W, Error>(this.inner.replace(w))
    }

    /**
     * Attempt to finish this output stream, writing out final chunks of data.
     *
     * Note that this function can only be used once data has finished being
     * written to the output stream. After this function is called then further
     * calls to `write` may result in a panic.
     *
     * # Panics
     *
     * Attempts to write data to this stream may result in a panic after this
     * function is called.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun tryFinish(): Result<Unit, Error> = this.inner.finish()

    /**
     * Consumes this encoder, flushing the output stream.
     *
     * This will flush the underlying data stream, close off the compressed
     * stream and, if successful, return the contained writer.
     *
     * Note that this function may not be suitable to call in a situation where
     * the underlying stream is an asynchronous I/O stream. To finish a stream
     * the `tryFinish` (or `shutdown`) method should be used instead. To
     * re-acquire ownership of a stream it is safe to call this method after
     * `tryFinish` or `shutdown` has returned `Ok`.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun finish(): Result<W, Error> {
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        return Result.Ok<W, Error>(this.inner.takeInner())
    }

    /**
     * Consumes this encoder, flushing the output stream.
     *
     * This will flush the underlying data stream and then return the contained
     * writer if the flush succeeded.
     * The compressed stream will not be closed but only flushed. This
     * means that obtained byte array can by extended by another deflated
     * stream. To close the stream add the two bytes 0x3 and 0x0.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun flushFinish(): Result<W, Error> {
        when (val tryResult = this.inner.flush()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        return Result.Ok<W, Error>(this.inner.takeInner())
    }

    /**
     * Returns the number of bytes that have been written to this compressor.
     *
     * Note that not all bytes written to this object may be accounted for,
     * there may still be some active buffering.
     */
    public open fun totalIn(): ULong = this.inner.data.totalIn()

    /**
     * Returns the number of bytes that the compressor has produced.
     *
     * Note that not all bytes may have been written yet, some may still be
     * buffered.
     */
    public open fun totalOut(): ULong = this.inner.data.totalOut()

    public override fun write(buf: List<UByte>): Result<Int, Error> = this.inner.write(buf)

    public override fun flush(): Result<Unit, Error> = this.inner.flush()

    public companion object {
        public operator fun <W : Write<W>> invoke(
            inner: Writer<W, Compress, CompressError, FlushCompress>,
        ): ZlibEncoder<W> = ZlibEncoder<W>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new encoder which will write compressed data to the stream
         * given at the given compression level.
         *
         * When this encoder is dropped or unwrapped the final pieces of data will
         * be flushed.
         */
        public fun <W : Write<W>> new(w: W, level: Compression): ZlibEncoder<W> = ZlibEncoder(inner = Writer.new(w, Compress.new(level, true)))

        /**
         * Creates a new encoder which will write compressed data to the stream
         * `w` with the given `compression` settings.
         */
        public fun <W : Write<W>> newWithCompress(w: W, compression: Compress): ZlibEncoder<W> = ZlibEncoder(inner = Writer.new(w, compression))
    }
}

public fun <W> ZlibEncoder<W>.read(buf: MutableList<UByte>): Result<Int, Error> where W : Read<W>, W : Write<W> = this.getMut().read(buf)

/**
 * A ZLIB decoder, or decompressor.
 *
 * This structure implements a [Write] and will emit a stream of decompressed
 * data when fed a stream of compressed data.
 *
 * After decoding a single member of the ZLIB data this writer will return the number of bytes up
 * to the end of the ZLIB member and subsequent writes will return Ok(0) allowing the caller to
 * handle any data following the ZLIB member.
 *
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.write.ZlibDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Zlib Encoded vector of bytes and returns a string or error
 * // Here Vec<u8> implements Write
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var writer = Vec.new()
 *     var z = ZlibDecoder.new(writer)
 *     when (val tryResult = z.writeAll((bytes).asSlice())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     writer = when (val tryResult = z.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     val returnString = fromUtf8String(writer).expect("String parsing error")
 *     return Result.Ok<RustAllocString, Error>(returnString)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class ZlibDecoder<W : Write<W>> internal constructor(
    innerCtorArg: Writer<W, Decompress, DecompressError, FlushDecompress>,
) : Write<ZlibDecoder<W>> {
    public var inner: Writer<W, Decompress, DecompressError, FlushDecompress> = innerCtorArg
        internal set

    /**
     * Acquires a reference to the underlying writer.
     */
    public open fun getRef(): W = this.inner.getRef()

    /**
     * Acquires a mutable reference to the underlying writer.
     *
     * Note that mutating the output/input state of the stream may corrupt this
     * object, so care must be taken when using this method.
     */
    public open fun getMut(): W = this.inner.getMut()

    /**
     * Resets the state of this decoder entirely, swapping out the output
     * stream for another.
     *
     * This will reset the internal state of this decoder and replace the
     * output stream with the one provided, returning the previous output
     * stream. Future data written to this decoder will be decompressed into
     * the output stream `w`.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun reset(w: W): Result<W, Error> {
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        this.inner.data = Decompress.new(true)
        return Result.Ok<W, Error>(this.inner.replace(w))
    }

    /**
     * Attempt to finish this output stream, writing out final chunks of data.
     *
     * Note that this function can only be used once data has finished being
     * written to the output stream. After this function is called then further
     * calls to `write` may result in a panic.
     *
     * # Panics
     *
     * Attempts to write data to this stream may result in a panic after this
     * function is called.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun tryFinish(): Result<Unit, Error> = this.inner.finish()

    /**
     * Consumes this encoder, flushing the output stream.
     *
     * This will flush the underlying data stream and then return the contained
     * writer if the flush succeeded.
     *
     * Note that this function may not be suitable to call in a situation where
     * the underlying stream is an asynchronous I/O stream. To finish a stream
     * the `tryFinish` (or `shutdown`) method should be used instead. To
     * re-acquire ownership of a stream it is safe to call this method after
     * `tryFinish` or `shutdown` has returned `Ok`.
     *
     * # Errors
     *
     * This function will perform I/O to complete this stream, and any I/O
     * errors which occur will be returned from this function.
     */
    public open fun finish(): Result<W, Error> {
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        return Result.Ok<W, Error>(this.inner.takeInner())
    }

    /**
     * Returns the number of bytes that the decompressor has consumed for
     * decompression.
     *
     * Note that this will likely be smaller than the number of bytes
     * successfully written to this stream due to internal buffering.
     */
    public open fun totalIn(): ULong = this.inner.data.totalIn()

    /**
     * Returns the number of bytes that the decompressor has written to its
     * output stream.
     */
    public open fun totalOut(): ULong = this.inner.data.totalOut()

    public override fun write(buf: List<UByte>): Result<Int, Error> = this.inner.write(buf)

    public override fun flush(): Result<Unit, Error> = this.inner.flush()

    public companion object {
        public operator fun <W : Write<W>> invoke(
            inner: Writer<W, Decompress, DecompressError, FlushDecompress>,
        ): ZlibDecoder<W> = ZlibDecoder<W>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new decoder which will write uncompressed data to the stream.
         *
         * When this decoder is dropped or unwrapped the final pieces of data will
         * be flushed.
         */
        public fun <W : Write<W>> new(w: W): ZlibDecoder<W> = ZlibDecoder(inner = Writer.new(w, Decompress.new(true)))

        /**
         * Creates a new decoder which will write uncompressed data to the stream `w`
         * using the given `decompression` settings.
         *
         * When this decoder is dropped or unwrapped the final pieces of data will
         * be flushed.
         */
        public fun <W : Write<W>> newWithDecompress(w: W, decompression: Decompress): ZlibDecoder<W> = ZlibDecoder(inner = Writer.new(w, decompression))
    }
}

public fun <W> ZlibDecoder<W>.read(buf: MutableList<UByte>): Result<Int, Error> where W : Read<W>, W : Write<W> = this.inner.getMut().read(buf)
