// port-lint: source gz/bufread.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz.bufread

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.crc.CrcReader
import io.github.kotlinmania.flate2.crc.fillBuf
import io.github.kotlinmania.flate2.deflate.bufread.DeflateDecoder
import io.github.kotlinmania.flate2.deflate.bufread.DeflateEncoder
import io.github.kotlinmania.flate2.deflate.bufread.read
import io.github.kotlinmania.flate2.gz.GzBuilder
import io.github.kotlinmania.flate2.gz.GzHeader
import io.github.kotlinmania.flate2.gz.GzHeaderParser
import io.github.kotlinmania.flate2.gz.corrupt
import io.github.kotlinmania.flate2.gz.readInto
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.RustMutableReference
import io.github.kotlinmania.rustlang.core.mem.allocateNativeCell
import io.github.kotlinmania.rustlang.core.mem.replace
import io.github.kotlinmania.rustlang.core.mem.take
import io.github.kotlinmania.rustlang.core.ptr.constptr.len
import io.github.kotlinmania.rustlang.core.ptr.constptr.read
import io.github.kotlinmania.rustlang.core.ptr.nonnull.NonNull
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.asPtr
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.io.prelude.*

internal fun copy(into: MutableList<UByte>, from: List<UByte>, pos: RustMutableReference<Int>): Int {
    val pos1 = pos
    val min = min(into.size, from.size - (pos1).read())
    run { val dstTmp0 = into; val srcTmp0 = ((from).subList((pos1).read(), (pos1).read() + min)); for (idxTmp0 in srcTmp0.indices) dstTmp0[idxTmp0] = srcTmp0[idxTmp0] }
    (pos1).let { targetPlace -> var currentValue = targetPlace.read(); currentValue += (min); targetPlace.write(currentValue) }
    return min
}

