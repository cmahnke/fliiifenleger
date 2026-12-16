// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

/**
 * An {@link ImageSource} that transforms the output of another source
 * instead of reading image data itself.
 */
public interface ManipulatorImageSource extends  ImageSource {

    /**
     * Sets the base source this manipulator wraps; delegating methods operate on it.
     *
     * @param baseSource The underlying image source to manipulate.
     */
    void load(ImageSource baseSource);

}

