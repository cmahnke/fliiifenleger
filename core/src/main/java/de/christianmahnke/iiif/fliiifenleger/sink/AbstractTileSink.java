// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Christian Mahnke

package de.christianmahnke.iiif.fliiifenleger.sink;

import de.christianmahnke.iiif.fliiifenleger.ImageInfo;
import de.christianmahnke.iiif.fliiifenleger.OptionDescriptor;

import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.awt.image.BufferedImage;

/**
 * Base class for {@link TileSink} implementations providing common
 * behavior: a configurable tile image {@code format} option and the
 * corresponding file extension.
 */
public abstract class AbstractTileSink implements TileSink {

    /** Default constructor (used by ServiceLoader / reflective instantiation). */
    public AbstractTileSink() {
    }

    /** Tile image format written by this sink (also used as file extension). */
    protected String format = "jpg"; // Default format

    @Override
    public String getFormatExtension() {
        return format;
    }

    @Override
    public void setOptions(Map<String, String> options) {
        if (options != null) {
            this.format = options.getOrDefault("format", this.format);
        }
    }

    @Override
    public List<OptionDescriptor> getAvailableOptions() {
        return List.of(
                OptionDescriptor.optional("format",
                        "Tile image format written by this sink (e.g. jpg, png).",
                        "jpg", "string"));
    }

    /**
     * Convenience overload that saves a tile without per-tile metadata,
     * delegating to {@link #saveTile(OutputStream, BufferedImage, Map)}
     * with a {@code null} metadata map.
     *
     * @param outputStream The destination stream for the tile.
     * @param image The image data to save.
     * @throws TileSinkException if an error occurs during saving.
     */
    public void saveTile(OutputStream outputStream, BufferedImage image) throws TileSinkException {
        this.saveTile(outputStream, image, null);
    }

    /**
     * Derives the base output path for an image from its source URL file
     * name, stripping the extension.
     *
     * @param outputDir The output directory to resolve against.
     * @param imageInfo The image info whose source URL names the file.
     * @return The base path (source file name without extension) inside {@code outputDir}.
     * @deprecated Use per-tile paths derived from IIIF URL semantics instead.
     */
    @Deprecated
    public Path getBasePath(Path outputDir, ImageInfo imageInfo) {
        return outputDir.resolve(imageInfo.getImage().getUrl().getPath().substring(imageInfo.getImage().getUrl().getPath().lastIndexOf('/') + 1).replaceFirst("[.][^.]+$", ""));
    }
}