/**
 * A gzip streaming encoder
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
 * import flate2.bufread.GzEncoder
 * import io.github.kotlinmania.rustlang.alloc.io.buffered.bufreader.BufReader
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Opens sample file, compresses the contents and returns a Vector or error
 * // File wrapped in a BufReader implements BufRead
 * fun openHelloWorld(): Result<Vec<UByte, Global>, Error> {
 *     val f = when (val tryResult = File.open("examples/helloWorld.txt")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<UByte, Global>, Error>(tryResult.errValue()) }
 *     val b = BufReader.new(f)
 *     var gz = GzEncoder.new(b, Compression.fast())
 *     val buffer = Vec.new<UByte>()
 *     when (val tryResult = gz.readToEnd(buffer)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<UByte, Global>, Error>(tryResult.errValue()) }
 *     return Result.Ok<Vec<UByte, Global>, Error>(buffer)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class GzEncoder<R> internal constructor(
    innerCtorArg: DeflateEncoder<CrcReader<R>>,
    headerCtorArg: Vec<UByte, Global>,
    public var pos: Int,
    public var eof: Boolean,
) {
    public var inner: DeflateEncoder<CrcReader<R>> = innerCtorArg
        internal set

    public var header: Vec<UByte, Global> = headerCtorArg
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
            inner: DeflateEncoder<CrcReader<R>>,
            header: Vec<UByte, Global>,
            pos: Int,
            eof: Boolean,
        ): GzEncoder<R> = GzEncoder<R>(
            innerCtorArg = inner,
            headerCtorArg = header,
            pos = pos,
            eof = eof,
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
        public fun <R : BufRead> new(r: R, level: Compression): GzEncoder<R> = GzBuilder.new().bufRead(r, level)
    }
}

public fun <R : BufRead> gzEncoder(header: Vec<UByte, Global>, r: R, lvl: Compression): GzEncoder<R> {
    val crc = CrcReader.new(r)
    return GzEncoder(inner = DeflateEncoder.new(crc, lvl), header = header, pos = 0, eof = false)
}

public fun <R : BufRead> GzEncoder<R>.readFooter(into: MutableList<UByte>): Result<Int, Error> {
    if (this.pos == 8) {
        return Result.Ok<Int, Error>(0)
    }
    val crc = this.inner.getRef().crc()
    val calcedCrcBytes = run { val rawBits = crc.sum(); ubyteArrayOf(rawBits.toUByte(), (rawBits shr 8).toUByte(), (rawBits shr 16).toUByte(), (rawBits shr 24).toUByte()) }
    val arr = listOf(calcedCrcBytes[0], calcedCrcBytes[1], calcedCrcBytes[2], calcedCrcBytes[3], crc.amount().toUByte(), (crc.amount() shr 8).toUByte(), (crc.amount() shr 16).toUByte(), (crc.amount() shr 24).toUByte())
    return Result.Ok<Int, Error>(run { val mutRef2 = RustMutableReference(allocateNativeCell(this.pos, PrimitiveLayouts.USIZE32), PrimitiveLayouts.USIZE32); try { copy(NonNull.from(into).asPtr().asConstPtr(), arr.asList(), mutRef2) } finally { this.pos = mutRef2.read() } })
}

internal fun finish(buf: UByteArray): Pair<UInt, UInt> {
    val crc = (buf[0].toUInt()) or ((buf[1].toUInt()) shl 8) or ((buf[2].toUInt()) shl 16) or ((buf[3].toUInt()) shl 24)
    val amt = (buf[4].toUInt()) or ((buf[5].toUInt()) shl 8) or ((buf[6].toUInt()) shl 16) or ((buf[7].toUInt()) shl 24)
    return Pair(crc, amt)
}

public fun <R : BufRead> GzEncoder<R>.read(into: MutableList<UByte>): Result<Int, Error> {
    var into1 = into
    var amt = 0
    if (this.eof) {
        return this.readFooter(into1)
    } else if (this.pos < this.header.len()) {
        amt += run { val mutRef2 = RustMutableReference(allocateNativeCell(this.pos, PrimitiveLayouts.USIZE32), PrimitiveLayouts.USIZE32); try { copy(NonNull.from(into1).asPtr().asConstPtr(), this.header, mutRef2) } finally { this.pos = mutRef2.read() } }
        if (amt == into1.size) {
            return Result.Ok<Int, Error>(amt)
        }
        val tmp = into1
        into1 = tmp.subList(amt, tmp.size)
    }
    return when (val matchVal = when (val tryResult = this.inner.read(into1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }) {
        0 -> {
            this.eof = true
            this.pos = 0
            this.readFooter(into1)
        }
        else -> {
            val n = matchVal
            Result.Ok<Int, Error>(amt + n)
        }
    }
}

public fun <R> GzEncoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : BufRead, R : Write<R> = this.getMut().write(buf)

public fun <R> GzEncoder<R>.flush(): Result<Unit, Error> where R : BufRead, R : Write<R> = this.getMut().flush()

/**
 * A decoder for a single member of a [gzip file].
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [BufRead] and provides the uncompressed data.
 *
 * After reading a single member of the gzip data this reader will return
 * Ok(0) even if there are more bytes available in the underlying reader.
 * If you need the following bytes, call `intoInner()` after Ok(0) to
 * recover the underlying reader.
 *
 * To handle gzip files that may have multiple members, see [MultiGzDecoder]
 * or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [BufRead]: https://doc.rust-lang.org/std/io/trait.BufRead.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.bufread.GzDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Gz Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements BufRead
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
    public var state: GzState,
    readerCtorArg: CrcReader<DeflateDecoder<R>>,
    internal var multi: Boolean,
) {
    public var reader: CrcReader<DeflateDecoder<R>> = readerCtorArg
        internal set

    /**
     * Returns the header associated with this stream, if it was valid
     */
    public open fun header(): GzHeader? =
        when (val matchVal = this.state) {
            is GzState.Body -> {
                val (header) = matchVal
                header
            }
            is GzState.Finished -> {
                val (header1, _, _) = matchVal
                header1
            }
            is GzState.End -> {
                val (header2) = matchVal
                header2
            }
            else -> null
        }

    /**
     * Acquires a reference to the underlying reader.
     */
    public open fun getRef(): R = this.reader.getRef().getRef()

    /**
     * Acquires a mutable reference to the underlying stream.
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder is continued to be used.
     */
    public open fun getMut(): R = this.reader.getMut().get().getMut()

    /**
     * Consumes this decoder, returning the underlying reader.
     */
    public open fun intoInner(): R = this.reader.intoInner().intoInner()

    public companion object {
        public operator fun <R> invoke(
            state: GzState,
            reader: CrcReader<DeflateDecoder<R>>,
            multi: Boolean,
        ): GzDecoder<R> = GzDecoder<R>(
            state = state,
            readerCtorArg = reader,
            multi = multi,
        )

        /**
         * Creates a new decoder from the given reader, immediately parsing the
         * gzip header.
         */
        public fun <R : BufRead> new(r: R): GzDecoder<R> {
            val headerParser = GzHeaderParser.new()
            val state =
                run {
                    val matchVal = headerParser.parse(r)
                    when {
                        matchVal is Result.Ok -> GzState.Body(GzHeader.from(headerParser))
                        matchVal is Result.Err && ErrorKind.WouldBlock == matchVal.errValue().kind() -> {
                            GzState.Header(headerParser)
                        }
                        matchVal is Result.Err -> {
                            val err = matchVal.errValue()
                            GzState.Err(err)
                        }
                        else -> error("unreachable")
                    }
                }
            return GzDecoder(state = state, reader = CrcReader.new(DeflateDecoder.new(r)), multi = false)
        }
    }
}

