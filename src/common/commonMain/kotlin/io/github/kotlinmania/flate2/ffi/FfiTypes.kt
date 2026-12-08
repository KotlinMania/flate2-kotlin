package io.github.kotlinmania.flate2.ffi

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.mem.Status
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Traits specifying the interface of the backends.
 *
 * Sync + Send are added as a condition to ensure they are available
 * for the frontend.
 */
public interface Backend {
    public fun totalIn(): ULong

    public fun totalOut(): ULong
}

public interface InflateBackend<T> : Backend {
    public fun make(zlibHeader: Boolean, windowBits: UByte): T

    public fun decompress(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError>

    public fun decompressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushDecompress): Result<Status, DecompressError> = this.decompress(input, initializeBuffer(output), flush)

    public fun reset(zlibHeader: Boolean)
}

public interface DeflateBackend<T> : Backend {
    public fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): T

    public fun compress(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError>

    public fun compressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushCompress): Result<Status, CompressError> = this.compress(input, initializeBuffer(output), flush)

    public fun reset()
}
