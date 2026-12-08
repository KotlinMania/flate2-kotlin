@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.bufreader.BufReader
import io.github.kotlinmania.flate2.crc.Crc
import io.github.kotlinmania.flate2.gz.write.GzEncoder
import io.github.kotlinmania.flate2.gz.write.gzEncoder
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.ffi.cstr.CString
import io.github.kotlinmania.rustlang.alloc.io.bufread.BufRead
import io.github.kotlinmania.rustlang.alloc.io.read.Read
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.Result
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.rustlang.std.time.SystemTime
import io.github.kotlinmania.rustlang.std.time.UNIX_EPOCH
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

/**
 * A structure representing the header of a gzip stream.
 *
 * The header can contain metadata about the file that was compressed, if
 * present.
 */
public open class GzHeader(
    internal var extra: Vec<UByte, Global>?,
    internal var filename: Vec<UByte, Global>?,
    internal var comment: Vec<UByte, Global>?,
    internal var operatingSystem: UByte,
    internal var mtime: UInt,
) {
    public open fun clone(): GzHeader = GzHeader(extra, filename, comment, operatingSystem, mtime)

    /**
     * Returns the `filename` field of this gzip stream's header, if present.
     */
    public open fun filename(): List<UByte>? = this.filename?.let({ s -> (s).asSlice() })

    /**
     * Returns the `extra` field of this gzip stream's header, if present.
     */
    public open fun extra(): List<UByte>? = this.extra?.let({ s -> (s).asSlice() })

    /**
     * Returns the `comment` field of this gzip stream's header, if present.
     */
    public open fun comment(): List<UByte>? = this.comment?.let({ s -> (s).asSlice() })

    /**
     * Returns the `operatingSystem` field of this gzip stream's header.
     *
     * There are predefined values for various operating systems.
     * 255 means that the value is unknown.
     */
    public open fun operatingSystem(): UByte = this.operatingSystem

    /**
     * This gives the most recent modification time of the original file being compressed.
     *
     * The time is in Unix format, i.e., seconds since 00:00:00 GMT, Jan. 1, 1970.
     * (Note that this may cause problems for MS-DOS and other systems that use local
     * rather than Universal time.) If the compressed data did not come from a file,
     * `mtime` is set to the time at which compression started.
     * `mtime` = 0 means no time stamp is available.
     *
     * The usage of `mtime` is discouraged because of Year 2038 problem.
     */
    public open fun mtime(): UInt = this.mtime

    /**
     * Returns the most recent modification time represented by a date-time type.
     * Returns `None` if the value of the underlying counter is 0,
     * indicating no time stamp is available.
     *
     * The time is measured as seconds since 00:00:00 GMT, Jan. 1 1970.
     * See [`mtime`](#method.mtime) for more detail.
     */
    public open fun mtimeAsDatetime(): SystemTime? =
        if (this.mtime == 0u) {
            null
        } else {
            val duration = Duration.new(this.mtime.toULong(), 0u)
            val datetime = UNIX_EPOCH + duration
            datetime
        }

    public companion object {
        public fun default(): GzHeader = GzHeader(null, null, null, 0u, 0u)

        public fun from(parser: GzHeaderParser): GzHeader {
            check(when (parser.state) {
                GzHeaderState.Complete -> true
                else -> false
            })
            return parser.header
        }
    }
}

