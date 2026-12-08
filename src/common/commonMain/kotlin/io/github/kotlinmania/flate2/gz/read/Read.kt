// port-lint: source gz/read.rs
package io.github.kotlinmania.flate2.gz.read

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.bufreader.BufReader
import io.github.kotlinmania.flate2.gz.GzBuilder
import io.github.kotlinmania.flate2.gz.GzHeader
import io.github.kotlinmania.flate2.gz.bufread.read
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.std.io.prelude.*

/**
 * A gzip streaming encoder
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
 * import flate2.read.GzEncoder
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Return a vector containing the GZ compressed version of hello world
 * fun gzencodeHelloWorld(): Result<Vec<UByte, Global>, Error> {
 *     val retVec = Vec.new<UByte>()
 *     val bytestring = "hello world".encodeToByteArray()
 *     var gz = GzEncoder.new(bytestring, Compression.fast())
 *     when (val tryResult = gz.readToEnd(retVec)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<UByte, Global>, Error>(tryResult.errValue()) }
 *     return Result.Ok<Vec<UByte, Global>, Error>(retVec)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class GzEncoder<R> internal constructor(
    innerCtorArg: io.github.kotlinmania.flate2.gz.bufread.GzEncoder<BufReader<R>>,
) {
    public var inner: io.github.kotlinmania.flate2.gz.bufread.GzEncoder<BufReader<R>> = innerCtorArg
        internal set

    /**
     * Acquires a reference to the underlying reader.
     */
    public open fun getRef(): R = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying reader.
     *
     * Note that mutation of the reader may result in surprising results if
     * this encoder is continued to be used.
     */
    public open fun getMut(): R = this.inner.getMut().getMut().get()

    /**
     * Returns the underlying stream, consuming this encoder
     */
    public open fun intoInner(): R = this.inner.intoInner().intoInner()

    public companion object {
        public operator fun <R> invoke(
            inner: io.github.kotlinmania.flate2.gz.bufread.GzEncoder<BufReader<R>>,
        ): GzEncoder<R> = GzEncoder<R>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new encoder which will use the given compression level.
         *
         * The encoder is not configured specially for the emitted header. For
         * header configuration, see the `GzBuilder` type.
         *
         * The data read from the stream `r` will be compressed and available
         * through the returned reader.
         */
        public fun <R : Read<R>> new(r: R, level: Compression): GzEncoder<R> = GzBuilder.new().read(r, level)
    }
}

public fun <R : Read<R>> gzEncoder(inner: io.github.kotlinmania.flate2.gz.bufread.GzEncoder<BufReader<R>>): GzEncoder<R> = GzEncoder(inner = inner)

public fun <R : Read<R>> GzEncoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = this.inner.read(into)

public fun <R> GzEncoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : Read<R>, R : Write<R> = this.getMut().write(buf)

public fun <R> GzEncoder<R>.flush(): Result<Unit, Error> where R : Read<R>, R : Write<R> = this.getMut().flush()

