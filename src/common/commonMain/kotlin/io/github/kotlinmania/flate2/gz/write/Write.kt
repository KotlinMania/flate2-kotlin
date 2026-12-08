// port-lint: source gz/write.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz.write

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.crc.Crc
import io.github.kotlinmania.flate2.crc.CrcWriter
import io.github.kotlinmania.flate2.gz.GzBuilder
import io.github.kotlinmania.flate2.gz.GzHeader
import io.github.kotlinmania.flate2.gz.GzHeaderParser
import io.github.kotlinmania.flate2.gz.corrupt
import io.github.kotlinmania.flate2.mem.Compress
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.Decompress
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.mem.Status
import io.github.kotlinmania.flate2.zio.Writer
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.ops.range.Bound
import io.github.kotlinmania.rustlang.core.ops.range.RangeBounds
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

/**
 * A gzip streaming encoder
 *
 * This structure exposes a [Write] interface that will emit compressed data
 * to the underlying writer `W`.
 *
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.Compression
 * import flate2.write.GzEncoder
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Vec<u8> implements Write to print the compressed bytes of sample string
 * var e = GzEncoder.new(Vec.new(), Compression.default())
 * e.writeAll("Hello World".encodeToByteArray()).unwrap()
 * println("${e.finish().unwrap()}")
 * ```
 */
