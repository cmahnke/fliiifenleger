// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.net.URL;

/**
 * A generic source for an image that can be tiled.
 * This is analogous to the `ImageSource` trait in the Rust version.
 */
public interface ImageSource {
    /**
     * Returns the (short) name of this image source.
     * @return The (short) name of a ImageSource.
     */
    String getName();

    /**
     * Returns the full source image.
     *
     * @return The full source image as a BufferedImage.
     * @throws ImageSourceException if the image cannot be loaded.
     */
    BufferedImage getImage() throws ImageSourceException;

    /**
     * Returns a URL identifying this image source.
     * @return The URL for the image source, which can be used as a unique identifier.
     */
    URL getUrl();

    /**
     * Loads the image from URL.
     *
     * @param url The URL to load the image from.
     * @throws ImageSourceException if the image cannot be loaded.
     */
    void load(URL url)throws ImageSourceException;

    /**
     * Returns the width of the source image in pixels.
     * @return The width of the source image.
     */
    int getWidth();

    /**
     * Returns the height of the source image in pixels.
     * @return The height of the source image.
     */
    int getHeight();

    /**
     * Extracts a rectangular region from the image.
     * @param x The x coordinate of the upper-left corner of the region.
     * @param y The y coordinate of the upper-left corner of the region.
     * @param width The width of the region in pixels.
     * @param height The height of the region in pixels.
     * @param scale The factor by which the cropped image should be scaled down. A scale of 1 means no scaling.
     * @return A new BufferedImage representing the cropped region.
     * @throws ImageSourceException if the region cannot be extracted.
     */
    BufferedImage crop(int x, int y, int width, int height, double scale) throws ImageSourceException;

    /**
     * Returns metadata extracted from the image, such as EXIF or XMP data.
     * @return A map representing the image metadata.
     */
    Map<String, Object> getMetadata();

        /**
     * Sets options for this image source.
     *
     * @param options A map of key-value pairs.
     */
    default void setOptions(Map<String, String> options) {}

    /**
     * Returns a short human-readable description of this source.
     * @return Short human-readable description of this source (used by {@code info list-sources}).
     */
    default String getDescription() {
        return "";
    }

    /**
     * Introspects the configuration options accepted by {@link #setOptions}.
     *
     * @return Descriptors with name and description (plus default, required flag and
     *         type hint); empty when this source takes no options.
     */
    default List<de.christianmahnke.iiif.fliiifenleger.OptionDescriptor> getAvailableOptions() {
        return List.of();
    }
}