public sealed class GzState {
    public data class Header(public var value: GzHeaderParser) : GzState()
    public data class Body(public var value: GzHeader) : GzState()
    public data class Finished(public var field0: GzHeader, public var field1: Int, public var field2: UByteArray) : GzState()
    public data class Err(public var value: Error) : GzState()
    public data class End(public var value: GzHeader?) : GzState()
}

public fun <R : BufRead> GzDecoder<R>.multi(flag: Boolean): GzDecoder<R> {
    this.multi = flag
    return this
}

public fun <R : BufRead> GzDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> {
    while (true) {
        when (val matchVal = this.state) {
            is GzState.Header -> {
                val (parser) = matchVal
                when (val tryResult = parser.parse(this.reader.getMut().get().getMut())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
                this.state = GzState.Body(GzHeader.from(take(parser, { GzHeaderParser.default() })))
            }
            is GzState.Body -> {
                val (header) = matchVal
                if (into.isEmpty()) {
                    return Result.Ok<Int, Error>(0)
                }
                when (val matchVal1 = when (val tryResult = this.reader.read(into)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }) {
                    0 -> {
                        this.state = GzState.Finished(take(header, { GzHeader.default() }), 0, UByteArray(8) { 0u.toUByte() })
                    }
                    else -> {
                        val n = matchVal1
                        return Result.Ok<Int, Error>(n)
                    }
                }
            }
            is GzState.Finished -> {
                var (header1, pos, buf) = matchVal
                try {
                    if (pos < buf.size) {
                        pos += when (val tryResult = run { val subSlice1 = buf.sliceArray(pos until buf.size); try { readInto(this.reader.getMut().get().getMut(), subSlice1) } finally { subSlice1.copyInto(buf, destinationOffset = pos) } }) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
                    } else {
                        val (crc, amt) = finish(buf)
                        if (crc != this.reader.crc().sum() || amt != this.reader.crc().amount()) {
                            this.state = GzState.End(take(header1, { GzHeader.default() }))
                            return Result.Err<Int, Error>(corrupt())
                        } else if (this.multi) {
                            val isEof = when (val tryResult = this.reader.getMut().get().getMut().fillBuf().map({ buf1 -> buf1.isEmpty() })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
                            if (isEof) {
                                this.state = GzState.End(take(header1, { GzHeader.default() }))
                            } else {
                                this.reader.reset()
                                this.reader.getMut().get().resetData()
                                this.state = GzState.Header(GzHeaderParser.new())
                            }
                        } else {
                            this.state = GzState.End(take(header1, { GzHeader.default() }))
                        }
                    }
                } finally {
                                    matchVal.field1 = pos
                }
            }
            is GzState.Err -> {
                val (err) = matchVal
                val result = Result.Err<Int, Error>(replace(err, ErrorKind.Other.into()))
                this.state = GzState.End(null)
                return result
            }
            is GzState.End -> { return Result.Ok<Int, Error>(0) }
        }
    }
}

public fun <R> GzDecoder<R>.write(buf: List<UByte>): Result<Int, Error> where R : BufRead, R : Write<R> = this.getMut().write(buf)

public fun <R> GzDecoder<R>.flush(): Result<Unit, Error> where R : BufRead, R : Write<R> = this.getMut().flush()

/**
 * A gzip streaming decoder that decodes a [gzip file] that may have multiple members.
 *
 * This structure implements a [Read] interface. When read from, it reads
 * compressed data from the underlying [BufRead] and provides the uncompressed data.
 *
 * A gzip file consists of a series of *members* concatenated one after another.
 * MultiGzDecoder decodes all members from the data and only returns Ok(0) when the
 * underlying reader does. For a file, this reads to the end of the file.
 *
 * To handle members separately, see [GzDecoder] or read more
 * [in the introduction](../index.html#about-multi-member-gzip-files).
 *
 * [gzip file]: https://www.rfc-editor.org/rfc/rfc1952#page-5
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 * [BufRead]: https://doc.rust-lang.org/std/io/trait.BufRead.html
 *
 * # Examples
 *
 * ```kotlin
 * import flate2.bufread.MultiGzDecoder
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // Uncompresses a Gz Encoded vector of bytes and returns a string or error
 * // Here &[u8] implements BufRead
 * fun decodeReader(bytes: Vec<UByte, Global>): Result<RustAllocString, Error> {
 *     var gz = MultiGzDecoder.new((bytes).asSlice())
 *     var s = RustAllocString.new()
 *     when (val tryResult = gz.readToString(s)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
 *     return Result.Ok<RustAllocString, Error>(s)
 * }
 * return Result.Ok<Unit, Error>(Unit)
 * ```
 */
public open class MultiGzDecoder<R>(
    public var value: GzDecoder<R>,
) {
    public var field0: GzDecoder<R>
        get() = value
        set(v) {
            value = v
        }

    /**
     * Returns the current header associated with this stream, if it's valid
     */
    public open fun header(): GzHeader? = this.value.header()

    /**
     * Acquires a reference to the underlying reader.
     */
    public open fun getRef(): R = this.value.getRef()

    /**
     * Acquires a mutable reference to the underlying stream.
     *
     * Note that mutation of the stream may result in surprising results if
     * this decoder is continued to be used.
     */
    public open fun getMut(): R = this.value.getMut()

    /**
     * Consumes this decoder, returning the underlying reader.
     */
    public open fun intoInner(): R = this.value.intoInner()

    public companion object {
        /**
         * Creates a new decoder from the given reader, immediately parsing the
         * (first) gzip header. If the gzip stream contains multiple members all will
         * be decoded.
         */
        public fun <R : BufRead> new(r: R): MultiGzDecoder<R> = MultiGzDecoder(GzDecoder.new(r).multi(true))
    }
}

public fun <R : BufRead> MultiGzDecoder<R>.read(into: MutableList<UByte>): Result<Int, Error> = this.value.read(into)
