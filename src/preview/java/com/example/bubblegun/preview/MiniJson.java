package com.example.bubblegun.preview;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A minimal JSON reader for the preview tool (which runs without the game's libraries): objects become
 * {@code Map<String, Object>}, arrays {@code List<Object>}, numbers {@code Double}, plus strings, booleans and
 * {@code null}. Enough for the mod's model files.
 */
final class MiniJson {

    private final String text;
    private int position;

    private MiniJson(String text) {
        this.text = text;
    }

    /**
     * Reads a JSON file.
     *
     * @throws IOException if the file cannot be read or is not valid JSON
     */
    static Object read(Path file) throws IOException {
        MiniJson parser = new MiniJson(Files.readString(file, StandardCharsets.UTF_8));
        try {
            Object value = parser.value();
            parser.skipWhitespace();
            if (parser.position != parser.text.length()) {
                throw parser.error("Trailing characters");
            }
            return value;
        } catch (IllegalStateException broken) {
            throw new IOException(file + ": " + broken.getMessage(), broken);
        }
    }

    /** The object member, which must be a JSON object. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value, String what) throws IOException {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new IOException("Expected an object for " + what);
    }

    /** The array, which must be a JSON array. */
    @SuppressWarnings("unchecked")
    static List<Object> array(Object value, String what) throws IOException {
        if (value instanceof List<?> list) {
            return (List<Object>) list;
        }
        throw new IOException("Expected an array for " + what);
    }

    /** The number, which must be a JSON number. */
    static double number(Object value, String what) throws IOException {
        if (value instanceof Double number) {
            return number;
        }
        throw new IOException("Expected a number for " + what);
    }

    private Object value() {
        skipWhitespace();
        if (position >= text.length()) {
            throw error("Unexpected end");
        }
        char next = text.charAt(position);
        return switch (next) {
            case '{' -> objectValue();
            case '[' -> arrayValue();
            case '"' -> stringValue();
            case 't' -> literal("true", Boolean.TRUE);
            case 'f' -> literal("false", Boolean.FALSE);
            case 'n' -> literal("null", null);
            default -> numberValue();
        };
    }

    private Map<String, Object> objectValue() {
        Map<String, Object> result = new LinkedHashMap<>();
        position++;
        skipWhitespace();
        if (peek() == '}') {
            position++;
            return result;
        }
        while (true) {
            skipWhitespace();
            String key = stringValue();
            skipWhitespace();
            expect(':');
            result.put(key, value());
            skipWhitespace();
            if (peek() == ',') {
                position++;
            } else {
                expect('}');
                return result;
            }
        }
    }

    private List<Object> arrayValue() {
        List<Object> result = new ArrayList<>();
        position++;
        skipWhitespace();
        if (peek() == ']') {
            position++;
            return result;
        }
        while (true) {
            result.add(value());
            skipWhitespace();
            if (peek() == ',') {
                position++;
            } else {
                expect(']');
                return result;
            }
        }
    }

    private String stringValue() {
        expect('"');
        StringBuilder result = new StringBuilder();
        while (position < text.length()) {
            char next = text.charAt(position++);
            if (next == '"') {
                return result.toString();
            }
            if (next == '\\') {
                if (position >= text.length()) {
                    break;
                }
                char escaped = text.charAt(position++);
                switch (escaped) {
                    case 'n' -> result.append('\n');
                    case 't' -> result.append('\t');
                    case 'r' -> result.append('\r');
                    case 'b' -> result.append('\b');
                    case 'f' -> result.append('\f');
                    case 'u' -> {
                        if (position + 4 > text.length()) {
                            throw error("Broken unicode escape");
                        }
                        result.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                        position += 4;
                    }
                    default -> result.append(escaped);
                }
            } else {
                result.append(next);
            }
        }
        throw error("Unterminated string");
    }

    private Double numberValue() {
        int start = position;
        while (position < text.length() && "+-0123456789.eE".indexOf(text.charAt(position)) >= 0) {
            position++;
        }
        if (start == position) {
            throw error("Unexpected character '" + text.charAt(position) + "'");
        }
        try {
            return Double.parseDouble(text.substring(start, position));
        } catch (NumberFormatException broken) {
            throw error("Bad number " + text.substring(start, position));
        }
    }

    private Object literal(String word, Object value) {
        if (!text.startsWith(word, position)) {
            throw error("Unexpected token");
        }
        position += word.length();
        return value;
    }

    private void expect(char wanted) {
        if (peek() != wanted) {
            throw error("Expected '" + wanted + "'");
        }
        position++;
    }

    private char peek() {
        return position < text.length() ? text.charAt(position) : '\0';
    }

    private void skipWhitespace() {
        while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
            position++;
        }
    }

    private IllegalStateException error(String message) {
        return new IllegalStateException(message + " at offset " + position);
    }
}
