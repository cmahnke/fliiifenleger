// SPDX-License-Identifier: MIT
// Copyright (c) 2025 Christian Mahnke
package de.christianmahnke.iiif.fliiifenleger;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Collection;

/**
 * Represents an IIIF Presentation manifest (API versions 2, 3 and 4) with its
 * canvases, and supports serialization to and deserialization from JSON.
 */
public class IiifManifest {

    /** Shared Jackson mapper used for all JSON operations. */
    protected static final ObjectMapper MAPPER = new ObjectMapper();

    /** Context URI for IIIF Presentation API version 2 manifests. */
    public static final String V2_CONTEXT = "http://iiif.io/api/presentation/2/context.json";
    /** Context URI for IIIF Presentation API version 3 manifests. */
    public static final String V3_CONTEXT = "http://iiif.io/api/presentation/3/context.json";
    /** Context URI for IIIF Presentation API version 4 manifests. */
    public static final String V4_CONTEXT = "http://iiif.io/api/presentation/4/context.json";

    /** Legacy context emitted by earlier versions; still accepted on input. */
    protected static final String V3_LEGACY_CONTEXT = "https://www.w3.org/ns/iiif/presentation/3/context.json";

    /** The IIIF Presentation API version of this manifest. */
    protected final ImageInfo.IIIFVersion version;
    /** The base URI of the manifest, used as prefix for derived URIs. */
    protected String baseUri;
    /** The label (title) of the manifest, may be {@code null}. */
    protected String label;
    /** The description (summary) of the manifest, may be {@code null}. */
    protected String description;
    /** The canvases (pages) of this manifest. */
    protected final List<CanvasRef> canvases = new ArrayList<>();

    /**
     * Creates a new manifest for the given IIIF version and base URI.
     *
     * @param version The IIIF Presentation API version of the manifest.
     * @param baseUri The base URI of the manifest.
     */
    public IiifManifest(ImageInfo.IIIFVersion version, String baseUri) {
        this.version = version;
        this.baseUri = baseUri;
    }

    /**
     * Creates a new manifest for the given IIIF version, base URI and label.
     *
     * @param version The IIIF Presentation API version of the manifest.
     * @param baseUri The base URI of the manifest.
     * @param label The label (title) of the manifest.
     */
    public IiifManifest(ImageInfo.IIIFVersion version, String baseUri, String label) {
        this.version = version;
        this.baseUri = baseUri;
        this.label = label;
    }

    /**
     * Returns the IIIF Presentation API version of this manifest.
     *
     * @return The IIIF version.
     */
    public ImageInfo.IIIFVersion getVersion() { return version; }

    /**
     * Returns the base URI of this manifest.
     *
     * @return The base URI.
     */
    public String getBaseUri() { return baseUri; }

    /**
     * Sets the base URI of this manifest.
     *
     * @param baseUri The new base URI.
     */
    public void setBaseUri(String baseUri) { this.baseUri = baseUri; }

    /**
     * Returns the label (title) of this manifest.
     *
     * @return The label, may be {@code null}.
     */
    public String getLabel() { return label; }

    /**
     * Sets the label (title) of this manifest.
     *
     * @param label The new label.
     */
    public void setLabel(String label) { this.label = label; }

    /**
     * Returns the description (summary) of this manifest.
     *
     * @return The description, may be {@code null}.
     */
    public String getDescription() { return description; }

    /**
     * Sets the description (summary) of this manifest.
     *
     * @param description The new description.
     */
    public void setDescription(String description) { this.description = description; }

    /**
     * Returns the canvases of this manifest.
     *
     * @return The modifiable list of canvases.
     */
    public List<CanvasRef> getCanvases() { return canvases; }

    /**
     * Adds a new canvas to this manifest.
     *
     * @param canvasId The identifier of the canvas.
     * @param label The label of the canvas, may be {@code null}.
     * @param imageInfoId The URI of the image info service backing the canvas.
     * @param width The width of the canvas in pixels.
     * @param height The height of the canvas in pixels.
     */
    public void addCanvas(String canvasId, String label, String imageInfoId, int width, int height) {
        canvases.add(new CanvasRef(canvasId, label, imageInfoId, width, height));
    }

    /**
     * Serializes this manifest to a JSON tree according to its IIIF version.
     *
     * @return The manifest as a {@link JsonNode}.
     */
    public JsonNode toJson() {
        return switch (version) {
            case V2 -> buildV2();
            case V3 -> buildV3();
            case V4 -> buildV4();
        };
    }

