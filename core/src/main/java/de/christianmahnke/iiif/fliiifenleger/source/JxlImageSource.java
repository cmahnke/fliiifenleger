// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.RasterFormatException;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Map;

import com.google.auto.service.AutoService;

/**
 * {@link ImageSource} for JPEG XL images, decoding via ImageIO with the
 * {@code imageio-jxl} plugin registered on the classpath.
 */
@AutoService(ImageSource.class)
public class JxlImageSource extends AbstractImageSource implements ImageSource {

    /** Default constructor (used by ServiceLoader / reflective instantiation). */
    public JxlImageSource() {
    }

    /** The decoded image, set by {@link #loadImage()}. */
    protected BufferedImage image;
    private static final String NAME = "jxl";

    @Override
    public BufferedImage getImage() {
        return image;
    }

    @Override
    public void load(URL url)throws ImageSourceException{
        this.url = url;
        loadImage();
    }

    @Override
    public int getWidth() {
        return image.getWidth();
    }

    @Override
    public int getHeight() {
        return image.getHeight();
    }

    /**
     * Loads the image from the URL set by {@link #load}.
     *
     * @throws IllegalStateException if no URL has been set.
     * @throws ImageSourceException if the image cannot be read (e.g. the
     *         {@code imageio-jxl} plugin is missing).
     */
     protected void loadImage() throws ImageSourceException  {
        if (this.url == null){
            throw new IllegalStateException("URL has not been set for JxlImageSource.");
        }
        try {
            BufferedImage loadedImage = ImageIO.read(AbstractImageSource.getInputStream(this.url));
            if (loadedImage == null) {
                throw new ImageSourceException("Could not read JXL image file (is the imageio-jxl plugin on the classpath?): " + url);
            }
            this.image = loadedImage;
        } catch (MalformedURLException e) {
            throw new ImageSourceException("Could not create URL from path: " +url, e);
        } catch (IOException e) {
            throw new ImageSourceException("Could not read image from path: " + url, e);
        } catch (Exception e) {
            throw new ImageSourceException("Could not read JXL image from path: " + url, e);
        }

    }

    @Override
    public BufferedImage crop(int x, int y, int width, int height, double scale) throws ImageSourceException {
        getImage();
        if (image == null) loadImage();
        BufferedImage cropped;
        try {
            cropped = image.getSubimage(x, y, width, height);
        } catch (RasterFormatException e) {
            throw new ImageSourceException(String.format("Crop region [x=%d, y=%d, width=%d, height=%d] is outside the image bounds [width=%d, height=%d].", x, y, width, height, image.getWidth(), image.getHeight()), e);
        }
        if (scale == 1.0) {
            return cropped;
        }

        int newWidth = (int) Math.ceil(width / scale);
        int newHeight = (int) Math.ceil(height / scale);

        // See https://github.com/usnistgov/pyramidio/issues/7#issuecomment-369357845
        BufferedImage scaled = new BufferedImage(newWidth, newHeight, cropped.getType()==0?5:cropped.getType());
        Graphics2D g = scaled.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(cropped, 0, 0, newWidth, newHeight, null);
        } finally {
            g.dispose();
        }
        return scaled;
    }

    @Override
    public Map<String, Object> getMetadata() {
        // The underlying JXL library doesn't expose EXIF/XMP metadata easily.
        // We'll return some basic decoder info, similar to the Rust version.
        return Map.of(
            "jxl_decoder", "imageio-jxl"
        );
    }

    public String getName() {
        return JxlImageSource.NAME;
    }

    @Override
    public String getDescription() {
        return "JPEG XL source via the NightMonkeys imageio-jxl plugin (no options).";
    }

}