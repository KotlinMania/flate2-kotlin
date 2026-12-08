// port-lint: source ffi/c.rs
package io.github.kotlinmania.flate2.ffi.c

import io.github.kotlinmania.flate2.Compression
import io.github.kotlinmania.flate2.ffi.Backend
import io.github.kotlinmania.flate2.ffi.DeflateBackend
import io.github.kotlinmania.flate2.ffi.InflateBackend
import io.github.kotlinmania.flate2.mem.CompressError
import io.github.kotlinmania.flate2.mem.DecompressError
import io.github.kotlinmania.flate2.mem.FlushCompress
import io.github.kotlinmania.flate2.mem.FlushDecompress
import io.github.kotlinmania.flate2.mem.Status
import io.github.kotlinmania.flate2.mem.compressFailed
import io.github.kotlinmania.flate2.mem.decompressFailed
import io.github.kotlinmania.flate2.mem.decompressNeedDict
import io.github.kotlinmania.libz.*
import io.github.kotlinmania.libzsys.deflateInit2
import io.github.kotlinmania.libzsys.inflateInit2
import io.github.kotlinmania.rustlang.alloc.alloc.alloc
import io.github.kotlinmania.rustlang.alloc.alloc.dealloc
import io.github.kotlinmania.rustlang.alloc.boxed.Box
import io.github.kotlinmania.rustlang.alloc.boxed.fromRaw
import io.github.kotlinmania.rustlang.alloc.boxed.intoRaw
import io.github.kotlinmania.rustlang.alloc.boxed.new
import io.github.kotlinmania.rustlang.core.alloc.layout.Layout
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.ffi.cstr.CStr
import io.github.kotlinmania.rustlang.core.ffi.primitives.CInt
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.marker.PhantomData
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.alignOf
import io.github.kotlinmania.rustlang.core.mem.drop
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.mem.mutPtrFromRustCast
import io.github.kotlinmania.rustlang.core.mem.rustDerefPtr
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.ptr.MutPtr
import io.github.kotlinmania.rustlang.core.ptr.constptr.add
import io.github.kotlinmania.rustlang.core.ptr.constptr.isNull
import io.github.kotlinmania.rustlang.core.ptr.constptr.offset
import io.github.kotlinmania.rustlang.core.ptr.mutptr.add
import io.github.kotlinmania.rustlang.core.ptr.mutptr.isNull
import io.github.kotlinmania.rustlang.core.ptr.mutptr.offset
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.asMutPtr
import io.github.kotlinmania.rustlang.core.slice.asPtr
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.libz.ZStream as MzStream
import io.github.kotlinmania.libz.Z_BUF_ERROR as MZ_BUF_ERROR
import io.github.kotlinmania.libz.Z_DATA_ERROR as MZ_DATA_ERROR
import io.github.kotlinmania.libz.Z_DEFAULT_STRATEGY as MZ_DEFAULT_STRATEGY
import io.github.kotlinmania.libz.Z_DEFLATED as MZ_DEFLATED
import io.github.kotlinmania.libz.Z_MEM_ERROR as MZ_MEM_ERROR
import io.github.kotlinmania.libz.Z_NEED_DICT as MZ_NEED_DICT
import io.github.kotlinmania.libz.Z_OK as MZ_OK
import io.github.kotlinmania.libz.Z_STREAM_END as MZ_STREAM_END
import io.github.kotlinmania.libz.Z_STREAM_ERROR as MZ_STREAM_ERROR

// Implementation for C backends.

public open class ErrorMessage(
    public var value: String?,
) {
    public var field0: String?
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): ErrorMessage = ErrorMessage(value)

    public open fun get(): String? = this.value

    public companion object {
        public fun default(): ErrorMessage = ErrorMessage(null)
    }
}

