package io.github.kotlinmania.flate2.ffi

import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.mem.mutPtrFromRustCast
import io.github.kotlinmania.rustlang.core.mem.rustDerefPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr
import io.github.kotlinmania.rustlang.core.ptr.mutptr.writeBytes
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.asMutPtr

internal fun initializeBuffer(output: MutableList<MaybeUninit<UByte>>): MutableList<UByte> {
    // SAFETY: Here we zero-initialize the output and cast it to [u8]
    return run {
        output.asMutPtr().writeBytes(0.toUByte(), output.size, UnresolvedTypeLayout<MaybeUninit<UByte>>())
        rustDerefPtr<MutableList<UByte>>(((mutPtrFromRustCast(output)).let { ptrSrc -> MutPtr(ptrSrc.rawAddress, ptrSrc.rawMeta) }))
    }
}

public fun ErrorMessage.fmt(f: StringBuilder): Result<Unit, Error> = this.get().fmt(f)
