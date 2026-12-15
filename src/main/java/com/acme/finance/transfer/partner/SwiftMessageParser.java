package com.acme.finance.transfer.partner;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONML;

/**
 * Converts partner-bank SWIFT XML envelopes to JSON for internal logging
 * and settlement hand-off.
 *
 * <p>Uses {@link JSONML} from {@code org.json:json}. Lightwell remediates
 * CVE-2022-45688 with a nesting-depth hard stop; this class adds an
 * application-level boundary so untrusted partner input is bounded and
 * rejected with a typed, controlled exception instead of an unchecked
 * library failure.
 */
public class SwiftMessageParser {

    /**
     * Application-side nesting limit. Matches the remediated library
     * hard-stop so a pathological document is rejected before it can drive
     * the recursive {@code JSONML.parse} stack into a DoS.
     */
    public static final int MAX_NESTING_DEPTH = 512;

    /**
     * Maximum accepted partner XML size (characters). A SWIFT envelope is
     * normally only a few KiB; this keeps the pre-scan and the parser bounded.
     */
    public static final int MAX_XML_CHARS = 256 * 1024;

    private final int maxNestingDepth;

    public SwiftMessageParser() {
        this(MAX_NESTING_DEPTH);
    }

    /**
     * @param maxNestingDepth deepest element nesting accepted by this parser;
     *                        must be at least 1
     */
    public SwiftMessageParser(int maxNestingDepth) {
        if (maxNestingDepth < 1) {
            throw new IllegalArgumentException("maxNestingDepth must be >= 1");
        }
        this.maxNestingDepth = maxNestingDepth;
    }

    /**
     * Parse a SWIFT / partner XML document into JSONML array form.
     *
     * @param xml partner message body
     * @return JSONML {@link JSONArray}
     * @throws SwiftMessageParseException if the XML is too large, exceeds the
     *         allowed nesting depth, or cannot be parsed safely
     * @throws IllegalArgumentException if {@code xml} is null or blank
     */
    public JSONArray toJsonArray(String xml) throws JSONException {
        if (xml == null || xml.trim().isEmpty()) {
            throw new IllegalArgumentException("swift xml message is required");
        }
        if (xml.length() > MAX_XML_CHARS) {
            throw new SwiftMessageParseException(
                    "SWIFT XML message is too large: " + xml.length()
                    + " characters (maximum " + MAX_XML_CHARS + ")");
        }

        int depth = maxElementDepth(xml);
        if (depth > maxNestingDepth) {
            throw new SwiftMessageParseException(
                    "SWIFT XML nesting depth " + depth
                    + " exceeds the maximum allowed depth of "
                    + maxNestingDepth);
        }

        try {
            return JSONML.toJSONArray(xml);
        } catch (JSONException e) {
            // The remediated jar hard-stops at depth 512. Preserve the cause
            // for diagnostics while returning a controlled application error.
            throw new SwiftMessageParseException(
                    "SWIFT XML could not be parsed safely: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            throw new SwiftMessageParseException(
                    "SWIFT XML could not be parsed safely", e);
        }
    }

    /**
     * Lightweight, non-validating element-depth scan used as a pre-flight
     * guard. It skips comments, CDATA, processing instructions and
     * declarations so markup inside them is not mistaken for nesting.
     */
    static int maxElementDepth(String xml) {
        int depth = 0;
        int max = 0;
        int i = 0;
        final int length = xml.length();

        while (i < length) {
            int lt = xml.indexOf('<', i);
            if (lt < 0) {
                break;
            }
            if (xml.startsWith("<!--", lt)) {
                int end = xml.indexOf("-->", lt + 4);
                i = end < 0 ? length : end + 3;
                continue;
            }
            if (xml.startsWith("<![CDATA[", lt)) {
                int end = xml.indexOf("]]>", lt + 9);
                i = end < 0 ? length : end + 3;
                continue;
            }
            if (xml.startsWith("<?", lt)) {
                int end = xml.indexOf("?>", lt + 2);
                i = end < 0 ? length : end + 2;
                continue;
            }
            if (xml.startsWith("<!", lt)) {
                int end = declarationEnd(xml, lt + 2);
                i = end < 0 ? length : end + 1;
                continue;
            }

            int end = tagEnd(xml, lt + 1);
            if (end < 0) {
                // Let JSONML produce the detailed syntax error.
                break;
            }

            if (xml.startsWith("</", lt)) {
                if (depth > 0) {
                    depth--;
                }
            } else if (!isSelfClosing(xml, lt, end)) {
                depth++;
                if (depth > max) {
                    max = depth;
                }
            }
            i = end + 1;
        }
        return max;
    }

    private static int tagEnd(String xml, int from) {
        char quote = 0;
        for (int i = from; i < xml.length(); i++) {
            char c = xml.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i;
            }
        }
        return -1;
    }

    private static int declarationEnd(String xml, int from) {
        int subset = 0;
        char quote = 0;
        for (int i = from; i < xml.length(); i++) {
            char c = xml.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '[') {
                subset++;
            } else if (c == ']' && subset > 0) {
                subset--;
            } else if (c == '>' && subset == 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isSelfClosing(String xml, int lt, int end) {
        int i = end - 1;
        while (i > lt && Character.isWhitespace(xml.charAt(i))) {
            i--;
        }
        return i > lt && xml.charAt(i) == '/';
    }

    /**
     * Build a nested XML document of the given element depth (for tests and
     * resilience probes). Depth 1 is {@code <e0>payload</e0>}.
     */
    public static String nestedXml(int depth, String payload) {
        if (depth < 1) {
            throw new IllegalArgumentException("depth must be >= 1");
        }
        String body = payload == null ? "" : payload;
        StringBuilder sb = new StringBuilder(depth * 16 + body.length());
        for (int i = 0; i < depth; i++) {
            sb.append('<').append('e').append(i).append('>');
        }
        sb.append(body);
        for (int i = depth - 1; i >= 0; i--) {
            sb.append("</").append('e').append(i).append('>');
        }
        return sb.toString();
    }
}