public open class StreamWrapper internal constructor(
    innerCtorArg: MutPtr,
) : AutoCloseable {
    // SAFETY: The field `inner` must always be accessed as a raw pointer,
    // since it points to a cyclic structure, and it must never be copied
    // by Rust.
    public var inner: MutPtr = innerCtorArg
        internal set

    override fun close() {
        this.drop()
    }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("StreamWrapper"); Result.Ok<Unit, Error>(Unit) }

    public open fun drop() {
        // SAFETY: At this point, every other allocation for struct has been freed by
        // `inflateEnd` or `deflateEnd`, and no copies of `inner` are retained by `C`,
        // so it is safe to drop the struct as long as the user respects the invariant that
        // `inner` must never be copied by Rust.
        drop(Box.fromRaw(this.inner))
    }

    public companion object {
        public fun typeLayout(): TypeLayout<StreamWrapper> =
            object : TypeLayout<StreamWrapper> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): StreamWrapper =
                    StreamWrapper(
                        (PrimitiveLayouts.mutPtrLayout(64)).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: StreamWrapper) {
                    (PrimitiveLayouts.mutPtrLayout(64)).writeNative(addr, value.inner)
                }
                override fun readBytes(buf: ByteArray, offset: Int): StreamWrapper =
                    StreamWrapper(
                        (PrimitiveLayouts.mutPtrLayout(64)).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: StreamWrapper) {
                    (PrimitiveLayouts.mutPtrLayout(64)).writeBytes(buf, offset, value.inner)
                }
            }

        public operator fun invoke(
            inner: MutPtr,
        ): StreamWrapper = StreamWrapper(
            innerCtorArg = inner,
        )

        public fun default(): StreamWrapper {
            // SAFETY: The field `state` will be initialized across the FFI to
            // point to the opaque type `mzInternalState`, which will contain a copy
            // of `inner`. This cyclic structure breaks the uniqueness invariant of
            // mzStream, so we must use a raw pointer instead of Holder<mzStream>.
            return StreamWrapper(inner = Box.intoRaw(Box.new(MzStream(nextIn = MutPtr(0L), availIn = 0, totalIn = 0, nextOut = MutPtr(0L), availOut = 0, totalOut = 0, msg = MutPtr(0L), adler = 0, dataType = 0, reserved = 0, opaque = MutPtr(0L), state = MutPtr(0L), zalloc = ::zalloc, zfree = ::zfree))))
        }
    }
}

public val ALIGN: Int = alignOf<Int>(typeLayoutT = PrimitiveLayouts.USIZE32)

internal fun alignUp(size: Int, align: Int): Int = (size + align - 1) and (align - 1).inv()

public fun zalloc(ptr: MutPtr, items: UInt, itemSize: UInt): MutPtr {
    // We need to multiply `items` and `itemSize` to get the actual desired
    // allocation size. Since `zfree` doesn't receive a size argument we
    // also need to allocate space for a `Int` as a header so we can store
    // how large the allocation is to deallocate later.
    val size =
        when (val matchVal = items.checkedMul(itemSize)?.let({ i -> Int.tryFrom(i).ok() })?.let({ size -> alignUp(size, ALIGN) })?.let({ i -> i.checkedAdd(sizeOf<Int>(typeLayoutT = PrimitiveLayouts.USIZE32)) })) {
            null -> { return MutPtr(0L) }
            else -> {
                val i = matchVal
                i
            }
        }
    // Make sure the `size` isn't too big to fail `Layout`s restrictions
    val layout1 =
        run {
            val matchVal1 = Layout.fromSizeAlign(size, ALIGN)
            when (matchVal1) { is Result.Ok -> {
                val layout = matchVal1.okValue()
                layout
            }; is Result.Err -> {
                return MutPtr(0L)
            } }
        }
    return run {
        // Allocate the data, and if successful store the size we allocated
        // at the beginning and then return an offset pointer.
        val ptr1 = mutPtrFromRustCast(alloc(layout1))
        if (ptr1.isNull()) {
            return MutPtr(ptr1.rawAddress, ptr1.rawMeta)
        }
        (PrimitiveLayouts.USIZE32).writeNative((ptr1).rawAddress, size)
        (ptr1.add(1, PrimitiveLayouts.USIZE32)).let { ptrSrc -> MutPtr(ptrSrc.rawAddress, ptrSrc.rawMeta) }
    }
}

public fun zfree(ptr: MutPtr, address: MutPtr) {
    run {
        // Move our address being freed back one pointer, read the size we
        // stored in `zalloc`, and then free it using the standard Rust
        // allocator.
        val ptr1 = (MutPtr(address.rawAddress, address.rawMeta)).offset(-1, PrimitiveLayouts.USIZE32)
        val size = (PrimitiveLayouts.USIZE32).readNative((ptr1).rawAddress)
        val layout = Layout.fromSizeAlignUnchecked(size, ALIGN)
        dealloc(MutPtr(ptr1.rawAddress, ptr1.rawMeta), layout)
    }
}

