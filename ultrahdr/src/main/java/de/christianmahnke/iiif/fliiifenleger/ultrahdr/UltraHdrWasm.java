// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Christian Mahnke

// src/main/java/de/christianmahnke/iiif/fliiifenleger/ultrahdr/UltraHdrWasm.java
package de.christianmahnke.iiif.fliiifenleger.ultrahdr;

import de.christianmahnke.iiif.fliiifenleger.wasm.WasmEngine;
import de.christianmahnke.iiif.fliiifenleger.wasm.WasmMemory;
import de.christianmahnke.iiif.fliiifenleger.wasm.WasmModule;

import java.io.IOException;

/**
 * Low-level binding to the {@code ultrahdr_wasm} WASM module.
 *
 * <p>Each public method corresponds to one {@code #[no_mangle] pub extern "C"}
 * export from the Rust wrapper crate.  The engine executes the module via the
 * shared {@link WasmEngine} layer (Chicory by default, GraalWasm on GraalVM).
 *
 * <p><b>Important:</b> the ultrahdr codec keeps process-global state — only
 * ONE {@code UltraHdrWasm} instance should be alive per JVM, and concurrent
 * use must be routed through a single thread (see {@link GainMapCodec}).
 *
 * <p>This class is {@link java.io.Closeable}; always call {@link #close()} (or use
 * try-with-resources) to release the engine.
 */
public class UltraHdrWasm extends WasmModule {

    // ── Construction ──────────────────────────────────────────────────────────

    /**
     * Load the WASM module from a file on the local file system.
     *
     * @param wasmPath Path to {@code ultrahdr_wasm.wasm}.
     * @throws IOException if the file cannot be read or the module is invalid.
     */
    public UltraHdrWasm(java.nio.file.Path wasmPath) throws IOException {
        super(wasmPath);
    }

    /**
     * Load the WASM module from a raw byte array with the engine selected by
     * the {@code wasm.engine} system property (or {@code auto}).
     *
     * @param wasmBytes Raw WASM binary bytes.
     * @throws IOException if the module cannot be loaded by any engine.
     */
    public UltraHdrWasm(byte[] wasmBytes) throws IOException {
        super(wasmBytes);
    }

    /**
     * Load the WASM module from a raw byte array, using the engine selected
     * by {@code engineSelection} (see {@link WasmEngine#create}).
     *
     * @param wasmBytes       Raw WASM binary bytes.
     * @param engineSelection {@code auto}, {@code chicory}, {@code graalvm},
     *                        or {@code null} for the {@code wasm.engine}
     *                        system property / {@code auto}.
     * @throws IOException if the module cannot be loaded by any engine.
     */
    public UltraHdrWasm(byte[] wasmBytes, String engineSelection) throws IOException {
        super(wasmBytes, engineSelection);
    }

    /**
     * Convenience factory: load the WASM module from the classpath.
     *
     * <p>Checks the resource {@code /ultrahdr_wasm.wasm} first, then
     * {@code /wasm/ultrahdr_wasm.wasm} (the location used by the Maven build).
     *
     * @return A ready-to-use {@link UltraHdrWasm} instance.
     * @throws IOException if the resource is not found or cannot be read.
     */
    public static UltraHdrWasm fromClasspath() throws IOException {
        return new UltraHdrWasm(fromClasspathBytes());
    }