public open class GzEncoder<W : Write<W>> internal constructor(
    innerCtorArg: Writer<W, Compress, CompressError, FlushCompress>,
    public var crc: Crc,
    public var crcBytesWritten: Int,
    headerCtorArg: Vec<UByte, Global>,
) : Write<GzEncoder<W>>, AutoCloseable {
    public var inner: Writer<W, Compress, CompressError, FlushCompress> = innerCtorArg
        internal set

    public var header: Vec<UByte, Global> = headerCtorArg
        internal set

    override fun close() {
        this.drop()
    }

    /**
     * Acquires a reference to the underlying writer.
     */
    public open fun getRef(): W = this.inner.getRef()

    /**
     * Acquires a mutable reference to the underlying writer.
     *
     * Note that mutation of the writer may result in surprising results if
     * this encoder is continued to be used.
     */
    public open fun getMut(): W = this.inner.getMut()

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
    public open fun tryFinish(): Result<Unit, Error> {
        when (val tryResult = this.writeHeader()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        while (this.crcBytesWritten < 8) {
            val (sum, amt) = Pair(this.crc.sum(), this.crc.amount())
            val buf = ubyteArrayOf(sum.toUByte(), (sum shr 8).toUByte(), (sum shr 16).toUByte(), (sum shr 24).toUByte(), amt.toUByte(), (amt shr 8).toUByte(), (amt shr 16).toUByte(), (amt shr 24).toUByte())
            val inner = this.inner.getMut()
            val n = when (val tryResult = inner.write(((buf).sliceArray(this.crcBytesWritten until buf.size)).asList())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            this.crcBytesWritten += n
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Finish encoding this stream, returning the underlying writer once the
     * encoding is done.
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
        when (val tryResult = this.tryFinish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        return Result.Ok<W, Error>(this.inner.takeInner())
    }

    public open fun writeHeader(): Result<Unit, Error> {
        while (!this.header.isEmpty()) {
            val n = when (val tryResult = this.inner.getMut().write(this.header)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            this.header.drain(run { val rEnd: Int = n; object : RangeBounds<Int> { override fun startBound(): Bound<Int> = Bound.Unbounded(); override fun endBound(): Bound<Int> = Bound.Excluded(rEnd) } })
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public override fun write(buf: List<UByte>): Result<Int, Error> {
        check(this.crcBytesWritten == 0)
        when (val tryResult = this.writeHeader()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
        val n = when (val tryResult = this.inner.write(buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
        this.crc.update(((buf).subList(0, n)))
        return Result.Ok<Int, Error>(n)
    }

    public override fun flush(): Result<Unit, Error> {
        check(this.crcBytesWritten == 0)
        when (val tryResult = this.writeHeader()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return this.inner.flush()
    }

    public open fun drop() {
        if (this.inner.isPresent()) {
            this.tryFinish()
        }
    }

    public companion object {
        public operator fun <W : Write<W>> invoke(
            inner: Writer<W, Compress, CompressError, FlushCompress>,
            crc: Crc,
            crcBytesWritten: Int,
            header: Vec<UByte, Global>,
        ): GzEncoder<W> = GzEncoder<W>(
            innerCtorArg = inner,
            crc = crc,
            crcBytesWritten = crcBytesWritten,
            headerCtorArg = header,
        )

        /**
         * Creates a new encoder which will use the given compression level.
         *
         * The encoder is not configured specially for the emitted header. For
         * header configuration, see the `GzBuilder` type.
         *
         * The data written to the returned encoder will be compressed and then
         * written to the stream `w`.
         */
        public fun <W : Write<W>> new(w: W, level: Compression): GzEncoder<W> = GzBuilder.new().write(w, level)
    }
}

public fun <W : Write<W>> gzEncoder(header: Vec<UByte, Global>, w: W, lvl: Compression): GzEncoder<W> = GzEncoder(inner = Writer.new(w, Compress.new(lvl, false)), crc = Crc.new(), header = header, crcBytesWritten = 0)

public fun <R> GzEncoder<R>.read(buf: MutableList<UByte>): Result<Int, Error> where R : Read<R>, R : Write<R> = this.getMut().read(buf)

/**
 * A decoder for a single member of a [gzip file].
 *
 * This structure exposes a [Write] interface, receiving compressed data and
 * writing uncompressed data to the underlying writer.
 *
 * After decoding a single member of the gzip data this writer will return the number of bytes up to
 * to the end of the gzip member and subsequent writes will return Ok(0) allowing the caller to
 * handle any data following the gzip member.
 *
 * To handle gzip files that may have multiple members, see [MultiGzDecoder]
 * or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.Compression
 * import flate2.write.GzDecoder
 * import flate2.write.GzEncoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.alloc.string.fromUtf8String
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a gzip encoded vector of bytes and returns a string or error
 * // Here Vec<u8> implements Write
 * fun decodeWriter(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var writer = Vec.new()
 *     var decoder = GzDecoder.new(writer)
 *     when (val tryResult = decoder.writeAll((bytes).asSlice())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     writer = when (val tryResult = decoder.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     val returnString = fromUtf8String(writer).expect("String parsing error")
 *     return Result.Ok<RustAllocString, Error>(returnString)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class GzDecoder<W : Write<W>> internal constructor(
    innerCtorArg: Writer<CrcWriter<W>, Decompress, DecompressError, FlushDecompress>,
    crcBytesCtorArg: Vec<UByte, Global>,
    public var headerParser: GzHeaderParser,
) : Write<GzDecoder<W>> {
    public var inner: Writer<CrcWriter<W>, Decompress, DecompressError, FlushDecompress> = innerCtorArg
        internal set

    public var crcBytes: Vec<UByte, Global> = crcBytesCtorArg
        internal set

    /**
     * Returns the header associated with this stream.
     */
    public open fun header(): GzHeader? = this.headerParser.header()

    /**
     * Acquires a reference to the underlying writer.
     */
    public open fun getRef(): W = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying writer.
     *
     * Note that mutating the output/input state of the stream may corrupt this
     * object, so care must be taken when using this method.
     */
    public open fun getMut(): W = this.inner.getMut().getMut()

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
     * This function will perform I/O to finish the stream, returning any
     * errors which happen.
     */
    public open fun tryFinish(): Result<Unit, Error> {
        when (val tryResult = this.finishAndCheckCrc()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Consumes this decoder, flushing the output stream.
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
        when (val tryResult = this.finishAndCheckCrc()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<W, Error>(tryResult.errValue()) }
        return Result.Ok<W, Error>(this.inner.takeInner().intoInner())
    }

    public open fun finishAndCheckCrc(): Result<Unit, Error> {
        when (val tryResult = this.inner.finish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (this.crcBytes.len() != 8) {
            return Result.Err<Unit, Error>(corrupt())
        }
        val crc = (this.crcBytes.get(0).toUInt()) or ((this.crcBytes.get(1).toUInt()) shl 8) or ((this.crcBytes.get(2).toUInt()) shl 16) or ((this.crcBytes.get(3).toUInt()) shl 24)
        val amt = (this.crcBytes.get(4).toUInt()) or ((this.crcBytes.get(5).toUInt()) shl 8) or ((this.crcBytes.get(6).toUInt()) shl 16) or ((this.crcBytes.get(7).toUInt()) shl 24)
        if (crc != this.inner.getRef().crc().sum()) {
            return Result.Err<Unit, Error>(corrupt())
        }
        if (amt != this.inner.getRef().crc().amount()) {
            return Result.Err<Unit, Error>(corrupt())
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public override fun write(buf: List<UByte>): Result<Int, Error> {
        val buflen = buf.size
        return if (this.header() == null) {
            run {
                val matchVal = this.headerParser.parse(buf)
                when (matchVal) { is Result.Ok -> {
                    check(this.header() != null)
                    // buf now contains the unread part of the original buf
                    val n = buflen - buf.size
                    Result.Ok<Int, Error>(n)
                }; is Result.Err -> {
                    val err = matchVal.errValue()
                    if (err.kind() == ErrorKind.UnexpectedEof) {
                        // all data read but header still not complete
                        Result.Ok<Int, Error>(buflen)
                    } else {
                        Result.Err<Int, Error>(err)
                    }
                } }
            }
        } else {
            val (n1, status) = when (val tryResult = this.inner.writeWithStatus(buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
            if (status == Status.StreamEnd && n1 < buf.size && this.crcBytes.len() < 8) {
                val remaining = buf.size - n1
                val crcBytes = min(remaining, CRC_BYTES_LEN - this.crcBytes.len())
                this.crcBytes.extend(((buf).subList(n1, n1 + crcBytes)))
                return Result.Ok<Int, Error>(n1 + crcBytes)
            }
            Result.Ok<Int, Error>(n1)
        }
    }

    public override fun flush(): Result<Unit, Error> = this.inner.flush()

    public companion object {
        public operator fun <W : Write<W>> invoke(
            inner: Writer<CrcWriter<W>, Decompress, DecompressError, FlushDecompress>,
            crcBytes: Vec<UByte, Global>,
            headerParser: GzHeaderParser,
        ): GzDecoder<W> = GzDecoder<W>(
            innerCtorArg = inner,
            crcBytesCtorArg = crcBytes,
            headerParser = headerParser,
        )

        /**
         * Creates a new decoder which will write uncompressed data to the stream.
         *
         * When this encoder is dropped or unwrapped the final pieces of data will
         * be flushed.
         */
        public fun <W : Write<W>> new(w: W): GzDecoder<W> = GzDecoder(inner = Writer.new(CrcWriter.new(w), Decompress.new(false)), crcBytes = Vec.withCapacity(CRC_BYTES_LEN), headerParser = GzHeaderParser.new())
    }
}

public val CRC_BYTES_LEN: Int = 8

public fun <W> GzDecoder<W>.read(buf: MutableList<UByte>): Result<Int, Error> where W : Read<W>, W : Write<W> = this.inner.getMut().getMut().read(buf)

/**
 * A gzip streaming decoder that decodes a [gzip file] with multiple members.
 *
 * This structure exposes a [Write] interface that will consume compressed data and
 * write uncompressed data to the underlying writer.
 *
 * A gzip file consists of a series of *members* concatenated one after another.
 * `MultiGzDecoder` decodes all members of a file and writes them to the
 * underlying writer one after another.
 *
 * To handle members separately, see [GzDecoder] or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 */
public open class MultiGzDecoder<W : Write<W>> internal constructor(
    innerCtorArg: GzDecoder<W>,
) : Write<MultiGzDecoder<W>> {
    public var inner: GzDecoder<W> = innerCtorArg
        internal set

    /**
     * Returns the header associated with the current member.
     */
    public open fun header(): GzHeader? = this.inner.header()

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
     * This function will perform I/O to finish the stream, returning any
     * errors which happen.
     */
    public open fun tryFinish(): Result<Unit, Error> = this.inner.tryFinish()

    /**
     * Consumes this decoder, flushing the output stream.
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
    public open fun finish(): Result<W, Error> = this.inner.finish()

    public override fun write(buf: List<UByte>): Result<Int, Error> {
        return if (buf.isEmpty()) {
            Result.Ok<Int, Error>(0)
        } else {
            run {
                val matchVal = this.inner.write(buf)
                when {
                    matchVal is Result.Ok && matchVal.okValue() == 0 -> {
                        // When the GzDecoder indicates that it has finished
                        // create a new GzDecoder to handle additional data.
                        when (val tryResult = this.inner.tryFinish()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
                        val w = this.inner.inner.takeInner().intoInner()
                        this.inner = GzDecoder.new(w)
                        this.inner.write(buf)
                    }
                    else -> {
                        val res = matchVal
                        res
                    }
                }
            }
        }
    }

    public override fun flush(): Result<Unit, Error> = this.inner.flush()

    public companion object {
        public operator fun <W : Write<W>> invoke(
            inner: GzDecoder<W>,
        ): MultiGzDecoder<W> = MultiGzDecoder<W>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new decoder which will write uncompressed data to the stream.
         * If the gzip stream contains multiple members all will be decoded.
         */
        public fun <W : Write<W>> new(w: W): MultiGzDecoder<W> = MultiGzDecoder(inner = GzDecoder.new(w))
    }
}