/**
 * Trait used to call the right destroy/end function on the inner
 * stream object on drop.
 */
public interface Direction {
    public fun destroy(stream: MutPtr): CInt
}

public object DirCompress : Direction {
    public override fun destroy(stream: MutPtr): CInt = mzDeflateEnd(stream)
}

public object DirDecompress : Direction {
    public override fun destroy(stream: MutPtr): CInt = mzInflateEnd(stream)
}

public open class Stream<D : Direction> internal constructor(
    public var streamWrapper: StreamWrapper,
    public var totalIn: ULong,
    public var totalOut: ULong,
    markerCtorArg: PhantomData<D>,
) {
    public var marker: PhantomData<D> = markerCtorArg
        internal set

    public open fun msg(): ErrorMessage {
        // SAFETY: The field `inner` must always be accessed as a raw pointer,
        // since it points to a cyclic structure. No copies of `inner` can be
        // retained for longer than the scope of `self`.
        val msg = rustDerefPtr<MzStream>(this.streamWrapper.inner).msg
        return ErrorMessage(if (msg.isNull()) {
            null
        } else {
            val s = CStr.fromPtr(msg)
            fromUtf8(s.toBytes()).ok()
        })
    }

    public open fun drop(destroyDFn: (MutPtr) -> CInt) {
        run {
            destroyDFn(this.streamWrapper.inner)
        }
    }

    public companion object {
        public fun <D : Direction> typeLayout(): TypeLayout<Stream<D>> =
            object : TypeLayout<Stream<D>> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 24L
                override fun readNative(addr: Long): Stream<D> =
                    Stream(
                        (StreamWrapper.typeLayout()).readNative(addr),
                        (PrimitiveLayouts.U64).readNative(addr + 8L),
                        (PrimitiveLayouts.U64).readNative(addr + 16L),
                        (PhantomData.typeLayout<D>()).readNative(addr + 24L),
                    )
                override fun writeNative(addr: Long, value: Stream<D>) {
                    (StreamWrapper.typeLayout()).writeNative(addr, value.streamWrapper)
                    (PrimitiveLayouts.U64).writeNative(addr + 8L, value.totalIn)
                    (PrimitiveLayouts.U64).writeNative(addr + 16L, value.totalOut)
                    (PhantomData.typeLayout<D>()).writeNative(addr + 24L, value.marker)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Stream<D> =
                    Stream(
                        (StreamWrapper.typeLayout()).readBytes(buf, offset),
                        (PrimitiveLayouts.U64).readBytes(buf, offset + 8),
                        (PrimitiveLayouts.U64).readBytes(buf, offset + 16),
                        (PhantomData.typeLayout<D>()).readBytes(buf, offset + 24),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Stream<D>) {
                    (StreamWrapper.typeLayout()).writeBytes(buf, offset, value.streamWrapper)
                    (PrimitiveLayouts.U64).writeBytes(buf, offset + 8, value.totalIn)
                    (PrimitiveLayouts.U64).writeBytes(buf, offset + 16, value.totalOut)
                    (PhantomData.typeLayout<D>()).writeBytes(buf, offset + 24, value.marker)
                }
            }

        public operator fun <D : Direction> invoke(
            streamWrapper: StreamWrapper,
            totalIn: ULong,
            totalOut: ULong,
            marker: PhantomData<D>,
        ): Stream<D> = Stream<D>(
            streamWrapper = streamWrapper,
            totalIn = totalIn,
            totalOut = totalOut,
            markerCtorArg = marker,
        )
    }
}