    /**
     * Builds the JSON tree of a version 2 manifest.
     *
     * @return The manifest as an {@link ObjectNode}.
     */
    protected ObjectNode buildV2() {
        ObjectNode manifest = MAPPER.createObjectNode();
        manifest.put("@context", V2_CONTEXT);
        manifest.put("@id", baseUri);
        manifest.put("@type", "sc:Manifest");
        if (label != null) manifest.put("label", label);
        if (description != null) manifest.put("description", description);

        ObjectNode sequence = MAPPER.createObjectNode();
        sequence.put("@id", baseUri + "/sequence/normal");
        sequence.put("@type", "sc:Sequence");

        ArrayNode canvasesArray = MAPPER.createArrayNode();
        for (CanvasRef canvas : canvases) {
            canvasesArray.add(buildCanvasV2(canvas));
        }
        sequence.set("canvases", canvasesArray);

        ArrayNode sequencesArray = MAPPER.createArrayNode();
        sequencesArray.add(sequence);
        manifest.set("sequences", sequencesArray);

        return manifest;
    }

    /**
     * Builds the JSON tree of a single canvas of a version 2 manifest.
     *
     * @param canvas The canvas to serialize.
     * @return The canvas as an {@link ObjectNode}.
     */
    protected ObjectNode buildCanvasV2(CanvasRef canvas) {
        ObjectNode canvasNode = MAPPER.createObjectNode();
        canvasNode.put("@id", baseUri + "/canvas/" + canvas.id);
        canvasNode.put("@type", "sc:Canvas");
        if (canvas.label != null) canvasNode.put("label", canvas.label);
        canvasNode.put("width", canvas.width);
        canvasNode.put("height", canvas.height);

        ObjectNode annotation = MAPPER.createObjectNode();
        annotation.put("@id", baseUri + "/canvas/" + canvas.id + "/annotation");
        annotation.put("@type", "oa:Annotation");
        annotation.put("motivation", "sc:painting");

        ObjectNode resource = MAPPER.createObjectNode();
        resource.put("@id", canvas.imageInfoId);
        resource.put("@type", "dctypes:Image");
        resource.put("format", "image/jpeg");
        resource.put("width", canvas.width);
        resource.put("height", canvas.height);

        ObjectNode service = MAPPER.createObjectNode();
        service.put("@id", canvas.imageInfoId);
        service.put("@type", "iiif:ImageService");
        service.put("profile", "http://iiif.io/api/image/2/level2.json");
        resource.set("service", service);

        annotation.set("resource", resource);

        ObjectNode onTarget = MAPPER.createObjectNode();
        onTarget.put("@id", baseUri + "/canvas/" + canvas.id + "/full");
        annotation.set("on", onTarget);

        ArrayNode imagesArray = MAPPER.createArrayNode();
        imagesArray.add(annotation);
        canvasNode.set("images", imagesArray);

        if (canvas.seeAlso != null && !canvas.seeAlso.isEmpty()) {
            ArrayNode seeAlsoArray = MAPPER.createArrayNode();
            for (SeeAlsoRef ref : canvas.seeAlso) {
                ObjectNode seeAlsoNode = MAPPER.createObjectNode();
                seeAlsoNode.put("id", ref.id);
                if (ref.type != null) {
                    seeAlsoNode.put("type", ref.type);
                }
                if (ref.format != null) {
                    seeAlsoNode.put("format", ref.format);
                }
                if (ref.profile != null) {
                    seeAlsoNode.put("profile", ref.profile);
                }
                seeAlsoArray.add(seeAlsoNode);
            }
            canvasNode.set("seeAlso", seeAlsoArray);
        }

        return canvasNode;
    }

    /**
     * Builds the JSON tree of a version 3 manifest.
     *
     * @return The manifest as an {@link ObjectNode}.
     */
    protected ObjectNode buildV3() {
        return buildPresentation(V3_CONTEXT);
    }

    /**
     * Builds the JSON tree of a version 4 manifest.
     *
     * @return The manifest as an {@link ObjectNode}.
     */
    protected ObjectNode buildV4() {
        return buildPresentation(V4_CONTEXT);
    }

