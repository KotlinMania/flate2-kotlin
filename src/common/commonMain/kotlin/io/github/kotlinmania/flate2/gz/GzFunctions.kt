@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.flate2.gz

import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.io.bufread.BufRead
import io.github.kotlinmania.rustlang.alloc.io.error.new
import io.github.kotlinmania.rustlang.alloc.io.read.Read
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.io.error.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

// Attempt to fill the `buffer` from `r`. Return the number of bytes read.
// Return an error if EOF is read before the buffer is full.  This differs
// from `read` in that Ok(0) means that more data may be available.
internal fun <R : Read<R>> readInto(r: R, buffer: MutableList<UByte>): Result<Int> {
    check(!buffer.isEmpty())
    return run {
        val matchVal = r.read(buffer)
        when {
            matchVal is RustResult.Ok && matchVal.okValue() == 0 -> RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(io.github.kotlinmania.rustlang.core.io.error.Error.from(ErrorKind.UnexpectedEof))
            matchVal is RustResult.Ok -> {
                val n = matchVal.okValue()
                RustResult.Ok<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(n)
            }
            matchVal is RustResult.Err && matchVal.errValue().kind() == ErrorKind.Interrupted -> RustResult.Ok<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(0)
            matchVal is RustResult.Err -> {
                val e = matchVal.errValue()
                RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(e)
            }
            else -> error("unreachable")
        }
    }
}

// Read `r` up to the first nul byte, pushing non-nul bytes to `buffer`.
internal fun <R : BufRead> readToNul(r: R, buffer: Vec<UByte, Global>): Result<Unit> {
    val bytes = r.bytes()
    while (true) {
        run {
            val matchVal = when (val tryResult = bytes.next().transpose()) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
            when {
                matchVal != null && matchVal == 0 -> { return RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Unit) }
                matchVal != null && buffer.len() == MAX_HEADER_BUF -> {
                    return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Error.new(ErrorKind.InvalidInput, "gzip header field too long"))
                }
                matchVal != null -> {
                    val byte = matchVal
                    buffer.push(byte)
                }
                else -> {
                    return RustResult.Err<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(io.github.kotlinmania.rustlang.core.io.error.Error.from(ErrorKind.UnexpectedEof))
                }
            }
        }
    }
}

internal fun parseLeU16(buffer: UByteArray): UShort = run { val bytesTmp0 = buffer; ((bytesTmp0[1].toInt() shl 8) or bytesTmp0[0].toInt()).toUShort() }

internal fun badHeader(): Error = Error.new(ErrorKind.InvalidInput, "invalid gzip header")

internal fun corrupt(): Error = Error.new(ErrorKind.InvalidInput, "corrupt gzip stream does not have a matching checksum")