public open class Inflate internal constructor(
    innerCtorArg: Stream<DirDecompress>,
) : InflateBackend<Inflate>, Backend {
    public var inner: Stream<DirDecompress> = innerCtorArg
        internal set

    public open fun decompressInner(input: List<UByte>, outputPtr: MutPtr, outputLen: Int, flush: FlushDecompress): Result<Status, DecompressError> {
        val raw = this.inner.streamWrapper.inner
        // SAFETY: The field `inner` must always be accessed as a raw pointer,
        // since it points to a cyclic structure. No copies of `inner` can be
        // retained for longer than the scope of `self`.
        return run {
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.msg = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            ((input.asPtr()).let { ptrSrc -> MutPtr(ptrSrc.rawAddress, ptrSrc.rawMeta) }).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (input.size.min(UInt.MAX_VALUE.toInt()).toUInt()).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (outputPtr).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (outputLen.min(UInt.MAX_VALUE.toInt()).toUInt()).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            val rc = mzInflate(raw, flush.toInt())
            // Unfortunately the total counters provided by zlib might be only
            // 32 bits wide and overflow while processing large amounts of data.
            this.inner.totalIn += ((rustDerefPtr<MzStream>(raw).nextIn).toInt() - input.asPtr().rawAddress.toInt()).toULong()
            this.inner.totalOut += ((rustDerefPtr<MzStream>(raw).nextOut).toInt() - outputPtr.rawAddress.toInt()).toULong()
            // reset these pointers so we don't accidentally read them later
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availIn = 0; targetLayout.writeNative(targetPtr.rawAddress, currentValue) }
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availOut = 0; targetLayout.writeNative(targetPtr.rawAddress, currentValue) }
            when (rc) {
                MZ_DATA_ERROR, MZ_STREAM_ERROR, MZ_MEM_ERROR -> {
                    decompressFailed(this.inner.msg())
                }
                MZ_OK -> Result.Ok<Status, DecompressError>(Status.Ok)
                MZ_BUF_ERROR -> Result.Ok<Status, DecompressError>(Status.BufError)
                MZ_STREAM_END -> Result.Ok<Status, DecompressError>(Status.StreamEnd)
                MZ_NEED_DICT -> decompressNeedDict((rustDerefPtr<MzStream>(raw).adler).toUInt())
                else -> {
                    val c = rc
                    error("unknown return code: $c")
                }
            }
        }
    }

    public override fun make(zlibHeader: Boolean, windowBits: UByte): Inflate = Companion.make(zlibHeader, windowBits)

    public override fun decompress(input: List<UByte>, output: MutableList<UByte>, flush: FlushDecompress): Result<Status, DecompressError> = this.decompressInner(input, output.asMutPtr(), output.size, flush)

    public override fun decompressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushDecompress): Result<Status, DecompressError> = this.decompressInner(input, output.asMutPtr(), output.size, flush)

    public override fun reset(zlibHeader: Boolean) {
        val bits =
            if (zlibHeader) {
                MZ_DEFAULT_WINDOW_BITS
            } else {
                -MZ_DEFAULT_WINDOW_BITS
            }
        run {
            inflateReset2(this.inner.streamWrapper.inner, bits)
        }
        this.inner.totalOut = 0uL
        this.inner.totalIn = 0uL
    }

    public override fun totalIn(): ULong = this.inner.totalIn

    public override fun totalOut(): ULong = this.inner.totalOut

    public companion object {
        public operator fun invoke(
            inner: Stream<DirDecompress>,
        ): Inflate = Inflate(
            innerCtorArg = inner,
        )

        public fun make(zlibHeader: Boolean, windowBits: UByte): Inflate =
            run {
                val state = StreamWrapper.default()
                val ret =
                    mzInflateInit2(state.inner, if (zlibHeader) {
                        windowBits.toInt()
                    } else {
                        -(windowBits.toInt())
                    })
                check(ret == 0)
                Inflate(inner = Stream<DirDecompress>(streamWrapper = state, totalIn = 0uL, totalOut = 0uL, marker = PhantomData))
            }
    }
}

