package util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zero-dependency JSON parser and serializer implemented in pure Java.
 */
public final class SimpleJson {

    private final String input;
    private int pos;

    private SimpleJson(String input) {
        this.input = input;
        this.pos = 0;
    }

    /**
     * Parses a JSON string expected to represent a JSON object.
     *
     * @param json raw JSON text
     * @return ordered map of object keys to parsed Java values
     * @throws IllegalArgumentException if the input is null, malformed, or not a JSON object
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        Object parsed = parseValue(json);
        if (!(parsed instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Expected a JSON object");
        }
        return (Map<String, Object>) parsed;
    }

    /**
     * Parses any valid JSON value (object, array, string, number, boolean, or null).
     *
     * @param json raw JSON text
     * @return parsed Java object representation
     * @throws IllegalArgumentException if the input is malformed or contains trailing content
     */
    public static Object parseValue(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("JSON input must not be empty");
        }
        SimpleJson parser = new SimpleJson(json);
        parser.skipWhitespace();
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (parser.pos < parser.input.length()) {
            throw new IllegalArgumentException("Unexpected trailing character at position " + parser.pos);
        }
        return value;
    }

    /**
     * Serializes a Java value into compact JSON.
     */
    public static String toJson(Object value) {
        StringBuilder sb = new StringBuilder();
        writeJson(sb, value, false, 0);
        return sb.toString();
    }

    /**
     * Serializes a Java value into human-readable indented JSON.
     */
    public static String toPrettyJson(Object value) {
        StringBuilder sb = new StringBuilder();
        writeJson(sb, value, true, 0);
        return sb.toString();
    }

    /**
     * Escapes special characters for inclusion inside JSON string quotes.
     */
    public static String escape(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private Object readValue() {
        skipWhitespace();
        if (pos >= input.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON input");
        }
        char c = input.charAt(pos);
        return switch (c) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> readString();
            case 't', 'f' -> readBoolean();
            case 'n' -> readNull();
            default -> {
                if (c == '-' || (c >= '0' && c <= '9')) {
                    yield readNumber();
                }
                throw new IllegalArgumentException("Unexpected character '" + c + "' at position " + pos);
            }
        };
    }

    private Map<String, Object> readObject() {
        expect('{');
        Map<String, Object> map = new LinkedHashMap<>();
        skipWhitespace();
        if (peek('}')) {
            pos++;
            return map;
        }
        while (true) {
            skipWhitespace();
            if (!peek('"')) {
                throw new IllegalArgumentException("Expected string key at position " + pos);
            }
            String key = readString();
            skipWhitespace();
            expect(':');
            Object value = readValue();
            map.put(key, value);
            skipWhitespace();
            if (peek(',')) {
                pos++;
            } else if (peek('}')) {
                pos++;
                return map;
            } else {
                throw new IllegalArgumentException("Expected ',' or '}' at position " + pos);
            }
        }
    }

    private List<Object> readArray() {
        expect('[');
        List<Object> list = new ArrayList<>();
        skipWhitespace();
        if (peek(']')) {
            pos++;
            return list;
        }
        while (true) {
            list.add(readValue());
            skipWhitespace();
            if (peek(',')) {
                pos++;
            } else if (peek(']')) {
                pos++;
                return list;
            } else {
                throw new IllegalArgumentException("Expected ',' or ']' at position " + pos);
            }
        }
    }

    private String readString() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (pos < input.length()) {
            char c = input.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                if (pos >= input.length()) {
                    throw new IllegalArgumentException("Unterminated escape sequence");
                }
                char esc = input.charAt(pos++);
                switch (esc) {
                    case '"', '\\', '/' -> sb.append(esc);
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (pos + 4 > input.length()) {
                            throw new IllegalArgumentException("Invalid unicode escape");
                        }
                        String hex = input.substring(pos, pos + 4);
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException e) {
                            throw new IllegalArgumentException("Invalid unicode escape: \\u" + hex);
                        }
                        pos += 4;
                    }
                    default -> throw new IllegalArgumentException("Invalid escape '\\" + esc + "'");
                }
            } else if (c < 0x20) {
                throw new IllegalArgumentException("Unescaped control character in JSON string");
            } else {
                sb.append(c);
            }
        }
        throw new IllegalArgumentException("Unterminated string literal");
    }

    private Boolean readBoolean() {
        if (input.startsWith("true", pos)) {
            pos += 4;
            return Boolean.TRUE;
        }
        if (input.startsWith("false", pos)) {
            pos += 5;
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("Invalid boolean literal at position " + pos);
    }

    private Object readNull() {
        if (input.startsWith("null", pos)) {
            pos += 4;
            return null;
        }
        throw new IllegalArgumentException("Invalid null literal at position " + pos);
    }

    private Number readNumber() {
        int start = pos;
        if (peek('-')) {
            pos++;
        }
        if (pos >= input.length() || !Character.isDigit(input.charAt(pos))) {
            throw new IllegalArgumentException("Invalid number at position " + start);
        }
        if (input.charAt(pos) == '0') {
            pos++;
        } else {
            while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                pos++;
            }
        }
        boolean isFloat = false;
        if (peek('.')) {
            isFloat = true;
            pos++;
            if (pos >= input.length() || !Character.isDigit(input.charAt(pos))) {
                throw new IllegalArgumentException("Invalid fractional number at position " + start);
            }
            while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                pos++;
            }
        }
        if (pos < input.length() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
            isFloat = true;
            pos++;
            if (pos < input.length() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) {
                pos++;
            }
            if (pos >= input.length() || !Character.isDigit(input.charAt(pos))) {
                throw new IllegalArgumentException("Invalid exponent at position " + start);
            }
            while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                pos++;
            }
        }
        String raw = input.substring(start, pos);
        try {
            if (isFloat) {
                return Double.parseDouble(raw);
            }
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Number out of range: " + raw);
        }
    }

    private void skipWhitespace() {
        while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
            pos++;
        }
    }

    private boolean peek(char expected) {
        return pos < input.length() && input.charAt(pos) == expected;
    }

    private void expect(char expected) {
        if (pos >= input.length() || input.charAt(pos) != expected) {
            throw new IllegalArgumentException("Expected '" + expected + "' at position " + pos);
        }
        pos++;
    }

    private static void writeJson(StringBuilder sb, Object value, boolean pretty, int indent) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String s) {
            sb.append('"').append(escape(s)).append('"');
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Map<?, ?> map) {
            writeMap(sb, map, pretty, indent);
        } else if (value instanceof Collection<?> col) {
            writeCollection(sb, col, pretty, indent);
        } else {
            sb.append('"').append(escape(value.toString())).append('"');
        }
    }

    private static void writeMap(StringBuilder sb, Map<?, ?> map, boolean pretty, int indent) {
        if (map.isEmpty()) {
            sb.append("{}");
            return;
        }
        sb.append('{');
        int idx = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (idx++ > 0) {
                sb.append(',');
            }
            if (pretty) {
                sb.append('\n').append("  ".repeat(indent + 1));
            }
            sb.append('"').append(escape(String.valueOf(entry.getKey()))).append("\":");
            if (pretty) {
                sb.append(' ');
            }
            writeJson(sb, entry.getValue(), pretty, indent + 1);
        }
        if (pretty) {
            sb.append('\n').append("  ".repeat(indent));
        }
        sb.append('}');
    }

    private static void writeCollection(StringBuilder sb, Collection<?> col, boolean pretty, int indent) {
        if (col.isEmpty()) {
            sb.append("[]");
            return;
        }
        sb.append('[');
        int idx = 0;
        for (Object item : col) {
            if (idx++ > 0) {
                sb.append(',');
            }
            if (pretty) {
                sb.append('\n').append("  ".repeat(indent + 1));
            }
            writeJson(sb, item, pretty, indent + 1);
        }
        if (pretty) {
            sb.append('\n').append("  ".repeat(indent));
        }
        sb.append(']');
    }
}
