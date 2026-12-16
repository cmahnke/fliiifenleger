// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger.source;

import com.google.auto.service.AutoService;
import de.christianmahnke.iiif.fliiifenleger.OptionDescriptor;
import de.christianmahnke.iiif.fliiifenleger.Tiler;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Map;

/**
 * Composite {@link ImageSource} chaining a base source with zero or more
 * {@link ManipulatorImageSource}s, configured either via legacy
 * {@code source.N} options or a YAML config file. Accessor and crop methods
 * operate on the final source in the chain.
 */
@AutoService(ImageSource.class)
public class StackedImageSource implements ImageSource {

    /** Default constructor (used by ServiceLoader / reflective instantiation). */
    public StackedImageSource() {
    }

    private static final Logger log = LoggerFactory.getLogger(StackedImageSource.class);
    private static final String NAME = "stacked";

    /** The final source in the processing chain, set during configuration. */
    protected ImageSource finalSource;
    /** Width of the composite image. */
    protected int totalWidth = 0;
    /** Height of the composite image. */
    protected int totalHeight = 0;
    /** The URL reported by {@link #getUrl()}; a virtual composite URL once configured. */
    protected URL url;

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDescription() {
        return "Composite source chaining a base source with manipulator sources (legacy source.N options or YAML config).";
    }

    @Override
    public List<OptionDescriptor> getAvailableOptions() {
        return List.of(
                OptionDescriptor.optional("config",
                        "Path to a YAML config file with a 'sources' list (first entry is the base source with type/path, following entries are manipulators with type/options).",
                        "", "path"),
                OptionDescriptor.optional("source.N",
                        "Legacy chained source definition N=0,1,...: 'type:/path/to/image' for the base source, 'type:key=value,...' for manipulators.",
                        "", "string"));
    }

    @Override
    public BufferedImage getImage() throws ImageSourceException {
        // This could be very memory intensive. It's better to use crop.
        log.warn("Requesting the full composite image. This can be memory-intensive.");
        return finalSource.crop(0, 0, totalWidth, totalHeight, 1.0);
    }

    @Override
    public URL getUrl() {
        // The stacked source doesn't have a single URL. We can return the URL of the first image.
        return url;
    }

    @Override
    public void load(URL url)throws ImageSourceException{
        this.url = url;
        log.warn("setUrl() called on StackedImageSource, but it must be configured via setOptions(). Ignoring.");
    }

    @Override
    public int getWidth() {
        return totalWidth;
    }

    @Override
    public int getHeight() {
        return totalHeight;
    }

    @Override
    public BufferedImage crop(int x, int y, int width, int height, double scale) throws ImageSourceException {
        if (finalSource == null) {
            throw new IllegalStateException("StackedImageSource has not been configured. Call setOptions() first.");
        }
        return finalSource.crop(x, y, width, height, scale);
    }

    @Override
    public Map<String, Object> getMetadata() {
        // Return metadata from the final, fully-wrapped source in the chain.
        return finalSource != null ? finalSource.getMetadata() : new HashMap<>();
    }

    /**
     * Returns the final source in the processing chain.
     * This is package-private for testing purposes.
     *
     * @return The final source in the processing chain.
     */
    protected ImageSource getFinalSource() {
        return finalSource;
    }

    @Override
    public void setOptions(Map<String, String> options) {
        if (options == null) {
            return;
        }

        if (options.containsKey("config")) {
            String configPath = options.get("config");
            parseYamlConfig(configPath);
        } else {
            parseLegacyOptions(options);
        }
    }

    /**
     * Builds the source chain from legacy {@code source.N} options: the
     * first definition is the base source, following ones are manipulators.
     *
     * @param options The options containing {@code source.N} entries.
     * @throws IllegalArgumentException if no {@code source.N} options are present.
     * @throws RuntimeException if the source chain cannot be built.
     */
    @SuppressWarnings("unchecked")
    protected void parseLegacyOptions(Map<String, String> options) {
        // Expecting options like 'source.0=default:/path/to/image1.jpg', 'source.1=jxl:/path/to/image2.jxl'
        List<Map.Entry<String, String>> sourceDefs = options.entrySet().stream()
                .filter(e -> e.getKey().startsWith("source."))
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toList());

        if (sourceDefs.isEmpty()) {
            throw new IllegalArgumentException("StackedImageSource requires 'source.N' options.");
        }