public open class GzHeaderParser(
    public var state: GzHeaderState,
    public var flags: UByte,
    internal var header: GzHeader,
) {
    public open fun <R : BufRead> parse(r: R): Result<Unit> {
        while (true) {
            when (val matchVal = this.state) {
                is GzHeaderState.Start -> {
                    var (count, buffer) = matchVal
                    try {
                        while ((count.toInt()) < buffer.size) {
                            count += (when (val tryResult = run { val subSlice1 = buffer.slice(count.toInt() until buffer.size).toMutableList(); try { readInto(r, subSlice1) } finally { for (subIdx1 in subSlice1.indices) buffer[(count.toInt()) + subIdx1] = subSlice1[subIdx1] } }) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }).toUByte()
                        }
                        // Gzip identification bytes
                        if (buffer[0] != 0x1fu.toUByte() || buffer[1] != 0x8bu.toUByte()) {
                            return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(badHeader())
                        }
                        // Gzip compression method (8 = deflate)
                        if (buffer[2] != 8u.toUByte()) {
                            return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(badHeader())
                        }
                        this.flags = buffer[3]
                        // RFC1952: "must give an error indication if any reserved bit is non-zero"
                        if (this.flags and FRESERVED != 0u.toUByte()) {
                            return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(badHeader())
                        }
                        this.header.mtime = (buffer[4].toUInt()) or ((buffer[5].toUInt()) shl 8) or ((buffer[6].toUInt()) shl 16) or ((buffer[7].toUInt()) shl 24)
                        buffer[8]
                        this.header.operatingSystem = buffer[9]
                        val crc1 =
                            if (this.flags and FHCRC != 0u.toUByte()) {
                                val crc = Crc.new()
                                crc.update(buffer)
                                crc
                            } else {
                                null
                            }
                        this.state = GzHeaderState.Xlen(crc1, 0u.toUByte(), UByteArray(2) { 0u.toUByte() })
                    } finally {
                                            matchVal.field0 = count
                    }
                }
                is GzHeaderState.Xlen -> {
                    var (crc2, count1, buffer1) = matchVal
                    try {
                        if (this.flags and FEXTRA != 0u.toUByte()) {
                            while ((count1.toInt()) < buffer1.size) {
                                count1 += (when (val tryResult = run { val subSlice1 = buffer1.slice(count1.toInt() until buffer1.size).toMutableList(); try { readInto(r, subSlice1) } finally { for (subIdx1 in subSlice1.indices) buffer1[(count1.toInt()) + subIdx1] = subSlice1[subIdx1] } }) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }).toUByte()
                            }
                            if (crc2 != null) {
                                val crc3 = crc2
                                crc3.update(buffer1.asList())
                            }
                            val xlen = parseLeU16(buffer1)
                            this.header.extra = Vec.fromElem(0u.toUByte(), xlen.toInt())
                            this.state = GzHeaderState.Extra(crc2.also { crc2 = null }, 0u.toUShort())
                        } else {
                            this.state = GzHeaderState.Filename(crc2.also { crc2 = null })
                        }
                    } finally {
                                            matchVal.field0 = crc2
                                            matchVal.field1 = count1
                    }
                }
                is GzHeaderState.Extra -> {
                    var (crc4, count2) = matchVal
                    try {
                        check(this.header.extra != null)
                        val extra = this.header.extra!!
                        while ((count2.toInt()) < extra.len()) {
                            count2 += (when (val tryResult = run { val subSlice1 = extra.asSlice().subList(count2.toInt(), extra.len()).toMutableList(); try { readInto(r, subSlice1) } finally { for (subIdx1 in subSlice1.indices) extra.set((count2.toInt()) + subIdx1, subSlice1[subIdx1]) } }) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }).toUShort()
                        }
                        if (crc4 != null) {
                            val crc5 = crc4
                            crc5.update(extra)
                        }
                        this.state = GzHeaderState.Filename(crc4.also { crc4 = null })
                    } finally {
                                            matchVal.field0 = crc4
                                            matchVal.field1 = count2
                    }
                }
                is GzHeaderState.Filename -> {
                    var (crc6) = matchVal
                    try {
                        if (this.flags and FNAME != 0u.toUByte()) {
                            val filename = (this.header.filename ?: (Vec.new()).also { this.header.filename = it })
                            when (val tryResult = readToNul(r, filename)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
                            if (crc6 != null) {
                                val crc7 = crc6
                                crc7.update(filename)
                                crc7.update("\u0000".encodeToByteArray().map { it.toUByte() })
                            }
                        }
                        this.state = GzHeaderState.Comment(crc6.also { crc6 = null })
                    } finally {
                                            matchVal.value = crc6
                    }
                }
                is GzHeaderState.Comment -> {
                    var (crc8) = matchVal
                    try {
                        if (this.flags and FCOMMENT != 0u.toUByte()) {
                            val comment = (this.header.comment ?: (Vec.new()).also { this.header.comment = it })
                            when (val tryResult = readToNul(r, comment)) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
                            if (crc8 != null) {
                                val crc9 = crc8
                                crc9.update(comment)
                                crc9.update("\u0000".encodeToByteArray().map { it.toUByte() })
                            }
                        }
                        this.state = GzHeaderState.Crc(crc8.also { crc8 = null }, 0u.toUByte(), UByteArray(2) { 0u.toUByte() })
                    } finally {
                                            matchVal.value = crc8
                    }
                }
                is GzHeaderState.Crc -> {
                    var (crc10, count3, buffer2) = matchVal
                    try {
                        if (crc10 != null) {
                            val crc11 = crc10
                            check(this.flags and FHCRC != 0u.toUByte())
                            while ((count3.toInt()) < buffer2.size) {
                                count3 += (when (val tryResult = run { val subSlice1 = buffer2.slice(count3.toInt() until buffer2.size).toMutableList(); try { readInto(r, subSlice1) } finally { for (subIdx1 in subSlice1.indices) buffer2[(count3.toInt()) + subIdx1] = subSlice1[subIdx1] } }) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }).toUByte()
                            }
                            val storedCrc = parseLeU16(buffer2)
                            val calcedCrc = crc11.sum().toUShort()
                            if (storedCrc != calcedCrc) {
                                return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(corrupt())
                            }
                        }
                        this.state = GzHeaderState.Complete
                    } finally {
                                            matchVal.field1 = count3
                    }
                }
                GzHeaderState.Complete -> {
                    return RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Unit)
                }
            }
        }
    }

    public open fun header(): GzHeader? =
        when (this.state) {
            GzHeaderState.Complete -> this.header
            else -> null
        }

    public companion object {
        public fun default(): GzHeaderParser = GzHeaderParser(null as GzHeaderState, 0u, GzHeader.default())

        public fun new(): GzHeaderParser = GzHeaderParser(state = GzHeaderState.Start(0u.toUByte(), UByteArray(10) { 0u.toUByte() }), flags = 0u.toUByte(), header = GzHeader.default())
    }
}

