// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Merges several IIIF manifests into a single manifest: the canvas references
 * of the inputs are concatenated in input order, the label is the inputs'
 * labels joined with "{@code +}", and occurrences of the inputs' base URIs
 * are rewritten to the configured base URI.
 */
public class ManifestMerger {

    /** Shared JSON mapper for parsing and serializing manifests. */
    protected static final ObjectMapper MAPPER = new ObjectMapper();

    /** The default IIIF version, used when the version cannot be determined from the inputs. */
    protected final ImageInfo.IIIFVersion version;
    /** The base URI to apply to the merged manifest. */
    protected String baseUri;
    /** The manifests to merge, in insertion order. */
    protected final List<ManifestData> manifests = new ArrayList<>();

    /**
     * Creates a merger for the given IIIF version and base URI.
     *
     * @param version The default IIIF version of the merged manifest.
     * @param baseUri The base URI to apply to the merged manifest.
     */
    public ManifestMerger(ImageInfo.IIIFVersion version, String baseUri) {
        this.version = version;
        this.baseUri = baseUri;
    }

    /**
     * Adds a manifest given as a JSON string.
     *
     * @param json The manifest document.
     * @throws Exception if the document cannot be parsed.
     */
    public void addManifest(String json) throws Exception {
        JsonNode node = MAPPER.readTree(json);
        manifests.add(new ManifestData(node));
    }

    /**
     * Adds a manifest read from a file.
     *
     * @param manifestPath The path of the manifest file.
     * @throws Exception if the file cannot be read or parsed.
     */
    public void addManifest(Path manifestPath) throws Exception {
        try (InputStream is = Files.newInputStream(manifestPath)) {
            manifests.add(new ManifestData(MAPPER.readTree(is)));
        }
    }

    /**
     * Adds a manifest read from a URL.
     *
     * @param manifestUrl The URL of the manifest document.
     * @throws Exception if the document cannot be fetched or parsed.
     */
    public void addManifest(URL manifestUrl) throws Exception {
        try (InputStream is = manifestUrl.openStream()) {
            manifests.add(new ManifestData(MAPPER.readTree(is)));
        }
    }

    /**
     * Merges the added manifests into a single manifest: canvas references
     * are concatenated in input order, the label is the inputs' labels joined
     * with "{@code +}", and occurrences of the inputs' base URIs are replaced
     * with the configured base URI.
     *
     * @return The merged manifest as a JSON object node.
     * @throws Exception if a manifest cannot be parsed or serialized.
     */
    public JsonNode merge() throws Exception {
        ImageInfo.IIIFVersion effectiveVersion = determineVersion();
        List<String> labels = new ArrayList<>();
        List<IiifManifest.CanvasRef> allCanvases = new ArrayList<>();
        List<String> oldBaseUris = new ArrayList<>();

        for (ManifestData data : manifests) {
            IiifManifest manifest = IiifManifest.fromJson(MAPPER.writeValueAsString(data.node));
            labels.add(manifest.getLabel() != null ? manifest.getLabel() : "");
            allCanvases.addAll(manifest.getCanvases());
            oldBaseUris.add(data.id);
        }

        IiifManifest merged = new IiifManifest(effectiveVersion, baseUri);
        merged.setLabel(String.join(" + ", labels));
        merged.getCanvases().addAll(allCanvases);

        ObjectNode result = (ObjectNode) merged.toJson();

        for (String oldBase : oldBaseUris) {
            if (oldBase != null) {
                JsonNode replaced = replaceBaseUriValue(result, oldBase, baseUri);
                if (replaced.isObject()) {
                    result = (ObjectNode) replaced;
                }
            }
        }

        return result;
    }

    /**
     * Merges the added manifests and returns the result as pretty-printed JSON.
     *
     * @return The merged manifest as a JSON string.
     * @throws Exception if merging fails.
     */
    public String mergeToJson() throws Exception {
        return IiifManifest.toPrettyJson(merge());
    }

    /**
     * Returns the canvas references of all added manifests in input order.
     * Manifests that cannot be parsed are skipped.
     *
     * @return The canvas references of all added manifests.
     */
    public List<IiifManifest.CanvasRef> getCanvases() {
        List<IiifManifest.CanvasRef> all = new ArrayList<>();
        for (ManifestData data : manifests) {
            try {
                IiifManifest manifest = IiifManifest.fromJson(MAPPER.writeValueAsString(data.node));
                all.addAll(manifest.getCanvases());
            } catch (Exception e) { /* skip */ }
        }
        return all;
    }

    /**
     * Returns the number of added manifests.
     *
     * @return The number of manifests added so far.
     */
    public int getManifestCount() {
        return manifests.size();
    }

    /**
     * Determines the effective IIIF version: the version of the first added
     * manifest if it can be parsed, otherwise the configured default version.
     *
     * @return The effective IIIF version.
     */
    protected ImageInfo.IIIFVersion determineVersion() {
        if (!manifests.isEmpty()) {
            try {
                IiifManifest first = IiifManifest.fromJson(MAPPER.writeValueAsString(manifests.get(0).node));
                return first.getVersion();
            } catch (Exception e) { /* fall through */ }
        }
        return version;
    }

