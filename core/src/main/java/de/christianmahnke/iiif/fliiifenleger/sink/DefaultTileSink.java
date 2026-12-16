// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Christian Mahnke

package de.christianmahnke.iiif.fliiifenleger.sink;

import com.google.auto.service.AutoService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;

/**
 * Default {@link TileSink} writing tiles with {@link ImageIO} in the
 * configurable image format (see {@link AbstractTileSink}).
 *
 * <p>Tile images with transparency are flattened onto a white background
 * for formats that do not support alpha (e.g. JPEG); PNG tiles are saved
 * as-is. Per-tile metadata is accepted but not written to the output.
 */
@AutoService(TileSink.class)
public class DefaultTileSink extends AbstractTileSink {

    /** Default constructor (used by ServiceLoader / reflective instantiation). */
    public DefaultTileSink() {
    }

    private static final Logger log = LoggerFactory.getLogger(DefaultTileSink.class);

    @Override
    public void saveTile(OutputStream outputStream, BufferedImage image, Map<String, Object> metadata) throws TileSinkException {
        BufferedImage imageToSave;
        // Handle transparency for formats that don't support it (like JPEG)
        if (image.getTransparency() != Transparency.TRANSLUCENT || "png".equalsIgnoreCase(this.format)) {
            imageToSave = image;
        } else {
            imageToSave = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = imageToSave.createGraphics();
            try {
                g.setColor(Color.WHITE); // Default background
                g.fillRect(0, 0, image.getWidth(), image.getHeight());
                g.drawImage(image, 0, 0, null);
            } finally {
                g.dispose();
            }
        }
        if (metadata != null && !metadata.isEmpty()) {
            log.trace("Image metadata available: {}", metadata.keySet());
        }
        try {
            ImageIO.write(imageToSave, format, outputStream);
        } catch (IOException e) {
            throw new TileSinkException("Failed to write tile with format " + format, e);
        }
    }

    @Override
    public String getName() { return "default"; }

    @Override
    public String getDescription() {
        return "Default tile sink writing tiles with ImageIO.";
    }
}