// port-lint: source crc.rs
package io.github.kotlinmania.flate2.crc

import io.github.kotlinmania.crc32fast.Hasher
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.num.wrappingAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.io.prelude.*

// Simple CRC bindings backed by miniz.c

/**
 * The CRC calculated by a [CrcReader].
 *
 * [CrcReader]: struct.CrcReader.html
 */
public open class Crc(
    public var amt: UInt,
    public var hasher: Hasher,
) {
    /**
     * Returns the current crc32 checksum.
     */
    public open fun sum(): UInt = this.hasher.clone().finalize()

    /**
     * The number of bytes that have been used to calculate the CRC.
     * This value is only accurate if the amount is lower than 2<sup>32</sup>.
     */
    public open fun amount(): UInt = this.amt

    /**
     * Update the CRC with the bytes in `data`.
     */
    public open fun update(data: List<UByte>) {
        this.amt = this.amt.wrappingAdd(data.size.toUInt())
        this.hasher.update(data)
    }

    /**
     * Reset the CRC.
     */
    public open fun reset() {
        this.amt = 0u
        this.hasher.reset()
    }

    /**
     * Combine the CRC with the CRC for the subsequent block of bytes.
     */
    public open fun combine(additionalCrc: Crc) {
        this.amt = this.amt.wrappingAdd(additionalCrc.amt)
        this.hasher.combine(additionalCrc.hasher)
    }

    public companion object {
        public fun default(): Crc = Crc(0u, null as Hasher)

        /**
         * Create a new CRC.
         */
        public fun new(): Crc = Crc.default()
    }
}

/**
 * A wrapper around a [Read] that calculates the CRC.
 *
 * [Read]: https://doc.rust-lang.org/std/io/trait.Read.html
 */
public open class CrcReader<R>(
    public var inner: R,
    internal var crc: Crc,
) {
    /**
     * Get the Crc for this `CrcReader`.
     */
    public open fun crc(): Crc = this.crc

    /**
     * Get the reader that is wrapped by this `CrcReader`.
     */
    public open fun intoInner(): R = this.inner

    /**
     * Get the reader that is wrapped by this `CrcReader` by reference.
     */
    public open fun getRef(): R = this.inner

    /**
     * Get a mutable reference to the reader that is wrapped by this `CrcReader`.
     */
    public open fun getMut(): kotlin.reflect.KMutableProperty0<R> {
        return this::inner
    }

    /**
     * Reset the Crc in this `CrcReader`.
     */
    public open fun reset() {
        this.crc.reset()
    }

    public companion object {
        /**
         * Create a new `CrcReader`.
         */
        public fun <R : Read<R>> new(r: R): CrcReader<R> = CrcReader(inner = r, crc = Crc.new())
    }
}

public fun <R : Read<R>> CrcReader<R>.read(into: MutableList<UByte>): Result<Int, Error> {
    val amt = when (val tryResult = this.inner.read(into)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
    this.crc.update(((into).subList(0, amt)))
    return Result.Ok<Int, Error>(amt)
}

public fun <R : BufRead> CrcReader<R>.fillBuf(): Result<List<UByte>, Error> = this.inner.fillBuf()

public fun <R : BufRead> CrcReader<R>.consume(amt: Int) {
    when (val matchVal = this.inner.fillBuf()) {
        is Result.Ok -> {
            val data = matchVal.okValue()
            this.crc.update(data[0 until amt])
        }
        else -> {}
    }
    this.inner.consume(amt)
}

/**
 * A wrapper around a [Write] that calculates the CRC.
 *
 * [Write]: https://doc.rust-lang.org/std/io/trait.Write.html
 */
public open class CrcWriter<W>(
    public var inner: W,
    internal var crc: Crc,
) {
    /**
     * Get the Crc for this `CrcWriter`.
     */
    public open fun crc(): Crc = this.crc

    /**
     * Get the writer that is wrapped by this `CrcWriter`.
     */
    public open fun intoInner(): W = this.inner

    /**
     * Get the writer that is wrapped by this `CrcWriter` by reference.
     */
    public open fun getRef(): W = this.inner

    /**
     * Get a mutable reference to the writer that is wrapped by this `CrcWriter`.
     */
    public open fun getMut(): kotlin.reflect.KMutableProperty0<W> {
        return this::inner
    }

    /**
     * Reset the Crc in this `CrcWriter`.
     */
    public open fun reset() {
        this.crc.reset()
    }

    public companion object {
        /**
         * Create a new `CrcWriter`.
         */
        public fun <W : Write<W>> new(w: W): CrcWriter<W> = CrcWriter(inner = w, crc = Crc.new())
    }
}

public fun <W : Write<W>> CrcWriter<W>.write(buf: List<UByte>): Result<Int, Error> {
    val amt = when (val tryResult = this.inner.write(buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Int, Error>(tryResult.errValue()) }
    this.crc.update(((buf).subList(0, amt)))
    return Result.Ok<Int, Error>(amt)
}

public fun <W : Write<W>> CrcWriter<W>.flush(): Result<Unit, Error> = this.inner.flush()