    /**
     * Builds the JSON tree of a version 3 or 4 manifest using the given context URI.
     *
     * @param context The {@code @context} URI to emit.
     * @return The manifest as an {@link ObjectNode}.
     */
    protected ObjectNode buildPresentation(String context) {
        ObjectNode manifest = MAPPER.createObjectNode();
        manifest.put("@context", context);
        manifest.put("id", baseUri);
        manifest.put("type", "Manifest");
        if (label != null) manifest.set("label", lngString(label));
        if (description != null) manifest.set("summary", lngString(description));

        ArrayNode itemsArray = MAPPER.createArrayNode();
        for (CanvasRef canvas : canvases) {
            itemsArray.add(buildCanvasPresentation(canvas));
        }
        manifest.set("items", itemsArray);
        return manifest;
    }

    /**
     * Builds the JSON tree of a single canvas of a version 3 manifest.
     *
     * @param canvas The canvas to serialize.
     * @return The canvas as an {@link ObjectNode}.
     */
    protected ObjectNode buildCanvasV3(CanvasRef canvas) {
        return buildCanvasPresentation(canvas);
    }

    /**
     * Builds the JSON tree of a single canvas of a version 4 manifest.
     *
     * @param canvas The canvas to serialize.
     * @return The canvas as an {@link ObjectNode}.
     */
    protected ObjectNode buildCanvasV4(CanvasRef canvas) {
        return buildCanvasPresentation(canvas);
    }

    /**
     * Builds the JSON tree of a single canvas of a version 3 or 4 manifest.
     *
     * @param canvas The canvas to serialize.
     * @return The canvas as an {@link ObjectNode}.
     */
    protected ObjectNode buildCanvasPresentation(CanvasRef canvas) {
        String canvasId = baseUri + "/canvas/" + canvas.id;
        ObjectNode canvasNode = MAPPER.createObjectNode();
        canvasNode.put("id", canvasId);
        canvasNode.put("type", "Canvas");
        if (canvas.label != null) canvasNode.set("label", lngString(canvas.label));
        canvasNode.put("width", canvas.width);
        canvasNode.put("height", canvas.height);

        ObjectNode body = MAPPER.createObjectNode();
        if (canvas.imageInfoId != null) body.put("id", canvas.imageInfoId);
        body.put("type", "Image");
        body.put("format", "image/jpeg");
        body.put("width", canvas.width);
        body.put("height", canvas.height);

        ObjectNode service = MAPPER.createObjectNode();
        if (canvas.imageInfoId != null) service.put("id", canvas.imageInfoId);
        service.put("type", "ImageService3");
        service.put("profile", "level2");
        body.set("service", MAPPER.createArrayNode().add(service));

        ObjectNode target = MAPPER.createObjectNode();
        target.put("id", canvasId);
        target.put("type", "Canvas");

        ObjectNode annotation = MAPPER.createObjectNode();
        annotation.put("id", canvasId + "/annotation");
        annotation.put("type", "Annotation");
        annotation.set("motivation", MAPPER.createArrayNode().add("painting"));
        annotation.set("body", body);
        annotation.set("target", target);

        ObjectNode page = MAPPER.createObjectNode();
        page.put("id", canvasId + "/page");
        page.put("type", "AnnotationPage");
        page.set("items", MAPPER.createArrayNode().add(annotation));

        canvasNode.set("items", MAPPER.createArrayNode().add(page));

        if (canvas.seeAlso != null && !canvas.seeAlso.isEmpty()) {
            ArrayNode seeAlsoArray = MAPPER.createArrayNode();
            for (SeeAlsoRef ref : canvas.seeAlso) {
                ObjectNode seeAlsoNode = MAPPER.createObjectNode();
                seeAlsoNode.put("id", ref.id);
                if (ref.type != null) {
                    seeAlsoNode.put("type", ref.type);
                }
                if (ref.format != null) {
                    seeAlsoNode.put("format", ref.format);
                }
                if (ref.profile != null) {
                    seeAlsoNode.put("profile", ref.profile);
                }
                seeAlsoArray.add(seeAlsoNode);
            }
            canvasNode.set("seeAlso", seeAlsoArray);
        }

        return canvasNode;
    }

    /**
     * Wraps a string into a language map with a single {@code en} entry, as
     * used by Presentation API versions 3 and 4.
     *
     * @param value The string to wrap.
     * @return The language map as an {@link ObjectNode}.
     */
    protected static ObjectNode lngString(String value) {
        ObjectNode node = MAPPER.createObjectNode();
        node.set("en", MAPPER.createArrayNode().add(value));
        return node;
    }

