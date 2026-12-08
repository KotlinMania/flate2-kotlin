// port-lint: source zlib/read.rs
package io.github.kotlinmania.flate2.zlib.read

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.bufreader.BufReader
import io.github.kotlinmania.flate2.mem.Compress
import io.github.kotlinmania.flate2.mem.Decompress
import io.github.kotlinmania.flate2.zlib.bufread.read
import io.github.kotlinmania.flate2.zlib.bufread.resetDecoderData
import io.github.kotlinmania.flate2.zlib.bufread.resetEncoderData
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.std.io.prelude.*

/**
 * A ZLIB encoder, or compressor.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * uncompressed data from the underlying [Read] and provides the compressed data.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.Compression
 * import flate2.read.ZlibEncoder
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Open example file and compress the contents using Read interface
 * val f = when (val tryResult = File.open("examples/helloWorld.txt")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * var z = ZlibEncoder.new(f, Compression.fast())
 * val buffer = Vec.new()
 * when (val tryResult = z.readToEnd(buffer)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * return Result.Ok(Unit)
 * ```
 */
public open class ZlibEncoder<R> internal constructor(
    innerCtorArg: io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder<BufReader<R>>,
) {
    public var inner: io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder<BufReader<R>> = innerCtorArg
        internal set

    /**
     * Resets the state of this encoder entirely, swapping out the input
     * stream for another.
     *
     * This function will reset the internal state of this encoder and replace
     * the input stream with the one provided, returning the previous input
     * stream. Future data read from this encoder will be the compressed
     * version of `r`s data.
     *
     * Note that there may be currently buffered data when this function is
     * called, and in that case the buffered data is discarded.
     */
    public open fun reset(r: R): R {
        resetEncoderData(this.inner)
        return this.inner.getMut().reset(r)
    }

    /**
     * Acquires a reference to the underlying stream
     */
    public open fun getRef(): R = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying stream
     *
     * Note that mutation of the stream may result in surprising results if
     * this encoder is continued to be used.
     */
    public open fun getMut(): R = this.inner.getMut().getMut().get()

    /**
     * Consumes this encoder, returning the underlying reader.
     *
     * Note that there may be buffered bytes which are not re-acquired as part
     * of this transition. It's recommended to only call this function after
     * EOF has been reached.
     */
    public open fun intoInner(): R = this.inner.intoInner().intoInner()

    /**
     * Returns the number of bytes that have been read into this compressor.
     *
     * Note that not all bytes read from the underlying object may be accounted
     * for, there may still be some active buffering.
     */
    public open fun totalIn(): ULong = this.inner.totalIn()

    /**
     * Returns the number of bytes that the compressor has produced.
     *
     * Note that not all bytes may have been read yet, some may still be
     * buffered.
     */
    public open fun totalOut(): ULong = this.inner.totalOut()

    public companion object {
        public operator fun <R> invoke(
            inner: io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder<BufReader<R>>,
        ): ZlibEncoder<R> = ZlibEncoder<R>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new encoder which will read uncompressed data from the given
         * stream and emit the compressed stream.
         */
        public fun <R : Read<R>> new(r: R, level: Compression): ZlibEncoder<R> = ZlibEncoder(inner = io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder.new(BufReader.new(r), level))

        /**
         * Creates a new encoder with the given `compression` settings which will
         * read uncompressed data from the given stream `r` and emit the compressed stream.
         */
        public fun <R : Read<R>> newWithCompress(r: R, compression: Compress): ZlibEncoder<R> = ZlibEncoder(inner = io.github.kotlinmania.flate2.zlib.bufread.ZlibEncoder.newWithCompress(BufReader.new(r), compression))
    }
}

public fun <R : Read<R>> ZlibEncoder<R>.read(buf: MutableList<UByte>): Result<Int, Error> = this.inner.read(buf)

public fun <W> ZlibEncoder<W>.write(buf: List<UByte>): Result<Int, Error> where W : Read<W>, W : Write<W> = this.getMut().write(buf)

public fun <W> ZlibEncoder<W>.flush(): Result<Unit, Error> where W : Read<W>, W : Write<W> = this.getMut().flush()

