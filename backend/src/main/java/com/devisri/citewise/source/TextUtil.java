package com.devisri.citewise.source;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small helpers shared by the source clients. */
final class TextUtil {

    /** Longest text kept per document; keeps prompts small for the free AI limits. */
    static final int MAX_TEXT = 6000;

    private static final Pattern BLOCK_TAG = Pattern.compile("(?i)</?(p|br|li|ul|ol|pre|div|blockquote|h[1-6])\\b[^>]*>");
    private static final Pattern ANY_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern HEX_ENTITY = Pattern.compile("&#x([0-9a-fA-F]+);");
    private static final Pattern DEC_ENTITY = Pattern.compile("&#(\\d+);");

    private TextUtil() {
    }

    /** Turns an HTML fragment (Hacker News, Stack Overflow) into plain text with single spaces. */
    static String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        String text = BLOCK_TAG.matcher(html).replaceAll(" ");
        text = ANY_TAG.matcher(text).replaceAll("");
        return unescape(text);
    }

    /** Decodes HTML entities and collapses whitespace. */
    static String unescape(String text) {
        if (text == null) {
            return "";
        }
        text = replaceCodePoints(HEX_ENTITY, text, 16);
        text = replaceCodePoints(DEC_ENTITY, text, 10);
        text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&nbsp;", " ").replace("&amp;", "&");
        return collapse(text);
    }

    /** URL-encodes a value for a query string. */
    static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Parses a response body as JSON, turning parse errors into a {@link SourceException}. */
    static JsonNode json(ObjectMapper mapper, String body, String source) {
        try {
            return mapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new SourceException(source + " returned a response that is not valid JSON", e);
        }
    }

    static String collapse(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    static String clip(String text) {
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT).trim();
    }

    /** Reads a text field; missing and JSON null both give "". */
    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText("");
    }

    private static String replaceCodePoints(Pattern pattern, String text, int radix) {
        Matcher m = pattern.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String replacement;
            try {
                replacement = new String(Character.toChars(Integer.parseInt(m.group(1), radix)));
            } catch (IllegalArgumentException e) {
                replacement = "";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }
}