    /**
     * Extracts a plain string from a JSON node, resolving language maps, objects
     * and arrays to their first string value.
     *
     * @param node The node to read, may be {@code null}.
     * @return The extracted string, or {@code null} if none could be found.
     */
    protected static String textFromNode(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isString()) return node.asString();
        if (node.isObject()) {
            for (String key : node.propertyNames()) {
                JsonNode values = node.get(key);
                if (values.isArray() && !values.isEmpty()) {
                    return values.get(0).asString();
                }
                if (values.isString()) return values.asString();
            }
        }
        if (node.isArray() && !node.isEmpty()) return textFromNode(node.get(0));
        return null;
    }

    /**
     * Parses a IIIF Presentation manifest from its JSON representation.
     *
     * @param json The manifest JSON document.
     * @return The parsed manifest.
     * @throws Exception if the JSON cannot be parsed.
     */
    public static IiifManifest fromJson(String json) throws Exception {
        JsonNode node = MAPPER.readTree(json);
        ImageInfo.IIIFVersion version = detectVersion(node);
        String id = version == ImageInfo.IIIFVersion.V2
                ? (node.has("@id") ? node.get("@id").asString() : null)
                : (node.has("id") ? node.get("id").asString() : null);
        String label = textFromNode(node.get("label"));
        String description = textFromNode(node.has("summary") ? node.get("summary") : node.get("description"));

        IiifManifest manifest = new IiifManifest(version, id, label);
        if (description != null) manifest.setDescription(description);

        List<CanvasRef> canvasRefs = extractCanvases(node, version);
        manifest.getCanvases().addAll(canvasRefs);

        return manifest;
    }

    /**
     * Detects the IIIF Presentation API version of a manifest JSON document from
     * its {@code @context} or {@code type} property.
     *
     * @param node The parsed manifest JSON document.
     * @return The detected IIIF version, defaulting to V2.
     */
    public static ImageInfo.IIIFVersion detectVersion(JsonNode node) {
        JsonNode context = node.get("@context");
        if (context != null) {
            List<String> contexts = new ArrayList<>();
            if (context.isString()) {
                contexts.add(context.asString());
            } else if (context.isArray()) {
                for (JsonNode entry : context) {
                    if (entry.isString()) contexts.add(entry.asString());
                }
            }
            for (String ctx : contexts) {
                if (ctx.contains("presentation/4")) return ImageInfo.IIIFVersion.V4;
                if (ctx.contains("presentation/3")) return ImageInfo.IIIFVersion.V3;
            }
        }
        if (node.has("type") && "Manifest".equals(textFromNode(node.get("type")))) return ImageInfo.IIIFVersion.V3;
        return ImageInfo.IIIFVersion.V2;
    }

    /**
     * Extracts the image identifier from a version 3 or 4 canvas node.
     *
     * @param canvasNode The canvas JSON node.
     * @return The image identifier, or {@code null} if none could be found.
     */
    protected static String extractImageId(JsonNode canvasNode) {
        JsonNode items = canvasNode.get("items");
        if (items == null || !items.isArray() || items.isEmpty()) return null;
        JsonNode first = items.get(0);
        JsonNode body = first;
        if (first.has("items") && first.get("items").isArray() && !first.get("items").isEmpty()) {
            JsonNode annotation = first.get("items").get(0);
            if (annotation.has("body")) body = annotation.get("body");
        } else if (first.has("body")) {
            body = first.get("body");
        }
        if (body.isArray() && !body.isEmpty()) body = body.get(0);
        if (body.has("id")) return body.get("id").asString();
        JsonNode service = body.get("service");
        if (service != null) {
            if (service.isArray() && !service.isEmpty()) service = service.get(0);
            if (service.has("id")) return service.get("id").asString();
        }
        return null;
    }

    /**
     * Extracts the canvases from a manifest JSON document.
     *
     * @param node The parsed manifest JSON document.
     * @param version The IIIF Presentation API version of the document.
     * @return The list of extracted canvas references.
     */
    protected static List<CanvasRef> extractCanvases(JsonNode node, ImageInfo.IIIFVersion version) {
        List<CanvasRef> refs = new ArrayList<>();
        if (version == ImageInfo.IIIFVersion.V2) {
            JsonNode sequences = node.get("sequences");
            if (sequences != null && sequences.isArray() && sequences.size() > 0) {
                JsonNode canvases = sequences.get(0).get("canvases");
                if (canvases != null && canvases.isArray()) {
                    for (JsonNode canvasNode : canvases) {
                        String canvasId = canvasNode.has("@id") ? canvasNode.get("@id").asString() : null;
                        String canvasLabel = textFromNode(canvasNode.get("label"));
                        int width = canvasNode.has("width") ? canvasNode.get("width").asInt() : 0;
                        int height = canvasNode.has("height") ? canvasNode.get("height").asInt() : 0;
                        String imageInfoId = null;
                        if (canvasNode.has("images") && canvasNode.get("images").isArray()
                                && canvasNode.get("images").size() > 0) {
                            JsonNode images = canvasNode.get("images").get(0);
                            if (images != null && images.has("resource")) {
                                imageInfoId = images.get("resource").get("@id").asString();
                            }
                        }
                        List<SeeAlsoRef> seeAlsoRefs = extractSeeAlso(canvasNode);
                        if (canvasId != null) {
                            String id = canvasId.substring(canvasId.lastIndexOf('/') + 1);
                            refs.add(new CanvasRef(id, canvasLabel, imageInfoId, width, height, null, seeAlsoRefs));
                        }
                    }
                }
            }
        } else {
            JsonNode items = node.get("items");
            if (items != null && items.isArray()) {
                for (JsonNode canvasNode : items) {
                    String canvasId = canvasNode.has("id") ? canvasNode.get("id").asString() : null;
                    String canvasLabel = textFromNode(canvasNode.get("label"));
                    int width = canvasNode.has("width") ? canvasNode.get("width").asInt() : 0;
                    int height = canvasNode.has("height") ? canvasNode.get("height").asInt() : 0;
                    String imageInfoId = extractImageId(canvasNode);
                    List<SeeAlsoRef> seeAlsoRefs = extractSeeAlso(canvasNode);
                    if (canvasId != null) {
                        String id = canvasId.substring(canvasId.lastIndexOf('/') + 1);
                        refs.add(new CanvasRef(id, canvasLabel, imageInfoId, width, height, null, seeAlsoRefs));
                    }
                }
            }
        }
        return refs;
    }

    /**
     * Extracts the {@code seeAlso} references from a canvas JSON node.
     *
     * @param canvasNode The canvas JSON node.
     * @return The list of extracted references, possibly empty.
     */
    protected static List<SeeAlsoRef> extractSeeAlso(JsonNode canvasNode) {
        List<SeeAlsoRef> seeAlsoRefs = new ArrayList<>();
        JsonNode seeAlsoNode = canvasNode.get("seeAlso");
        if (seeAlsoNode != null && seeAlsoNode.isArray()) {
            for (JsonNode ref : seeAlsoNode) {
                String refId = ref.has("id") ? ref.get("id").asString() : null;
                String refType = ref.has("type") ? ref.get("type").asString() : null;
                String refFormat = ref.has("format") ? ref.get("format").asString() : null;
                String refProfile = ref.has("profile") ? ref.get("profile").asString() : null;
                if (refId != null) {
                    seeAlsoRefs.add(new SeeAlsoRef(refId, refType, refFormat, refProfile));
                }
            }
        }
        return seeAlsoRefs;
    }

    /**
     * Replaces all string values starting with oldBase with newBase in the JSON tree.
     * Returns the modified JSON as a pretty-printed string.
     *
     * @param json     The JSON document to process.
     * @param oldBase  The base URI prefix to replace; string values not
     *                 starting with it are left unchanged.
     * @param newBase  The replacement base URI prefix.
     * @return The modified JSON as a pretty-printed string.
     * @throws Exception if the JSON cannot be parsed or serialized.
     */
    public static String replaceBaseUriInJson(String json, String oldBase, String newBase) throws Exception {
        JsonNode node = MAPPER.readTree(json);
        ObjectNode output = (ObjectNode) replaceBaseUri(node, oldBase, newBase);
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(output);
    }

    /**
     * Recursively replaces the given base URI prefix in all string values of a JSON tree.
     *
     * @param node The node to process.
     * @param oldBase The base URI prefix to replace.
     * @param newBase The replacement base URI prefix.
     * @return The processed node.
     */
    protected static JsonNode replaceBaseUri(JsonNode node, String oldBase, String newBase) {
        if (node.isObject()) {
            ObjectNode result = MAPPER.createObjectNode();
            Collection<String> propNames = node.propertyNames();
            for (String key : propNames) {
                result.set(key, replaceBaseUri(node.get(key), oldBase, newBase));
            }
            return result;
        } else if (node.isArray()) {
            ArrayNode arr = MAPPER.createArrayNode();
            for (int i = 0; i < node.size(); i++) {
                arr.add(replaceBaseUri(node.get(i), oldBase, newBase));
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
     * Serializes a JSON node to a pretty-printed string.
     *
     * @param node The node to serialize.
     * @return The pretty-printed JSON string.
     * @throws Exception if the node cannot be serialized.
     */
    public static String toPrettyJson(JsonNode node) throws Exception {
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(node);
    }

    /**
     * Reference to a single canvas (page) of a manifest, holding its identifier,
     * label, image info URI and dimensions.
     */
    public static class CanvasRef {
        /** The identifier of the canvas. */
        public final String id;
        /** The label of the canvas, may be {@code null}. */
        public final String label;
        /** The URI of the image info service backing the canvas, may be {@code null}. */
        public final String imageInfoId;
        /** The width of the canvas in pixels. */
        public final int width;
        /** The height of the canvas in pixels. */
        public final int height;
        /** Additional metadata of the canvas, may be {@code null}. */
        public final Map<String, Object> metadata;
        /** Additional resources related to the canvas. */
        public final List<SeeAlsoRef> seeAlso;

        /**
         * Creates a new canvas reference without metadata.
         *
         * @param id The identifier of the canvas.
         * @param label The label of the canvas.
         * @param imageInfoId The URI of the image info service backing the canvas.
         * @param width The width of the canvas in pixels.
         * @param height The height of the canvas in pixels.
         */
        public CanvasRef(String id, String label, String imageInfoId, int width, int height) {
            this(id, label, imageInfoId, width, height, null, new ArrayList<>());
        }

        /**
         * Creates a new canvas reference without {@code seeAlso} references.
         *
         * @param id The identifier of the canvas.
         * @param label The label of the canvas.
         * @param imageInfoId The URI of the image info service backing the canvas.
         * @param width The width of the canvas in pixels.
         * @param height The height of the canvas in pixels.
         * @param metadata Additional metadata, may be {@code null}.
         */
        public CanvasRef(String id, String label, String imageInfoId, int width, int height, Map<String, Object> metadata) {
            this(id, label, imageInfoId, width, height, metadata, new ArrayList<>());
        }

        /**
         * Creates a new canvas reference.
         *
         * @param id The identifier of the canvas.
         * @param label The label of the canvas.
         * @param imageInfoId The URI of the image info service backing the canvas.
         * @param width The width of the canvas in pixels.
         * @param height The height of the canvas in pixels.
         * @param metadata Additional metadata, may be {@code null}.
         * @param seeAlso Additional related resources, may be {@code null}.
         */
        public CanvasRef(String id, String label, String imageInfoId, int width, int height, Map<String, Object> metadata, List<SeeAlsoRef> seeAlso) {
            this.id = id;
            this.label = label;
            this.imageInfoId = imageInfoId;
            this.width = width;
            this.height = height;
            this.metadata = metadata;
            this.seeAlso = seeAlso != null ? seeAlso : new ArrayList<>();
        }

        /**
         * Adds a {@code seeAlso} reference to this canvas.
         *
         * @param ref The reference to add.
         */
        public void addSeeAlso(SeeAlsoRef ref) {
            this.seeAlso.add(ref);
        }
    }

    /**
     * Reference to an additional resource related to a canvas.
     */
    public static class SeeAlsoRef {
        /** The URI of the referenced resource. */
        public final String id;
        /** The type of the referenced resource, may be {@code null}. */
        public final String type;
        /** The media type (format) of the referenced resource, may be {@code null}. */
        public final String format;
        /** The profile of the referenced resource, may be {@code null}. */
        public final String profile;

        /**
         * Creates a new {@code seeAlso} reference.
         *
         * @param id The URI of the referenced resource.
         * @param type The type of the referenced resource.
         * @param format The media type of the referenced resource.
         * @param profile The profile of the referenced resource.
         */
        public SeeAlsoRef(String id, String type, String format, String profile) {
            this.id = id;
            this.type = type;
            this.format = format;
            this.profile = profile;
        }
    }
}
