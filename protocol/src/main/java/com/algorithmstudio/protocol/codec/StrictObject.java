package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.util.*;

/**
 * Strict JSON object node with key-level accessors and strict whitelist validation.
 */
public final class StrictObject extends StrictElement {

    private final Map<String, StrictElement> properties = new LinkedHashMap<>();

    public void put(String key, StrictElement value) {
        properties.put(Objects.requireNonNull(key, "key không được null."),
                value != null ? value : StrictNull.INSTANCE);
    }

    public boolean has(String key) {
        return properties.containsKey(key);
    }

    public StrictElement get(String key) {
        return properties.get(key);
    }

    public Set<String> keySet() {
        return Collections.unmodifiableSet(properties.keySet());
    }

    public Map<String, StrictElement> getProperties() {
        return Collections.unmodifiableMap(properties);
    }

    /**
     * Enforces strict schema whitelisting. Rejects any property not in allowedFields with BAD_REQUEST.
     */
    public void validateWhitelist(Set<String> allowedFields, String objectContext) throws ProtocolSyntaxException {
        for (String key : properties.keySet()) {
            if (!allowedFields.contains(key)) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Phát hiện trường lạ không thuộc schema whitelist (" + objectContext + "): '" + key + "'.");
            }
        }
    }

    /**
     * Gets a required property. Throws BAD_REQUEST if absent or null.
     */
    public StrictElement getRequired(String key, String objectContext) throws ProtocolSyntaxException {
        if (!properties.containsKey(key)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Thiếu trường bắt buộc (" + objectContext + "): '" + key + "'.");
        }
        StrictElement elem = properties.get(key);
        if (elem == null || elem.isNull()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường bắt buộc không được mang giá trị null (" + objectContext + "): '" + key + "'.");
        }
        return elem;
    }

    /**
     * Gets an optional property that is NOT nullable.
     * Returns null if key is absent.
     * Throws BAD_REQUEST if key is present but carries explicit null literal.
     */
    public StrictElement getOptional(String key, String objectContext) throws ProtocolSyntaxException {
        if (!properties.containsKey(key)) {
            return null;
        }
        StrictElement elem = properties.get(key);
        if (elem == null || elem.isNull()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + key + "' (" + objectContext + ") không được mang giá trị null.");
        }
        return elem;
    }

    /**
     * Gets an optional property that is NOT nullable.
     * Returns null if key is absent.
     * Throws BAD_REQUEST if key is present but carries explicit null literal.
     */
    public StrictElement getOptional(String key) throws ProtocolSyntaxException {
        return getOptional(key, "object");
    }

    /**
     * Gets a property that is explicitly allowed to be nullable (can be absent or explicit null).
     * Returns null if absent or explicit null literal.
     */
    public StrictElement getNullable(String key) {
        StrictElement elem = properties.get(key);
        if (elem == null || elem.isNull()) {
            return null;
        }
        return elem;
    }

    @Override
    public String toString() {
        return properties.toString();
    }
}
