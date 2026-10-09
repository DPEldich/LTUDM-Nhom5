package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.google.gson.*;

import java.nio.charset.StandardCharsets;

/**
 * Strict JSON serializer producing deterministic UTF-8 bytes.
 * Rejects NaN and Infinity floating point numbers.
 */
public final class StrictJsonSerializer {

    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .disableHtmlEscaping()
            .registerTypeAdapter(GraphEdgeInputDto.class, (JsonSerializer<GraphEdgeInputDto>) (src, typeOfSrc, context) -> {
                JsonArray arr = new JsonArray(3);
                arr.add(src.getU());
                arr.add(src.getV());
                arr.add(src.getWeight());
                return arr;
            })
            .registerTypeAdapter(GraphEdgeInputDto.class, (JsonDeserializer<GraphEdgeInputDto>) (json, typeOfT, context) -> {
                if (!json.isJsonArray()) {
                    throw new JsonParseException("GraphEdgeInputDto must be an array [u, v, weight]");
                }
                JsonArray arr = json.getAsJsonArray();
                if (arr.size() != 3) {
                    throw new JsonParseException("GraphEdgeInputDto array must have length 3");
                }
                return new GraphEdgeInputDto(arr.get(0).getAsString(), arr.get(1).getAsString(), arr.get(2).getAsInt());
            })
            .create();

    private StrictJsonSerializer() {}

    /**
     * Serializes an object to JSON String.
     */
    public static String toJson(Object object) {
        if (object == null) {
            return "null";
        }
        return GSON.toJson(object);
    }

    /**
     * Serializes an object directly to UTF-8 encoded bytes.
     */
    public static byte[] toBytes(Object object) {
        return toJson(object).getBytes(StandardCharsets.UTF_8);
    }
}