public open class Deflate internal constructor(
    innerCtorArg: Stream<DirCompress>,
) : DeflateBackend<Deflate>, Backend {
    public var inner: Stream<DirCompress> = innerCtorArg
        internal set

    public open fun compressInner(input: List<UByte>, outputPtr: MutPtr, outputLen: Int, flush: FlushCompress): Result<Status, CompressError> {
        val raw = this.inner.streamWrapper.inner
        // SAFETY: The field `inner` must always be accessed as a raw pointer,
        // since it points to a cyclic structure. No copies of `inner` can be
        // retained for longer than the scope of `self`.
        return run {
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.msg = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            ((input.asPtr()).let { ptrSrc -> MutPtr(ptrSrc.rawAddress, ptrSrc.rawMeta) }).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (input.size.min(UInt.MAX_VALUE.toInt()).toUInt()).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (outputPtr).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (outputLen.min(UInt.MAX_VALUE.toInt()).toUInt()).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            val rc = mzDeflate(raw, flush.toInt())
            // Unfortunately the total counters provided by zlib might be only
            // 32 bits wide and overflow while processing large amounts of data.
            this.inner.totalIn += ((rustDerefPtr<MzStream>(raw).nextIn).toInt() - input.asPtr().rawAddress.toInt()).toULong()
            this.inner.totalOut += ((rustDerefPtr<MzStream>(raw).nextOut).toInt() - outputPtr.rawAddress.toInt()).toULong()
            // reset these pointers so we don't accidentally read them later
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextIn = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availIn = 0; targetLayout.writeNative(targetPtr.rawAddress, currentValue) }
            (MutPtr(0L)).let { __rustFieldValue -> (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.nextOut = __rustFieldValue; targetLayout.writeNative(targetPtr.rawAddress, currentValue) } }
            (raw).let { targetPtr -> val targetLayout = UnresolvedTypeLayout<MzStream>(); val currentValue = targetLayout.readNative(targetPtr.rawAddress); currentValue.availOut = 0; targetLayout.writeNative(targetPtr.rawAddress, currentValue) }
            when (rc) {
                MZ_OK -> Result.Ok<Status, CompressError>(Status.Ok)
                MZ_BUF_ERROR -> Result.Ok<Status, CompressError>(Status.BufError)
                MZ_STREAM_END -> Result.Ok<Status, CompressError>(Status.StreamEnd)
                MZ_STREAM_ERROR -> compressFailed(this.inner.msg())
                else -> {
                    val c = rc
                    error("unknown return code: $c")
                }
            }
        }
    }

    public override fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate = Companion.make(level, zlibHeader, windowBits)

    public override fun compress(input: List<UByte>, output: MutableList<UByte>, flush: FlushCompress): Result<Status, CompressError> = this.compressInner(input, output.asMutPtr(), output.size, flush)

    public override fun compressUninit(input: List<UByte>, output: MutableList<MaybeUninit<UByte>>, flush: FlushCompress): Result<Status, CompressError> = this.compressInner(input, output.asMutPtr(), output.size, flush)

    public override fun reset() {
        this.inner.totalIn = 0uL
        this.inner.totalOut = 0uL
        val rc = mzDeflateReset(this.inner.streamWrapper.inner)
        check(rc == MZ_OK)
    }

    public override fun totalIn(): ULong = this.inner.totalIn

    public override fun totalOut(): ULong = this.inner.totalOut

    public companion object {
        public operator fun invoke(
            inner: Stream<DirCompress>,
        ): Deflate = Deflate(
            innerCtorArg = inner,
        )

        public fun make(level: Compression, zlibHeader: Boolean, windowBits: UByte): Deflate =
            run {
                val state = StreamWrapper.default()
                val ret =
                    mzDeflateInit2(state.inner, level.value.toInt(), MZ_DEFLATED, if (zlibHeader) {
                        windowBits.toInt()
                    } else {
                        -(windowBits.toInt())
                    }, 8, MZ_DEFAULT_STRATEGY)
                check(ret == 0)
                Deflate(inner = Stream<DirCompress>(streamWrapper = state, totalIn = 0uL, totalOut = 0uL, marker = PhantomData))
            }
    }
}

public val MZ_DEFAULT_WINDOW_BITS: CInt = 15

public fun mzDeflateInit2(stream: MutPtr, level: CInt, method: CInt, windowBits: CInt, memLevel: CInt, strategy: CInt): CInt = deflateInit2(stream, level, method, windowBits, memLevel, strategy, zlibVersion(), sizeOf<MzStream>(typeLayoutT = UnresolvedTypeLayout<MzStream>()))

public fun mzInflateInit2(stream: MutPtr, windowBits: CInt): CInt = inflateInit2(stream, windowBits, zlibVersion(), sizeOf<MzStream>(typeLayoutT = UnresolvedTypeLayout<MzStream>()))