/**
 * A ZLIB decoder, or decompressor.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [Read] and provides the uncompressed data.
 *
 * After reading a single member of the ZLIB data this reader will return
 * Ok(0) even if there are more bytes available in the underlying reader.
 * `ZlibDecoder` may have read additional bytes past the end of the ZLIB data.
 * If you need the following bytes, wrap the `Reader` in a `std.io.BufReader`
 * and use `bufread.ZlibDecoder` instead.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.read.ZlibDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Zlib Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements Read
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var z = ZlibDecoder.new((bytes).asSlice())
 *     var s = RustAllocString.new()
 *     when (val tryResult = z.readToString(s)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     return Result.Ok<RustAllocString, Error>(s)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class ZlibDecoder<R> internal constructor(
    innerCtorArg: io.github.kotlinmania.flate2.zlib.bufread.ZlibDecoder<BufReader<R>>,
) {
    public var inner: io.github.kotlinmania.flate2.zlib.bufread.ZlibDecoder<BufReader<R>> = innerCtorArg
        internal set

    /**
     * Resets the state of this decoder entirely, swapping out the input
     * stream for another.
     *
     * This will reset the internal state of this decoder and replace the
     * input stream with the one provided, returning the previous input
     * stream. Future data read from this decoder will be the decompressed
     * version of `r`s data.
     *
     * Note that there may be currently buffered data when this function is
     * called, and in that case the buffered data is discarded.
     */
    public open fun reset(r: R): R {
        resetDecoderData(this.inner)
        return this.inner.getMut().reset(r)
    }

    /**
     * Acquires a reference to the underlying stream
     */
    public open fun getRef(): R = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying stream
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder is continued to be used.
     */
    public open fun getMut(): R = this.inner.getMut().getMut().get()

    /**
     * Consumes this decoder, returning the underlying reader.
     *
     * Note that there may be buffered bytes which are not re-acquired as part
     * of this transition. It's recommended to only call this function after
     * EOF has been reached.
     */
    public open fun intoInner(): R = this.inner.intoInner().intoInner()

    /**
     * Returns the number of bytes that the decompressor has consumed.
     *
     * Note that this will likely be smaller than what the decompressor
     * actually read from the underlying stream due to buffering.
     */
    public open fun totalIn(): ULong = this.inner.totalIn()

    /**
     * Returns the number of bytes that the decompressor has produced.
     */
    public open fun totalOut(): ULong = this.inner.totalOut()

    public companion object {
        public operator fun <R> invoke(
            inner: io.github.kotlinmania.flate2.zlib.bufread.ZlibDecoder<BufReader<R>>,
        ): ZlibDecoder<R> = ZlibDecoder<R>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new decoder which will decompress data read from the given
         * stream.
         */
        public fun <R : Read<R>> new(r: R): ZlibDecoder<R> = ZlibDecoder.newWithBuf(r, Vec.fromElem(0, (32 * 1024).toInt()))

        /**
         * Creates a new decoder which will decompress data read from the given
         * stream `r`, using `buf` as backing to speed up reading.
         *
         * Note that the specified buffer will only be used up to its current
         * length. The buffer's capacity will also not grow over time.
         */
        public fun <R : Read<R>> newWithBuf(r: R, buf: Vec<UByte, Global>): ZlibDecoder<R> = ZlibDecoder(inner = io.github.kotlinmania.flate2.zlib.bufread.ZlibDecoder.new(BufReader.withBuf(buf, r)))

        /**
         * Creates a new decoder which will decompress data read from the given
         * stream `r`, along with `decompression` settings.
         */
        public fun <R : Read<R>> newWithDecompress(r: R, decompression: Decompress): ZlibDecoder<R> = ZlibDecoder.newWithDecompressAndBuf(r, Vec.fromElem(0, (32 * 1024).toInt()), decompression)

        /**
         * Creates a new decoder which will decompress data read from the given
         * stream `r`, using `buf` as backing to speed up reading,
         * along with `decompression` settings to configure decoder.
         *
         * Note that the specified buffer will only be used up to its current
         * length. The buffer's capacity will also not grow over time.
         */
        public fun <R : Read<R>> newWithDecompressAndBuf(r: R, buf: Vec<UByte, Global>, decompression: Decompress): ZlibDecoder<R> = ZlibDecoder(inner = io.github.kotlinmania.flate2.zlib.bufread.ZlibDecoder.newWithDecompress(BufReader.withBuf(buf, r), decompression))
    }
}

public fun <R : Read<R>> ZlibDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = this.inner.read(into)

public fun <R> ZlibDecoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : Read<R>, R : Write<R> = this.getMut().write(buf)

public fun <R> ZlibDecoder<R>.flush(): Result<Unit, Error> where R : Read<R>, R : Write<R> = this.getMut().flush()