    /**
     * Read the raw WASM module bytes from the classpath.
     *
     * @return Raw WASM binary bytes.
     * @throws IOException if the resource is not found or cannot be read.
     */
    public static byte[] fromClasspathBytes() throws IOException {
        return fromClasspathBytes("ultrahdr_wasm.wasm");
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    /**
     * Returns the {@link WasmMemory} helper bound to this module's memory.
     *
     * @return The {@link WasmMemory} helper bound to this module.
     */
    public WasmMemory memory() {
        return memory;
    }

    /** Invoke an export and return the single i32/u32 result. */
    int call(String name, long... args) {
        return engine.callExport(name, args);
    }

    /** Returns the underlying engine (for alloc/free via {@link WasmMemory}). */
    WasmEngine engine() {
        return engine;
    }

    // ── Utility exports ───────────────────────────────────────────────────────

    /**
     * {@code uhdr_version(out_len) -> *mut u8}
     *
     * @param outLenSlot WASM address of a {@code u32} slot; receives byte
     *                   length of the returned string.
     * @return Pointer to version string bytes (host must free).
     */
    public int uhdrVersion(int outLenSlot) {
        return call("uhdr_version", outLenSlot);
    }

    // ── Decode exports ────────────────────────────────────────────────────────

    /**
     * {@code uhdr_decode(data_ptr, data_len, err_ptr, err_len) -> handle}
     *
     * @param dataPtr Pointer into WASM linear memory holding the input JPEG bytes.
     * @param dataLen Byte length of the input.
     * @param errPtr  WASM address of the slot receiving the error-message pointer on failure.
     * @param errLen  WASM address of the slot receiving the error-message byte length on failure.
     * @return Opaque decode handle, or {@code 0} on failure (check errPtr).
     */
    public int uhdrDecode(int dataPtr, int dataLen, int errPtr, int errLen) {
        return call("uhdr_decode", dataPtr, dataLen, errPtr, errLen);
    }

    /**
     * {@code uhdr_decode_primary(handle, out_len, err_ptr, err_len) -> ptr}
     *
     * @param handle     Opaque decode handle from {@link #uhdrDecode}.
     * @param outLenSlot WASM address of a {@code u32} slot; receives the byte
     *                   length of the returned blob.
     * @param errPtr     WASM address of the slot receiving the error-message pointer on failure.
     * @param errLen     WASM address of the slot receiving the error-message byte length on failure.
     * @return Pointer to primary JPEG bytes (host must free), or {@code 0}.
     */
    public int uhdrDecodePrimary(int handle, int outLenSlot, int errPtr, int errLen) {
        return call("uhdr_decode_primary", handle, outLenSlot, errPtr, errLen);
    }

    /**
     * {@code uhdr_decode_gainmap(handle, out_len, err_ptr, err_len) -> ptr}
     *
     * @param handle     Opaque decode handle from {@link #uhdrDecode}.
     * @param outLenSlot WASM address of a {@code u32} slot; receives the byte
     *                   length of the returned blob.
     * @param errPtr     WASM address of the slot receiving the error-message pointer on failure.
     * @param errLen     WASM address of the slot receiving the error-message byte length on failure.
     * @return Pointer to gain map JPEG bytes (host must free), or {@code 0}.
     */
    public int uhdrDecodeGainmap(int handle, int outLenSlot, int errPtr, int errLen) {
        return call("uhdr_decode_gainmap", handle, outLenSlot, errPtr, errLen);
    }

    /**
     * {@code uhdr_decode_metadata(handle, out_len, err_ptr, err_len) -> ptr}
     *
     * @param handle     Opaque decode handle from {@link #uhdrDecode}.
     * @param outLenSlot WASM address of a {@code u32} slot; receives the byte
     *                   length of the returned blob.
     * @param errPtr     WASM address of the slot receiving the error-message pointer on failure.
     * @param errLen     WASM address of the slot receiving the error-message byte length on failure.
     * @return Pointer to metadata JSON bytes (host must free), or {@code 0}.
     */
    public int uhdrDecodeMetadata(int handle, int outLenSlot, int errPtr, int errLen) {
        return call("uhdr_decode_metadata", handle, outLenSlot, errPtr, errLen);
    }

    /**
     * {@code uhdr_decode_free(handle)}
     *
     * @param handle Opaque decode handle from {@link #uhdrDecode}; {@code 0}
     *               is ignored.
     */
    public void uhdrDecodeFree(int handle) {
        if (handle != 0) {
            engine.execExport("uhdr_decode_free", handle);
        }
    }

    // ── Encode export ─────────────────────────────────────────────────────────

    /**
     * {@code uhdr_encode(primary…, gainmap…, metadata…, base_quality,
     *                    gainmap_quality, out_len, err_ptr, err_len) -> ptr}
     *
     * @param primaryPtr     Pointer into WASM linear memory holding the primary (SDR) JPEG bytes.
     * @param primaryLen     Byte length of the primary image.
     * @param gainmapPtr     Pointer into WASM linear memory holding the gain map JPEG bytes.
     * @param gainmapLen     Byte length of the gain map image.
     * @param metadataPtr    Pointer into WASM linear memory holding the ISO 21496-1 metadata JSON bytes.
     * @param metadataLen    Byte length of the metadata JSON.
     * @param baseQuality    JPEG quality (1–100) for the primary image.
     * @param gainmapQuality JPEG quality (1–100) for the gain map.
     * @param outLenSlot     WASM address of a {@code u32} slot; receives the byte
     *                       length of the returned JPEG.
     * @param errPtr         WASM address of the slot receiving the error-message pointer on failure.
     * @param errLen         WASM address of the slot receiving the error-message byte length on failure.
     * @return Pointer to UHDR JPEG bytes (host must free), or {@code 0}.
     */
    public int uhdrEncode(
            int primaryPtr, int primaryLen,
            int gainmapPtr, int gainmapLen,
            int metadataPtr, int metadataLen,
            int baseQuality, int gainmapQuality,
            int outLenSlot, int errPtr, int errLen) {
        return call("uhdr_encode",
                    primaryPtr, primaryLen,
                    gainmapPtr, gainmapLen,
                    metadataPtr, metadataLen,
                    baseQuality, gainmapQuality,
                    outLenSlot, errPtr, errLen);
    }
}
