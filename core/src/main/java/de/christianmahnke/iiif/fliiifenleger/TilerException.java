// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger;

/**
 * Signals failures during tile generation.
 */
public class TilerException extends Exception {
    /**
     * Creates an exception with the given detail message.
     *
     * @param message The detail message.
     */
    public TilerException(String message) {
        super(message);
    }

    /**
     * Creates an exception with the given cause.
     *
     * @param cause The underlying cause.
     */
    public TilerException(Exception cause) {
        super(cause);
    }

    /**
     * Creates an exception with a detail message and cause.
     *
     * @param message The detail message.
     * @param cause   The underlying cause.
     */
        public TilerException(String message, Exception cause) {
        super(message,cause);
    }
}