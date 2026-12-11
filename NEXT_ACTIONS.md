# Immediate Actions - High-Value Files

Based on AST analysis, here are the concrete next steps.

## Summary

- **Files Present:** 13/21 (61.9%)
- **Function parity:** 292/399 matched (target 358) — 73.2%
- **Class/type parity:** 37/53 matched (target 52) — 69.8%
- **Combined symbol parity:** 329/452 matched (target 410) — 72.8%
- **Average inline-code cosine:** 0.30 (function body across 13 matched files)
- **Average documentation cosine:** 0.74 (doc text across 13 matched files)
- **Cheat-zeroed Files:** 0
- **Critical Issues:** 13 files with <0.60 function similarity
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

- **Target:** `mem.Mem`
- **Similarity:** 0.23
- **Dependents:** 7
- **Priority Score:** 7154607.5
- **Functions:** 23/38 matched (target 55)
- **Missing functions:** `new_with_window_bits`, `new_gzip`, `set_dictionary`, `set_dictionary`, `set_level`, `new_with_window_bits`, `new_gzip`, `set_dictionary`, `set_dictionary`, `from`, `from`, `issue51`, `reset`, `test_gzip_flate`, `test_error_message`
- **Types:** 8/8 matched (target 18)
- **Missing types:** _none_
- **Tests:** 0/4 matched

### 2. zio

- **Target:** `zio.Zio`
- **Similarity:** 0.15
- **Dependents:** 5
- **Priority Score:** 5113108.5
- **Functions:** 17/27 matched (target 31)
- **Missing functions:** `total_in`, `total_out`, `total_in`, `total_out`, `none`, `sync`, `none`, `sync`, `finish`, `finish`
- **Types:** 3/4 matched (target 3)
- **Missing types:** `Error`

### 3. gz.write

- **Target:** `write.Write`
- **Similarity:** 0.26
- **Dependents:** 4
- **Priority Score:** 4084007.5
- **Functions:** 29/37 matched (target 35)
- **Missing functions:** `decode_writer_one_chunk`, `decode_writer_partial_header`, `decode_writer_partial_header_filename`, `decode_writer_partial_header_comment`, `decode_writer_exact_header`, `decode_writer_partial_crc`, `decode_multi_writer`, `decode_extra_data`
- **Types:** 3/3 matched
- **Missing types:** _none_
- **Tests:** 0/8 matched

### 4. bufreader

- **Target:** `bufreader.Bufreader`
- **Similarity:** 0.26
- **Dependents:** 4
- **Priority Score:** 4001107.5
- **Functions:** 10/10 matched
- **Missing functions:** _none_
- **Types:** 1/1 matched
- **Missing types:** _none_

### 5. gz.bufread

- **Target:** `bufread.Bufread`
- **Similarity:** 0.34
- **Dependents:** 3
- **Priority Score:** 3013106.5
- **Functions:** 26/27 matched (target 28)
- **Missing functions:** `decode_extra_data`
- **Types:** 4/4 matched (target 9)
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 6. gz.read

- **Target:** `read.Read`
- **Similarity:** 0.32
- **Dependents:** 0
- **Priority Score:** 73406.8
- **Functions:** 24/30 matched (target 27)
- **Missing functions:** `new`, `set_position`, `write`, `flush`, `read`, `blocked_partial_header_read`
- **Types:** 3/4 matched (target 3)
- **Missing types:** `BlockingCursor`
- **Tests:** 0/6 matched

### 7. zlib.write

- **Target:** `zlib.write.Write`
- **Similarity:** 0.33
- **Dependents:** 0
- **Priority Score:** 12806.7
- **Functions:** 25/26 matched (target 27)
- **Missing functions:** `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 8. zlib.bufread

- **Target:** `zlib.bufread.Bufread`
- **Similarity:** 0.33
- **Dependents:** 0
- **Priority Score:** 12706.7
- **Functions:** 24/25 matched (target 24)
- **Missing functions:** `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 9. deflate.bufread

- **Target:** `deflate.bufread.Bufread`
- **Similarity:** 0.30
- **Dependents:** 0
- **Priority Score:** 12607.0
- **Functions:** 23/24 matched (target 23)
- **Missing functions:** `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 10. deflate.write

- **Target:** `deflate.write.Write`
- **Similarity:** 0.31
- **Dependents:** 0
- **Priority Score:** 12606.9
- **Functions:** 23/24 matched (target 25)
- **Missing functions:** `decode_extra_data`
- **Types:** 2/2 matched
- **Missing types:** _none_
- **Tests:** 0/1 matched

### 11. crc

- **Target:** `crc.Crc`
- **Similarity:** 0.27
- **Dependents:** 0
- **Priority Score:** 2607.3
- **Functions:** 23/23 matched (target 24)
- **Missing functions:** _none_
- **Types:** 3/3 matched
- **Missing types:** _none_

### 12. zlib.read

- **Target:** `zlib.read.Read`
- **Similarity:** 0.43
- **Dependents:** 0
- **Priority Score:** 2605.7
- **Functions:** 24/24 matched (target 26)
- **Missing functions:** _none_
- **Types:** 2/2 matched
- **Missing types:** _none_

### 13. deflate.read

- **Target:** `deflate.read.Read`
- **Similarity:** 0.41
- **Dependents:** 0
- **Priority Score:** 2305.9
- **Functions:** 21/21 matched (target 23)
- **Missing functions:** _none_
- **Types:** 2/2 matched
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
| `deflate.mod` | `deflate.Mod` | 0 | `deflate/mod.rs` | `deflate/Mod.kt` |
| `ffi.mod` | `ffi.Mod` | 0 | `ffi/mod.rs` | `ffi/Mod.kt` |
| `gz.mod` | `gz.Mod` | 0 | `gz/mod.rs` | `gz/Mod.kt` |
| `lib` | `Lib` | 0 | `lib.rs` | `Lib.kt` |
| `zlib.mod` | `zlib.Mod` | 0 | `zlib/mod.rs` | `zlib/Mod.kt` |

