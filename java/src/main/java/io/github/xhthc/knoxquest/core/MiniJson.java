package io.github.xhthc.knoxquest.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal zero-dependency RFC 8259 JSON parser for KnoxQuest external packs and themes.
 * Avoids shading external JSON libraries into KnoxQuest_Client.jar.
 */
public final class MiniJson {
    public static final int MAX_NODES = 250_000;
    private final String src;
    private final int maxNodes;
    private int pos;
    private int depth;
    private int nodes;
    private int line = 1;
    private int col = 1;

    private MiniJson(String src, int maxNodes) {
        this.src = src;
        this.maxNodes = maxNodes;
    }

    public static Object parse(String text) {
        return parse(text, MAX_NODES);
    }

    public static Object parse(String text, int maxNodes) {
        int[] budget = { Math.max(1, maxNodes) };
        return parse(text, budget);
    }

    public static Object parse(String text, int[] remainingNodes) {
        if (text == null) {
            throw new IllegalArgumentException("JSON input is null");
        }
        int limit = remainingNodes != null && remainingNodes.length > 0 ? remainingNodes[0] : MAX_NODES;
        if (limit <= 0) {
            throw new IllegalArgumentException("JSON node limit exceeded");
        }
        String clean = text.startsWith("\uFEFF") ? text.substring(1) : text;
        MiniJson p = new MiniJson(clean, limit);
        p.skipWs();
        Object val = p.parseValue();
        p.skipWs();
        if (p.pos != p.src.length()) {
            throw p.error("Unexpected trailing character '" + p.src.charAt(p.pos) + "'");
        }
        if (remainingNodes != null && remainingNodes.length > 0) {
            remainingNodes[0] = Math.max(0, limit - p.nodes);
        }
        return val;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        return parseObject(text, MAX_NODES);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text, int maxNodes) {
        Object val = parse(text, maxNodes);
        if (!(val instanceof Map)) {
            throw new IllegalArgumentException("Expected top-level JSON object");
        }
        return (Map<String, Object>) val;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text, int[] remainingNodes) {
        Object val = parse(text, remainingNodes);
        if (!(val instanceof Map)) {
            throw new IllegalArgumentException("Expected top-level JSON object");
        }
        return (Map<String, Object>) val;
    }

    private Object parseValue() {
        skipWs();
        if (pos >= src.length()) {
            throw error("Unexpected end of JSON input");
        }
        if (++nodes > maxNodes) {
            throw error("JSON node limit exceeded");
        }
        char c = src.charAt(pos);
        switch (c) {
            case '{': case '[':
                if (++depth>64) throw error("JSON nesting limit exceeded");
                Object result = c=='{' ? parseObj() : parseArr();
                depth--;
                return result;
            case '"': return parseStr();
            case 't': return parseLiteral("true", Boolean.TRUE);
            case 'f': return parseLiteral("false", Boolean.FALSE);
            case 'n': return parseLiteral("null", null);
            default:
                if (c == '-' || (c >= '0' && c <= '9')) {
                    return parseNum();
                }
                throw error("Unexpected character '" + c + "'");
        }
    }

    private Map<String, Object> parseObj() {
        expect('{');
        skipWs();
        Map<String, Object> map = new LinkedHashMap<>();
        if (peek('}')) {
            advance();
            return Collections.unmodifiableMap(map);
        }
        while (true) {
            skipWs();
            if (!peek('"')) {
                throw error("Expected string key in object");
            }
            String key = parseStr();
            skipWs();
            expect(':');
            Object val = parseValue();
            if (map.containsKey(key)) throw error("Duplicate key: " + key);
            map.put(key, val);
            skipWs();
            if (peek(',')) {
                advance();
            } else if (peek('}')) {
                advance();
                return Collections.unmodifiableMap(map);
            } else {
                throw error("Expected ',' or '}' in object");
            }
        }
    }

    private List<Object> parseArr() {
        expect('[');
        skipWs();
        List<Object> list = new ArrayList<>();
        if (peek(']')) {
            advance();
            return Collections.unmodifiableList(list);
        }
        while (true) {
            list.add(parseValue());
            skipWs();
            if (peek(',')) {
                advance();
            } else if (peek(']')) {
                advance();
                return Collections.unmodifiableList(list);
            } else {
                throw error("Expected ',' or ']' in array");
            }
        }
    }

    private String parseStr() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (pos < src.length()) {
            char c = advance();
            if (c == '"') {
                String value=sb.toString();
                if (value.codePoints().anyMatch(cp->cp>=0xd800 && cp<=0xdfff)) throw error("Unpaired surrogate");
                return value;
            }
            if (c == '\\') {
                if (pos >= src.length()) {
                    throw error("Unterminated escape sequence");
                }
                char e = advance();
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (pos + 4 > src.length()) {
                            throw error("Truncated unicode escape");
                        }
                        String hex = src.substring(pos, pos + 4);
                        for (int i = 0; i < 4; i++) {
                            advance();
                        }
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException ex) {
                            throw error("Invalid unicode escape \\u" + hex);
                        }
                        break;
                    default:
                        throw error("Invalid escape '\\" + e + "'");
                }
            } else if (c < 0x20) {
                throw error("Unescaped control character in string");
            } else {
                sb.append(c);
            }
        }
        throw error("Unterminated string literal");
    }

    private Double parseNum() {
        int start = pos;
        if (peek('-')) {
            advance();
        }
        if (pos >= src.length()) {
            throw error("Invalid number");
        }
        if (peek('0')) {
            advance();
        } else if (src.charAt(pos) >= '1' && src.charAt(pos) <= '9') {
            while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
                advance();
            }
        } else {
            throw error("Invalid number digit");
        }
        if (peek('.')) {
            advance();
            int fracStart = pos;
            while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
                advance();
            }
            if (pos == fracStart) {
                throw error("Expected digit after decimal point");
            }
        }
        if (peek('e') || peek('E')) {
            advance();
            if (peek('+') || peek('-')) {
                advance();
            }
            int expStart = pos;
            while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
                advance();
            }
            if (pos == expStart) {
                throw error("Expected digit in exponent");
            }
        }
        String raw = src.substring(start, pos);
        try {
            double n=Double.parseDouble(raw);
            if (!Double.isFinite(n)) throw error("Number out of range");
            return n;
        } catch (NumberFormatException ex) {
            throw error("Malformed number '" + raw + "'");
        }
    }

    private Object parseLiteral(String lit, Object value) {
        if (!src.startsWith(lit, pos)) {
            throw error("Expected '" + lit + "'");
        }
        for (int i = 0; i < lit.length(); i++) {
            advance();
        }
        return value;
    }

    private void skipWs() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                advance();
            } else {
                break;
            }
        }
    }

    private boolean peek(char expected) {
        return pos < src.length() && src.charAt(pos) == expected;
    }

    private void expect(char expected) {
        if (!peek(expected)) {
            throw error("Expected '" + expected + "'");
        }
        advance();
    }

    private char advance() {
        char c = src.charAt(pos++);
        if (c == '\n') {
            line++;
            col = 1;
        } else {
            col++;
        }
        return c;
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException(msg + " at line " + line + ", col " + col);
    }
}