        try {
            // The first source is the base ImageSource
            this.finalSource = createSourceFromString(sourceDefs.get(0).getValue(), null);

            // Subsequent sources are ManipulatorImageSources wrapping the previous one
            chainManipulators(sourceDefs.subList(1, sourceDefs.size()));
            finalizeConfiguration();
        } catch (Exception e) {
            throw new RuntimeException("Failed to configure StackedImageSource from legacy options", e);
        }
    }

    /**
     * Parses a YAML configuration file to build the image source chain.
     * The first source in the list must be a base ImageSource with a path.
     * Subsequent sources must be ManipulatorImageSources.
     *
     * <p>Example YAML format:
     * <pre>{@code
     * sources:
     *   - type: default
     *     path: /path/to/base/image.jpg
     *   - type: filter
     *     options:
     *       type: sepia
     * }</pre>
     * @param configPath The path to the YAML configuration file.
     */
    protected void parseYamlConfig(String configPath) {
        ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
        try {
            File configFile = new File(configPath);
            Map<String, Object> config = mapper.readValue(configFile, Map.class);
    
            Object sourcesObj = config.get("sources");
            if (!(sourcesObj instanceof List)) {
                throw new IllegalArgumentException("YAML config must contain a 'sources' list.");
            }
    
            @SuppressWarnings("unchecked") // We've checked that it's a List
            List<Map<String, Object>> sourceConfigs = (List<Map<String, Object>>) sourcesObj;
            if (sourceConfigs.isEmpty()) {
                throw new IllegalArgumentException("YAML config 'sources' list cannot be empty.");
            }
    
            // First source is the base
            this.finalSource = createSourceFromConfig(sourceConfigs.get(0));

            // Subsequent sources are manipulators
            for (Map<String, Object> manipulatorConfig : sourceConfigs.subList(1, sourceConfigs.size())) {
                this.finalSource = createManipulatorFromConfig(manipulatorConfig, this.finalSource);
            }
            finalizeConfiguration();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read or parse YAML config file: " + configPath, e);
        } catch (Exception e) {
            throw new RuntimeException("Failed to configure StackedImageSource from YAML", e);
        }
    }

    /**
     * Wraps the current final source with the given manipulator definitions
     * in order.
     *
     * @param manipulatorDefs The manipulator definitions ({@code type:key=value,...}).
     * @throws Exception if a manipulator cannot be created.
     */
    protected void chainManipulators(List<Map.Entry<String, String>> manipulatorDefs) throws Exception {
        for (Map.Entry<String, String> def : manipulatorDefs) {
            this.finalSource = createManipulatorFromString(def.getValue(), this.finalSource);
        }
    }

    /**
     * Creates a base source from a {@code type:/path/to/image} definition.
     *
     * @param sourceDef The source definition string.
     * @param options Options passed to the source; may be {@code null}.
     * @return The loaded base source.
     * @throws Exception if the definition is invalid or the source cannot be created.
     */
    protected ImageSource createSourceFromString(String sourceDef, Map<String, String> options) throws Exception {
        String[] parts = sourceDef.split(":", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid source definition: " + sourceDef + ". Expected format 'type:/path/to/image'");
        }
        return createSource(parts[0], parts[1], options);
    }

    /**
     * Creates a base source from a YAML config entry with {@code type},
     * {@code path} and optional {@code options}.
     *
     * @param config The source configuration entry.
     * @return The loaded base source.
     * @throws Exception if the source cannot be created.
     */
    protected ImageSource createSourceFromConfig(Map<String, Object> config) throws Exception {
        String type = (String) config.get("type");
        String path = (String) config.get("path");
        @SuppressWarnings("unchecked")
        Map<String, String> sourceOpts = ((Map<String, Object>) config.getOrDefault("options", new HashMap<>()))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().toString()));
        return createSource(type, path, sourceOpts);
    }

    /**
     * Instantiates a registered source type, loads it from the given path
     * and applies the given options.
     *
     * @param type The registered source type name.
     * @param path The file path of the image to load.
     * @param options Options passed to the source; may be {@code null}.
     * @return The loaded source instance.
     * @throws Exception if the type is unknown or the source cannot be created.
     */
    protected ImageSource createSource(String type, String path, Map<String, String> options) throws Exception {
        ImageSource sourceTemplate = Tiler.SOURCE_REGISTRY.get(type);
        if (sourceTemplate == null) {
            throw new IllegalArgumentException("Unknown source type '" + type + "'");
        }

        URL sourceUrl = new File(path).toURI().toURL();
        ImageSource instance = sourceTemplate.getClass().getConstructor().newInstance();
        instance.load(sourceUrl);

        if (options != null) {
            instance.setOptions(options);
        }
        return instance;
    }

    /**
     * Creates a manipulator from a {@code type} or {@code type:key=value,...}
     * definition string.
     *
     * @param sourceDef The manipulator definition string.
     * @param baseSource The source the manipulator wraps.
     * @return The configured manipulator.
     * @throws Exception if the manipulator cannot be created.
     */
    protected ManipulatorImageSource createManipulatorFromString(String sourceDef, ImageSource baseSource) throws Exception {
        // Manipulators can be defined as just "type" or with options like "type:key1=value1,key2=value2".
        // The path part of a source definition is used for options here.
        String[] parts = sourceDef.split(":", 2);
        String type = parts[0];
        Map<String, String> manipulatorOptions = new HashMap<>();

        if (parts.length > 1 && parts[1] != null && !parts[1].isEmpty()) {
            String[] optionPairs = parts[1].split(",");
            for (String pair : optionPairs) {
                String[] keyValue = pair.split("=", 2);
                if (keyValue.length == 2) {
                    manipulatorOptions.put(keyValue[0].trim(), keyValue[1].trim());
                }
            }
        }
        return createManipulator(type, manipulatorOptions, baseSource);
    }

    /**
     * Creates a manipulator from a YAML config entry with {@code type} and
     * optional {@code options}.
     *
     * @param config The manipulator configuration entry.
     * @param baseSource The source the manipulator wraps.
     * @return The configured manipulator.
     * @throws Exception if the manipulator cannot be created.
     */
    protected ManipulatorImageSource createManipulatorFromConfig(Map<String, Object> config, ImageSource baseSource) throws Exception {
        String type = (String) config.get("type");
        @SuppressWarnings("unchecked")
        Map<String, String> sourceOpts = ((Map<String, Object>) config.getOrDefault("options", new HashMap<>()))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().toString()));
        return createManipulator(type, sourceOpts, baseSource);
    }

    /**
     * Instantiates a registered {@link ManipulatorImageSource} type, applies
     * the given options and wraps it around the given base source.
     *
     * @param type The registered manipulator type name.
     * @param options Options passed to the manipulator.
     * @param baseSource The source the manipulator wraps.
     * @return The configured manipulator.
     * @throws Exception if the manipulator cannot be created.
     */
    protected ManipulatorImageSource createManipulator(String type, Map<String, String> options, ImageSource baseSource) throws Exception {
        ImageSource sourceTemplate = Tiler.SOURCE_REGISTRY.get(type);
        if (sourceTemplate == null) throw new IllegalArgumentException("Unknown source type '" + type + "'");
        if (!(sourceTemplate instanceof ManipulatorImageSource)) throw new IllegalArgumentException("Source type '" + type + "' is not a ManipulatorImageSource.");

        ManipulatorImageSource instance = (ManipulatorImageSource) sourceTemplate.getClass().getConstructor().newInstance();
        instance.setOptions(options);
        instance.load(baseSource);
        return instance;
    }

    /**
     * Finishes configuration: sets a virtual composite URL derived from the
     * final source's path and calculates the overall dimensions.
     *
     * @throws MalformedURLException if the virtual URL cannot be created.
     * @throws IllegalArgumentException if no source has been configured.
     */
    protected void finalizeConfiguration() throws MalformedURLException {
        if (finalSource != null) {
            // Set a virtual URL for the stacked image, using the final source's path
            String firstImagePath = finalSource.getUrl().getPath();
            String stackedPath = "file:" + firstImagePath.substring(0, firstImagePath.lastIndexOf('/') + 1) + "stacked-image.composite";
            this.url = URI.create(stackedPath).toURL();
            calculateDimensions();
        } else {
            throw new IllegalArgumentException("StackedImageSource requires at least one source to be configured.");
        }
    }
    
    /**
     * Copies the final source's dimensions into {@link #totalWidth} and
     * {@link #totalHeight}.
     */
    protected void calculateDimensions() {
        if (finalSource == null) {
            totalWidth = 0;
            totalHeight = 0;
            return;
        }

        totalWidth = finalSource.getWidth();
        totalHeight = finalSource.getHeight();

        log.info("Chained source configured. Final dimensions: {}x{}", totalWidth, totalHeight);
    }
}