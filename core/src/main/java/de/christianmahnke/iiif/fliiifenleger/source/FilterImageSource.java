// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

import com.google.auto.service.AutoService;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorConvertOp;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.awt.image.RescaleOp;
import java.util.List;
import java.util.Map;

import de.christianmahnke.iiif.fliiifenleger.OptionDescriptor;

/**
 * Manipulator {@link ImageSource} that applies a configurable image filter
 * (grayscale, invert, posterize, threshold, sepia, blur) to the crops of the
 * wrapped base source.
 */
@AutoService(ImageSource.class)
public class FilterImageSource extends AbstractManipulatorImageSource {
    private static final String NAME = "filter";

    /** Default constructor (used by ServiceLoader / reflective instantiation). */
    public FilterImageSource() {
    }

    /**
     * The filter to apply: none, grayscale, invert, posterize, threshold, sepia, or blur.
     */
    protected String filterType = "none";

    /**
     * Luminance threshold (0-255) used by the threshold filter.
     */
    protected int thresholdValue = 128; // Default for threshold filter

    /**
     * Number of color levels per channel used by the posterize filter.
     */
    protected int posterizeLevels = 4; // Default for posterize filter

    /**
     * Kernel radius used by the blur filter (made odd internally).
     */
    protected int blurRadius = 3; // Default for blur filter

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDescription() {
        return "Manipulator source applying an image filter (grayscale, invert, posterize, threshold, sepia, blur).";
    }

    @Override
    public List<OptionDescriptor> getAvailableOptions() {
        return List.of(
                OptionDescriptor.optional("type",
                        "Filter to apply: none, grayscale, invert, posterize, threshold, sepia, blur.",
                        "none"),
                OptionDescriptor.optional("threshold",
                        "Luminance threshold (0-255) for the threshold filter.",
                        "128", "int"),
                OptionDescriptor.optional("posterizeLevels",
                        "Number of color levels per channel for the posterize filter.",
                        "4", "int"),
                OptionDescriptor.optional("blurRadius",
                        "Blur kernel radius (made odd internally) for the blur filter.",
                        "3", "int"));
    }

    @Override
    public void setOptions(Map<String, String> options) {
        if (options == null) return;
        this.filterType = options.getOrDefault("type", "none");
        if (options.containsKey("threshold")) {
            this.thresholdValue = Integer.parseInt(options.get("threshold"));
        }
        if (options.containsKey("posterizeLevels")) {
            this.posterizeLevels = Integer.parseInt(options.get("posterizeLevels"));
        }
        if (options.containsKey("blurRadius")) {
            this.blurRadius = Integer.parseInt(options.get("blurRadius"));
        }
    }

    @Override
    public BufferedImage crop(int x, int y, int width, int height, double scale) throws ImageSourceException {
        // First, get the cropped image from the base source
        BufferedImage originalCrop = baseSource.crop(x, y, width, height, scale);

        // Now, apply the configured filter
        return applyFilter(originalCrop);
    }

    /**
     * Applies the configured filter to the given image.
     *
     * @param original The image to filter; returned unchanged for the "none" filter.
     * @return The filtered image, or {@code null} when the input is {@code null}.
     * @throws IllegalArgumentException if the configured filter type is unknown.
     */
    protected BufferedImage applyFilter(BufferedImage original) {
        if (original == null) return null;

        switch (filterType.toLowerCase()) {
            case "grayscale":
                return toGrayscale(original);
            case "invert":
                return invertColors(original);
            case "posterize":
                return posterize(original);
            case "threshold":
                return toThreshold(original);
            case "sepia":
                return toSepia(original);
            case "blur":
                return blur(original);
            case "none":
                return original; // No filter
            default:
                throw new IllegalArgumentException("Unknown filter type: " + filterType);
        }
    }

    /**
     * Converts the image to 8-bit grayscale.
     *
     * @param original The image to convert.
     * @return A new grayscale image.
     */
    protected BufferedImage toGrayscale(BufferedImage original) {
        BufferedImage grayImage = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        ColorConvertOp op = new ColorConvertOp(original.getColorModel().getColorSpace(), grayImage.getColorModel().getColorSpace(), null);
        op.filter(original, grayImage);
        return grayImage;
    }

