# Immediate Actions - High-Value Files

Based on AST analysis, here are the concrete next steps.

## Summary

- **Files Present:** 17/21 (81.0%)
- **Function parity:** 258/470 matched (target 358) — 54.9%
- **Class/type parity:** 26/59 matched (target 78) — 44.1%
- **Combined symbol parity:** 284/529 matched (target 436) — 53.7%
- **Average inline-code cosine:** 0.18 (function body across 14 matched files)
- **Average documentation cosine:** 0.55 (doc text across 14 matched files)
- **Cheat-zeroed Files:** 3
- **Critical Issues:** 17 files with <0.60 function similarity
- **Needs Review:** 0 files with 0.60-0.84 function similarity
- **Excellent:** 0 files with >=0.85 function similarity

## Priority 1: Fix Incomplete High-Dependency Files

No incomplete high-dependency files detected.

## Priority 2: Port Missing High-Value Files

Critical missing files (>10 dependencies):

No missing high-value files detected.

## Detailed Work Items

Every matched file is listed below with function and type symbol parity.

### 1. mem

- **Target:** `flate2.Mem`
- **Similarity:** 0.12
- **Dependents:** 7
- **Priority Score:** 7074609.0
- **Functions:** 31/38 matched (target 72)
- **Missing functions:** `set_dictionary`, `set_dictionary`, `from`, `fmt`, `from`, `fmt`, `write_to_spare_capacity_of_vec`
- **Types:** 8/8 matched (target 17)
- **Missing types:** _none_
- **Tests:** 4/4 matched

### 2. zio

- **Target:** `flate2.Zio`
- **Similarity:** 0.12
- **Dependents:** 5
- **Priority Score:** 5113109.0
- **Functions:** 19/27 matched (target 32)
- **Missing functions:** `none`, `sync`, `none`, `sync`, `finish`, `read`, `finish`, `drop`
- **Types:** 1/4 matched (target 11)
- **Missing types:** `Ops`, `Error`, `Flush`

### 3. gz.write

- **Target:** `gz.Write`
- **Similarity:** 0.19
- **Dependents:** 4
- **Priority Score:** 4154008.0
- **Functions:** 25/37 matched (target 28)
- **Missing functions:** `gz_encoder`, `read`, `drop`, `read`, `decode_writer_one_chunk`, `decode_writer_partial_header`, `decode_writer_partial_header_filename`, `decode_writer_partial_header_comment`, `decode_writer_exact_header`, `decode_writer_partial_crc`, `decode_multi_writer`, `decode_extra_data`
- **Types:** 0/3 matched
- **Missing types:** `GzEncoder`, `GzDecoder`, `MultiGzDecoder`
- **Tests:** 0/8 matched

### 4. bufreader

- **Target:** `flate2.Bufreader`
- **Similarity:** 0.11
- **Dependents:** 4
- **Priority Score:** 4011109.0
- **Functions:** 9/10 matched (target 11)
- **Missing functions:** `fmt`
- **Types:** 1/1 matched
- **Missing types:** _none_

### 5. gz.bufread

- **Target:** `gz.Bufread`
- **Similarity:** 0.17
- **Dependents:** 3
- **Priority Score:** 3073108.2
- **Functions:** 20/27 matched (target 28)
- **Missing functions:** `write`, `flush`, `multi`, `write`, `flush`, `new`, `decode_extra_data`
- **Types:** 4/4 matched (target 10)
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 6. gz.read

- **Target:** `gz.Read`
- **Similarity:** 0.11
- **Dependents:** 0
- **Priority Score:** 263408.8
- **Functions:** 8/30 matched (target 9)
- **Missing functions:** `gz_encoder`, `new`, `read`, `write`, `flush`, `new`, `read`, `write`, `flush`, `new`, `get_ref`, `get_mut`, `into_inner`, `read`, `write`, `flush`, `new`, `set_position`, `write`, `flush`, `read`, `blocked_partial_header_read`
- **Types:** 0/4 matched (target 3)
- **Missing types:** `GzEncoder`, `GzDecoder`, `MultiGzDecoder`, `BlockingCursor`
- **Tests:** 0/6 matched

### 7. gz.mod

- **Target:** `gz.Mod [STUB]`
- **Similarity:** 0.00
- **Dependents:** 0
- **Priority Score:** 214310.0
- **Functions:** 18/38 matched (target 21)
- **Missing functions:** `mtime_as_datetime`, `from`, `bad_header`, `corrupt`, `write`, `read`, `buf_read`, `roundtrip`, `roundtrip_zero`, `roundtrip_big`, `roundtrip_big2`, `new`, `update_crc`, `crc`, `roundtrip_header`, `fields`, `keep_reading_after_end`, `qc_reader`, `test`, `flush_after_write`
- **Types:** 4/5 matched (target 12)
- **Missing types:** `Rfc1952Crc`
- **Tests:** 0/13 matched

### 8. deflate.mod