/**
 * A builder structure to create a new gzip Encoder.
 *
 * This structure controls header configuration options such as the filename.
 *
 * # Examples
 *
 * ```kotlin
 * import Compression
 * import io.github.kotlinmania.rustlang.core.io.error.Error
 * import io.github.kotlinmania.rustlang.core.io.error.Result
 * import io.github.kotlinmania.rustlang.core.result.Result as RustResult
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.io.prelude.*
 *
 * // GzBuilder opens a file and writes a sample string using GzBuilder pattern
 * val f = when (val tryResult = File.create("examples/helloWorld.gz")) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
 * var gz = GzBuilder.new().filename("helloWorld.txt").comment("test file, please delete").write(f, Compression.default())
 * when (val tryResult = gz.writeAll("hello world".encodeToByteArray())) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
 * when (val tryResult = gz.finish()) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
 * return RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Unit)
 * ```
 */
public open class GzBuilder(
    internal var extra: Vec<UByte, Global>?,
    internal var filename: CString?,
    internal var comment: CString?,
    internal var operatingSystem: UByte?,
    internal var mtime: UInt,
) {
    /**
     * Configure the `mtime` field in the gzip header.
     */
    public open fun mtime(mtime: UInt): GzBuilder {
        this.mtime = mtime
        return this
    }

    /**
     * Configure the `operatingSystem` field in the gzip header.
     */
    public open fun operatingSystem(os: UByte): GzBuilder {
        this.operatingSystem = os
        return this
    }

    /**
     * Configure the `extra` field in the gzip header.
     */
    public open fun extra(extra: Vec<UByte, Global>): GzBuilder {
        this.extra = extra
        return this
    }

    /**
     * Configure the `filename` field in the gzip header.
     *
     * # Panics
     *
     * Panics if the `filename` slice contains a zero.
     */
    public open fun filename(filename: Vec<UByte, Global>): GzBuilder {
        this.filename = CString.new(filename).unwrap()
        return this
    }

    /**
     * Configure the `comment` field in the gzip header.
     *
     * # Panics
     *
     * Panics if the `comment` slice contains a zero.
     */
    public open fun comment(comment: Vec<UByte, Global>): GzBuilder {
        this.comment = CString.new(comment).unwrap()
        return this
    }

    /**
     * Consume this builder, creating a writer encoder in the process.
     *
     * The data written to the returned encoder will be compressed and then
     * written out to the supplied parameter `w`.
     */
    public open fun <W : Write<W>> write(w: W, lvl: Compression): GzEncoder<W> = gzEncoder(this.intoHeader(lvl), w, lvl)

    /**
     * Consume this builder, creating a reader encoder in the process.
     *
     * Data read from the returned encoder will be the compressed version of
     * the data read from the given reader.
     */
    public open fun <R : Read<R>> read(r: R, lvl: Compression): io.github.kotlinmania.flate2.gz.read.GzEncoder<R> = io.github.kotlinmania.flate2.gz.read.gzEncoder(this.bufRead(BufReader.new(r), lvl))

    /**
     * Consume this builder, creating a reader encoder in the process.
     *
     * Data read from the returned encoder will be the compressed version of
     * the data read from the given reader.
     */
    public open fun <R> bufRead(r: R, lvl: Compression): io.github.kotlinmania.flate2.gz.bufread.GzEncoder<R> where R : BufRead = io.github.kotlinmania.flate2.gz.bufread.gzEncoder(this.intoHeader(lvl), r, lvl)

    public open fun intoHeader(lvl: Compression): Vec<UByte, Global> {
        val extra = this.extra
        val filename = this.filename
        val comment = this.comment
        val operatingSystem = this.operatingSystem
        val mtime = this.mtime
        var flg = 0u.toUByte()
        val header = Vec.fromElem(0u.toUByte(), 10)
        if (extra != null) {
            val v = extra
            flg = flg or FEXTRA
            header.extend(run { val rawBits = (v.len().toUShort()).toUInt(); ubyteArrayOf(rawBits.toUByte(), (rawBits shr 8).toUByte()) })
            header.extend(v)
        }
        if (filename != null) {
            val filename1 = filename
            flg = flg or FNAME
            header.extend(filename1.asBytesWithNul().iter().copied())
        }
        if (comment != null) {
            val comment1 = comment
            flg = flg or FCOMMENT
            header.extend(comment1.asBytesWithNul().iter().copied())
        }
        header.set(0, 0x1fu.toUByte())
        header.set(1, 0x8bu.toUByte())
        header.set(2, 8u.toUByte())
        header.set(3, flg)
        header.set(4, mtime.toUByte())
        header.set(5, (mtime shr 8).toUByte())
        header.set(6, (mtime shr 16).toUByte())
        header.set(7, (mtime shr 24).toUByte())
        header.set(8, if (lvl.value >= Compression.best().value) {
            2u.toUByte()
        } else if (lvl.value <= Compression.fast().value) {
            4u.toUByte()
        } else {
            0u.toUByte()
        })
        // Typically this byte indicates what OS the gz stream was created on,
        // but in an effort to have cross-platform reproducible streams just
        // default this value to 255. I'm not sure that if we "correctly" set
        // this it'd do anything anyway...
        header.set(9, (operatingSystem ?: 255u.toUByte()))
        return header
    }

    public companion object {
        public fun default(): GzBuilder = GzBuilder(null, null, null, null, 0u)

        /**
         * Create a new blank builder with no header by default.
         */
        public fun new(): GzBuilder = GzBuilder.default()
    }
}
