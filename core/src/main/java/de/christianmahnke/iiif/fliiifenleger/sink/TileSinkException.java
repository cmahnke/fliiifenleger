// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Christian Mahnke

package de.christianmahnke.iiif.fliiifenleger.sink;

import de.christianmahnke.iiif.fliiifenleger.TilerException;

/**
 * Signals that a {@link TileSink} failed to save a tile.
 */
public class TileSinkException extends TilerException {
    /**
     * Creates an exception with a detail message.
     *
     * @param message The detail message.
     */
    public TileSinkException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a detail message and cause.
     *
     * @param message The detail message.
     * @param cause The underlying cause.
     */
    public TileSinkException(String message, Exception cause) {
        super(message, cause);
    }
}