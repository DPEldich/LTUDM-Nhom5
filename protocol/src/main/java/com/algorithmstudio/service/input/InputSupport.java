package com.algorithmstudio.service.input;

import com.google.gson.*;
import com.google.gson.internal.Streams;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public final class InputSupport {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private InputSupport() {}
    public static void checkSize(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Dữ liệu nguồn đang trống.");
        if (raw.length() > MAX_BYTES || raw.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IllegalArgumentException("Dữ liệu vượt giới hạn 2 MB.");
    }
    public static String readFile(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) throw new IOException("Tệp vượt giới hạn 2 MB.");
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data)).toString();
        }
    }
    public static JsonElement parseJson(String raw) {
        checkSize(raw);
        int depth = 0; boolean quoted = false, escaped = false;
        for (char c : raw.toCharArray()) {
            if (quoted) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == '{' || c == '[') {
                if (++depth > 64) throw new IllegalArgumentException("JSON lồng quá sâu (tối đa 64 cấp).");
            } else if (c == '}' || c == ']') depth--;
        }
        try (JsonReader reader = new JsonReader(new StringReader(raw))) {
            reader.setLenient(false);
            JsonElement value = Streams.parse(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Dữ liệu thừa sau JSON.");
            return value;
        } catch (IOException | JsonParseException ex) { throw new IllegalArgumentException("JSON không hợp lệ: " + ex.getMessage(), ex); }
    }
    public static int integer(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new InputValidationException(field + " phải là số nguyên 32-bit.");
        return integer(value.getAsString(), field);
    }
    public static int integer(String value, String field) {
        if (value == null || !value.trim().matches("[+-]?\\d+")) throw new InputValidationException(field + " phải là số nguyên 32-bit.");
        try { return Integer.parseInt(value.trim()); }
        catch (NumberFormatException ex) { throw new InputValidationException(field + " vượt phạm vi số nguyên 32-bit."); }
    }
    public static String string(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new InputValidationException(field + " phải là chuỗi.");
        return value.getAsString();
    }
    public static String csvField(String value) {
        return value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")
                ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }
    public static Document xml(String raw) {
        checkSize(raw);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override public void error(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException { throw e; }
                @Override public void fatalError(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException { throw e; }
            });
            return builder.parse(new InputSource(new StringReader(raw)));
        } catch (Exception ex) { throw new IllegalArgumentException("XML không hợp lệ hoặc chứa nội dung ngoài bị cấm: " + ex.getMessage(), ex); }
    }
}