/**
 * A decoder for a single member of a [gzip file].
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [Read] and provides the uncompressed data.
 *
 * After reading a single member of the gzip data this reader will return
 * Ok(0) even if there are more bytes available in the underlying reader.
 * `GzDecoder` may have read additional bytes past the end of the gzip data.
 * If you need the following bytes, wrap the `Reader` in a `std.io.BufReader`
 * and use `bufread.GzDecoder` instead.
 *
 * To handle gzip files that may have multiple members, see [MultiGzDecoder]
 * or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.read.GzDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Gz Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements Read
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var gz = GzDecoder.new((bytes).asSlice())
 *     var s = RustAllocString.new()
 *     when (val tryResult = gz.readToString(s)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     return Result.Ok<RustAllocString, Error>(s)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class GzDecoder<R> internal constructor(
    innerCtorArg: io.github.kotlinmania.flate2.gz.bufread.GzDecoder<BufReader<R>>,
) {
    public var inner: io.github.kotlinmania.flate2.gz.bufread.GzDecoder<BufReader<R>> = innerCtorArg
        internal set

    /**
     * Returns the header associated with this stream, if it was valid.
     */
    public open fun header(): GzHeader? = this.inner.header()

    /**
     * Acquires a reference to the underlying reader.
     *
     * Note that the decoder may have read past the end of the gzip data.
     * To prevent this use [bufread.GzDecoder] instead.
     */
    public open fun getRef(): R = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying stream.
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder continues to be used.
     *
     * Note that the decoder may have read past the end of the gzip data.
     * To prevent this use [bufread.GzDecoder] instead.
     */
    public open fun getMut(): R = this.inner.getMut().getMut().get()

    /**
     * Consumes this decoder, returning the underlying reader.
     *
     * Note that the decoder may have read past the end of the gzip data.
     * Subsequent reads will skip those bytes. To prevent this use
     * [bufread.GzDecoder] instead.
     */
    public open fun intoInner(): R = this.inner.intoInner().intoInner()

    public companion object {
        public operator fun <R> invoke(
            inner: io.github.kotlinmania.flate2.gz.bufread.GzDecoder<BufReader<R>>,
        ): GzDecoder<R> = GzDecoder<R>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new decoder from the given reader, immediately parsing the
         * gzip header.
         */
        public fun <R : Read<R>> new(r: R): GzDecoder<R> = GzDecoder(inner = io.github.kotlinmania.flate2.gz.bufread.GzDecoder.new(BufReader.new(r)))
    }
}

public fun <R : Read<R>> GzDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = this.inner.read(into)

public fun <R> GzDecoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : Read<R>, R : Write<R> = this.getMut().write(buf)

public fun <R> GzDecoder<R>.flush(): Result<Unit, Error> where R : Read<R>, R : Write<R> = this.getMut().flush()

/**
 * A gzip streaming decoder that decodes a [gzip file] that may have multiple members.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [Read] and provides the uncompressed
 * data.
 *
 * A gzip file consists of a series of *members* concatenated one after another.
 * MultiGzDecoder decodes all members of a file and returns Ok(0) once the
 * underlying reader does.
 *
 * To handle members separately, see [GzDecoder] or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.read.MultiGzDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Gz Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements Read
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var gz = MultiGzDecoder.new((bytes).asSlice())
 *     var s = RustAllocString.new()
 *     when (val tryResult = gz.readToString(s)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     return Result.Ok<RustAllocString, Error>(s)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class MultiGzDecoder<R> internal constructor(
    innerCtorArg: io.github.kotlinmania.flate2.gz.bufread.MultiGzDecoder<BufReader<R>>,
) {
    public var inner: io.github.kotlinmania.flate2.gz.bufread.MultiGzDecoder<BufReader<R>> = innerCtorArg
        internal set

    /**
     * Returns the current header associated with this stream, if it's valid.
     */
    public open fun header(): GzHeader? = this.inner.header()

    /**
     * Acquires a reference to the underlying reader.
     */
    public open fun getRef(): R = this.inner.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying stream.
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder is continued to be used.
     */
    public open fun getMut(): R = this.inner.getMut().getMut().get()

    /**
     * Consumes this decoder, returning the underlying reader.
     */
    public open fun intoInner(): R = this.inner.intoInner().intoInner()

    public companion object {
        public operator fun <R> invoke(
            inner: io.github.kotlinmania.flate2.gz.bufread.MultiGzDecoder<BufReader<R>>,
        ): MultiGzDecoder<R> = MultiGzDecoder<R>(
            innerCtorArg = inner,
        )

        /**
         * Creates a new decoder from the given reader, immediately parsing the
         * (first) gzip header. If the gzip stream contains multiple members all will
         * be decoded.
         */
        public fun <R : Read<R>> new(r: R): MultiGzDecoder<R> = MultiGzDecoder(inner = io.github.kotlinmania.flate2.gz.bufread.MultiGzDecoder.new(BufReader.new(r)))
    }
}

public fun <R : Read<R>> MultiGzDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = this.inner.read(into)

public fun <R> MultiGzDecoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : Read<R>, R : Write<R> = this.getMut().write(buf)

public fun <R> MultiGzDecoder<R>.flush(): Result<Unit, Error> where R : Read<R>, R : Write<R> = this.getMut().flush()
