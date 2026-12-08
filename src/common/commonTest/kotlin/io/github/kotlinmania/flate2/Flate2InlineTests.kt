package io.github.kotlinmania.flate2

import io.github.kotlinmania.rand.rng.Rng

// A DEFLATE-based stream compression/decompression library
//
// This library provides support for compression and decompression of
// DEFLATE-based streams:
//
// * the DEFLATE format itself
// * the zlib format
// * gzip
//
// These three formats are all closely related and largely only differ in their
// headers/footers. This crate has three types in each submodule for dealing
// with these three formats.
//
// # Implementation
//
// In addition to supporting three formats, this crate supports several different
// backends, controlled through this crate's *features flags*:
//
// * `default`, or `rustBackend` - this implementation currently uses the `minizOxide`
//   crate which is a port of `miniz.c` to Rust. This feature does not
//   require a C compiler, and only uses safe Rust code.
//
//   Note that the `rustBackend` feature may at some point be switched to use `zlib - rs`,
//   and that `minizOxide` should be used explicitly if this is not desired.
//
// * `zlib - rs` - this implementation utilizes the `zlib - rs` crate, a Rust rewrite of zlib.
//   This backend is the fastest, at the cost of some `unchecked` Rust code.
//
// Several backends implemented in C are also available.
// These are useful in case you are already using a specific C implementation
// and need the result of compression to be bit-identical.
// See the crate's README for details on the available C backends.
//
// The `zlib - rs` backend typically outperforms all the C implementations.
//
// # Feature Flags
//
// ## Ambiguous feature selection
//
// As Cargo features are additive, while backends are not, there is an order in which backends
// become active if multiple are selected.
//
// * zlib-ng
// * zlib-rs
// * cloudflareZlib
// * minizOxide
//
// # Organization
//
// This crate consists of three main modules: `bufread`, `read`, and `write`. Each module
// implements DEFLATE, zlib, and gzip for [std.io.BufRead] input types, [std.io.Read] input
// types, and [std.io.Write] output types respectively.
//
// Use the [mod.bufread] implementations if you can provide a `BufRead` type for the input.
// The `[UByte]` slice type implements the `BufRead` trait.
//
// The [mod.read] implementations conveniently wrap a `Read` type in a `BufRead` implementation.
// However, the `read` implementations may
// [read past the end of the input data](https://github.com/rust-lang/flate2-rs/issues/338),
// making the `Read` type useless for subsequent reads of the input. If you need to re-use the
// `Read` type, wrap it in a [std.io.BufReader], use the `bufread` implementations,
// and perform subsequent reads on the `BufReader`.
//
// The [mod.write] implementations are most useful when there is no way to create a `BufRead`
// type, notably when reading async iterators (streams).
//
// ```kotlin
// import flate2.write.GzDecoder
// import futures.Stream
// import io.github.kotlinmania.rustlang.core.io.error.Result
// import io.github.kotlinmania.rustlang.core.result.Result as RustResult
// import io.github.kotlinmania.rustlang.std.pin.pin
//
// fun <S> decompressGzipStream(stream: S): Result<Vec<UByte, Global>> where S : Stream<List<UByte>> {
//     var stream1 = pin(stream)
//     val w = Vec.new<UByte>()
//     var decoder = GzDecoder.new(w)
//     while (true) {
//         val matchVal = stream1.next()
//         if (matchVal == null) break
//         val input = matchVal
//         when (val tryResult = decoder.writeAll(input.asRef())) { is RustResult.Ok -> tryResult.okValue(); is RustResult.Err -> return RustResult.Err<Vec<UByte, Global>, io.github.kotlinmania.rustlang.core.io.error.Error>(tryResult.errValue()) }
//     }
//     return decoder.finish()
// }
// return RustResult.Ok<Unit, io.github.kotlinmania.rustlang.core.io.error.Error>(Unit)
// ```
//
// Note that types which operate over a specific trait often implement the mirroring trait as well.
// For example a `bufread.DeflateDecoder<T>` *also* implements the
// [Write] trait if `T: Write`. That is, the "dual trait" is forwarded directly
// to the underlying object if available.
//
// # About multi-member Gzip files
//
// While most `gzip` files one encounters will have a single *member* that can be read
// with the [GzDecoder], there may be some files which have multiple members.
//
// A [GzDecoder] will only read the first member of gzip data, which may unexpectedly
// provide partial results when a multi-member gzip file is encountered. `GzDecoder` is appropriate
// for data that is designed to be read as single members from a multi-member file. `bufread.GzDecoder`
// and `write.GzDecoder` also allow non-gzip data following gzip data to be handled.
//
// The [MultiGzDecoder] on the other hand will decode all members of a `gzip` file
// into one consecutive stream of bytes, which hides the underlying *members* entirely.
// If a file contains non-gzip data after the gzip data, MultiGzDecoder will
// emit an error after decoding the gzip data. This behavior matches the `gzip`,
// `gunzip`, and `zcat` command line tools.
//
// [GzDecoder]: bufread.GzDecoder
// [MultiGzDecoder]: bufread.MultiGzDecoder

public class Flate2InlineTests {
    @kotlin.test.Test
    public fun randomBytes(): Iterator<UByte> = Iter.repeat(Unit).map({ Rng().random() })
}