    /**
     * Recursively rewrites string values that start with {@code oldBase},
     * replacing that prefix with {@code newBase}.
     *
     * @param node The node to rewrite.
     * @param oldBase The base URI prefix to replace.
     * @param newBase The base URI prefix to substitute.
     * @return A copy of the node with rewritten strings, or the node itself
     *         if nothing changed.
     */
    protected static JsonNode replaceBaseUriValue(JsonNode node, String oldBase, String newBase) {
        if (node.isObject()) {
            ObjectNode result = MAPPER.createObjectNode();
            for (String key : node.propertyNames()) {
                result.set(key, replaceBaseUriValue(node.get(key), oldBase, newBase));
            }
            return result;
        } else if (node.isArray()) {
            ArrayNode arr = MAPPER.createArrayNode();
            for (int i = 0; i < node.size(); i++) {
                arr.add(replaceBaseUriValue(node.get(i), oldBase, newBase));
            }
            return arr;
        } else if (node.isString()) {
            String text = node.asString();
            if (text.startsWith(oldBase) && !oldBase.equals(newBase)) {
                return MAPPER.getNodeFactory().stringNode(text.replace(oldBase, newBase));
            }
            return node;
        }
        return node;
    }

    /**
     * Merges manifests given as JSON strings.
     *
     * @param manifestJsons The manifest documents.
     * @param version The default IIIF version of the merged manifest.
     * @param baseUri The base URI to apply to the merged manifest.
     * @return The merged manifest as pretty-printed JSON.
     * @throws Exception if a manifest cannot be parsed or serialized.
     */
    public static String mergeManifests(List<String> manifestJsons, ImageInfo.IIIFVersion version, String baseUri) throws Exception {
        ManifestMerger merger = new ManifestMerger(version, baseUri);
        for (String json : manifestJsons) {
            merger.addManifest(json);
        }
        return merger.mergeToJson();
    }

    /**
     * Merges manifests read from files.
     *
     * @param manifestPaths The paths of the manifest files.
     * @param version The default IIIF version of the merged manifest.
     * @param baseUri The base URI to apply to the merged manifest.
     * @return The merged manifest as pretty-printed JSON.
     * @throws Exception if a manifest cannot be read, parsed, or serialized.
     */
    public static String mergeManifestsFromPaths(List<Path> manifestPaths, ImageInfo.IIIFVersion version, String baseUri) throws Exception {
        ManifestMerger merger = new ManifestMerger(version, baseUri);
        for (Path path : manifestPaths) {
            merger.addManifest(path);
        }
        return merger.mergeToJson();
    }

    /**
     * Merges manifests given as strings; each entry is parsed as a JSON
     * document, not fetched from a URL.
     *
     * @param manifestJsons The manifest documents.
     * @param version The default IIIF version of the merged manifest.
     * @param baseUri The base URI to apply to the merged manifest.
     * @return The merged manifest as pretty-printed JSON.
     * @throws Exception if a manifest cannot be parsed or serialized.
     */
    public static String mergeManifestsFromUrls(List<String> manifestJsons, ImageInfo.IIIFVersion version, String baseUri) throws Exception {
        ManifestMerger merger = new ManifestMerger(version, baseUri);
        for (String json : manifestJsons) {
            merger.addManifest(json);
        }
        return merger.mergeToJson();
    }

    /**
     * Merges manifests from the given inputs and writes the result to a file.
     * Each input is interpreted as a URL first and, failing that, as a file path.
     *
     * @param inputs The URLs or file paths of the manifest documents.
     * @param version The default IIIF version of the merged manifest.
     * @param baseUri The base URI to apply to the merged manifest.
     * @param output The destination file for the merged manifest JSON.
     * @throws Exception if an input cannot be read, or the manifest cannot be
     *                    merged or written.
     */
    public static void mergeAndSave(List<String> inputs, ImageInfo.IIIFVersion version, String baseUri, Path output) throws Exception {
        ManifestMerger merger = new ManifestMerger(version, baseUri);
        for (String input : inputs) {
            try {
                merger.addManifest(new URI(input).toURL());
            } catch (Exception e) {
                try {
                    merger.addManifest(Path.of(input));
                } catch (Exception e2) {
                    throw new Exception("Error reading manifest input: " + input, e2);
                }
            }
        }
        String result = merger.mergeToJson();
        Files.writeString(output, result);
    }

    /**
     * A manifest added for merging, held as its parsed JSON tree together
     * with its original base URI ({@code @id} or {@code id}), if present.
     */
    protected static class ManifestData {
        final JsonNode node;
        final String id;

        ManifestData(JsonNode node) throws Exception {
            this.node = node;
            this.id = node.has("@id") ? node.get("@id").asString()
                    : (node.has("id") ? node.get("id").asString() : null);
        }
    }
}