- **Target:** `deflate.Mod [STUB]`
- **Similarity:** 0.00
- **Dependents:** 0
- **Priority Score:** 131310.0
- **Functions:** 0/13 matched (target 0)
- **Missing functions:** `roundtrip`, `drop_writes`, `total_in`, `roundtrip2`, `roundtrip3`, `reset_writer`, `reset_reader`, `reset_decoder`, `zero_length_read_with_data`, `qc_reader`, `test`, `qc_writer`, `test`
- **Types:** 0/0 matched (target 1)
- **Missing types:** _none_
- **Tests:** 0/13 matched

### 9. zlib.read

- **Target:** `zlib.Read`
- **Similarity:** 0.20
- **Dependents:** 0
- **Priority Score:** 122608.0
- **Functions:** 14/24 matched (target 14)
- **Missing functions:** `new`, `new_with_compress`, `write`, `flush`, `new`, `new_with_buf`, `new_with_decompress`, `new_with_decompress_and_buf`, `write`, `flush`
- **Types:** 0/2 matched
- **Missing types:** `ZlibEncoder`, `ZlibDecoder`

### 10. zlib.mod

- **Target:** `zlib.Mod [STUB]`
- **Similarity:** 0.00
- **Dependents:** 0
- **Priority Score:** 111110.0
- **Functions:** 0/11 matched (target 0)
- **Missing functions:** `roundtrip`, `drop_writes`, `total_in`, `roundtrip2`, `roundtrip3`, `reset_decoder`, `bad_input`, `qc_reader`, `test`, `qc_writer`, `test`
- **Types:** 0/0 matched (target 1)
- **Missing types:** _none_
- **Tests:** 0/11 matched

### 11. zlib.write

- **Target:** `zlib.Write`
- **Similarity:** 0.23
- **Dependents:** 0
- **Priority Score:** 92807.7
- **Functions:** 19/26 matched (target 19)
- **Missing functions:** `new`, `new_with_compress`, `read`, `new`, `new_with_decompress`, `read`, `decode_extra_data`
- **Types:** 0/2 matched
- **Missing types:** `ZlibEncoder`, `ZlibDecoder`
- **Tests:** 0/1 matched

### 12. zlib.bufread

- **Target:** `zlib.Bufread`
- **Similarity:** 0.11
- **Dependents:** 0
- **Priority Score:** 92708.9
- **Functions:** 16/25 matched (target 18)
- **Missing functions:** `new`, `new_with_compress`, `write`, `flush`, `new`, `new_with_decompress`, `write`, `flush`, `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 13. deflate.read

- **Target:** `deflate.Read`
- **Similarity:** 0.23
- **Dependents:** 0
- **Priority Score:** 92307.7
- **Functions:** 14/21 matched (target 14)
- **Missing functions:** `new`, `write`, `flush`, `new`, `new_with_buf`, `write`, `flush`
- **Types:** 0/2 matched
- **Missing types:** `DeflateEncoder`, `DeflateDecoder`

### 14. deflate.bufread

- **Target:** `deflate.Bufread`
- **Similarity:** 0.12
- **Dependents:** 0
- **Priority Score:** 72608.8
- **Functions:** 17/24 matched (target 20)
- **Missing functions:** `new`, `write`, `flush`, `new`, `write`, `flush`, `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 15. deflate.write

- **Target:** `deflate.Write`
- **Similarity:** 0.25
- **Dependents:** 0
- **Priority Score:** 72607.5
- **Functions:** 19/24 matched (target 19)
- **Missing functions:** `new`, `read`, `new`, `read`, `decode_extra_data`
- **Types:** 0/2 matched
- **Missing types:** `DeflateEncoder`, `DeflateDecoder`
- **Tests:** 0/1 matched

### 16. lib

- **Target:** `flate2.Lib`
- **Similarity:** 0.38
- **Dependents:** 0
- **Priority Score:** 31006.2
- **Functions:** 6/9 matched (target 16)
- **Missing functions:** `_assert_send_sync`, `_assert_send_sync`, `random_bytes`
- **Types:** 1/1 matched (target 2)
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 17. crc

- **Target:** `flate2.Crc`
- **Similarity:** 0.15
- **Dependents:** 0
- **Priority Score:** 2608.5
- **Functions:** 23/23 matched (target 37)
- **Missing functions:** _none_
- **Types:** 3/3 matched (target 5)
- **Missing types:** _none_

## Success Criteria

For each file to be considered "complete":
- **Similarity ≥ 0.85** (Excellent threshold)
- All public APIs ported
- All tests ported
- Documentation ported
- port-lint header present

## Reexport / Wiring Modules

These files match `reexport_modules` patterns in `.ast_distance_config.json`. They are filtered out of
normal priority and missing-file ladders because they are wiring
modules, not direct logic ports. Consult them for call-site routing;
do not treat them as the next implementation target by default.

### Missing

| Source | Expected target | Deps | Source path | Expected path |
|--------|-----------------|------|-------------|---------------|
| `ffi.mod` | `ffi.Mod` | 0 | `ffi/mod.rs` | `ffi/Mod.kt` |

