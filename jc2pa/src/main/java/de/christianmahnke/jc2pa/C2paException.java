// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Christian Mahnke

// src/main/java/de/christianmahnke/jc2pa/C2paException.java
package de.christianmahnke.jc2pa;

import de.christianmahnke.iiif.fliiifenleger.wasm.WasmException;

/**
 * Thrown when a c2pa WASM function returns an error string.
 *
 * <p>The message contains the UTF-8 error string returned by the Rust
 * {@code WasmError} type, which wraps {@code c2pa::Error},
 * {@code serde_json::Error}, or a boxed {@code std::error::Error}.
 */
public class C2paException extends WasmException {

    private static final long serialVersionUID = 1L;

    /**
     * Create an exception with the given error message.
     *
     * @param message The UTF-8 error string returned by the WASM function.
     */
    public C2paException(String message) {
        super(message);
    }

    /**
     * Create an exception with the given error message and cause.
     *
     * @param message The UTF-8 error string returned by the WASM function.
     * @param cause   The underlying cause, if any.
     */
    public C2paException(String message, Throwable cause) {
        super(message, cause);
    }
}