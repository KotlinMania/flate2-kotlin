// port-lint: tests gz/read.rs
package io.github.kotlinmania.flate2.gz.read

import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.io.read.Read
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.io.error.Error
import io.github.kotlinmania.rustlang.core.io.error.ErrorKind
import io.github.kotlinmania.rustlang.core.io.error.Result
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.std.io.prelude.*
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

// a cursor turning EOF into blocking errors
public open class BlockingCursor internal constructor(
    cursorCtorArg: Cursor<Vec<UByte, Global>>,
) : Write<BlockingCursor>, Read<BlockingCursor> {
    public var cursor: Cursor<Vec<UByte, Global>> = cursorCtorArg
        internal set

    public open fun setPosition(pos: ULong) {
        this.cursor.setPosition(pos)
    }

    public override fun write(buf: List<UByte>): Result<Int> = this.cursor.write(buf)

    public override fun flush(): Result<Unit> = this.cursor.flush()

    public override fun read(buf: MutableList<UByte>): Result<Int> {
        // use the cursor, except it turns eof into blocking error
        val r = this.cursor.read(buf)
        when {
            r is RustResult.Err -> {
                val err = r.errValue()
                if (err.kind() == ErrorKind.UnexpectedEof) {
                    return RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(Error.from(ErrorKind.WouldBlock))
                }
            }
            r is RustResult.Ok && r.okValue() == 0 -> {
                // regular EOF turned into blocking error
                return RustResult.Err<Int, io.github.kotlinmania.rustlang.core.io.error.Error>(Error.from(ErrorKind.WouldBlock))
            }
            r is RustResult.Ok -> {}
            else -> error("unreachable")
        }
        return r
    }

    public companion object {
        public operator fun invoke(
            cursor: Cursor<Vec<UByte, Global>>,
        ): BlockingCursor = BlockingCursor(
            cursorCtorArg = cursor,
        )

        public fun new(): BlockingCursor = BlockingCursor(cursor = Cursor.new(Vec.new()))
    }
}

public class ReadInlineTests {
    @kotlin.test.Test
    public fun blockedPartialHeaderRead() {
        // this is a reader which receives data afterwards
        val r = BlockingCursor.new()
        val data = Vec.from(listOf(1, 2, 3))
        run {
            val matchVal = r.writeAll(data)
            when (matchVal) { is RustResult.Ok -> {}; is RustResult.Err -> {
                error("Unexpected result for write_all")
            } }
        }
        r.setPosition(0)
        // this is unused except for the buffering
        val decoder = GzDecoder.new(r)
        val out = Vec.withCapacity(7)
        when (val matchVal1 = decoder.read(out)) {
            is RustResult.Err -> {
                val e = matchVal1.errValue()
                check(e.kind() == ErrorKind.WouldBlock)
            }
            else -> {
                error("Unexpected result for decoder.read")
            }
        }
    }
}
