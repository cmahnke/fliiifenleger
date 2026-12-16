// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

import de.christianmahnke.iiif.fliiifenleger.TilerException;

/**
 * Signals that an {@link ImageSource} failed to load or process an image.
 */
public class ImageSourceException extends TilerException {
    /**
     * Creates an exception with a detail message and cause.
     *
     * @param message The detail message.
     * @param cause The underlying cause.
     */
    public ImageSourceException(String message, Exception cause) {
        super(message, cause);
    }

    /**
     * Creates an exception with a detail message.
     *
     * @param message The detail message.
     */
    public ImageSourceException(String message) {
        super(message);
    }
}