    /**
     * Inverts the colors of the image.
     *
     * @param original The image to invert.
     * @return A new image with inverted colors.
     */
    protected BufferedImage invertColors(BufferedImage original) {
        // Invert colors using RescaleOp
        RescaleOp op = new RescaleOp(-1.0f, 255f, null);
        return op.filter(original, null);
    }

    /**
     * Reduces the number of color levels per channel, quantizing each channel.
     *
     * @param original The image to posterize.
     * @return A new posterized image, or the original when fewer than two levels are configured.
     */
    protected BufferedImage posterize(BufferedImage original) {
        if (posterizeLevels <= 1) {
            return original; // No change or invalid level
        }

        BufferedImage posterizedImage = new BufferedImage(original.getWidth(), original.getHeight(), original.getType());
        // The number of segments to divide the color range into.
        int numLevels = Math.max(2, posterizeLevels);
        // The size of each color segment.
        int step = 255 / (numLevels - 1);

        for (int y = 0; y < original.getHeight(); y++) {
            for (int x = 0; x < original.getWidth(); x++) {
                int rgb = original.getRGB(x, y);
                int a = (rgb >> 24) & 0xFF;
                int r = ((rgb >> 16) & 0xFF) / step * step;
                int g = ((rgb >> 8) & 0xFF) / step * step;
                int b = (rgb & 0xFF) / step * step;

                int newRgb = (a << 24) | (r << 16) | (g << 8) | b;
                posterizedImage.setRGB(x, y, newRgb);
            }
        }
        return posterizedImage;
    }

    /**
     * Converts the image to a black-and-white image using the configured luminance threshold.
     *
     * @param original The image to threshold.
     * @return A new binary image.
     */
    protected BufferedImage toThreshold(BufferedImage original) {
        BufferedImage thresholdImage = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < original.getHeight(); y++) {
            for (int x = 0; x < original.getWidth(); x++) {
                int rgb = original.getRGB(x, y);
                // A simple luminance calculation
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int gray = (int) (0.299 * r + 0.587 * g + 0.114 * b);

                if (gray > thresholdValue) {
                    thresholdImage.setRGB(x, y, 0xFFFFFF); // White
                } else {
                    thresholdImage.setRGB(x, y, 0x000000); // Black
                }
            }
        }
        return thresholdImage;
    }

    /**
     * Applies a sepia tone to the image.
     *
     * @param original The image to convert.
     * @return A new sepia-toned image.
     */
    protected BufferedImage toSepia(BufferedImage original) {
        BufferedImage sepiaImage = new BufferedImage(original.getWidth(), original.getHeight(), original.getType());

        for (int y = 0; y < original.getHeight(); y++) {
            for (int x = 0; x < original.getWidth(); x++) {
                int rgb = original.getRGB(x, y);
                int a = (rgb >> 24) & 0xFF;
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                int newR = (int) (0.393 * r + 0.769 * g + 0.189 * b);
                int newG = (int) (0.349 * r + 0.686 * g + 0.168 * b);
                int newB = (int) (0.272 * r + 0.534 * g + 0.131 * b);

                // Clamp values to 0-255 range
                r = Math.min(255, newR);
                g = Math.min(255, newG);
                b = Math.min(255, newB);

                int newRgb = (a << 24) | (r << 16) | (g << 8) | b;
                sepiaImage.setRGB(x, y, newRgb);
            }
        }
        return sepiaImage;
    }

    /**
     * Blurs the image with a box kernel of the configured radius.
     *
     * @param original The image to blur.
     * @return A new blurred image.
     */
    protected BufferedImage blur(BufferedImage original) {
        // The radius must be odd for a symmetrical kernel
        int radius = (blurRadius % 2 == 0) ? blurRadius + 1 : blurRadius;
        int size = radius * radius;
        float[] data = new float[size];
        for (int i = 0; i < size; i++) {
            data[i] = 1.0f / size;
        }

        Kernel kernel = new Kernel(radius, radius, data);

        // ConvolveOp requires the source and destination to have compatible ColorModels.
        // Creating a destination image of the same type ensures this.
        BufferedImage blurredImage = new BufferedImage(original.getWidth(), original.getHeight(), original.getType());

        // EDGE_NO_OP is a good default to avoid darkening at the edges.
        ConvolveOp op = new ConvolveOp(kernel, ConvolveOp.EDGE_NO_OP, null);
        op.filter(original, blurredImage);

        return blurredImage;
    }
}