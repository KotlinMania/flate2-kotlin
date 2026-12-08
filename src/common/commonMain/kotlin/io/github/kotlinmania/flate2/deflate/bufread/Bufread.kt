// port-lint: source deflate/bufread.rs
package io.github.kotlinmania.flate2.deflate.bufread

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.mem.Compress
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.Decompress
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.std.io.prelude.*

/**
 * A DEFLATE encoder, or compressor.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * uncompressed data from the underlying [BufRead] and provides the compressed data.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [BufRead]: https://doc.rust-lang.org/std/io/trait.BufRead.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.Compression
 * import flate2.bufread.DeflateEncoder
 * import io.github.kotlinmania.rustlang.alloc.io.buffered.bufreader.BufReader
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Opens sample file, compresses the contents and returns a Vector
 * fun openHelloWorld(): Result<Vec<UByte, Global>, Error> {
 *     val f = when (val tryResult = File.open("examples/helloWorld.txt")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<UByte, Global>, Error>(tryResult.errValue()) }
 *     val b = BufReader.new(f)
 *     var deflater = DeflateEncoder.new(b, Compression.fast())
 *     val buffer = Vec.new<UByte>()
 *     when (val tryResult = deflater.readToEnd(buffer)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<UByte, Global>, Error>(tryResult.errValue()) }
 *     return Result.Ok<Vec<UByte, Global>, Error>(buffer)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class DeflateEncoder<R>(
    public var obj: R,
    public var data: Compress,
) {
    /**
     * Resets the state of this encoder entirely, swapping out the input
     * stream for another.
     *
     * This function will reset the internal state of this encoder and replace
     * the input stream with the one provided, returning the previous input
     * stream. Future data read from this encoder will be the compressed
     * version of `r`s data.
     */
    public open fun reset(r: R): R {
        resetEncoderData(this)
        return (this.obj).also { this.obj = r }
    }

    /**
     * Acquires a reference to the underlying reader
     */
    public open fun getRef(): R = this.obj

    /**
     * Acquires a mutable reference to the underlying stream
     *
     * Note that mutation of the stream may result in surprising results if
     * this encoder is continued to be used.
     */
    public open fun getMut(): kotlin.reflect.KMutableProperty0<R> {
        return this::obj
    }

    /**
     * Consumes this encoder, returning the underlying reader.
     */
    public open fun intoInner(): R = this.obj

    /**
     * Returns the number of bytes that have been read into this compressor.
     *
     * Note that not all bytes read from the underlying object may be accounted
     * for, there may still be some active buffering.
     */
    public open fun totalIn(): ULong = this.data.totalIn()

    /**
     * Returns the number of bytes that the compressor has produced.
     *
     * Note that not all bytes may have been read yet, some may still be
     * buffered.
     */
    public open fun totalOut(): ULong = this.data.totalOut()

    public companion object {
        /**
         * Creates a new encoder which will read uncompressed data from the given
         * stream and emit the compressed stream.
         */
        public fun <R : BufRead> new(r: R, level: Compression): DeflateEncoder<R> = DeflateEncoder(obj = r, data = Compress.new(level, false))
    }
}

public fun <R> resetEncoderData(zlib: DeflateEncoder<R>) {
    zlib.data.reset()
}

public fun <R : BufRead> DeflateEncoder<R>.read(buf: MutableList<UByte>): Result<Int, Error> = io.github.kotlinmania.flate2.zio.read(this.obj, this.data, buf, { wArg0, wArg1 -> CompressError.new(wArg0, wArg1) }, { FlushCompress.finish() }, { FlushCompress.none() })

public fun <W> DeflateEncoder<W>.write(buf: List<UByte>): Result<Int, Error> where W : BufRead, W : Write<W> = this.getMut().get().write(buf)

public fun <W> DeflateEncoder<W>.flush(): Result<Unit, Error> where W : BufRead, W : Write<W> = this.getMut().get().flush()

/**
 * A DEFLATE decoder, or decompressor.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [BufRead] and provides the uncompressed data.
 *
 * After reading a single member of the DEFLATE data this reader will return
 * Ok(0) even if there are more bytes available in the underlying reader.
 * If you need the following bytes, call `intoInner()` after Ok(0) to
 * recover the underlying reader.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [BufRead]: https://doc.rust-lang.org/std/io/trait.BufRead.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.bufread.DeflateDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Deflate Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements Read
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var deflater = DeflateDecoder.new((bytes).asSlice())
 *     var s = RustAllocString.new()
 *     when (val tryResult = deflater.readToString(s)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     return Result.Ok<RustAllocString, Error>(s)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class DeflateDecoder<R>(
    public var obj: R,
    public var data: Decompress,
) {
    /**
     * Resets the state of this decoder entirely, swapping out the input
     * stream for another.
     *
     * This will reset the internal state of this decoder and replace the
     * input stream with the one provided, returning the previous input
     * stream. Future data read from this decoder will be the decompressed
     * version of `r`s data.
     */
    public open fun reset(r: R): R {
        resetDecoderData(this)
        return (this.obj).also { this.obj = r }
    }

    /**
     * Resets the state of this decoder's data
     *
     * This will reset the internal state of this decoder. It will continue
     * reading from the same stream.
     */
    public open fun resetData() {
        resetDecoderData(this)
    }

    /**
     * Acquires a reference to the underlying stream
     */
    public open fun getRef(): R = this.obj

    /**
     * Acquires a mutable reference to the underlying stream
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder is continued to be used.
     */
    public open fun getMut(): kotlin.reflect.KMutableProperty0<R> {
        return this::obj
    }

    /**
     * Consumes this decoder, returning the underlying reader.
     */
    public open fun intoInner(): R = this.obj

    /**
     * Returns the number of bytes that the decompressor has consumed.
     *
     * Note that this will likely be smaller than what the decompressor
     * actually read from the underlying stream due to buffering.
     */
    public open fun totalIn(): ULong = this.data.totalIn()

    /**
     * Returns the number of bytes that the decompressor has produced.
     */
    public open fun totalOut(): ULong = this.data.totalOut()

    public companion object {
        /**
         * Creates a new decoder which will decompress data read from the given
         * stream.
         */
        public fun <R : BufRead> new(r: R): DeflateDecoder<R> = DeflateDecoder(obj = r, data = Decompress.new(false))
    }
}

public fun <R> resetDecoderData(zlib: DeflateDecoder<R>) {
    zlib.data.reset(false)
}

public fun <R : BufRead> DeflateDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = io.github.kotlinmania.flate2.zio.read(this.obj, this.data, into, { wArg0, wArg1 -> DecompressError.new(wArg0, wArg1) }, { FlushDecompress.finish() }, { FlushDecompress.none() })

public fun <W> DeflateDecoder<W>.write(buf: List<UByte>): Result<Int, Error> where W : BufRead, W : Write<W> = this.getMut().get().write(buf)

public fun <W> DeflateDecoder<W>.flush(): Result<Unit, Error> where W : BufRead, W : Write<W> = this.getMut().get().flush()
