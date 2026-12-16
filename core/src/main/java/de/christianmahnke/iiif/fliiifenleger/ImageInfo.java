// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.christianmahnke.iiif.fliiifenleger.source.ImageSource;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Holds the IIIF Image API info data for a single image, including tile
 * dimensions, scale factors and the sizes of the derived zoom level images.
 */
public class ImageInfo {
    @Getter
    private final ImageSource image;
    @Getter
    private final int tileWidth;
    @Getter
    private final int tileHeight;
    @Getter
    private final List<Integer> scaleFactors;
    @Getter
    private final List<Size> sizes;
    @Getter
    private final String identifier;
    @Getter
    private final IIIFVersion version;

    /**
     * Creates a new image info record for the given image source.
     *
     * @param image The image source backing this info.
     * @param tileWidth The tile width in pixels.
     * @param tileHeight The tile height in pixels.
     * @param zoomLevels The number of zoom levels, used to derive the scale factors.
     * @param identifier The service identifier prefix.
     * @param version The IIIF Image API version.
     */
    public ImageInfo(ImageSource image, int tileWidth, int tileHeight, int zoomLevels, String identifier, IIIFVersion version) {
        this.image = image;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.scaleFactors = calculateScaleFactors(zoomLevels);
        this.sizes = calculateSizes(image.getWidth(), image.getHeight());
        this.identifier = identifier;
        this.version = version;
    }

    /**
     * Calculates the scale factors (powers of two) for the given number of zoom levels.
     *
     * @param zoomLevels The number of zoom levels.
     * @return An unmodifiable list of scale factors.
     */
    protected List<Integer> calculateScaleFactors(int zoomLevels) {
        List<Integer> factors = new ArrayList<>();
        for (int i = 0; i < zoomLevels; i++) {
            factors.add((int) Math.pow(2, i));
        }
        return Collections.unmodifiableList(factors);
    }

    /**
     * Calculates the optimal number of zoom levels based on image and tile dimensions.
     * The number of levels is determined by how many times the longest side of the image
     * can be halved until it is smaller than or equal to the tile size.
     *
     * @param width The width of the image.
     * @param height The height of the image.
     * @param tileSize The size of one side of a square tile.
     * @return The calculated number of zoom levels.
     */
    public static int calculateZoomLevels(int width, int height, int tileSize) {
        double maxDim = Math.max(width, height);
        return (int) Math.ceil(Math.log(maxDim / tileSize) / Math.log(2)) + 1;
    }

    /**
     * Calculates the sizes of the derived images for each zoom level by halving
     * the dimensions until they reach the tile size.
     *
     * @param width The full width of the image in pixels.
     * @param height The full height of the image in pixels.
     * @return An unmodifiable list of sizes, largest first.
     */
    protected List<Size> calculateSizes(int width, int height) {
        List<Size> sizeList = new ArrayList<>();
        int currentWidth = width;
        int currentHeight = height;

        while (currentWidth > tileWidth || currentHeight > tileHeight) {
            if (currentWidth > tileWidth) {
                sizeList.add(new Size(currentWidth, currentHeight));
            }
            currentWidth /= 2;
            currentHeight /= 2;
        }
        sizeList.add(new Size(currentWidth, currentHeight));
        return Collections.unmodifiableList(sizeList);
    }

    /**
     * Builds the IIIF Image API info.json content for this image.
     *
     * @return The info.json content as a map.
     * @throws IllegalArgumentException if the IIIF version is {@link IIIFVersion#V4},
     *         which has no Image API info.json.
     */
    public Map<String, Object> toJson() {
        if (version == IIIFVersion.V4) {
            throw new IllegalArgumentException(
                    "IIIF Presentation API 4 has no Image API info.json; use V2 or V3 for tile generation.");
        }
        Map<String, Object> json = new LinkedHashMap<>();
        if (version == IIIFVersion.V3) {
            json.put("@context", "http://iiif.io/api/image/3/context.json");
            json.put("id", identifier + image.getUrl().getPath().substring(image.getUrl().getPath().lastIndexOf('/') + 1).replaceFirst("[.][^.]+$", ""));
            json.put("type", "ImageService3");
            json.put("protocol", "http://iiif.io/api/image");
            json.put("profile", "level2");
            json.put("width", image.getWidth());
            json.put("height", image.getHeight());
            json.put("maxWidth", image.getWidth());
            json.put("maxHeight", image.getHeight());

            List<Tile> tiles = new ArrayList<>();
            Tile tile = new Tile();
            tile.width = getTileWidth();
            tile.height = getTileHeight();
            tile.scaleFactors = getScaleFactors();
            tiles.add(tile);
            json.put("tiles", tiles);

            json.put("sizes", getSizes().stream()
                    .map(s -> Map.of("width", s.width(), "height", s.height()))
                    .collect(Collectors.toList()));

        } else { // V2
            json.put("@context", "http://iiif.io/api/image/2/context.json");
            json.put("@id", identifier + image.getUrl().getPath().substring(image.getUrl().getPath().lastIndexOf('/') + 1).replaceFirst("[.][^.]+$", ""));
            json.put("protocol", "http://iiif.io/api/image");
            json.put("profile", List.of("http://iiif.io/api/image/2/level2.json"));
            json.put("width", image.getWidth());
            json.put("height", image.getHeight());

            List<Tile> tiles = new ArrayList<>();
            Tile tile = new Tile();
            tile.width = getTileWidth();
            // V2 doesn't have tile height in the same way
            tile.scaleFactors = getScaleFactors();
            tiles.add(tile);
            json.put("tiles", tiles);

            json.put("sizes", getSizes().stream()
                    .map(s -> Map.of("width", s.width(), "height", s.height()))
                    .collect(Collectors.toList()));
        }
        return json;
    }

    /**
     * A width/height pair describing the size of a derived image.
     *
     * @param width The width in pixels.
     * @param height The height in pixels.
     */
    public record Size(int width, int height) {

        @Override
            public String toString() {
                return "Size{" +
                        "width=" + width +
                        ", height=" + height +
                        '}';
            }
        }

    /**
     * Tile definition of an info.json document, describing the tile dimensions
     * and supported scale factors.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    protected static class Tile {
        /** The tile width in pixels. */
        @JsonProperty
        public int width;
        /** The tile height in pixels, may be {@code null} if not reported. */
        @JsonProperty
        public Integer height;
        /** The scale factors supported for this tile. */
        @JsonProperty
        public List<Integer> scaleFactors;

        /** Default constructor. */
        protected Tile() {
        }
    }

    /**
     * Enum representing supported IIIF versions. V2 and V3 are Image API
     * versions; V4 exists only for the Presentation API and is rejected by
     * the Image API generation and validation paths.
     */
    public enum IIIFVersion {
        /** IIIF Image API version 2. */
        V2("2", "2.1.1"),
        /** IIIF Image API version 3. */
        V3("3", "3.0.0"),
        /** IIIF Presentation API version 4; has no Image API info.json. */
        V4("4", "4.0.0-draft");

        private final String shortName;
        private final String exactVersion;

        IIIFVersion(String shortName, String exactVersion) {
            this.shortName = shortName;
            this.exactVersion = exactVersion;
        }

        /**
         * Returns the short name of this version.
         *
         * @return The short version name.
         */
        public String getShortName() {
            return shortName;
        }

        /**
         * Returns the exact version string of this version.
         *
         * @return The exact version string.
         */
        public String getExactVersion() {
            return exactVersion;
        }
    }
}
